// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import android.content.Context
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
import io.github.joynix28.dialer.core.Logbook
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
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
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
    /** Typed, not made into sound yet; then on its way to the line. The next one is made while the one before is heard. */
    private var box = Channel<Out>(Channel.UNLIMITED)
    private var line = Channel<Out>(Channel.UNLIMITED)
    /** Sentences of the user that nobody has heard yet. */
    private val waiting = AtomicInteger()
    /** The language of what is in the field, found while it is being typed. */
    private val draft = MutableStateFlow("")
    @Volatile private var guessed: Pair<String, String>? = null
    private var sound: Any? = null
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

    /** @param after what follows the first sentence of the greeting: left out when the user has something to say. */
    private class Out(val id: Int, val text: String, val language: String?, val keep: Boolean, val after: String? = null) {
        /** Since when somebody waits for it. */
        @Volatile var at = SystemClock.elapsedRealtime()
        /** Whole frames, as they are made. */
        val sound = Channel<ShortArray>(Channel.UNLIMITED)
        @Volatile var dead = false
        /** Where the second part begins, in frames given before it. */
        @Volatile var cutAt = Int.MAX_VALUE
    }
    private class Unwanted : Exception()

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
        line = Channel(Channel.UNLIMITED)
        waiting.set(0)
        draft.value = ""; guessed = null
        said.clear()
        Logbook.add("text", "begun, ${c.phase}, ${if (again) "again" else "first time"}, voice of the ${settings.textSpeaker.value}, written by ${settings.textWriter.value}")
        _ui.value = TextUi(callId, if (c.phase == CallPhase.ACTIVE) TextUi.State.OPENING else TextUi.State.WAITING, _ui.value.lines.takeIf { again }.orEmpty(), language = tongue.now, known = known, writer = settings.textWriter.value)
        job = scope.launch {
            try { hold(callId, again) } catch (e: CancellationException) { throw e } catch (t: Throwable) {
                Journal.add("text", "stopped: ${t.javaClass.simpleName} ${t.message}", true)
                fail(R.string.text_lost)
            }
        }
    }

    /** A ringing call is answered, and the first thing heard is the voice. */
    fun answer(callId: String) { start(callId); if (active) CallManager.answer(callId, quiet = true) }

    /** Back to the user's own voice. */
    fun stop() {
        if (!active) return
        Logbook.add("text", "the user takes their own voice back")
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
        line.close()
        synchronized(told) { told.keys.toList().forEach { if (told[it] == TextUi.Told.WAITING || told[it] == TextUi.Told.SPEAKING) told[it] = TextUi.Told.LOST } }
        show()
        val s = sound
        sound = null
        // The button for the loudspeaker is Android's business again, but only once the line is.
        if (b != null) { Journal.add("text", "closed, ${b.info()}"); scope.launch(Dispatchers.IO) { b.close(); withContext(Dispatchers.Main) { CallManager.giveSound(s) } } }
    }

    /** The microphone stays shut: somebody who chose to write does not want to be heard by surprise. The mute button opens it. */
    private fun fail(@StringRes why: Int) {
        Journal.add("text", "failed: ${ctx.resources.getResourceEntryName(why)}, ${bridge.value?.info().orEmpty()}", true)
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
        // The engine takes a second to wake up, and so does the finder of languages: not while somebody waits.
        val hello = if (again || !settings.textHello.value) null else greeting(tongue.now).let { (parts, l) ->
            Out(script.typed(parts.joinToString(" "), now()).also { synchronized(told) { told[it] = TextUi.Told.WAITING } }, parts.first(), l, true, parts.drop(1).joinToString(" ").ifEmpty { null })
        }
        show()
        launch(Dispatchers.IO) { if (hello == null) voice.warm(Tongues.locale(ctx, tongue.now)) else make(hello) }
        launch(Dispatchers.Default) { guess("Hello, this is me.") }
        launch(Dispatchers.Default) { draft.collectLatest { t -> if (t.length >= 6 && !fixed) { delay(150); guessed = t to guess(t) } } }
        CallManager.ui.first { u -> u.calls.none { it.id == callId && it.phase != CallPhase.ACTIVE } }
        if (CallManager.ui.value.calls.none { it.id == callId }) return@coroutineScope
        _ui.update { it.copy(state = TextUi.State.OPENING) }
        // The switchboard had it before, and gives the line back first.
        withTimeoutOrNull(4_000) { Graph.desk.ui.first { !it.closing } }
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
        _ui.update { it.copy(state = TextUi.State.ON, asking = !Graph.assistant.proven(), openMic = Graph.assistant.proven() && settings.assistantOpenMic.value) }
        // Made one after the other, and said one after the other: neither waits for the other.
        launch { for (o in box) make(o) }
        hello?.let { it.at = now(); tell(it) }
        for (o in line) tell(o)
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
        val b = Bridge(ctx, service).apply { solo = true; tap = { heard, mine -> CallTap.heard(heard); CallTap.said(mine ?: SILENCE) } }
        if (!b.open(p.code + if (native) 10_000 else 0)) return false
        way = p
        val old = bridge.value
        bridge.value = b
        old?.forget()
        withContext(Dispatchers.Main) {
            CallManager.setMuted(p.usual || !b.redirected)
            // From now on the button moves our own sound, at once: Android could not.
            sound = CallManager.takeSound(b.redirected) { k, _ -> hearOn(k) }
        }
        return true
    }

    private fun hearOn(kind: RouteKind?) { val v = Lab.voices(ctx); bridge.value?.hearOn(kind, v.native.value, v.nativeLoud) }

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
            script.entries().lastOrNull { it.assistant }?.let { send(Out(it.id, it.text, null, false)) }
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
        val on = CallManager.ui.value.audio.route?.kind
        Lab.voices(ctx).learn(on == RouteKind.SPEAKER, twice)
        val b = bridge.value ?: return
        Journal.add("text", "way ${way.code}: the other is heard ${if (twice) "twice" else "no more"} on $on, ${b.info()}")
        if (b.redirected) { hearOn(on); return }
        scope.launch { val s = Health.helper(ctx) ?: return@launch; withContext(Dispatchers.IO) { open(s, way) } }
    }

    // --- Speaking

    /** The first words, sentence by sentence, and the language they are really in. */
    private fun greeting(language: String): Pair<List<String>, String> {
        val own = settings.textHelloOwn.value.trim()
        val usual = Tongues.known(ctx).first()
        if (own.isNotEmpty() && language == usual) return Farewell.sentences(own) to usual
        val (c, l) = Tongues.words(ctx, language)
        val who = settings.assistantName.value.trim()
        val hello = if (who.isEmpty()) c.getString(R.string.text_hello_1) else c.getString(R.string.text_hello_1_name, who)
        return listOf(hello, c.getString(if (settings.textWriter.value == Writer.NONE) R.string.text_hello_2 else R.string.text_hello_2_written)) to l
    }

    fun greeting(): String = greeting(Tongues.known(ctx).first()).first.joinToString(" ")

    private fun byService() = settings.textSpeaker.value == Speaker.AI && AiClient.ready(Graph.keys.counts.value)

    /** Plays the first sentence here, as it will be heard. @return false when no voice can say it. */
    suspend fun preview(): Boolean = Tongues.known(ctx).first().let { l -> greeting(l).let { (t, x) -> Speech.play(voice.say(t.joinToString(" "), Tongues.locale(ctx, x), true, byService()) ?: return false); true } }

    /** @param language when it is known: the sentences of the app itself. */
    fun say(text: String, language: String? = null) {
        val t = text.trim().ifEmpty { return }
        if (!active) return
        val id = script.typed(t, now())
        synchronized(told) { told[id] = TextUi.Told.WAITING }
        show()
        Logbook.add("text", "to say: ${t.length} letters, ${waiting.get()} before it")
        send(Out(id, t, language, false))
    }

    private fun send(o: Out) { waiting.incrementAndGet(); if (!box.trySend(o).isSuccess) waiting.decrementAndGet() }

    /** A sentence that was cut or lost, once more. */
    fun again(id: Int) { val e = script.entries().firstOrNull { it.id == id && it.assistant } ?: return; mark(id, TextUi.Told.WAITING); send(Out(id, e.text, null, false)) }

    /** Stops the voice, and what was waiting behind it. */
    fun cut() {
        Logbook.add("text", "cut by the user, ${waiting.get()} waiting")
        cut = true
        for (c in listOf(line, box)) while (true) { val o = c.tryReceive().getOrNull() ?: break; o.dead = true; waiting.decrementAndGet(); mark(o.id, TextUi.Told.LOST) }
        bridge.value?.flush()
    }

    /** Turns words into sound, handed over from the first tenth of a second on. */
    private suspend fun make(o: Out) {
        // Before its sound: the line knows at once that something is coming, and in which order.
        if (!o.keep) line.trySend(o)
        val t0 = now()
        try {
            val l = o.language ?: language(o.text)
            if (l != tongue.now && !o.keep) { tongue.set(l); _ui.update { it.copy(language = l) } }
            val t1 = now()
            var begun = false
            var n = 0
            for ((i, words) in listOfNotNull(o.text, o.after).withIndex()) {
                if (i > 0) o.cutAt = n
                var fit: Refit? = null
                val ok = voice.flow(words, Tongues.locale(ctx, l), o.keep, byService()) { s, rate ->
                    if (o.dead) throw Unwanted()
                    val f = fit ?: Refit(rate, Bridge.RATE, Bridge.FRAME, Bridge.RATE / 10).also { fit = it }
                    val x = f.push(s)
                    if (x.isEmpty()) return@flow
                    if (!begun) { begun = true; Logbook.add("text", "voice ready ${now() - o.at} ms after the touch: ${t0 - o.at} waiting, ${t1 - t0} for the language, ${now() - t1} for the voice") }
                    n += x.size / Bridge.FRAME
                    o.sound.trySend(x)
                }
                fit?.end()?.takeIf { it.isNotEmpty() }?.let { n += it.size / Bridge.FRAME; o.sound.trySend(it) }
                if (!ok) break
            }
        } catch (_: Unwanted) { } catch (e: CancellationException) { throw e } catch (t: Throwable) { Logbook.bad("text", "no sound", t) } finally { o.sound.close() }
    }

    /** Found while it was being typed, as a rule. */
    private suspend fun language(text: String): String {
        if (fixed || Tongues.known(ctx).size < 2) return tongue.now
        guessed?.let { (t, l) -> if (text.startsWith(t.trim()) && t.trim().length * 10 >= text.length * 7) return l }
        val asked = scope.async(Dispatchers.Default) { guess(text) }
        return withTimeoutOrNull(250) { asked.await() } ?: tongue.now.also { Logbook.bad("text", "the language was not found in time, still $it") }
    }

    private fun ahead() = (bridge.value?.until ?: 0L) - now()

    private suspend fun tell(o: Out) {
        cut = false
        show()
        var n = 0
        var skipped = false
        val t0 = now()
        for (x in o.sound) {
            if (cut || o.dead) break
            // Somebody who has something to say does not wait for the end of a presentation.
            if (n >= o.cutAt && waiting.get() > 0) { skipped = true; break }
            if (n == 0) { mark(o.id, TextUi.Told.SPEAKING); Logbook.add("text", "on the line ${now() - o.at} ms after the touch") }
            // In small pieces, a second ahead at most: what is already sent cannot be taken back.
            var i = 0
            while (i < x.size && !cut) {
                val k = minOf(x.size - i, Bridge.RATE / 5)
                bridge.value?.say(x.copyOfRange(i, i + k))
                i += k; n += k / Bridge.FRAME
                while (!cut && ahead() > 1_000) delay(40)
                if (n >= o.cutAt && waiting.get() > 0) break
            }
        }
        while (!cut && ahead() > 100) delay(30)
        if (!o.keep && !o.dead) waiting.decrementAndGet()
        val ok = n > 0
        if (skipped) script.became(o.id, o.text)
        if (!ok && !cut && !o.dead) _ui.update { it.copy(problem = if (voice.foreign) R.string.text_no_voice else R.string.text_voice_late) }
        else if (ok) _ui.update { it.copy(problem = if (byService() && voice.resting) R.string.text_ai_slow else it.problem.takeIf { p -> p != R.string.text_no_voice && p != R.string.text_voice_late && p != R.string.text_ai_slow }) }
        val how = if (ok && !cut) "whole" else if (cut) "cut" else "no voice"
        Journal.add("text", "said in ${tongue.now}, asked of ${if (byService() && !voice.resting) "the service" else "the phone"}: $how, ${o.text.length} letters, ${n * 20} ms of sound in ${now() - t0} ms", !ok)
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
    fun typing(text: String) {
        draft.value = text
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
