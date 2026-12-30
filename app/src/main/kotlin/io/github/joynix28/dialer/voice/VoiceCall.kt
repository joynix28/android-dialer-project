// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.voice

import android.content.Context
import android.media.AudioManager
import android.os.Process
import android.os.SystemClock
import dev.lyo.callrec.aidl.IRecorderService
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.assistant.Bridge
import io.github.joynix28.dialer.assistant.EchoGate
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.recording.CallTap
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.CallsUi
import io.github.joynix28.dialer.telecom.RouteKind
import java.util.concurrent.atomic.AtomicBoolean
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
    enum class State { OFF, WAITING, OPENING, ON, NO_SHIZUKU, NO_WAY, NO_MIC, BROKEN }
    enum class Heard { ALONE, BOTH, NOTHING }
    /** @param pure the true microphone is off the line for certain. @param sure the other person confirmed it. @param late in milliseconds. @param slow the phone barely keeps up. */
    data class Now(val state: State = State.OFF, val pure: Boolean = false, val sure: Boolean = false, val late: Int = 0, val step: Int = 0, val slow: Boolean = false)

    private val _now = MutableStateFlow(Now())
    val now: StateFlow<Now> = _now
    val busy = MutableStateFlow(false)
    /** The user listens to the voice before anybody answers: 0 no, 1 speaking, 2 working, 3 playing. */
    val trial = MutableStateFlow(0)
    private val wanted = MutableStateFlow(false)
    /** The line is taken again at once: the microphone stays shut in between. */
    @Volatile private var again = false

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
    /** See CallManager.takeSound. */
    @Volatile private var sound: Any? = null
    private var job: Job? = null

    /** Main thread. */
    fun start(ctx: Context) { if (!fits(CallManager.ui.value)) return; out.clear(); again = false; CallManager.silent = CallManager.ui.value.audio.muted; go(ctx) }

    fun listen() { if (_now.value.state == State.WAITING && trial.value == 0) wanted.value = true }

    private fun go(ctx: Context) {
        val before = job
        job = Graph.scope.launch {
            before?.let { it.cancel(); it.join() }
            // After the one before has let go: its last act is to hand the mute button back.
            if (CallManager.silent == null) withContext(Dispatchers.Main) { CallManager.silent = false }
            busy.value = true
            again = false
            _now.value = Now(State.OPENING, step = out.size)
            try { run(ctx.applicationContext) } catch (e: CancellationException) { throw e } catch (t: Throwable) {
                Journal.add("voice", "stopped: ${t.javaClass.simpleName} ${t.message}", true)
                _now.value = Now(State.BROKEN)
            } finally { withContext(NonCancellable + Dispatchers.IO) { release(ctx.applicationContext, bridge); bridge = null }; trial.value = 0; wanted.value = false; busy.value = false; if (!again) withContext(NonCancellable + Dispatchers.Main) { CallManager.silent = null } }
        }
    }

    fun stop() { again = false; job?.cancel(); job = null; _now.value = Now() }

    /** Gives the call back to the real microphone and the earpiece, and makes sure of it. */
    private suspend fun release(ctx: Context, b: Bridge?) {
        b?.close()
        if (again) mute(ctx, true) else recover(ctx)
        val s = sound
        sound = null
        if (s != null) withContext(Dispatchers.Main) { CallManager.giveSound(s) }
    }

    private fun mute(ctx: Context, on: Boolean) { ctx.getSystemService(AudioManager::class.java)?.let { a -> runCatching { if (a.isMicrophoneMute != on) a.isMicrophoneMute = on } } }

    /** Also after a crash or a call that ended badly: a phone must never stay mute because of a voice. */
    fun recover(ctx: Context) {
        val v = Lab.voices(ctx)
        if (!v.held) return
        val am = ctx.getSystemService(AudioManager::class.java)
        // The mute button of the call screen has its own say while the call goes on.
        val keep = CallManager.silent == true && CallManager.ui.value.primary?.phase?.live == true
        runCatching { am?.isMicrophoneMute = keep }
        Journal.add("voice", "line given back, microphone ${if (am?.isMicrophoneMute == true) "still muted" else "open"}, mode ${am?.mode}")
        v.held = false
    }

    /** What the other person says they hear. */
    fun heard(ctx: Context, h: Heard) {
        Journal.add("voice", "way ${plan.way}, $ear: heard $h, ${bridge?.info().orEmpty()}")
        val v = Lab.voices(ctx)
        if (h == Heard.ALONE) { v.good = plan.way to ear.substringBefore('/'); _now.value = _now.value.copy(sure = true); return }
        if (v.good?.first == plan.way) v.good = null
        if (v.last?.first == plan.way) v.last = null
        out += plan
        // The mute takes the changed voice away as well: it would in every way that has it.
        if (h == Heard.NOTHING && plan.muted) out += plans.filter { it.muted && it.way % 10 == plan.way % 10 }
        again = true
        go(ctx)
    }

    /** What the user hears of the other person: twice, or nothing. */
    fun other(ctx: Context, twice: Boolean) {
        val on = CallManager.ui.value.audio.route?.kind
        Journal.add("voice", "way ${plan.way}: the other is heard ${if (twice) "twice" else "no more"} on $on, ${bridge?.info().orEmpty()}")
        val v = Lab.voices(ctx)
        v.learn(on == RouteKind.SPEAKER, twice)
        val b = bridge ?: return
        // Off the line by the mode of the call: only our own playing changes. Else the volume was turned down as well.
        if (b.redirected) b.hearOn(on, v.native.value, v.nativeLoud) else { again = true; go(ctx) }
    }

    /**
     * Nobody answered yet. The microphone is shut from now on: the first word they hear is already the
     * changed one. Until then the voice can be chosen, and listened to.
     */
    private suspend fun wait(ctx: Context, service: IRecorderService, voices: Voices, changer: Changer) {
        fun ringing() = CallManager.ui.value.primary?.phase == CallPhase.DIALING
        if (!ringing()) return
        voices.held = true
        _now.value = Now(State.WAITING)
        Journal.add("voice", "ready before the answer")
        while (ringing()) {
            mute(ctx, true)
            if (wanted.value) {
                wanted.value = false
                try { withContext(Dispatchers.IO) { hear(ctx, service, voices, changer) { ringing() } } } catch (e: CancellationException) { throw e } catch (t: Throwable) { Journal.add("voice", "trial: ${t.javaClass.simpleName} ${t.message}") }
                trial.value = 0
            }
            delay(100)
        }
        _now.value = Now(State.OPENING)
    }

    /** Four seconds in, the same four seconds out. Given up at once when somebody answers. */
    private suspend fun hear(ctx: Context, service: IRecorderService, voices: Voices, changer: Changer, going: () -> Boolean) {
        trial.value = 1
        delay(200)
        val said = ArrayList<ShortArray>()
        val ear = Ears.find(service, (voices.good ?: voices.last)?.second.orEmpty()) ?: return
        ear.use { e -> while (said.size < 100 && going()) { val x = ShortArray(640); if (e.read(x) < 1) break; said += x } }
        if (!going()) return
        trial.value = 2
        val y = ArrayList<Short>()
        for (x in said) { if (!going()) return; changer.push(x).forEach { y.add(it) } }
        trial.value = 3
        Lab.play(ctx, y.toShortArray(), going)
    }

    private suspend fun run(ctx: Context) = coroutineScope {
        val service = Health.helper(ctx) ?: run { _now.value = Now(State.NO_SHIZUKU); return@coroutineScope }
        val voices = Lab.voices(ctx)
        val good = voices.good
        val tip = good ?: voices.last
        // Loaded before the line is taken: nobody waits in silence.
        val changer = withContext(Dispatchers.IO) { Changer(voices) }
        var mic: Ear? = null
        try {
            wait(ctx, service, voices, changer)
            if (CallManager.ui.value.primary?.phase != CallPhase.ACTIVE) { _now.value = Now(); return@coroutineScope }
            var deaf = false
            for (p in plans.filter { it !in out }.sortedByDescending { it.way == tip?.first }) {
                // No ear hears through the mute of this phone: the other ways that use it would not either.
                if (p.muted && deaf) continue
                val b = Bridge(ctx, service).apply { solo = true }
                voices.held = true
                if (!withContext(Dispatchers.IO) { b.open(p.way + if (voices.native.value) 10_000 else 0) }) continue
                // The mute of a method before, or of the waiting, would silence this one.
                if (!p.muted) mute(ctx, false)
                val e = withContext(Dispatchers.IO) {
                    // The mute reaches the driver a moment after it is asked for.
                    if (p.muted) delay(300)
                    listenIn(service, b, p, tip?.second.orEmpty())
                }
                if (e == null) { if (p.muted) deaf = true; Journal.add("voice", "way ${p.way}: nobody hears, ${b.info()}", true); withContext(Dispatchers.IO) { b.close() }; continue }
                plan = p; ear = e.name; mic = e; bridge = b
                break
            }
            val b = bridge ?: run { _now.value = Now(State.NO_WAY, step = out.size); return@coroutineScope }
            voices.last = plan.way to ear.substringBefore('/')
            Journal.add("voice", "way ${plan.way} with $ear, ${if (voices.native.value) "played by the phone" else "played here"}, ${b.info()}")
            // What comes out of the earpiece must not go back as if the user had said it, nor the user's own
            // words come back from the other phone.
            val here = EchoGate(30)
            val there = EchoGate(60)
            b.shape = { f -> there.own(f); if (there.echoing) for (i in f.indices) f[i] = (f[i] / 12).toShort() }
            // Android cannot move a sound that is not its own: from now on the loudspeaker button does it here, at once.
            withContext(Dispatchers.Main) { sound = CallManager.takeSound(b.redirected) { k, _ -> b.hearOn(k, voices.native.value, voices.nativeLoud) } }
            val lost = AtomicBoolean(false)
            CallTap.open()
            launch(Dispatchers.IO) { b.listen { here.reference(it); CallTap.heard(it) }; lost.set(true) }
            _now.value = Now(State.ON, plan.muted, good?.first == plan.way, step = out.size)
            try {
                var tries = 0
                while (true) {
                    val t0 = SystemClock.elapsedRealtime()
                    runInterruptible(Dispatchers.IO) { talk(b, mic!!, changer, here, there, voices, lost) { late, slow -> _now.value = _now.value.copy(late = late, slow = slow) } }
                    if (SystemClock.elapsedRealtime() - t0 > 10_000) tries = 0
                    if (lost.get() || ++tries > 3) break
                    // Another app or another route took this microphone away. The true one stays shut, another ear is found.
                    Journal.add("voice", "$ear stopped, looking for another")
                    mic?.close()
                    mic = withContext(Dispatchers.IO) { listenIn(service, b, plan, "") } ?: break
                    ear = mic!!.name
                }
                if (lost.get()) Journal.add("voice", "the line was closed from outside, ${b.info()}", true)
            }
            // First of all, and here: the listener above only ends once the line is given back.
            finally { CallTap.close(); withContext(NonCancellable + Dispatchers.IO) { release(ctx, b) } }
            if (isActive) _now.value = Now(if (lost.get()) State.BROKEN else State.NO_MIC)
        } finally { withContext(NonCancellable + Dispatchers.IO) { mic?.close(); changer.close() } }
    }

    /** Blocking. */
    private fun listenIn(service: IRecorderService, b: Bridge, p: Plan, first: String): Ear? =
        if (p.muted) Ears.find(service, first)?.let { x -> if (x.name == "shell-2" && Ears.echoes(b, x)) { x.close(); null } else x }
        else runCatching { Ears.ordinary() }.getOrNull()?.let { x -> if (Ears.hears(x)) x else { x.close(); null } }

    private fun talk(b: Bridge, mic: Ear, changer: Changer, here: EchoGate, there: EchoGate, voices: Voices, lost: AtomicBoolean, tell: (Int, Boolean) -> Unit) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        // Forty milliseconds: the engine works in less than half of that, and shorter blocks save little.
        val x = ShortArray(640)
        val ready = ArrayDeque<Short>()
        var blocks = 0
        var spent = 0L
        val half = ShortArray(320)
        var shut = 0
        // Played by the phone itself, the loudspeaker is heard before the copy of the call that tells the echo
        // apart gets here: the microphone waits for it. At the ear there is nothing to wait for.
        val late = ArrayDeque<ShortArray>()
        var behind = 0
        while (!Thread.currentThread().isInterrupted && !lost.get()) {
            if (mic.read(x) < 1) return
            val t0 = SystemClock.elapsedRealtimeNanos()
            var spoken = false
            for (k in 0 until x.size / half.size) {
                val wait = if (voices.native.value && (!b.redirected || voices.nativeLoud) && CallManager.ui.value.audio.route?.kind == RouteKind.SPEAKER) 4 else 0
                late.addLast(x.copyOfRange(k * half.size, (k + 1) * half.size))
                while (late.size > wait + 1) late.removeFirst()
                if (late.size > wait) late.removeFirst().copyInto(half) else half.fill(0)
                half.copyInto(x, k * half.size)
                if (here.own(half)) spoken = true else x.fill(0, k * half.size, (k + 1) * half.size)
            }
            shut = if (spoken) 0 else shut + 1
            val y = changer.push(x)
            // The engine finishes its last word, then breathes: that breath is not sent.
            if (shut > 4 || CallManager.silent == true) y.fill(0)
            y.forEach { ready.addLast(it) }
            spent += SystemClock.elapsedRealtimeNanos() - t0
            // Late speech is worse than a gap: what piled up while the phone was busy is dropped.
            val ahead = b.until - SystemClock.elapsedRealtime()
            if (ahead > 400) b.flush()
            val whole = ready.size / Bridge.FRAME * Bridge.FRAME
            for (k in 0 until whole / Bridge.FRAME) { val f = ShortArray(Bridge.FRAME) { ready.removeFirst() }; there.reference(f); CallTap.said(f); b.say(f) }
            if (++blocks % 25 == 0) {
                val work = (spent / 25 / 1_000_000).toInt()
                // Forty milliseconds of speech have to be ready in less than that.
                behind = if (work > 34) behind + 1 else 0
                tell(40 + 45 + work + ahead.coerceIn(0, 400).toInt(), behind >= 3)
                spent = 0
            }
        }
    }

    /** One call, and not an emergency: with two, nobody could tell who hears which voice. */
    fun fits(u: CallsUi): Boolean { val c = u.primary; return c != null && (c.phase == CallPhase.ACTIVE || c.phase == CallPhase.DIALING) && u.calls.size == 1 && !c.emergency }

    /** The end of the call, a second one or the assistant: the line goes back at once. */
    suspend fun follow(ctx: Context) = CallManager.ui.map(::fits).distinctUntilChanged().collectLatest { ok -> if (!ok) { delay(50); if (busy.value || _now.value.state != State.OFF) withContext(Dispatchers.Main) { stop() }; delay(1_500); if (!busy.value) recover(ctx) } }
}
