// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.voice

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Process
import android.os.SystemClock
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.assistant.Bridge
import io.github.joynix28.dialer.assistant.EchoGate
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.RouteKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/**
 * The user's voice, changed, in a cellular call. The line is taken the way the assistant takes it
 * (see CallBridge): what the microphone hears goes through the engine and then to the modem, and the
 * other person is played in the earpiece. Stopping, or the end of the call, gives everything back.
 */
internal object VoiceCall {
    enum class State { OFF, OPENING, ON, NO_SHIZUKU, NO_WAY, NO_MIC, BROKEN }
    enum class Heard { ALONE, BOTH, NOTHING }
    /** @param pure the true microphone is off the line for certain. @param sure the other person confirmed it. @param late in milliseconds. */
    data class Now(val state: State = State.OFF, val pure: Boolean = false, val sure: Boolean = false, val late: Int = 0, val step: Int = 0)

    private val _now = MutableStateFlow(Now())
    val now: StateFlow<Now> = _now
    val busy = MutableStateFlow(false)

    /** One attempt: a way into the call, see CallBridge, and whether the microphone is muted in it. */
    private data class Plan(val way: Int) { val muted: Boolean get() = way % 1000 >= 100 }

    /**
     * With the mute of the call first: nothing true can leave then, provided one of the [Ears] still
     * hears. Then with another microphone given to the call. The last ones only hope that the driver
     * takes the microphone off the line by itself.
     */
    private val plans = listOf(110, 100, 111, 101, 102, 103, 1010, 1000, 1012, 1002, 10, 0, 11, 1, 12, 2, 13, 3).map(::Plan)
    private val out = HashSet<Plan>()
    @Volatile private var plan = plans.first()
    @Volatile private var ear = ""
    @Volatile private var bridge: Bridge? = null
    private var job: Job? = null

    /** Main thread. */
    fun start(ctx: Context) { out.clear(); go(ctx) }

    private fun go(ctx: Context) {
        val before = job
        job = Graph.scope.launch {
            before?.let { it.cancel(); it.join() }
            busy.value = true
            _now.value = Now(State.OPENING, step = out.size)
            try { run(ctx.applicationContext) } catch (e: CancellationException) { throw e } catch (t: Throwable) {
                Journal.add("voice", "stopped: ${t.javaClass.simpleName} ${t.message}")
                _now.value = Now(State.BROKEN)
            } finally { withContext(NonCancellable + Dispatchers.IO) { release(ctx.applicationContext, bridge); bridge = null }; busy.value = false }
        }
    }

    fun stop() { job?.cancel(); job = null; _now.value = Now() }

    /** Gives the call back to the real microphone and the earpiece, and makes sure of it. */
    private fun release(ctx: Context, b: Bridge?) {
        b?.close()
        recover(ctx)
    }

    /** Also after a crash or a call that ended badly: a phone must never stay mute because of a voice. */
    fun recover(ctx: Context) {
        val v = Lab.voices(ctx)
        if (!v.held) return
        val am = ctx.getSystemService(AudioManager::class.java)
        // The mute button of the call screen has its own say while the call goes on.
        if (!CallManager.ui.value.audio.muted) runCatching { am?.isMicrophoneMute = false }
        Journal.add("voice", "line given back, microphone ${if (am?.isMicrophoneMute == true) "still muted" else "open"}, mode ${am?.mode}")
        v.held = false
    }

    /** What the other person says they hear. */
    fun heard(ctx: Context, h: Heard) {
        Journal.add("voice", "way ${plan.way}, $ear: heard $h, ${bridge?.info().orEmpty()}")
        val v = Lab.voices(ctx)
        if (h == Heard.ALONE) { v.good = plan.way to ear.substringBefore('/'); _now.value = _now.value.copy(sure = true); return }
        if (v.good?.first == plan.way) v.good = null
        out += plan
        // The mute takes the changed voice away as well: it would in every way that has it.
        if (h == Heard.NOTHING && plan.muted) out += plans.filter { it.muted && it.way % 10 == plan.way % 10 }
        go(ctx)
    }

    private suspend fun run(ctx: Context) = coroutineScope {
        val service = Health.helper(ctx) ?: run { _now.value = Now(State.NO_SHIZUKU); return@coroutineScope }
        val voices = Lab.voices(ctx)
        val good = voices.good
        // Loaded before the line is taken: nobody waits in silence.
        val changer = withContext(Dispatchers.IO) { Changer(voices) }
        var mic: Ear? = null
        try {
            var deaf = false
            for (p in plans.filter { it !in out }.sortedByDescending { it.way == good?.first }) {
                // No ear hears through the mute of this phone: the other ways that use it would not either.
                if (p.muted && deaf) continue
                val b = Bridge(ctx, service).apply { solo = true; output = device() }
                voices.held = true
                if (!withContext(Dispatchers.IO) { b.open(p.way) }) continue
                val e = withContext(Dispatchers.IO) {
                    // The mute reaches the driver a moment after it is asked for.
                    if (p.muted) { delay(300); Ears.find(service, good?.second.orEmpty())?.let { x -> if (x.name == "shell-2" && Ears.echoes(b, x)) { x.close(); null } else x } } else runCatching { Ears.ordinary() }.getOrNull()?.let { x -> if (Ears.hears(x)) x else { x.close(); null } }
                }
                if (e == null) { if (p.muted) deaf = true; Journal.add("voice", "way ${p.way}: nobody hears, ${b.info()}"); withContext(Dispatchers.IO) { b.close() }; continue }
                plan = p; ear = e.name; mic = e; bridge = b
                break
            }
            val b = bridge ?: run { _now.value = Now(State.NO_WAY, step = out.size); return@coroutineScope }
            Journal.add("voice", "way ${plan.way} with $ear, ${b.info()}")
            // What comes out of the earpiece must not go back as if the user had said it, nor the user's own
            // words come back from the other phone.
            val here = EchoGate(30)
            val there = EchoGate(60)
            b.shape = { f -> there.own(f); if (there.echoing) for (i in f.indices) f[i] = (f[i] / 12).toShort() }
            b.aloud = true
            launch(Dispatchers.IO) { b.listen { here.reference(it) } }
            // Earpiece, loudspeaker or headset: as chosen on the call screen.
            launch { CallManager.ui.map { it.audio.route }.distinctUntilChanged().collectLatest { b.output = device() } }
            _now.value = Now(State.ON, plan.muted, good?.first == plan.way, step = out.size)
            try { runInterruptible(Dispatchers.IO) { talk(b, mic!!, changer, here, there) { late -> _now.value = _now.value.copy(late = late) } } }
            // First of all, and here: the listener above only ends once the line is given back.
            finally { withContext(NonCancellable + Dispatchers.IO) { release(ctx, b) } }
            if (isActive) _now.value = Now(State.NO_MIC)
        } finally { withContext(NonCancellable + Dispatchers.IO) { mic?.close(); changer.close() } }
    }

    private fun device(): Int? = when (CallManager.ui.value.audio.route?.kind) {
        RouteKind.EARPIECE -> AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
        RouteKind.SPEAKER -> AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        else -> null
    }

    private fun talk(b: Bridge, mic: Ear, changer: Changer, here: EchoGate, there: EchoGate, tell: (Int) -> Unit) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        // Forty milliseconds: the engine works in less than half of that, and shorter blocks save little.
        val x = ShortArray(640)
        val ready = ArrayDeque<Short>()
        var blocks = 0
        var spent = 0L
        val half = ShortArray(320)
        var shut = 0
        while (!Thread.currentThread().isInterrupted) {
            if (mic.read(x) < 1) return
            val t0 = SystemClock.elapsedRealtimeNanos()
            var spoken = false
            for (k in 0 until x.size / half.size) {
                x.copyInto(half, 0, k * half.size, (k + 1) * half.size)
                if (here.own(half)) spoken = true else x.fill(0, k * half.size, (k + 1) * half.size)
            }
            shut = if (spoken) 0 else shut + 1
            val y = changer.push(x)
            // The engine finishes its last word, then breathes: that breath is not sent.
            if (shut > 4) y.fill(0)
            y.forEach { ready.addLast(it) }
            spent += SystemClock.elapsedRealtimeNanos() - t0
            // Late speech is worse than a gap: what piled up while the phone was busy is dropped.
            val ahead = b.until - SystemClock.elapsedRealtime()
            if (ahead > 400) b.flush()
            val whole = ready.size / Bridge.FRAME * Bridge.FRAME
            for (k in 0 until whole / Bridge.FRAME) { val f = ShortArray(Bridge.FRAME) { ready.removeFirst() }; there.reference(f); b.say(f) }
            if (++blocks % 25 == 0) { tell(40 + 45 + (spent / 25 / 1_000_000).toInt() + ahead.coerceIn(0, 400).toInt()); spent = 0 }
        }
    }

    /** The end of the call, a second one or the assistant: the line goes back at once. */
    suspend fun follow(ctx: Context) = CallManager.ui.map { u -> val c = u.primary; c != null && c.phase == CallPhase.ACTIVE && u.calls.size == 1 && !c.emergency }.distinctUntilChanged().collectLatest { ok -> if (!ok) { delay(50); if (busy.value || _now.value.state != State.OFF) withContext(Dispatchers.Main) { stop() }; delay(1_500); if (!busy.value) recover(ctx) } }
}
