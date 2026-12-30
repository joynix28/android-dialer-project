// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import androidx.annotation.StringRes
import dev.lyo.callrec.aidl.IRecorderService
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.ai.CallSummary
import io.github.joynix28.dialer.ai.Doors
import io.github.joynix28.dialer.ai.Keys
import io.github.joynix28.dialer.ai.Prompts
import io.github.joynix28.dialer.core.AiProvider
import io.github.joynix28.dialer.core.AnswerRules
import io.github.joynix28.dialer.core.AssistantAuto
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.core.Settings
import io.github.joynix28.dialer.spam.SpamAction
import io.github.joynix28.dialer.system.Notices
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.RouteKind
import io.github.joynix28.dialer.telecom.UiCall
import java.time.LocalDateTime
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class AssistantUi(
    /** The assistant holds the line: the user hears nothing and is not heard. */
    val active: Boolean = false,
    val callId: String? = null,
    val phase: Phase = Phase.IDLE,
    val lines: List<Line> = emptyList(),
    /** The user listens in, through the loudspeaker. */
    val listening: Boolean = false,
    val urgent: String? = null,
    val problem: Problem? = null,
    /** Nobody has confirmed yet that callers hear the assistant on this phone. */
    val asking: Boolean = false,
    /** This phone lets the room through whatever is tried: the user has to keep quiet. */
    val openMic: Boolean = false,
) {
    enum class Phase { IDLE, PREPARING, CONNECTING, SPEAKING, HEARING, THINKING, FAILED }
    enum class Problem(@StringRes val text: Int) {
        PHONE(R.string.assistant_no_phone), SHIZUKU(R.string.assistant_no_shizuku), SERVICE(R.string.assistant_no_service), VOICE(R.string.assistant_no_voice)
    }
    /** @param sure false while these are only the first guess at the caller's words. */
    data class Line(val assistant: Boolean, val text: String, val done: Boolean = true, val sure: Boolean = true)
}

/** What an engine can do on the line. */
internal interface Stage {
    fun play(pcm: ShortArray, rate: Int)
    /** The caller talks over the assistant: it stops. */
    fun interrupted()
    fun heard(text: String, done: Boolean)
    fun told(text: String, done: Boolean)
    fun urgent(reason: String)
    /** Hangs up once everything said has been heard. */
    fun end()
    /** False while the caller has not had a chance to say more, see Farewell. */
    fun mayEnd(sales: Boolean): Boolean
    /** The caller has finished a sentence: a soft sound tells them they were heard, until the answer comes. */
    fun thinking()
    fun hearing()
    /** Nothing to answer: it was a noise. */
    fun idle()
    /** Asks the caller to say it again. */
    suspend fun repeat()
    val anythingElse: String
    val speaking: Boolean
    /** @param language of these words, null: the one of the conversation. */
    suspend fun voice(text: String, language: String? = null): Pair<ShortArray, Int>?
    /** Said from its first tenth of a second on, while the rest is being made. */
    suspend fun speak(text: String, language: String? = null) { voice(text, language)?.let { currentCoroutineContext().ensureActive(); play(it.first, it.second) } }
}

/**
 * Answers in the user's place: says it is a machine, asks who calls and why, writes everything down
 * as it goes, and hands the line back at any moment. The user hears nothing of it unless they ask.
 *
 * It needs Shizuku and a phone that lets the system replace the microphone during a call. Only a
 * person on the line can say whether the voice arrives: during the first calls the screen asks, and
 * each "no" tries another way, see CallBridge. When none is left the assistant is withdrawn.
 */
class Assistant(private val ctx: Context, private val scope: CoroutineScope, private val settings: Settings) {
    private val _ui = MutableStateFlow(AssistantUi())
    val ui: StateFlow<AssistantUi> = _ui

    /** Switched on, with a service to think with, on a phone that did not refuse. */
    val offered: StateFlow<Boolean> = combine(settings.assistant.flow, Graph.keys.counts, settings.assistantRefused.flow, settings.noInternet.flow) { on, k, no, off -> on && !off && AiClient.ready(k) && possible(no) }
        .stateIn(scope, SharingStarted.Eagerly, settings.assistant.value && AiClient.ready(Graph.keys.counts.value) && possible(settings.assistantRefused.value))

    private val voice by lazy { Voice(ctx) }
    private var job: Job? = null
    /** See CallManager.takeSound. */
    private var sound: Any? = null
    /** The way into the call now in use; replaced while the conversation goes on when it turns out to be deaf. */
    private val bridge = MutableStateFlow<Bridge?>(null)
    private val said = LinkedHashMap<Path, Heard?>()
    private var path = Path.of(0)
    private var farewell = Farewell()
    private var stage: Line? = null
    private var script = Transcript()
    private var scribe: Scribe? = null
    private var number = ""
    private var name: String? = null
    private var startedAt = 0L

    /** The language of the conversation, which may change on the way. */
    private var tongue = Tongue("en")
    private fun usual(): String = Tongues.known(ctx).first()
    private fun locale(language: String): Locale = Tongues.locale(ctx, language)
    /** A sentence of the app, in the language of the conversation. */
    private fun words(id: Int): Pair<String, Locale> = Tongues.words(ctx, tongue.now).let { (c, l) -> c.getString(id) to locale(l) }
    private suspend fun greet(language: String): Pair<ShortArray, Int>? = greeting(language).let { (t, l) -> voice.say(t, l, keep = true) }

    /** The first sentence is fixed: people have a right to know they talk to a machine that writes. */
    fun greeting(): String = greeting(usual()).first

    private fun greeting(language: String): Pair<String, Locale> {
        val (c, l) = Tongues.words(ctx, language)
        val who = settings.assistantName.value.trim()
        val fixed = if (who.isEmpty()) c.getString(R.string.assistant_hello) else c.getString(R.string.assistant_hello_name, who)
        // The user's own question was written in one language only.
        val own = settings.assistantQuestion.value.trim().takeIf { l == Tongues.words(ctx, usual()).second }.orEmpty()
        return fixed + " " + own.ifEmpty { c.getString(R.string.assistant_question) } to locale(l)
    }

    /** While it rings: everything slow is done before the call is answered. */
    fun prepare() {
        if (!offered.value) return
        scope.launch(Dispatchers.IO) { runCatching { service() }; runCatching { greet(usual()) }; warm() }
    }

    /** With a service that speaks by itself, the first sentence is kept in the same voice. */
    private fun warm() {
        if (settings.aiProvider.value == AiProvider.GEMINI && settings.assistant.value) scope.launch(Dispatchers.IO) {
            val (c, l) = Tongues.words(ctx, usual())
            for (t in listOf(greeting(), c.getString(R.string.assistant_wait))) runCatching { voice.keep(t, locale(l)) }
        }
    }

    /** The settings page is open, or the words just changed. */
    fun rehearse() = warm()

    /** False once real calls showed that this phone, with this system version, keeps the voice for itself. */
    private fun possible(refused: String): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && refused != Build.FINGERPRINT
    fun supported(): Boolean = possible(settings.assistantRefused.value)
    fun proven(): Boolean = settings.assistantProven.value == Build.FINGERPRINT

    /** Starts over: another version of the app, or of the phone, may do better. */
    fun tryAgain() { settings.assistantRefused.value = ""; settings.assistantProven.value = ""; settings.assistantOpenMic.value = false; settings.assistantWay.value = -1 }

    /** Does it answer this call without being asked? What decided is written in the journal. */
    suspend fun takesAlone(c: UiCall): Boolean = withContext(Dispatchers.IO) {
        val s = settings
        val rules = AnswerRules(s.assistantAuto.value, s.assistantCount.value, s.assistantMoment.value, s.assistantFrom.value, s.assistantUntil.value, s.assistantSpares.value)
        if (rules.who == AssistantAuto.NEVER || c.emergency || !s.assistant.value) return@withContext false
        val why = when { !offered.value -> "no service, no phone or no internet"; !proven() -> "not proven on this phone"; s.assistantOpenMic.value -> "the microphone stays open"; else -> null }
        if (why != null) { Journal.add("assistant", "left to ring: $why"); return@withContext false }
        val earlier = if (!rules.counts || c.hidden || c.number.isBlank()) 0 else runCatching { Graph.callLogs.callsBefore(c.number, s.assistantWindow.value * 60_000L) }.getOrDefault(0)
        val quiet = runCatching {
            ctx.getSystemService(AudioManager::class.java).ringerMode != AudioManager.RINGER_MODE_NORMAL ||
                ctx.getSystemService(NotificationManager::class.java).currentInterruptionFilter.let { it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN }
        }.getOrDefault(false)
        val now = LocalDateTime.now()
        val f = AnswerRules.Facts(c.caller != null, c.caller?.starred == true, c.hidden, c.verdict?.action == SpamAction.WARN, earlier, quiet, now.hour * 60 + now.minute)
        rules.takes(f).also { Journal.add("assistant", (if (it) "takes it by itself" else "left to ring") + ": ${rules.who} ${rules.count} ${rules.moment}, contact ${f.contact}, earlier $earlier, quiet $quiet") }
    }

    /** What is missing on this phone, null when nothing is. Used by the settings page and before every call. */
    suspend fun missing(): AssistantUi.Problem? = when {
        !supported() -> AssistantUi.Problem.PHONE
        AiClient.current() == null -> AssistantUi.Problem.SERVICE
        service() == null -> AssistantUi.Problem.SHIZUKU
        greet(usual()) == null -> AssistantUi.Problem.VOICE
        else -> null
    }

    /** Plays the greeting on this phone, as callers will hear it. @return false when no voice can say it. */
    suspend fun preview(): Boolean {
        Speech.play(greet(usual()) ?: return false)
        return true
    }

    private suspend fun service(): IRecorderService? {
        if (!Graph.recorder.privilegedSupported || ShizukuWatch.state(ctx, 1_500) != ShizukuWatch.State.READY) return null
        Graph.recorder.shizuku.recompute()
        return withTimeoutOrNull(5_000) { Graph.recorder.shizuku.service.first { it != null } }
    }

    /** Main thread. */
    fun take(callId: String) {
        val c = CallManager.ui.value.calls.firstOrNull { it.id == callId } ?: return
        if (_ui.value.active || _ui.value.phase == AssistantUi.Phase.PREPARING || Graph.text.active) return
        number = c.number
        name = c.name
        startedAt = System.currentTimeMillis()
        _ui.value = AssistantUi(callId = callId, phase = AssistantUi.Phase.PREPARING)
        job = scope.launch {
            try {
                // Checked while it still rings: nobody should be left in silence with an assistant that cannot speak.
                val why = missing()
                if (why != null) {
                    Journal.add("assistant", "not answered: $why", true)
                    _ui.value = AssistantUi(callId = callId, phase = AssistantUi.Phase.FAILED, problem = why)
                    return@launch
                }
                withContext(Dispatchers.Main) {
                    if (CallManager.ui.value.calls.none { it.id == callId && it.phase == CallPhase.RINGING }) { _ui.value = AssistantUi(); return@withContext }
                    _ui.update { it.copy(active = true, phase = AssistantUi.Phase.CONNECTING, asking = !proven(), openMic = proven() && settings.assistantOpenMic.value) }
                    CallManager.answer(callId)
                }
                if (_ui.value.active) hold(callId)
            } catch (e: CancellationException) { throw e } catch (t: Throwable) {
                Journal.add("assistant", "stopped: ${t.javaClass.simpleName} ${t.message}", true)
                fail(AssistantUi.Problem.SERVICE)
            }
        }
    }

    private suspend fun hold(callId: String) = coroutineScope {
        withTimeoutOrNull(8_000) { CallManager.ui.first { u -> u.calls.any { it.id == callId && it.phase == CallPhase.ACTIVE } } } ?: run { reset(); return@coroutineScope }
        // Before anything else: the caller must never hear the room, nor the user the caller.
        withContext(Dispatchers.Main) { CallManager.setMuted(true) }
        hush(true)
        val service = service() ?: run { fail(AssistantUi.Problem.SHIZUKU); return@coroutineScope }
        val words = Transcript().also { script = it }
        val known = Tongues.known(ctx)
        val first = Tongues.greet(ctx, number, name != null).takeIf { it == known[0] || greet(it) != null } ?: known[0]
        val tongue = Tongue(first, known, Tongues.strict).also { tongue = it }
        val pen = AiClient.writer(settings.assistantWriter.value)?.let { Scribe(scope, words, tongue, it) { show(words) } }
        scribe = pen
        said.clear()
        farewell = Farewell()
        if (!connect(service, settings.assistantWay.value.takeIf { it >= 0 })) { refuse(service); return@coroutineScope }

        val l = Line(callId)
        stage = l
        val hello = greeting(first).first
        l.told(hello, true)
        val sound = greet(first)
        sound?.let { l.play(it.first, it.second) }

        val frames = Channel<ShortArray>(1_500, BufferOverflow.DROP_OLDEST)
        launch(Dispatchers.IO) {
            var b = bridge.value
            while (b != null) {
                b.listen { f -> l.level(f); pen?.add(f); frames.trySend(f) }
                val old = b
                // Closed on purpose to try another way in: the next one follows at once.
                b = withTimeoutOrNull(6_000) { bridge.first { it !== old } }
            }
            frames.close()
        }
        launch { watch(l) }
        val pace = settings.assistantPace.value.silenceMs
        fun prompt(past: List<Pair<String, String>> = emptyList()) = Prompts.assistant(settings.assistantName.value.trim(), settings.assistantQuestion.value.trim(), hello, locale(tongue.now), name, LocalDateTime.now(), minutes(), past, (known - tongue.now).map(::locale))
        val lead = settings.assistantMind.value.takeIf { AiClient.count(it, Graph.keys.counts.value) > 0 } ?: settings.aiProvider.value
        val client = AiClient.current(lead) ?: throw IllegalStateException("no service")
        // Gemini listens and speaks by itself; if that door is closed, or closes on the way, the slower way still works.
        // A long conversation outlives its connection: the next one is told what was said.
        var done = false
        var again = 0
        // Its keys that are not resting. A second one is tried, not a third: somebody is on the line.
        val live = if (lead != AiProvider.GEMINI) emptyList() else Doors.next(lead).filter { it.service == AiProvider.GEMINI.name && Doors.rest(it) == 0L }.take(2)
        var turn = 0
        pen?.on = live.isNotEmpty()
        while (!done && turn < live.size && again++ < 6) {
            val key = Graph.keys.get(Keys.Name.GEMINI, live[turn].key) ?: break
            val t0 = SystemClock.elapsedRealtime()
            done = runCatching { LiveEngine(key, prompt(if (again == 1) emptyList() else past()), settings.assistantVoice.value.id, pace, known.map { Tongues.full(ctx, it) }).run(frames, l) }
                .onFailure { if (it is CancellationException) throw it; Journal.add("assistant", "live: ${it.message}", true) }.getOrDefault(false)
            if (SystemClock.elapsedRealtime() - t0 < 30_000) turn++
        }
        // From here on the words are written from the sound anyway.
        pen?.on = false
        if (!done) StepEngine(client, prompt(), past(), tongue, pace).run(frames, l)
    }

    private fun minutes() = settings.assistantMinutes.value.coerceIn(1, 15)

    private fun past(): List<Pair<String, String>> = _ui.value.lines.filter { it.text.isNotBlank() }.map { (if (it.assistant) "assistant" else "user") to it.text }

    // --- The way into the call

    /** Opens the next way worth trying, the remembered one first. @return false when none is left. */
    private suspend fun connect(service: IRecorderService, start: Int?): Boolean = withContext(Dispatchers.IO) {
        while (true) {
            val p = Paths.next(start, said) ?: return@withContext false
            if (open(service, p)) return@withContext true
            said[p] = null
        }
        @Suppress("UNREACHABLE_CODE") false
    }

    private suspend fun open(service: IRecorderService, p: Path): Boolean {
        val b = Bridge(ctx, service)
        if (!b.open(p.code)) return false
        path = p
        b.aloud = _ui.value.listening
        val old = bridge.value
        bridge.value = b
        old?.forget()
        withContext(Dispatchers.Main) {
            CallManager.setMuted(p.usual || !b.redirected)
            // The loudspeaker button of the notification means the same as "listen in".
            sound = CallManager.takeSound(b.redirected) { k, asked -> if (asked && _ui.value.active) hear(k == RouteKind.SPEAKER) }
        }
        return true
    }

    /** What the person on the line hears: the assistant alone, the room behind it too, or nothing. */
    fun heard(what: Heard) {
        Journal.add("assistant", "way ${path.code}: heard $what, ${bridge.value?.info().orEmpty()}")
        if (what == Heard.ASSISTANT) { keep(false); return }
        val l = stage ?: return
        said[path] = what
        scope.launch {
            val hello = greet(tongue.now)
            l.interrupted()
            // One more second in this way, to write down what really leaves the phone: the voice, or a room that should be silent.
            if (what == Heard.NOTHING) hello?.let { l.play(it.first, it.second) }
            withContext(Dispatchers.IO) { delay(250); bridge.value?.let { Journal.add("assistant", "way ${path.code} leaves the phone at ${it.uplink()}") } }
            l.interrupted()
            val service = service()
            if (service == null) { fail(AssistantUi.Problem.SHIZUKU); return@launch }
            if (!connect(service, settings.assistantWay.value.takeIf { it >= 0 })) {
                // Better an assistant and a room that has to keep quiet than no assistant.
                val best = Paths.fallback(said)
                if (best == null || !withContext(Dispatchers.IO) { open(service, best) }) { refuse(service); return@launch }
                keep(true)
            }
            hello?.let { l.play(it.first, it.second) }
        }
    }

    private fun keep(open: Boolean) {
        settings.assistantWay.value = path.code
        settings.assistantOpenMic.value = open
        settings.assistantProven.value = Build.FINGERPRINT
        _ui.update { it.copy(asking = false, openMic = open) }
    }

    private fun refuse(service: IRecorderService) {
        // A service that died in the middle says nothing about the phone.
        if (!runCatching { service.asBinder().pingBinder() }.getOrDefault(false)) { fail(AssistantUi.Problem.SHIZUKU); return }
        settings.assistantRefused.value = Build.FINGERPRINT
        settings.assistantProven.value = ""
        fail(AssistantUi.Problem.PHONE)
    }

    /** The call's own volume at its lowest: whatever the phone still lets through stays inaudible. */
    private fun hush(on: Boolean) {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        val held = settings.heldVolume
        runCatching {
            if (on) {
                if (held.value < 0) held.value = am.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
                am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, am.getStreamMinVolume(AudioManager.STREAM_VOICE_CALL), 0)
            } else if (held.value >= 0) {
                am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, held.value, 0)
                held.value = -1
            } else return
            Logbook.add("sound", "call volume ${if (on) "turned down" else "given back"}: now ${am.getStreamVolume(AudioManager.STREAM_VOICE_CALL)} of ${am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)}")
        }
    }

    /** At start: the app was stopped while the assistant held the volume down. */
    fun recover() { if (settings.heldVolume.value >= 0 && !_ui.value.active) hush(false) }

    // --- Limits

    /** Silence and time limits, whatever the engine does. */
    private suspend fun watch(l: Line) {
        val t0 = SystemClock.elapsedRealtime()
        val limit = minutes() * 60_000L
        var asked = 0L
        while (true) {
            delay(500)
            val now = SystemClock.elapsedRealtime()
            // Thinking takes its time: the silence is ours.
            if (_ui.value.phase == AssistantUi.Phase.THINKING && now - l.thinkingSince < 25_000) { l.lastVoice = now; continue }
            val calm = now - maxOf(l.lastVoice, bridge.value?.until ?: 0L)
            if (l.lastVoice > asked) asked = 0L
            // During the first calls people compare two phones: silence means nothing then.
            val patient = if (_ui.value.asking) 30_000L else 0L
            when {
                now - t0 > limit -> { l.sayOwn(R.string.assistant_time_up); l.end(); return }
                calm > 14_000 + patient && asked == 0L -> { asked = now; l.sayOwn(R.string.assistant_still_there) }
                asked > 0L && now - asked > 12_000 && calm > 9_000 -> { l.sayOwn(R.string.assistant_goodbye); l.end(); return }
            }
        }
    }

    private fun fail(p: AssistantUi.Problem) {
        Journal.add("assistant", "failed: $p, ${bridge.value?.info().orEmpty()}", true)
        stopWork()
        _ui.update { it.copy(phase = AssistantUi.Phase.FAILED, problem = p, asking = false, openMic = false, listening = false) }
        // The caller waits in silence: the user has to know at once.
        Notices.urgent(ctx, name, number, ctx.getString(p.text) + " " + ctx.getString(R.string.assistant_take_it))
    }

    private fun stopWork() {
        job?.cancel()
        job = null
        val b = bridge.value
        bridge.value = null
        stage?.silent()
        stage = null
        val s = sound
        sound = null
        if (b != null) {
            Journal.add("assistant", "closed after ${(System.currentTimeMillis() - startedAt) / 1000} s, ${b.info()}")
            // Android is told where the sound goes only once the line is its own again: earlier it would not listen.
            scope.launch(Dispatchers.IO) { b.close(); hush(false); withContext(Dispatchers.Main) { CallManager.giveSound(s) } }
        } else hush(false)
    }

    /** Also after the end of the call, when nobody looks any more. */
    private fun show(words: Transcript) {
        if (words !== script) return
        val l = words.entries().map { AssistantUi.Line(it.assistant, it.text, it.done, it.assistant || it.settled) }
        _ui.update { if (it.callId == null) it else it.copy(lines = l) }
    }

    private fun reset() { stopWork(); _ui.value = AssistantUi() }

    // --- Commands of the user

    fun takeOver() {
        if (!_ui.value.active) return
        val aloud = _ui.value.listening
        Logbook.add("assistant", "the user takes the call, ${if (aloud) "was" else "was not"} listening")
        _ui.update { it.copy(active = false, phase = AssistantUi.Phase.IDLE, listening = false) }
        stopWork()
        CallManager.setMuted(false)
        // Somebody who was listening on the loudspeaker goes on so, unless they wear something. Everybody else has the phone at the ear.
        val worn = CallManager.ui.value.audio.routes.any { it.kind != RouteKind.EARPIECE && it.kind != RouteKind.SPEAKER }
        CallManager.setSpeaker(aloud && !worn)
    }

    /** Both voices on the loudspeaker, or in the headset when there is one. Nothing is heard before this, nor after. Main thread. */
    fun listen(on: Boolean) = hear(on)

    private fun hear(on: Boolean) {
        val b = bridge.value
        Logbook.add("assistant", "listening in: $on${if (b == null) ", no line yet" else ""}")
        // Played from here, whatever Android thinks of its own loudspeaker: it could not move this sound, and would remember the request until after the call.
        b?.aloud = on
        // Some phones go on playing the caller by themselves, at the ear: turned down again as soon as nobody listens.
        if (b == null || b.redirected) hush(!on)
        _ui.update { it.copy(listening = on) }
    }

    /** The message on the ringing screen has been read. */
    fun dismiss() { if (!_ui.value.active && _ui.value.phase == AssistantUi.Phase.FAILED) _ui.value = AssistantUi() }

    /** Words typed by the user, spoken by the assistant. */
    fun say(text: String) { val l = stage ?: return; scope.launch { l.interrupted(); l.sayNow(text) } }

    /** Called with every change of the calls. */
    fun follow(calls: List<UiCall>) {
        val id = _ui.value.callId ?: return
        if (calls.any { it.id == id && it.phase.live }) return
        val u = _ui.value
        val words = script
        val pen = scribe
        reset()
        val who = name
        val from = number
        val at = startedAt
        scope.launch {
            // The last words are still being written: a summary of guesses would be a guess.
            pen?.finish()
            val turns = words.entries().map { CallSummary.Turn(if (it.assistant) CallSummary.Who.ASSISTANT else CallSummary.Who.OTHER, it.text) }
            if (turns.none { it.who == CallSummary.Who.OTHER }) return@launch
            val callId = "a" + java.lang.Long.toString(at, 36)
            val s = Graph.summaries.fromAssistant(callId, from, who, at, System.currentTimeMillis() - at, turns, u.urgent != null)
            Notices.summary(ctx, callId, who, from, s, assistant = true)
        }
    }

    // --- The line, as engines see it

    private inner class Line(private val callId: String) : Stage {
        private val words = script
        private fun now() = SystemClock.elapsedRealtime()
        @Volatile var lastVoice = SystemClock.elapsedRealtime()
        private var noise = 200f

        fun level(f: ShortArray) {
            val r = Pcm.rms(f)
            if (r > maxOf(noise * 3, 300f)) lastVoice = SystemClock.elapsedRealtime() else noise = noise * 0.97f + r * 0.03f
        }

        override val speaking: Boolean get() = (bridge.value?.until ?: 0L) > SystemClock.elapsedRealtime()
        /** A voice comes in pieces: joined without a seam as long as one follows the other. */
        private var fit: Pair<Int, Refit>? = null
        @Synchronized private fun joined(pcm: ShortArray, rate: Int): ShortArray {
            val f = fit?.takeIf { it.first == rate && speaking } ?: (rate to Refit(rate, Bridge.RATE, Bridge.FRAME)).also { fit = it }
            return f.second.push(pcm)
        }
        override fun play(pcm: ShortArray, rate: Int) { quiet(); bridge.value?.say(joined(pcm, rate)); phase(AssistantUi.Phase.SPEAKING) }
        override fun interrupted() { quiet(); synchronized(this) { fit = null }; bridge.value?.flush() }
        override fun heard(text: String, done: Boolean) { if (done) words.said(text, now()) else words.guessed(text, false, now(), scribe?.speaking == true); show(words); if (done) phase(AssistantUi.Phase.THINKING) else if (waiting == null) phase(AssistantUi.Phase.HEARING) }
        override fun told(text: String, done: Boolean) { if (words.told(text, done, now())) scribe?.answered(); show(words) }
        override fun hearing() { quiet(); phase(AssistantUi.Phase.HEARING) }
        override fun idle() { quiet(); phase(AssistantUi.Phase.HEARING) }
        override val anythingElse: String get() = words(R.string.assistant_anything).first
        override suspend fun repeat() { quiet(); sayOwn(R.string.assistant_repeat) }

        // --- While it thinks

        @Volatile var thinkingSince = 0L
        @Volatile private var waiting: Job? = null

        @Synchronized private fun quiet() { waiting?.cancel(); waiting = null }

        /** Two soft notes: heard, thinking. A long wait is also explained in words, once. */
        @Synchronized override fun thinking() {
            quiet()
            thinkingSince = SystemClock.elapsedRealtime()
            phase(AssistantUi.Phase.THINKING)
            waiting = scope.launch {
                delay(250)
                if (settings.assistantBeep.value) sound(Tones.thinking(Bridge.RATE))
                delay(2_600)
                words(R.string.assistant_wait).let { (t, l) -> voice.say(t, l, keep = true) }?.let { (pcm, rate) -> if (isActive) sound(Pcm.resample(pcm, rate, Bridge.RATE)) }
                delay(2_400)
                repeat(5) { if (settings.assistantBeep.value) sound(Tones.still(Bridge.RATE)); delay(2_000) }
            }
        }

        fun silent() = quiet()
        private fun sound(pcm: ShortArray) { bridge.value?.say(pcm) }

        override fun mayEnd(sales: Boolean): Boolean {
            val caller = _ui.value.lines.filter { !it.assistant && it.text.isNotBlank() }
            return farewell.mayEnd(caller.size, caller.lastOrNull()?.text.orEmpty(), sales)
        }
        override suspend fun voice(text: String, language: String?): Pair<ShortArray, Int>? = voice.say(text, locale(Tongue.code(language) ?: tongue.now))

        override suspend fun speak(text: String, language: String?) { voice.flow(text, locale(Tongue.code(language) ?: tongue.now)) { s, r -> currentCoroutineContext().ensureActive(); play(s, r) } }

        suspend fun sayNow(text: String) { told(text, true); speak(text) }

        suspend fun sayOwn(id: Int) { val (t, l) = words(id); told(t, true); voice.say(t, l, keep = true)?.let { play(it.first, it.second) } }

        override fun urgent(reason: String) {
            if (_ui.value.urgent != null) return
            _ui.update { it.copy(urgent = reason) }
            Notices.urgent(ctx, name, number, reason)
        }

        override fun end() {
            scope.launch {
                var left = 24_000L
                // The last words may still be on their way.
                var calm = 0
                while (calm < 900 && left > 0) { delay(100); left -= 100; calm = if (speaking) 0 else calm + 100 }
                // Taken over in the meantime: it is the user's call now.
                withContext(Dispatchers.Main) { if (_ui.value.active && _ui.value.callId == callId) CallManager.hangUp(callId) }
            }
        }

        private fun phase(p: AssistantUi.Phase) = _ui.update { if (it.active) it.copy(phase = p) else it }
    }
}
