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
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.recording.CallTap
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.CallsUi
import io.github.joynix28.dialer.telecom.RouteKind
import io.github.joynix28.mark.Finder
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The user's voice, changed or signed, in a cellular call. The line is taken the way the assistant takes it
 * (see CallBridge): what the microphone hears goes through a [Turner] and then to the modem, and the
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
    /** How long the search may leave the other person without the user's voice, when nobody asked for it. */
    private const val PATIENCE = 3_500L
    /**
     * Those that end in 0 are refused there, each after more than a second without a voice. Those that end in 1 open. The driver of their
     * recent phones silences every capture with the usual mute of a call, ours too: its own switch takes the microphone off the line alone.
     */
    private val xiaomi = android.os.Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")
    private val out = HashSet<Plan>()
    @Volatile private var plan = plans.first()
    @Volatile private var ear = ""
    @Volatile private var bridge: Bridge? = null
    /** See CallManager.takeSound. */
    @Volatile private var sound: Any? = null
    private var job: Job? = null
    /** From the moment it is asked for. [busy] only follows once the work has begun. Main thread. */
    private val working: Boolean get() = job?.isActive == true

    private val _changed = MutableStateFlow(false)
    /** The user asked for another voice. */
    val changed: StateFlow<Boolean> = _changed

    // --- The signal of Protector, see [Signer]

    /** Protector asks for the voice to be signed, null when it does not. True: more plainly. */
    @Volatile private var signed: Boolean? = null
    @Volatile private var signer: Signer? = null
    /** What the attempt under way was begun with. */
    @Volatile private var running: Boolean? = null
    /** The user asked for it, and not Protector by itself: then a way that costs a few seconds of their voice may be tried as well. */
    @Volatile private var asked = false
    /** The call for which ways were tried already, and the one where the other person said that they hear nothing. */
    private var signedCall = ""
    private var deafCall = ""
    /** When it last began to work, for how long it did, and when it was last tried. */
    @Volatile private var onSince = 0L
    @Volatile private var lasted = 0L
    private var tried = 0L
    private val _signs = MutableStateFlow(false)
    /** The voice that leaves carries it. */
    val signs: StateFlow<Boolean> = _signs
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val forgotten = Runnable { if (signed != null) { Journal.add("voice", "Protector no longer asks"); unsign() } }

    private fun recording() = runCatching { Graph.recorder.ui.value.busy }.getOrDefault(false)

    /** Another part of the app speaks in the user's place, and has the line for that. */
    private fun taken() = Graph.assistant.ui.value.active || Graph.text.active || Graph.desk.active || Graph.desk.busy || Graph.holdLine.active

    /** Before such a part takes it: two bridges would close each other. */
    suspend fun leave() { if (!busy.value) return; withContext(Dispatchers.Main) { end() }; withTimeoutOrNull(4_000) { busy.first { !it } }; delay(200) }

    /** Main thread. */
    fun start(ctx: Context) { if (!fits(CallManager.ui.value)) return; out.clear(); _changed.value = true; take(ctx) }

    private fun take(ctx: Context) {
        again = working
        if (CallManager.silent == null) CallManager.silent = CallManager.ui.value.audio.muted
        go(ctx)
    }

    /**
     * Protector asks, and goes on asking for as long as it wants it: left without news, the voice is no longer signed. Main thread.
     * Asked while it rings, it begins with the first word.
     * @param what "ask", "off", "deaf" when the other person hears nothing, "sound" when the user hears them twice or not at all.
     * @param begin an attempt that ended badly is made once more, another way. By itself it never is: the user has to be heard.
     * @return what became of it.
     */
    fun sign(ctx: Context, what: String, strong: Boolean, begin: Boolean): String {
        val u = CallManager.ui.value
        main.removeCallbacks(forgotten)
        val c = u.primary
        if (c == null) { if (signed != null) unsign(); return "none" }
        when (what) {
            "off" -> { if (signed != null) { Journal.add("voice", "Protector lets go"); unsign() }; return "off" }
            "deaf" -> { unheard(ctx); return "off" }
            "sound" -> bridge?.let { other(ctx, twice = it.aloud) }
        }
        if (c.emergency) return "emergency"
        main.postDelayed(forgotten, 10_000)
        if (c.id != signedCall) { signedCall = c.id; lasted = 0; if (!_changed.value) out.clear() }
        if (begin) deafCall = "" else if (deafCall == c.id) return "deaf"
        if (taken()) return "busy"
        if (c.phase != CallPhase.ACTIVE && c.phase != CallPhase.HOLDING) { signed = strong; if (c.phase == CallPhase.DIALING) look(ctx); return "ringing" }
        if (!fits(u)) return if (u.calls.size > 1) "two" else "held"
        val s = _now.value.state
        val now = SystemClock.elapsedRealtime()
        val retry = !working && when (s) {
            // The microphone was never touched: as often as one likes.
            State.NO_SHIZUKU -> now - tried > 8_000
            // It went well for a while, then the phone took the line or the microphone away.
            State.BROKEN, State.NO_MIC -> lasted > 10_000
            State.OFF -> true
            else -> false
        }
        // Begun without it: the voice was being changed before Protector asked.
        if (signed == null || working && running != strong || begin && !working || retry) {
            if (begin && ways(ctx, true).isEmpty()) { Journal.add("voice", "every way was tried: from the beginning"); out.clear(); Lab.voices(ctx).unheard = emptySet() }
            Journal.add("voice", "Protector asks for the signal, $s, ${out.size} ways left out in this call")
            signed = strong; tried = now; lasted = 0; asked = begin
            take(ctx)
            return "opening"
        }
        return when (s) {
            State.OFF, State.WAITING, State.OPENING -> "opening"; State.ON -> "on"; State.NO_SHIZUKU -> "no link"; State.NO_WAY -> "no way"; State.NO_MIC -> "no mic"; State.BROKEN -> "broken"
        }
    }

    /** The other person hears nothing: the real microphone, at once, and this way is never taken again for the signal. Main thread. */
    fun unheard(ctx: Context) {
        Journal.add("voice", "way ${plan.way}, $ear: nobody hears the signed voice, ${bridge?.info().orEmpty()}", true)
        val v = Lab.voices(ctx)
        if (v.good?.first == plan.way) v.good = null
        if (v.last?.first == plan.way) v.last = null
        if (_now.value.state == State.ON) { v.unheard = v.unheard + plan.way; v.clear = v.clear - plan.way }
        out += plan
        deafCall = signedCall
        if (signed != null) unsign()
    }

    private var looking: Job? = null

    /**
     * Which ear hears through the usual mute of this phone. Looked for while it rings at the other end: nobody is there to miss the user's
     * voice. In the call itself each one that is tried is a third of a second of silence. Once found, it is known for good. Main thread.
     */
    private fun look(ctx: Context) {
        val v = Lab.voices(ctx)
        if (looking != null || working || busy.value || CallManager.silent != null || CallManager.ui.value.audio.muted || tip(v)?.second?.isNotEmpty() == true) return
        if (Ears.standIn(ctx) != null && !Ears.strict(ctx) || Ears.all(null).all { it.first in v.silent }) return
        fun rings() = CallManager.ui.value.primary?.phase == CallPhase.DIALING
        CallManager.silent = false
        v.held = true
        looking = Graph.scope.launch(Dispatchers.IO) {
            var shut: Job? = null
            try {
                val service = Health.helper(ctx) ?: return@launch
                // Telecom opens it again each time the call moves on.
                shut = launch { while (true) { mute(ctx, true); delay(100) } }
                delay(350)
                // The one that is kept for translation is cleaned of every noise: silent once, it may only be that nobody spoke.
                Ears.find(service, "", skip = v.silent, going = { rings() && isActive }) { if (!Ears.cleaned(it) || v.fail(it)) v.silent += it }?.let { e ->
                    // The same mute in the call, and nothing more: the driver's own switch might silence this ear too.
                    v.last = (if (xiaomi) 101 else 100) to e.name.substringBefore('/'); e.close(); Journal.add("voice", "${e.name} hears through the mute of this phone")
                }
            } finally {
                withContext(NonCancellable) {
                    shut?.cancelAndJoin()
                    withContext(Dispatchers.Main) { if (!working) { recover(ctx); CallManager.silent = null }; looking = null }
                }
            }
        }
    }

    /** In place of what the user says, for a moment. */
    fun say(pcm: ShortArray) { signer?.say(pcm) }
    /** The signal was found on what leaves the phone, or the other person was heard to say so. */
    val sure: Boolean get() = _now.value.state == State.ON && _now.value.sure
    /** For the journal of Protector. */
    fun info(): String = if (_now.value.state == State.ON) "way ${plan.way} with $ear, ${bridge?.info().orEmpty()}" else _now.value.state.name

    private fun unsign() {
        signed = null
        if (_changed.value && fits(CallManager.ui.value)) take(Graph.app) else end()
    }

    fun listen() { if (_now.value.state == State.WAITING && trial.value == 0) wanted.value = true }

    private fun go(ctx: Context) {
        val before = job
        running = signed
        val look = looking
        job = Graph.scope.launch {
            // At most a third of a second: the one it was listening to.
            look?.let { it.cancel(); it.join() }
            before?.let { it.cancel(); if (withTimeoutOrNull(5_000) { it.join(); true } != true) Journal.add("voice", "the one before does not end", true) }
            // After the one before has let go: its last act is to hand the mute button back.
            if (CallManager.silent == null) withContext(Dispatchers.Main) { CallManager.silent = false }
            busy.value = true
            again = false
            _now.value = Now(State.OPENING, step = out.size)
            try { run(ctx.applicationContext) } catch (e: CancellationException) { throw e } catch (t: Throwable) {
                Journal.add("voice", "stopped: ${t.javaClass.simpleName} ${t.message}", true)
                _now.value = Now(State.BROKEN)
            } finally {
                // All of it in there: a job that was cancelled and comes back from another thread drops whatever follows, and the mute
                // button went on being about a voice that was over. The real microphone did not hear of it any more.
                withContext(NonCancellable) {
                    if (onSince != 0L) lasted = SystemClock.elapsedRealtime() - onSince
                    onSince = 0; _signs.value = false
                    withContext(Dispatchers.IO) { release(ctx.applicationContext, bridge) }
                    bridge = null; trial.value = 0; wanted.value = false; busy.value = false
                    if (!again) { withContext(Dispatchers.Main) { CallManager.silent = null }; Logbook.add("voice", "over, the mute button is the phone's again") }
                }
            }
        }
    }

    /** The user's own voice again, signed when Protector asks for it. */
    fun stop() { _changed.value = false; if (signed != null && fits(CallManager.ui.value)) take(Graph.app) else end() }

    /** The line goes back, whoever asked for it. */
    fun end() { _changed.value = false; signed = null; again = false; job?.cancel(); _now.value = Now() }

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
        // The switch of the driver too: whoever turned it off may have died since.
        runCatching { am?.setParameters("device_mute=false;direction=tx"); am?.setParameters("translate_record=false") }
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
    private suspend fun wait(ctx: Context, service: IRecorderService, voices: Voices, changer: Turner) {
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
    private suspend fun hear(ctx: Context, service: IRecorderService, voices: Voices, changer: Turner, going: () -> Boolean) {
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

    /** In the order to try them: the one that was good first. */
    private fun ways(ctx: Context, plain: Boolean): List<Plan> {
        val v = Lab.voices(ctx)
        val first = tip(v)?.first
        val never = v.leaks + if (plain) v.unheard else emptySet()
        // No ear is left by the usual mute, as far as is known: the driver's own switch, then.
        val switch = xiaomi || Ears.all(null).all { it.first in v.silent }
        // Signed without being asked for by the user: only where the real microphone is off the line for certain, and no silence that leads nowhere.
        fun fits(p: Plan) = if (p.way == first && (p.muted || sure(v, p))) true else if (p.muted) !switch || asked else switch && p.way in 10..19 && (!xiaomi || p.way % 2 == 1)
        return plans.filter { it !in out && it.way !in never && (!plain || fits(it)) }
            .sortedWith(compareByDescending<Plan> { it.way == first }.thenBy { switch && it.muted }.thenBy { xiaomi && it.way % 10 == 0 })
    }
    /** The real microphone was seen to be off the line that way, or the other person said so. */
    private fun sure(v: Voices, p: Plan) = p.way in v.clear || v.good?.first == p.way
    private fun tip(v: Voices): Pair<Int, String>? = v.good ?: v.last ?: if (xiaomi) 11 to "" else null

    private suspend fun run(ctx: Context) = coroutineScope {
        val sign = running
        // Nothing is done to the voice but the signal: the user must hardly notice, and be heard all along.
        val plain = sign != null && !_changed.value
        val service = Health.helper(ctx) ?: run { _now.value = Now(State.NO_SHIZUKU); return@coroutineScope }
        val voices = Lab.voices(ctx)
        val good = voices.good
        val tip = tip(voices)
        // Loaded before the line is taken: nobody waits in silence.
        val changer: Turner = withContext(Dispatchers.IO) {
            val other = if (plain) null else Changer(voices)
            if (sign == null) other!! else Signer(other, sign, ::recording).also { signer = it }
        }
        var mic: Ear? = null
        var early: Early? = null
        try {
            if (!plain) wait(ctx, service, voices, changer)
            if (CallManager.ui.value.primary?.phase != CallPhase.ACTIVE) { _now.value = Now(); return@coroutineScope }
            var deaf = false
            val t0 = SystemClock.elapsedRealtime()
            var silence = 0L
            val witness = Witness()
            // From now on: it begins a moment after the call.
            if (plain) CallTap.raw = { x, n -> witness.hear(x, n, SystemClock.elapsedRealtime()) }
            if (plain && tip != null && Plan(tip.first).muted && tip.second.isNotEmpty()) withContext(Dispatchers.IO) { early = Ears.early(ctx, service, tip.second) }
            for (p in ways(ctx, plain)) {
                // No ear hears through the mute of this phone: the other ways that use it would not either.
                if (p.muted && deaf) continue
                if (plain && !p.muted) {
                    if (clear(ctx, service, voices, p, witness) { e, b -> mic = e; plan = p; ear = e.name; bridge = b }) break
                    continue
                }
                // Each of them is a second or more without the user's voice. Nobody asked for that: soon enough.
                if (plain && silence > PATIENCE) { Journal.add("voice", "no way found soon enough, the microphone is given back", true); break }
                val t1 = SystemClock.elapsedRealtime()
                val b = Bridge(ctx, service).apply { solo = true }
                voices.held = true
                early?.cut()
                // Given up in the middle of it, the line is given back all the same: nobody else knows that it was taken.
                try {
                    if (!withContext(Dispatchers.IO) { b.open(p.way + if (voices.native.value) 10_000 else 0) }) continue
                    // The mute of a method before, or of the waiting, would silence this one.
                    if (!p.muted) mute(ctx, false)
                    withContext(Dispatchers.IO) {
                        val kept = early
                        // One without the noise of the room is silent until somebody speaks: it was heard under this mute while it rang.
                        if (kept != null && p.muted && (kept.hears(500) || plain && Ears.cleaned(tip?.second.orEmpty()))) mic = kept.ear()
                        else if (kept != null && plain && !asked) {
                            // It was good the last time, or while it rang. Another one is not looked for at the expense of the user's voice.
                            val name = tip?.second.orEmpty()
                            kept.close()
                            if (voices.fail(name)) voices.silent += name
                            if (voices.last?.second == name) voices.last = null; if (voices.good?.second == name) voices.good = null
                            Journal.add("voice", "way ${p.way}: $name hears nothing any more", true)
                        } else {
                            kept?.close()
                            // The mute reaches the driver a moment after it is asked for.
                            if (p.muted) delay(300)
                            mic = listenIn(ctx, service, b, p, tip?.second.orEmpty(), if (plain) t1 + PATIENCE - silence else Long.MAX_VALUE)
                        }
                        early = null
                    }
                    val e = mic
                    if (e == null) { if (p.muted) deaf = true; Journal.add("voice", "way ${p.way}: nobody hears, ${b.info()}", true); continue }
                    plan = p; ear = e.name; bridge = b
                    break
                } finally { silence += SystemClock.elapsedRealtime() - t1; if (bridge !== b) withContext(NonCancellable + Dispatchers.IO) { b.close() } }
            }
            val b = bridge ?: run { _now.value = Now(State.NO_WAY, step = out.size); return@coroutineScope }
            voices.last = plan.way to ear.substringBefore('/')
            Journal.add("voice", "${if (sign != null) "signed, " else ""}way ${plan.way} with $ear after ${SystemClock.elapsedRealtime() - t0} ms, ${if (voices.native.value) "played by the phone" else "played here"}, ${b.info()}")
            // What comes out of the earpiece must not go back as if the user had said it, nor the user's own
            // words come back from the other phone.
            val here = EchoGate(30, if (plain && CallManager.ui.value.audio.route?.kind != RouteKind.SPEAKER) 0.02f else 0.12f)
            val there = EchoGate(60)
            b.shape = { f -> there.own(f); if (there.echoing) for (i in f.indices) f[i] = (f[i] / 12).toShort() }
            // Android cannot move a sound that is not its own: from now on the loudspeaker button does it here, at once.
            withContext(Dispatchers.Main) { sound = CallManager.takeSound(b.redirected) { k, _ -> b.hearOn(k, voices.native.value, voices.nativeLoud) } }
            val lost = AtomicBoolean(false)
            CallTap.open()
            // On its own: it only ends once the line is given back, and the microphone button must never have to wait for it.
            val listening = Graph.scope.launch(Dispatchers.IO) { b.listen { here.reference(it); CallTap.heard(it) }; lost.set(true) }
            val proof = if (sign != null) launch(Dispatchers.IO) { prove(b) } else null
            _now.value = Now(State.ON, plan.muted || sure(voices, plan), good?.first == plan.way, step = out.size)
            onSince = SystemClock.elapsedRealtime()
            _signs.value = sign != null
            try {
                var tries = 0
                while (true) {
                    val t1 = SystemClock.elapsedRealtime()
                    runInterruptible(Dispatchers.IO) { talk(b, mic!!, changer, plain, here, there, voices, lost) { late, slow -> _now.value = _now.value.copy(late = late, slow = slow) } }
                    if (SystemClock.elapsedRealtime() - t1 > 10_000) tries = 0
                    if (lost.get() || ++tries > 3) break
                    // Another app or another route took this microphone away. The true one stays shut, another ear is found.
                    Journal.add("voice", "$ear stopped, looking for another")
                    mic?.close()
                    mic = withContext(Dispatchers.IO) { listenIn(ctx, service, b, plan, "", if (plain) SystemClock.elapsedRealtime() + PATIENCE else Long.MAX_VALUE) } ?: break
                    ear = mic!!.name
                }
                if (lost.get()) Journal.add("voice", "the line was closed from outside, ${b.info()}", true)
            }
            // First of all, and here: everything else can wait.
            finally {
                withContext(NonCancellable) {
                    proof?.cancel(); CallTap.close(); CallTap.raw = null
                    withContext(Dispatchers.IO) { release(ctx, b) }
                    bridge = null
                    Graph.scope.launch { if (withTimeoutOrNull(3_000) { listening.join(); true } != true) Journal.add("voice", "the line is still listened to", true) }
                }
            }
            if (isActive) _now.value = Now(if (lost.get()) State.BROKEN else State.NO_MIC)
        } finally { signer = null; withContext(NonCancellable + Dispatchers.IO) { CallTap.raw = null; early?.close(); mic?.close(); changer.close() } }
    }

    /** How long what was captured takes to get here, at worst: the recording hands it over by quarters of a second. */
    private const val SETTLE = 500L

    /**
     * A way that leaves the microphone to the driver's own switch: every capture goes on hearing, but not every driver knows it. Until our
     * own recording has shown that the switch works, the real microphone stays and the other person hears the user as ever. Once shown, it
     * is known for good.
     * @param found told at once, here: what is given back by a cancelled block is lost.
     */
    private suspend fun clear(ctx: Context, service: IRecorderService, voices: Voices, p: Plan, w: Witness, found: (Ear, Bridge) -> Unit): Boolean = withContext(Dispatchers.IO) {
        fun now() = SystemClock.elapsedRealtime()
        // The mute button, while the real microphone may be on the line: it does what it says, at once. And what is seen meanwhile proves
        // nothing, it counts from the moment the user opens it again.
        var from = 0L
        val button = launch {
            while (true) {
                if (CallManager.silent == true) { from = Long.MAX_VALUE; mute(ctx, true); while (CallManager.silent == true) delay(40); mute(ctx, false); from = now() + SETTLE }
                delay(40)
            }
        }
        suspend fun until(ms: Long, what: () -> Boolean): Boolean { var end = now() + ms; while (!what()) { if (from > now()) end = now() + ms; if (now() > end) return false; delay(40) }; return true }
        fun line(way: Int) = Bridge(ctx, service).apply { solo = true }.also { voices.held = true }.let { b -> b to b.open(way + if (voices.native.value) 10_000 else 0) }
        val known = sure(voices, p)
        // Where the phone does not go on playing the other person by itself, they are not heard while the line is looked at: not for long, then.
        val native = voices.native.value && CallManager.ui.value.audio.route?.kind != RouteKind.SPEAKER
        var early: Early? = null
        var b: Bridge? = null
        var done = false
        try {
            // Off by the user's wish there is no voice to sign, and nothing hears: both begin once they open it.
            while (CallManager.silent == true) delay(40)
            mute(ctx, false)
            // Looked for while the real microphone is still on the line: nobody misses a word.
            val e = Ears.open(ctx, service, voices.open) ?: run { Journal.add("voice", "way ${p.way}: nobody hears, and the microphone is open", true); return@withContext false }
            val kept = Early(e) { x -> w.speaks(x, now()) }
            early = kept
            if (!known) {
                if (Ears.strict(ctx)) CallTap.raw = { x, n -> for (i in 0 until n / 2) { x[i * 2] = if (b != null && b?.switched == true) 0 else (i % 40).toByte(); x[i * 2 + 1] = 0 }; w.hear(x, n, now()) }
                val since = now()
                // It begins a moment after the call. Without one there is nothing to wait for.
                until(20_000) { w.alive(from) || w.deaf(from) || from <= now() && now() - since > 4_000 && !recording() }
                if (!w.alive(from)) { Journal.add("voice", "way ${p.way}: our recording does not hear this side, nothing can be checked, ${w.info(0)}"); return@withContext false }
                // The mode of a line that is taken may silence the recording by itself: first without the switch.
                val (first, ok) = line(p.way % 10)
                b = first
                if (!ok) { out += p; return@withContext false }
                val t = now() + SETTLE
                // The other person hears the user meanwhile, however long it takes for a word to come.
                until(if (native) 20_000 else 2_500) { w.alive(maxOf(t, from)) || w.deaf(maxOf(t, from)) }
                val hears = w.alive(maxOf(t, from))
                Journal.add("voice", "way ${p.way % 10}, the microphone left alone: ${if (hears) "heard" else "not heard, nothing can be checked"}, ${w.info(t)}")
                first.close(); b = null
                if (!hears) return@withContext false
            }
            kept.cut()
            val (second, ok) = line(p.way)
            b = second
            if (!ok) { out += p; return@withContext false }
            if (known) { button.cancelAndJoin(); mute(ctx, false) }
            if (!kept.hears(700)) {
                Journal.add("voice", "way ${p.way}: the switch of the driver silences ${e.name} as well", true)
                // The others that turn it would too. Three calls in a row are no chance.
                out += plans.filter { !it.muted && it.way % 100 >= 10 }; voices.fail("${p.way}"); if (known) voices.clear -= p.way
                return@withContext false
            }
            if (!known) {
                val t = now() + SETTLE
                var says = Witness.Says.NOTHING
                // It may take a few words: they are kept, and go out right after. Until they come there is nothing to miss.
                until(if (native) 20_000 else 6_000) { says = w.says(maxOf(t, from)); says != Witness.Says.NOTHING || w.spoke(maxOf(t, from)) > 1_500 }
                Journal.add("voice", "way ${p.way}, the switch of the driver: the microphone is ${when (says) { Witness.Says.OFF -> "off the line"; Witness.Says.ON -> "still on the line"; else -> "perhaps on the line" }}, ${w.info(t)}", says != Witness.Says.OFF)
                if (says != Witness.Says.OFF) { out += p; if (says == Witness.Says.ON) voices.fail("${p.way}"); return@withContext false }
                voices.clear += p.way
                button.cancelAndJoin(); mute(ctx, false)
            }
            voices.open = e.name
            done = true
            found(kept.ear(), second)
            true
        } finally { button.cancel(); if (!done) withContext(NonCancellable) { early?.close(); b?.close() } }
    }

    /**
     * Whether the signal gets as far as the modem: looked for in what our own recording captures of the user's side, before what was said
     * takes its place. Found, it is certain. Not found, it says nothing: some phones show zeros there while the other person hears well.
     */
    private suspend fun prove(b: Bridge) {
        val f = Finder()
        var top = 0
        CallTap.raw = { x, n -> var i = 0; while (i + 1 < n) { top = maxOf(top, kotlin.math.abs((x[i + 1].toInt() shl 8) or (x[i].toInt() and 0xFF))); i += 2 }; f.hear(x, n) }
        var s = 0
        while (!f.found && s < 90) { delay(1_000); if (++s == 10 || s == 30 || s == 90) Journal.add("voice", "what leaves the phone, after $s s: loudest $top, signal ${"%.1f".format(f.best)}, ${b.info()}") }
        CallTap.raw = null
        if (f.found) { _now.value = _now.value.copy(sure = true); Journal.add("voice", "the signal is on the line, found after $s s") }
    }

    /** Blocking. */
    private fun listenIn(ctx: Context, service: IRecorderService, b: Bridge, p: Plan, first: String, until: Long): Ear? =
        if (p.muted && Ears.strict(ctx)) { Lab.voices(ctx).silent = Ears.all(null).map { it.first }.toSet(); null }
        else if (p.muted) Ears.standIn(ctx) ?: Lab.voices(ctx).let { v -> Ears.find(service, first, until, if (asked) emptySet() else v.silent) { v.silent += it } }?.let { x -> if (x.name == "shell-2" && Ears.echoes(b, x)) { x.close(); null } else x }
        else Ears.open(ctx, service, Lab.voices(ctx).open)

    /** @param plain only signed: whole, as soon as it is caught, and never cut but for the return of the other person. */
    private fun talk(b: Bridge, mic: Ear, changer: Turner, plain: Boolean, here: EchoGate, there: EchoGate, voices: Voices, lost: AtomicBoolean, tell: (Int, Boolean) -> Unit) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        // Forty milliseconds: the engine works in less than half of that, and shorter blocks save little.
        val x = ShortArray(if (plain) 320 else 640)
        val ready = ArrayDeque<Short>()
        /** The same, before the signal: for our own recording. */
        val bare = ArrayDeque<Short>()
        val pause = Pause()
        var nothing = 0
        val cleaned = Ears.cleaned(ear); var ever = false
        // For the report: a voice that is heard badly is nearly always one of these.
        var top = 0; var cut = 0; var skipped = 0; var flushed = 0
        // A little ahead: what comes late once must not leave a hole in a word.
        if (plain && b.until <= SystemClock.elapsedRealtime()) b.say(ShortArray(Bridge.FRAME * 3))
        var blocks = 0
        var spent = 0L
        val half = ShortArray(320)
        var shut = 0
        // Played by the phone itself, the loudspeaker is heard before the copy of the call that tells the echo
        // apart gets here: the microphone waits for it. At the ear there is nothing to wait for.
        val late = ArrayDeque<ShortArray>()
        var behind = 0
        var aloud = false
        while (!Thread.currentThread().isInterrupted && !lost.get()) {
            if (mic.read(x) < 1) return
            // Given to somebody else without a word, it goes on, with perfect zeros.
            if (dead(x)) nothing = minOf(nothing + x.size, Bridge.RATE * 60) else { nothing = 0; ever = true }
            // One that is cleaned of every noise is as silent while the other person speaks. But not one word since the beginning is no silence of ours.
            if (nothing > if (!cleaned) Bridge.RATE else if (ever) Int.MAX_VALUE else Bridge.RATE * 6) {
                Journal.add("voice", "$ear hears nothing${if (ever) " any more" else ", and never did in this call"}", true)
                if (cleaned) { if (voices.fail(ear)) voices.silent += ear; if (voices.last?.second == ear) voices.last = null }
                return
            }
            val quiet = plain && pause.here(x)
            // At the ear next to nothing comes back; on the loudspeaker a lot does, from the first word.
            (CallManager.ui.value.audio.route?.kind == RouteKind.SPEAKER).let { if (it && !aloud) here.expect(0.12f); aloud = it }
            for (s in x) top = maxOf(top, kotlin.math.abs(s.toInt()))
            val t0 = SystemClock.elapsedRealtimeNanos()
            var spoken = false
            for (k in 0 until x.size / half.size) {
                val wait = if (voices.native.value && (!b.redirected || voices.nativeLoud) && CallManager.ui.value.audio.route?.kind == RouteKind.SPEAKER) 4 else 0
                late.addLast(x.copyOfRange(k * half.size, (k + 1) * half.size))
                while (late.size > wait + 1) late.removeFirst()
                if (late.size > wait) late.removeFirst().copyInto(half) else half.fill(0)
                half.copyInto(x, k * half.size)
                // A voice that is only signed goes out whole, its breath and the room around it too: only the return of the other person is kept back.
                if (here.own(half) || plain && !here.echoing) spoken = true else { cut++; x.fill(0, k * half.size, (k + 1) * half.size) }
            }
            // What was said while the line changed hands is still waiting: made up for in the pauses.
            if (quiet && b.until - SystemClock.elapsedRealtime() > 100) { skipped++; continue }
            shut = if (spoken) 0 else shut + 1
            val y = changer.push(x)
            val own = (changer as? Signer)?.clean ?: y
            // The engine finishes its last word, then breathes: that breath is not sent.
            if (shut > 4 && !plain || CallManager.silent == true) { y.fill(0); own.fill(0) }
            y.forEach { ready.addLast(it) }
            own.forEach { bare.addLast(it) }
            spent += SystemClock.elapsedRealtimeNanos() - t0
            // Late speech is worse than a gap: what piled up while the phone was busy is dropped.
            val ahead = b.until - SystemClock.elapsedRealtime()
            if (ahead > if (!plain) 400 else if (blocks < 500) 2_600 else 900) { b.flush(); flushed++ }
            if (plain && (blocks == 500 || blocks == 3_000)) Journal.add("voice", "after ${blocks / 50} s: loudest $top, raised ${"%.1f".format((changer as Signer).raised)} times, $cut of $blocks kept back as an echo, $skipped left out in pauses, $flushed times too late, $ahead ms waiting")
            val whole = ready.size / Bridge.FRAME * Bridge.FRAME
            for (k in 0 until whole / Bridge.FRAME) { val f = ShortArray(Bridge.FRAME) { ready.removeFirst() }; there.reference(f); CallTap.said(ShortArray(Bridge.FRAME) { bare.removeFirst() }); b.say(f) }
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
    suspend fun follow(ctx: Context) = CallManager.ui.map { fits(it) to (it.primary?.phase == CallPhase.ACTIVE) }.distinctUntilChanged().collectLatest { (ok, live) ->
        // Whoever turned the driver's switch off the line may have died since, and it stays so from one call to the next.
        if (ok && live && !busy.value && !taken()) runCatching { ctx.getSystemService(AudioManager::class.java)?.setParameters("device_mute=false;direction=tx") }
        // Protector asked while it rang: the signal is there from the first words on.
        if (ok && live && signed != null) withContext(Dispatchers.Main) { if (signed != null && !working && !taken()) { Journal.add("voice", "answered: the signal Protector asked for"); tried = SystemClock.elapsedRealtime(); take(ctx) } }
        if (!ok) { delay(50); if (busy.value || _now.value.state != State.OFF) withContext(Dispatchers.Main) { end() }; delay(1_500); if (!busy.value) recover(ctx) } }
}
