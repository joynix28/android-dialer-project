// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.annotation.StringRes
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.ai.CallSummary
import io.github.joynix28.dialer.ai.Prompts
import io.github.joynix28.dialer.core.AiProvider
import io.github.joynix28.dialer.core.AssistantAuto
import io.github.joynix28.dialer.core.Settings
import io.github.joynix28.dialer.spam.SpamAction
import io.github.joynix28.dialer.system.Notices
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.UiCall
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime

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
) {
    enum class Phase { IDLE, CONNECTING, SPEAKING, HEARING, THINKING, FAILED }
    enum class Problem(@StringRes val text: Int) { PHONE(R.string.assistant_no_phone), SHIZUKU(R.string.assistant_no_shizuku), SERVICE(R.string.assistant_no_service) }
    data class Line(val assistant: Boolean, val text: String, val done: Boolean = true)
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
    fun thinking()
    val speaking: Boolean
    suspend fun voice(text: String): Pair<ShortArray, Int>?
}

/**
 * Answers in the user's place: says it is a machine, asks who calls and why, writes everything down
 * as it goes, and hands the line back at any moment.
 *
 * It needs Shizuku and a phone that lets the system replace the microphone during a call. Whether
 * this phone does is only certain after a first real call; until then nothing is taken automatically.
 */
class Assistant(private val ctx: Context, private val scope: CoroutineScope, private val settings: Settings) {
    private val _ui = MutableStateFlow(AssistantUi())
    val ui: StateFlow<AssistantUi> = _ui

    /** Switched on, with a service to think with. */
    val offered: StateFlow<Boolean> = combine(settings.assistant.flow, settings.aiProvider.flow, Graph.keys.known) { on, p, k -> on && AiClient.ready(p, k) }
        .stateIn(scope, SharingStarted.Eagerly, settings.assistant.value && AiClient.ready(settings.aiProvider.value, Graph.keys.known.value))

    private val voice by lazy { Voice(ctx) }
    private var job: Job? = null
    private var bridge: Bridge? = null
    private var stage: Line? = null
    private var number = ""
    private var name: String? = null
    private var startedAt = 0L

    val locale: java.util.Locale get() = ctx.resources.configuration.locales[0]

    /** The first sentence is fixed: people have a right to know they talk to a machine that writes. */
    fun greeting(): String {
        val who = settings.assistantName.value.trim()
        val fixed = if (who.isEmpty()) ctx.getString(R.string.assistant_hello) else ctx.getString(R.string.assistant_hello_name, who)
        return fixed + " " + settings.assistantQuestion.value.trim().ifEmpty { ctx.getString(R.string.assistant_question) }
    }

    /** While it rings: everything slow is done before the call is answered. */
    fun prepare() {
        if (!offered.value || !supported()) return
        Graph.recorder.shizuku.recompute()
        scope.launch(Dispatchers.IO) { runCatching { voice.say(greeting(), locale) } }
    }

    /** False once a real call showed that this phone, with this system version, plays the voice elsewhere. */
    fun supported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && settings.assistantRefused.value != Build.FINGERPRINT
    fun proven(): Boolean = settings.assistantProven.value == Build.FINGERPRINT

    fun takesAlone(c: UiCall): Boolean {
        if (!offered.value || !proven() || c.emergency || c.hidden && settings.assistantAuto.value != AssistantAuto.UNKNOWN) return false
        return when (settings.assistantAuto.value) {
            AssistantAuto.NEVER -> false
            AssistantAuto.SUSPICIOUS -> c.caller == null && c.verdict?.action == SpamAction.WARN
            AssistantAuto.UNKNOWN -> c.caller == null
        }
    }

    fun take(callId: String) {
        val c = CallManager.ui.value.calls.firstOrNull { it.id == callId } ?: return
        if (_ui.value.active) return
        if (!supported()) { byText(c); return }
        number = c.number
        name = c.name
        startedAt = System.currentTimeMillis()
        _ui.value = AssistantUi(active = true, callId = callId, phase = AssistantUi.Phase.CONNECTING)
        CallManager.answer(callId)
        job = scope.launch {
            try { hold(callId) } catch (e: CancellationException) { throw e } catch (t: Throwable) { fail(AssistantUi.Problem.SERVICE) }
        }
    }

    /** Phones that keep their call audio to themselves: the question goes by message. */
    private fun byText(c: UiCall) {
        val text = ctx.getString(R.string.assistant_sms)
        if (c.canReplyByText) CallManager.decline(c.id, text) else CallManager.decline(c.id)
    }

    private suspend fun hold(callId: String) = coroutineScope {
        withTimeoutOrNull(8_000) { CallManager.ui.first { u -> u.calls.any { it.id == callId && it.phase == CallPhase.ACTIVE } } } ?: run { reset(); return@coroutineScope }
        // Before anything is said: the caller must never hear the room.
        CallManager.setMuted(true)
        CallManager.useEarpiece()
        if (ShizukuWatch.state(ctx, 1_500) != ShizukuWatch.State.READY) { fail(AssistantUi.Problem.SHIZUKU); return@coroutineScope }
        Graph.recorder.shizuku.recompute()
        val service = withTimeoutOrNull(5_000) { Graph.recorder.shizuku.service.first { it != null } }
        if (service == null) { fail(AssistantUi.Problem.SHIZUKU); return@coroutineScope }
        val b = Bridge(service)
        bridge = b
        if (!withContext(Dispatchers.IO) { b.open() }) { settings.assistantRefused.value = Build.FINGERPRINT; fail(AssistantUi.Problem.PHONE); return@coroutineScope }

        val l = Line(b, callId)
        stage = l
        val hello = greeting()
        l.told(hello, true)
        voice.say(hello, locale)?.let { l.play(it.first, it.second) }
        settings.assistantProven.value = Build.FINGERPRINT

        val frames = Channel<ShortArray>(1_500, BufferOverflow.DROP_OLDEST)
        launch(Dispatchers.IO) { b.listen { f -> l.level(f); frames.trySend(f) }; frames.close() }
        launch { watch(l) }
        val prompt = Prompts.assistant(settings.assistantName.value.trim(), settings.assistantQuestion.value.trim(), hello, locale, name, LocalDateTime.now())
        val client = AiClient.current() ?: throw IllegalStateException("no service")
        val key = Graph.keys.get(io.github.joynix28.dialer.ai.Keys.Name.GEMINI)
        // Gemini listens and speaks by itself; if that door is closed, the slower way still works.
        val live = settings.aiProvider.value == AiProvider.GEMINI && key != null && runCatching { LiveEngine(key!!, prompt).run(frames, l) }.onFailure { if (it is CancellationException) throw it }.isSuccess
        if (!live) StepEngine(client, prompt, hello, locale.language).run(frames, l)
    }

    /** Silence and time limits, whatever the engine does. */
    private suspend fun watch(l: Line) {
        val t0 = SystemClock.elapsedRealtime()
        val limit = settings.assistantMinutes.value.coerceIn(1, 15) * 60_000L
        var asked = 0L
        while (true) {
            delay(500)
            val now = SystemClock.elapsedRealtime()
            val calm = now - maxOf(l.lastVoice, bridge?.until ?: 0L)
            if (l.lastVoice > asked) asked = 0L
            when {
                now - t0 > limit -> { l.sayNow(ctx.getString(R.string.assistant_time_up)); l.end(); return }
                calm > 14_000 && asked == 0L -> { asked = now; l.sayNow(ctx.getString(R.string.assistant_still_there)) }
                asked > 0L && now - asked > 12_000 && calm > 9_000 -> { l.sayNow(ctx.getString(R.string.assistant_goodbye)); l.end(); return }
            }
        }
    }

    private fun fail(p: AssistantUi.Problem) {
        stopWork()
        _ui.value = _ui.value.copy(phase = AssistantUi.Phase.FAILED, problem = p)
        // The caller waits in silence: the user has to know at once.
        Notices.urgent(ctx, name, number, ctx.getString(p.text) + " " + ctx.getString(R.string.assistant_take_it))
    }

    private fun stopWork() {
        job?.cancel()
        job = null
        val b = bridge
        bridge = null
        stage = null
        if (b != null) scope.launch(Dispatchers.IO) { b.close() }
    }

    private fun reset() { stopWork(); _ui.value = AssistantUi() }

    // --- Commands of the user

    fun takeOver() {
        if (!_ui.value.active) return
        stopWork()
        CallManager.setMuted(false)
        _ui.value = _ui.value.copy(active = false, phase = AssistantUi.Phase.IDLE)
    }

    fun listen(on: Boolean) { CallManager.setSpeaker(on); _ui.value = _ui.value.copy(listening = on) }

    /** Words typed by the user, spoken by the assistant. */
    fun say(text: String) { val l = stage ?: return; scope.launch { l.interrupted(); l.sayNow(text) } }

    /** Called with every change of the calls. */
    fun follow(calls: List<UiCall>) {
        val id = _ui.value.callId ?: return
        if (calls.any { it.id == id && it.phase.live }) return
        val u = _ui.value
        reset()
        val turns = u.lines.filter { it.text.isNotBlank() }.map { CallSummary.Turn(if (it.assistant) CallSummary.Who.ASSISTANT else CallSummary.Who.OTHER, it.text) }
        if (turns.none { it.who == CallSummary.Who.OTHER }) return
        val who = name
        val from = number
        val at = startedAt
        scope.launch {
            val callId = "a" + java.lang.Long.toString(at, 36)
            val s = Graph.summaries.fromAssistant(callId, from, who, at, System.currentTimeMillis() - at, turns, u.urgent != null)
            Notices.summary(ctx, callId, who, from, s, assistant = true)
        }
    }

    // --- The line, as engines see it

    private inner class Line(private val b: Bridge, private val callId: String) : Stage {
        @Volatile var lastVoice = SystemClock.elapsedRealtime()
        private var noise = 200f

        fun level(f: ShortArray) {
            val r = Pcm.rms(f)
            if (r > maxOf(noise * 3, 300f)) lastVoice = SystemClock.elapsedRealtime() else noise = noise * 0.97f + r * 0.03f
        }

        override val speaking: Boolean get() = b.until > SystemClock.elapsedRealtime()
        override fun play(pcm: ShortArray, rate: Int) { b.say(Pcm.resample(pcm, rate, Bridge.RATE)); phase(AssistantUi.Phase.SPEAKING) }
        override fun interrupted() { b.flush() }
        override fun heard(text: String, done: Boolean) { line(false, text, done); phase(if (done) AssistantUi.Phase.THINKING else AssistantUi.Phase.HEARING) }
        override fun told(text: String, done: Boolean) = line(true, text, done)
        override fun thinking() = phase(AssistantUi.Phase.THINKING)
        override suspend fun voice(text: String): Pair<ShortArray, Int>? = voice.say(text, locale)

        suspend fun sayNow(text: String) { told(text, true); voice(text)?.let { play(it.first, it.second) } }

        override fun urgent(reason: String) {
            if (_ui.value.urgent != null) return
            _ui.value = _ui.value.copy(urgent = reason)
            Notices.urgent(ctx, name, number, reason)
        }

        override fun end() {
            scope.launch {
                var left = 24_000L
                while (speaking && left > 0) { delay(100); left -= 100 }
                delay(500)
                // Taken over in the meantime: it is the user's call now.
                if (_ui.value.active && _ui.value.callId == callId) CallManager.hangUp(callId)
            }
        }

        private fun phase(p: AssistantUi.Phase) { if (_ui.value.active) _ui.value = _ui.value.copy(phase = p) }

        /** Text arrives in pieces: an unfinished line grows until it is done. */
        @Synchronized private fun line(assistant: Boolean, text: String, done: Boolean) {
            val l = _ui.value.lines.toMutableList()
            val last = l.lastOrNull()
            if (last != null && !last.done && last.assistant == assistant) l[l.lastIndex] = last.copy(text = last.text + text, done = done)
            else { if (text.isBlank()) return; if (last != null && !last.done) l[l.lastIndex] = last.copy(done = true); l += AssistantUi.Line(assistant, text.trimStart(), done) }
            _ui.value = _ui.value.copy(lines = l)
        }
    }
}
