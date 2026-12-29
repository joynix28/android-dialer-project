// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import android.content.Context
import android.media.AudioDeviceInfo
import android.os.Build
import android.os.SystemClock
import android.view.textclassifier.TextClassificationManager
import android.view.textclassifier.TextLanguage
import androidx.annotation.StringRes
import dev.lyo.callrec.aidl.IRecorderService
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.ai.CallSummary
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.Settings
import io.github.joynix28.dialer.core.Speaker
import io.github.joynix28.dialer.core.Writer
import io.github.joynix28.dialer.recording.CallTap
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.RouteKind
import io.github.joynix28.dialer.telecom.UiCall
import io.github.joynix28.dialer.voice.Lab
import io.github.joynix28.dialer.voice.VoiceCall
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class TextUi(
    val callId: String? = null,
    val state: State = State.OFF,
    val lines: List<Line> = emptyList(),
    /** The other person is talking right now. */
    val hearing: Boolean = false,
    /** Nobody has confirmed yet that the voice arrives with this phone. */
    val asking: Boolean = false,
    /** This phone lets the room through whatever is tried. */
    val openMic: Boolean = false,
    /** Why it does not work, or what it does without. */
    @StringRes val problem: Int? = null,
    val writer: Writer = Writer.NONE,
    /** The voice speaks this one. */
    val language: String = "",
    /** Several to choose from. */
    val known: List<String> = emptyList(),
) {
    /** WAITING: the other person has not answered yet. */
    enum class State { OFF, WAITING, OPENING, ON }
    enum class Told { WAITING, SPEAKING, SAID, LOST }
    /** @param told for the user's own words. @param sure false while the words of the other person may still change. */
    data class Line(val id: Int, val mine: Boolean, val text: String, val told: Told = Told.SAID, val sure: Boolean = true)

    val active: Boolean get() = state != State.OFF
    val speaking: Boolean get() = lines.any { it.told == Told.SPEAKING }
}

/**
 * The user types, a voice says it to the other person, and the microphone stays shut from the first second
 * to the last. The line is taken the way the assistant takes it, see [Bridge]: what was learnt about this
 * phone serves both. The other person is heard as in any call; what they say can also be written down, by
 * the phone or by the user's AI service. Neither is needed: without Internet the phone's own voice speaks.
 */
class TextCall(private val ctx: Context, private val scope: CoroutineScope, private val settings: Settings) {
    private val _ui = MutableStateFlow(TextUi())
    val ui: StateFlow<TextUi> = _ui
    val active: Boolean get() = _ui.value.active

    private val voice by lazy { Voice(ctx) }
    private val bridge = MutableStateFlow<Bridge?>(null)
    private var job: Job? = null
    private var way = Path.of(0)
    private val said = LinkedHashMap<Path, Heard?>()
    private var script = Transcript(APART_MS)
    private var tongue = Tongue("en")
    /** Chosen on the call screen: no longer guessed from the words. */
    @Volatile private var fixed = false
    private var box = Channel<Out>(Channel.UNLIMITED)
    private val told = HashMap<Int, TextUi.Told>()
    @Volatile private var pen: Scribe? = null
    @Volatile private var ear: PhoneEar? = null
    /** The sentence being said is cut short. */
    @Volatile private var cut = false
    @Volatile private var typedAt = 0L

    // Of the call the conversation belongs to: it may be interrupted and taken up again.
    private var number = ""
    private var name: String? = null
    private var startedAt = 0L

    private class Out(val id: Int, val text: String, val language: String?, val keep: Boolean)

    /** On this phone, for this call. */
    fun offered(c: UiCall): Boolean = settings.textCall.value && Graph.assistant.supported() && !c.emergency && !c.conference

    // --- Start and end. Main thread.

    fun start(callId: String) {
        val c = CallManager.ui.value.calls.firstOrNull { it.id == callId } ?: return
        if (active || !offered(c) || Graph.assistant.ui.value.active) return
        if (_ui.value.callId != callId) { script = Transcript(APART_MS); told.clear(); number = c.number; name = c.name; startedAt = System.currentTimeMillis() }
        val again = script.entries().isNotEmpty()
        val known = Tongues.known(ctx)
        if (!again) { fixed = false; tongue = Tongue(Tongues.greet(ctx, c.number, c.name != null), known, Tongues.strict) }
        box = Channel(Channel.UNLIMITED)
        said.clear()
        _ui.value = TextUi(callId, if (c.phase == CallPhase.ACTIVE) TextUi.State.OPENING else TextUi.State.WAITING, _ui.value.lines.takeIf { again }.orEmpty(), language = tongue.now, known = known, writer = settings.textWriter.value)
        job = scope.launch {
            try { hold(callId, again) } catch (e: CancellationException) { throw e } catch (t: Throwable) {
                Journal.add("text", "stopped: ${t.javaClass.simpleName} ${t.message}")
                fail(R.string.text_lost)
            }
        }
    }

    /** A ringing call is answered, and the first thing heard is the voice. */
    fun answer(callId: String) { start(callId); if (active) CallManager.answer(callId) }

    /** Back to the user's own voice. */
    fun stop() {
        if (!active) return
        release()
        _ui.update { it.copy(state = TextUi.State.OFF, asking = false, openMic = false, hearing = false, problem = null) }
        CallManager.setMuted(false)
    }

    private fun release() {
        job?.cancel(); job = null
        val b = bridge.value
        bridge.value = null
        CallTap.close()
        ear?.let { e -> if (Build.VERSION.SDK_INT >= 33) e.stop() }
        ear = null
        box.close()
        synchronized(told) { told.keys.toList().forEach { if (told[it] == TextUi.Told.WAITING || told[it] == TextUi.Told.SPEAKING) told[it] = TextUi.Told.LOST } }
        show()
        if (b != null) { Journal.add("text", "closed, ${b.info()}"); scope.launch(Dispatchers.IO) { b.close() } }
    }

    /** The microphone stays shut: somebody who chose to write does not want to be heard by surprise. The mute button opens it. */
    private fun fail(@StringRes why: Int) {
        Journal.add("text", "failed: ${ctx.resources.getResourceEntryName(why)}, ${bridge.value?.info().orEmpty()}")
        release()
        _ui.update { it.copy(state = TextUi.State.OFF, asking = false, openMic = false, hearing = false, problem = why) }
    }

    /** The message was read. */
    fun dismiss() = _ui.update { it.copy(problem = null) }

    /** Called with every change of the calls. */
    fun follow(calls: List<UiCall>) {
        val u = _ui.value
        val id = u.callId ?: return
        val c = calls.firstOrNull { it.id == id }
        // Put on hold for another call: the line is not ours any more.
        if (c != null && c.phase.live) { if (active && c.phase == CallPhase.HOLDING) stop(); return }
        val words = script
        val last = pen
        pen = null
        release()
        _ui.value = TextUi()
        val row = Triple(number, name, startedAt)
        scope.launch {
            last?.finish()
            if (!settings.textKeep.value) return@launch
            val turns = words.entries().map { CallSummary.Turn(if (it.assistant) CallSummary.Who.ME else CallSummary.Who.OTHER, it.text) }
            if (turns.size > 1) Graph.summaries.fromTyped("t" + java.lang.Long.toString(row.third, 36), row.first, row.second, row.third, System.currentTimeMillis() - row.third, turns)
        }
    }

    // --- On the line

    private suspend fun hold(callId: String, again: Boolean) = coroutineScope {
        // The changed voice has the same line: it lets go first.
        if (VoiceCall.busy.value) { withContext(Dispatchers.Main) { VoiceCall.stop() }; withTimeoutOrNull(4_000) { VoiceCall.busy.first { !it } }; delay(200) }
        withContext(Dispatchers.Main) { CallManager.setMuted(true) }
        // The engine takes a second to wake up: not while somebody waits.
        if (!again && settings.textHello.value) launch { greeting(tongue.now).let { (t, l) -> sound(t, l, true) } }
        CallManager.ui.first { u -> u.calls.none { it.id == callId && it.phase != CallPhase.ACTIVE } }
        if (CallManager.ui.value.calls.none { it.id == callId }) return@coroutineScope
        _ui.update { it.copy(state = TextUi.State.OPENING) }
        withContext(Dispatchers.Main) { CallManager.setMuted(true) }
        val service = Health.helper(ctx) ?: run { fail(R.string.text_no_shizuku); return@coroutineScope }
        if (!connect(service, settings.assistantWay.value.takeIf { it >= 0 })) { refuse(service); return@coroutineScope }
        if (settings.textLoud.value) withContext(Dispatchers.Main) { CallManager.setSpeaker(true) }
        Journal.add("text", "way ${way.code}, writer ${settings.textWriter.value}, languages ${Tongues.known(ctx)}, ${bridge.value?.info().orEmpty()}")
        write(settings.textWriter.value)
        CallTap.open()
        launch(Dispatchers.IO) {
            var b = bridge.value
            while (b != null) {
                b.listen(::frame)
                val old = b
                // Closed on purpose to try another way in: the next one follows at once.
                b = withTimeoutOrNull(6_000) { bridge.first { it !== old } }
            }
            withContext(Dispatchers.Main) { if (active) fail(R.string.text_lost) }
        }
        launch { CallManager.ui.map { it.audio.route }.distinctUntilChanged().collectLatest { bridge.value?.output = device() } }
        _ui.update { it.copy(state = TextUi.State.ON, asking = !Graph.assistant.proven(), openMic = Graph.assistant.proven() && settings.assistantOpenMic.value) }
        if (!again && settings.textHello.value) greeting(tongue.now).let { (t, l) -> tell(Out(script.typed(t, now()).also { told[it] = TextUi.Told.WAITING }, t, l, true)) }
        for (o in box) tell(o)
    }

    private fun now() = SystemClock.elapsedRealtime()

    /** 20 ms of the other person. */
    private fun frame(f: ShortArray) {
        pen?.add(f)
        val e = ear
        if (e != null && Build.VERSION.SDK_INT >= 33) e.add(f)
        val talking = pen?.speaking == true || e != null && Build.VERSION.SDK_INT >= 33 && e.speaking
        if (talking != _ui.value.hearing) _ui.update { it.copy(hearing = talking) }
    }

    private fun device(): Int? = when (CallManager.ui.value.audio.route?.kind) {
        RouteKind.EARPIECE -> AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
        RouteKind.SPEAKER -> AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        else -> null
    }

    private suspend fun connect(service: IRecorderService, first: Int?): Boolean = withContext(Dispatchers.IO) {
        while (true) {
            val p = Paths.next(first, said) ?: return@withContext false
            if (open(service, p)) return@withContext true
            said[p] = null
        }
        @Suppress("UNREACHABLE_CODE") false
    }

    private suspend fun open(service: IRecorderService, p: Path): Boolean {
        // Some phones go on playing the other person by themselves: learnt with the changed voice.
        val native = Lab.voices(ctx).native.value
        val b = Bridge(ctx, service).apply { solo = true; output = device(); tap = { heard, mine -> CallTap.heard(heard); CallTap.said(mine ?: SILENCE) } }
        if (!b.open(p.code + if (native) 10_000 else 0)) return false
        way = p
        withContext(Dispatchers.Main) { CallManager.setMuted(p.usual || !b.redirected) }
        b.aloud = !native
        val old = bridge.value
        bridge.value = b
        old?.forget()
        return true
    }

    /** What the other person says they hear: the voice alone, the room behind it too, or nothing. */
    fun heard(what: Heard) {
        Journal.add("text", "way ${way.code}: heard $what, ${bridge.value?.info().orEmpty()}")
        if (what == Heard.ASSISTANT) { keep(false); return }
        said[way] = what
        scope.launch {
            val service = Health.helper(ctx) ?: run { fail(R.string.text_no_shizuku); return@launch }
            if (!connect(service, settings.assistantWay.value.takeIf { it >= 0 })) {
                val best = Paths.fallback(said)
                if (best == null || !withContext(Dispatchers.IO) { open(service, best) }) { refuse(service); return@launch }
                keep(true)
            }
            // The last sentence once more: the question is about this one.
            script.entries().lastOrNull { it.assistant }?.let { box.trySend(Out(it.id, it.text, null, false)) }
        }
    }

    private fun keep(open: Boolean) {
        settings.assistantWay.value = way.code
        settings.assistantOpenMic.value = open
        settings.assistantProven.value = Build.FINGERPRINT
        _ui.update { it.copy(asking = false, openMic = open) }
    }

    private fun refuse(service: IRecorderService) {
        // A service that died in the middle says nothing about the phone.
        if (!runCatching { service.asBinder().pingBinder() }.getOrDefault(false)) { fail(R.string.text_no_shizuku); return }
        settings.assistantRefused.value = Build.FINGERPRINT
        settings.assistantProven.value = ""
        fail(R.string.text_no_phone)
    }

    /** The other person is heard twice, or not at all: some phones play them by themselves, some do not. */
    fun other(twice: Boolean) {
        Lab.voices(ctx).native(twice)
        val b = bridge.value ?: return
        Journal.add("text", "way ${way.code}: the other is heard ${if (twice) "twice" else "no more"}, ${b.info()}")
        if (b.redirected) { b.aloud = !twice; return }
        scope.launch { val s = Health.helper(ctx) ?: return@launch; withContext(Dispatchers.IO) { open(s, way) } }
    }

    // --- Speaking

    /** The first sentence, and the language it is really in. */
    private fun greeting(language: String): Pair<String, String> {
        val own = settings.textHelloOwn.value.trim()
        val usual = Tongues.known(ctx).first()
        if (own.isNotEmpty() && language == usual) return own to usual
        val (c, l) = Tongues.words(ctx, language)
        val who = settings.assistantName.value.trim()
        val hello = if (who.isEmpty()) c.getString(R.string.text_hello_1) else c.getString(R.string.text_hello_1_name, who)
        return hello + " " + c.getString(if (settings.textWriter.value == Writer.NONE) R.string.text_hello_2 else R.string.text_hello_2_written) to l
    }

    fun greeting(): String = greeting(Tongues.known(ctx).first()).first

    private suspend fun sound(text: String, language: String, keep: Boolean) = voice.say(text, Tongues.locale(ctx, language), keep, ai = settings.textSpeaker.value == Speaker.AI && AiClient.ready(Graph.keys.counts.value))

    /** Plays the first sentence here, as it will be heard. @return false when no voice can say it. */
    suspend fun preview(): Boolean = Tongues.known(ctx).first().let { l -> greeting(l).let { (t, x) -> Speech.play(sound(t, x, true) ?: return false); true } }

    fun say(text: String) {
        val t = text.trim().ifEmpty { return }
        if (!active) return
        val id = script.typed(t, now())
        synchronized(told) { told[id] = TextUi.Told.WAITING }
        show()
        box.trySend(Out(id, t, null, false))
    }

    /** A sentence that was cut or lost, once more. */
    fun again(id: Int) { val e = script.entries().firstOrNull { it.id == id && it.assistant } ?: return; mark(id, TextUi.Told.WAITING); box.trySend(Out(id, e.text, null, false)) }

    /** Stops the voice, and what was waiting behind it. */
    fun cut() {
        cut = true
        while (true) { val o = box.tryReceive().getOrNull() ?: break; mark(o.id, TextUi.Told.LOST) }
        bridge.value?.flush()
    }

    private suspend fun tell(o: Out) {
        cut = false
        show()
        val l = o.language ?: withContext(Dispatchers.Default) { guess(o.text) }.also { g -> if (g != tongue.now) { tongue.set(g); _ui.update { it.copy(language = g) } } }
        val ai = settings.textSpeaker.value == Speaker.AI
        var ok = false
        // The phone's voice is ready at once: the first sentence is heard while the next is made. The service counts requests.
        for (s in if (ai || o.keep) listOf(o.text) else Farewell.sentences(o.text)) {
            if (cut) break
            val (pcm, rate) = sound(s, l, o.keep) ?: continue
            if (cut) break
            ok = true
            mark(o.id, TextUi.Told.SPEAKING)
            bridge.value?.say(Pcm.resample(pcm, rate, Bridge.RATE))
            while (!cut && (bridge.value?.until ?: 0L) - now() > 120) delay(60)
        }
        if (!ok && !cut) _ui.update { it.copy(problem = R.string.text_no_voice) } else if (ok) _ui.update { if (it.problem == R.string.text_no_voice) it.copy(problem = null) else it }
        Journal.add("text", "said in $l, asked of ${if (ai) "the service" else "the phone"}: ${if (ok && !cut) "whole" else if (cut) "cut" else "no voice"}, ${o.text.length} letters")
        mark(o.id, if (ok && !cut) TextUi.Told.SAID else TextUi.Told.LOST)
    }

    /** The language of the typed words, among those expected. Too short to tell: the one in use. */
    private fun guess(text: String): String {
        val known = Tongues.known(ctx)
        if (fixed || known.size < 2 || text.length < 6 || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return tongue.now
        return runCatching {
            val r = ctx.getSystemService(TextClassificationManager::class.java).textClassifier.detectLanguage(TextLanguage.Request.Builder(text).build())
            val all = (0 until r.localeHypothesisCount).map { r.getLocale(it).let { l -> io.github.joynix28.dialer.core.Languages.code(l.language) to r.getConfidenceScore(l) } }.filter { it.first in known }
            all.maxByOrNull { it.second }?.takeIf { it.second > if (it.first == tongue.now) 0f else 0.6f }?.first
        }.getOrNull() ?: tongue.now
    }

    /** @param language null: guessed again from the words. */
    fun language(language: String?) {
        fixed = language != null
        if (language != null) { tongue.set(language); _ui.update { it.copy(language = language) } }
    }
    val chosen: Boolean get() = fixed

    /** The keyboard is in use: a soft note now and then tells the other person that something is coming. */
    fun typing() {
        if (_ui.value.state != TextUi.State.ON || !settings.textBeep.value || _ui.value.speaking || _ui.value.hearing) return
        val t = now()
        if (t - typedAt < 4_000) return
        typedAt = t
        bridge.value?.takeIf { it.until < t }?.say(Tones.still(Bridge.RATE))
    }

    // --- Writing

    /** Also during the call: who writes from now on. */
    fun write(w: Writer) {
        settings.textWriter.value = w
        pen?.on = false
        pen = null
        ear?.let { if (Build.VERSION.SDK_INT >= 33) it.stop() }
        ear = null
        _ui.update { it.copy(writer = w, hearing = false, problem = null) }
        if (!active) return
        when (w) {
            Writer.NONE -> Unit
            Writer.AI -> {
                val client = AiClient.writer(settings.assistantWriter.value)
                if (client == null) _ui.update { it.copy(problem = R.string.text_no_ai) }
                else pen = Scribe(scope, script, tongue, client) { heardIn(); show() }.also { it.on = true }
            }
            Writer.PHONE -> if (Build.VERSION.SDK_INT >= 33) {
                if (PhoneEar.kind(ctx) == PhoneEar.Kind.NONE) _ui.update { it.copy(problem = R.string.text_no_ear) }
                else ear = PhoneEar(ctx, scope, script, tongue, if (fixed) emptyList() else Tongues.known(ctx), { heardIn(); show() }) { why ->
                    _ui.update { it.copy(problem = when (why) { PhoneEar.Trouble.LANGUAGE -> R.string.text_no_words; PhoneEar.Trouble.SILENT -> it.problem ?: R.string.text_ear_silent; PhoneEar.Trouble.ABSENT -> R.string.text_no_ear }) }
                }.also { it.start() }
            }
        }
    }

    /** They changed language: the voice follows. */
    private fun heardIn() { if (!fixed && _ui.value.language != tongue.now) _ui.update { it.copy(language = tongue.now) } }

    private fun mark(id: Int, t: TextUi.Told) { synchronized(told) { told[id] = t }; show() }

    private fun show() {
        val l = synchronized(told) { script.entries().map { TextUi.Line(it.id, it.assistant, it.text, told[it.id] ?: TextUi.Told.SAID, it.assistant || it.settled) } }
        _ui.update { if (it.callId == null) it else it.copy(lines = l) }
    }

    private companion object {
        const val APART_MS = 1_600L
        val SILENCE = ShortArray(Bridge.FRAME)
    }
}
