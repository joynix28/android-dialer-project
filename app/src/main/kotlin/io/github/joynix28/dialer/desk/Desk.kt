// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.desk

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.annotation.StringRes
import dev.lyo.callrec.aidl.IRecorderService
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.assistant.Bridge
import io.github.joynix28.dialer.assistant.Tongues
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.Settings
import io.github.joynix28.dialer.data.Caller
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.Hush
import io.github.joynix28.dialer.telecom.RouteKind
import io.github.joynix28.dialer.telecom.UiCall
import java.io.File
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class DeskUi(
    /** Null: nobody is with the switchboard. */
    val callId: String? = null,
    /** Null while the line is being taken. */
    val state: State? = null,
    /** On the elapsed-time clock. */
    val since: Long = 0,
    val plan: DeskPlan? = null,
    /** The user hears the caller, and what the caller hears. */
    val listening: Boolean = false,
    /** The line could not be taken: the phone rings, the caller waits in silence. */
    val mute: Boolean = false,
    /** The user has picked up, the line is on its way back to them. */
    val closing: Boolean = false,
) {
    enum class State { WELCOME, PAUSE, RINGING, AWAY, BUSY, CLOSED, BEEP, MESSAGE, AGAIN, HEAR, BYE }
}

/**
 * The switchboard: it answers in the user's place, plays a welcome and music, and only then lets the phone ring.
 * When nobody comes it takes a message. The microphone of the phone never takes part: the line belongs to the app,
 * the way the assistant takes it, see [Bridge], and what was learnt about this phone with it serves here too.
 *
 * What a caller goes through is in [DeskTalk], which knows no Android; whose calls are taken in [DeskRules].
 * Everything here runs on the main thread unless it says otherwise.
 */
class Desk(private val ctx: Context, private val scope: CoroutineScope, private val settings: Settings) {
    private val _ui = MutableStateFlow(DeskUi())
    val ui: StateFlow<DeskUi> = _ui
    val callId: String? get() = _ui.value.callId
    val active: Boolean get() = callId != null
    val busy: Boolean get() = _ui.value.closing
    /** The phone will ring for the caller it has, unless they give up before. */
    var rings = false
        private set

    internal val sounds = DeskSounds(ctx, scope, settings)
    val messages = DeskMessages(ctx, scope, settings)

    enum class Trouble(@StringRes val text: Int) {
        PHONE(R.string.desk_no_phone), UNPROVEN(R.string.desk_unproven), OPEN_MIC(R.string.desk_open_mic), SHIZUKU(R.string.desk_no_shizuku), LINE(R.string.desk_no_line)
    }

    /** @param afterMs the phone rings as usual until then. */
    private class Promise(val key: String, val at: Long, val caller: Caller?, val take: DeskRules.Take, val language: String, val afterMs: Long, val script: Deferred<DeskScript>)
    @Volatile private var promise: Promise? = null
    /** For a call that rings as usual first, by its id. */
    private var later: Pair<String, Promise>? = null

    private var job: Job? = null
    private var preparing: Job? = null
    @Volatile private var talk: DeskTalk? = null
    @Volatile private var bridge: Bridge? = null
    /** Keys that come by their name, not by their sound. */
    @Volatile private var names: KeyLog? = null
    /** Grows with each call and each end: work begun for an earlier one then knows it is not wanted any more. */
    @Volatile private var turn = 0
    private var sound: Any? = null
    private var lock: PowerManager.WakeLock? = null
    private var up = false

    private var number = ""
    private var name: String? = null
    private var startedAt = 0L

    fun plans(): List<DeskPlan> = plans(settings.deskPlans.value)
    fun plans(lines: List<String>): List<DeskPlan> = lines.mapNotNull(DeskPlan::read).ifEmpty { listOf(DeskPlan()) }
    fun save(p: DeskPlan) { if (p.id == DeskPlan.HOLD) { settings.holdPlan.value = p.write(); prepare(1_500); return }; val all = plans(); settings.deskPlans.value = (if (all.any { it.id == p.id }) all.map { if (it.id == p.id) p else it } else all + p).map { it.write() }; prepare(1_500) }
    fun remove(id: Int) { settings.deskPlans.value = plans().filter { it.id != id }.map { it.write() }; prepare(1_500) }

    /** Has every sentence spoken before the first caller needs it. Any thread. */
    fun prepare(waitMs: Long = 0) {
        if (!settings.desk.value && !settings.holdSound.value) return
        preparing?.cancel()
        preparing = scope.launch(Dispatchers.IO) { delay(waitMs); val hold = Graph.holdLine.plan(); sounds.prepare((if (settings.desk.value) plans() else emptyList()) + (if (settings.holdSound.value) listOf(hold) else emptyList()), plans() + hold) }
    }

    // --- Before the phone rings. Not on the main thread.

    /** What keeps it from answering right now, null when nothing does. */
    suspend fun trouble(): Trouble? = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !Graph.assistant.supported() -> Trouble.PHONE
        !Graph.assistant.proven() -> Trouble.UNPROVEN
        settings.assistantOpenMic.value -> Trouble.OPEN_MIC
        Health.helper(ctx) == null -> Trouble.SHIZUKU
        else -> null
    }

    private fun choose(number: String, hidden: Boolean, caller: Caller?, line: Int): DeskRules.Take? {
        val now = LocalDateTime.now()
        return DeskRules.choose(plans(), DeskRules.Facts(number, hidden, caller != null, caller?.starred == true, line, now.dayOfWeek.value - 1, now.hour * 60 + now.minute, Graph.sims.countryIso), settings.deskAway.value)
    }

    private fun key(number: String) = PhoneNumbers.key(number, Graph.sims.countryIso)

    /**
     * Asked by the filter of calls, before Android rings. True: Android stays quiet, and [take] follows. Everything
     * that could go wrong is looked at first: when in doubt the phone rings as it always did.
     * @param withinMs Android does not wait longer.
     */
    suspend fun wants(number: String, hidden: Boolean, caller: Caller?, withinMs: Long): Boolean {
        promise = null
        if (!settings.desk.value) return false
        if (settings.helpAwaited) { Logbook.add("desk", "left to ring: help was called less than an hour ago"); return false }
        val t = choose(number, hidden, caller, 0) ?: run { Logbook.add("desk", "not for this call"); return false }
        if (CallManager.ui.value.inCall) { Logbook.add("desk", "left to ring: another call is going on"); return false }
        // A car would show an open call from the first second, and its button would end it instead of answering.
        if (t.start == DeskRules.Start.WELCOME && settings.deskCar.value && CallManager.inCar(ctx)) { Logbook.add("desk", "left to ring: in a car"); return false }
        val t0 = now()
        val why = withTimeoutOrNull(withinMs) { listOf(trouble()) }.let { if (it == null) Trouble.SHIZUKU else it[0] }
        if (why != null) { Journal.add("desk", "left to ring: $why", true); settings.deskTrouble.value = why.name; return false }
        val l = Tongues.greet(ctx, if (hidden) "" else number, caller != null)
        val after = if (t.start == DeskRules.Start.WELCOME) t.plan.afterSec * 1_000L else 0L
        promise = Promise(key(number), now(), caller, t, l, after, scope.async(Dispatchers.IO) { sounds.script(t.plan, t.start, l) })
        Journal.add("desk", "takes it${if (after > 0) " after ${after / 1000} s" else ""}: reception ${t.plan.id}, ${t.start}, in $l, asked in ${now() - t0} ms")
        return after == 0L
    }

    /** Is this the call it said it would take? */
    fun expects(number: String): Boolean = promise.let { it != null && it.afterMs == 0L && now() - it.at < PROMISE_MS && it.key == key(number) }

    /** The phone rings for this one as usual, and the user has some time to answer. @return in how many milliseconds [take] is to follow, null: it does not. */
    fun waits(c: UiCall): Long? {
        val p = promise?.takeIf { it.afterMs > 0 && now() - it.at < PROMISE_MS && it.key == key(c.number) } ?: return null
        promise = null
        later = c.id to p
        return (p.afterMs - (now() - p.at)).coerceAtLeast(0)
    }

    // --- The call

    /** @return false: something changed in the meantime, the phone has to ring after all. */
    fun take(c: UiCall): Boolean {
        val p = later?.takeIf { it.first == c.id }?.second ?: promise
        promise = null
        later = null
        if (p == null || active || c.emergency || c.conference || Graph.assistant.ui.value.active || Graph.text.active) return false
        // Only now does Android say which SIM card it came in on.
        val line = if (plans().any { it.on && it.line != 0 }) Graph.sims.find(c.simId)?.position ?: 0 else 0
        val t = choose(c.number, c.hidden, p.caller, line) ?: run { Logbook.add("desk", "not on this line, $line"); return false }
        val script = if (t == p.take) p.script else scope.async(Dispatchers.IO) { sounds.script(t.plan, t.start, p.language) }
        number = c.number
        name = p.caller?.name ?: c.name
        startedAt = System.currentTimeMillis()
        up = false
        rings = t.start == DeskRules.Start.WELCOME
        val my = ++turn
        _ui.value = DeskUi(c.id, null, now(), t.plan)
        awake(true)
        job = scope.launch {
            try { hold(c.id, my, t.plan, script) } catch (e: CancellationException) { throw e } catch (e: Throwable) {
                Logbook.bad("desk", "stopped", e)
                if (turn == my) fail(c.id, my, t.plan, Trouble.LINE)
            }
        }
        return true
    }

    private suspend fun hold(id: String, my: Int, plan: DeskPlan, script: Deferred<DeskScript>) = coroutineScope {
        val t0 = now()
        // The room stays out of it from the first moment to the last.
        withContext(Dispatchers.Main) { if (turn == my) { CallManager.setMuted(true); CallManager.pickUp(id); Hush.set(ctx, true) } }
        val there = withTimeoutOrNull(12_000) { CallManager.ui.first { u -> u.calls.none { it.id == id } || u.calls.any { it.id == id && it.connected } } }
        if (there == null || there.calls.none { it.id == id }) { if (there == null) fail(id, my, plan, Trouble.LINE); return@coroutineScope }
        withContext(Dispatchers.Main) { CallManager.setMuted(true); if (turn == my) Hush.set(ctx, true) }
        val t1 = now()
        val service = Health.helper(ctx) ?: run { fail(id, my, plan, Trouble.SHIZUKU); return@coroutineScope }
        val b = open(service, my) ?: run { if (turn == my) fail(id, my, plan, Trouble.LINE); return@coroutineScope }
        val t2 = now()
        val s = withTimeoutOrNull(6_000) { script.await() } ?: error("no sounds")
        val said = DeskTalk(s, { Logbook.add("desk", it) }) { e -> event(id, my, e) }
        talk = said
        if (s.keys != null && s.message) names = KeyLog { k -> if (turn == my) said.key(k) }.also { if (s.keys.skip != DeskKeys.NONE) it.start() }
        Journal.add("desk", "on the line after ${now() - t0} ms: ${t1 - t0} to answer, ${t2 - t1} for the line, ${now() - t2} for the sounds")
        if (settings.deskTrouble.value.isNotEmpty()) settings.deskTrouble.value = ""
        launch(Dispatchers.IO) {
            val stand = standIn()
            b.listen { f -> said.hear(if (stand != null && (said.state == DeskTalk.State.MESSAGE || said.state == DeskTalk.State.AGAIN || said.state == DeskTalk.State.HEAR)) stand() ?: f else f) }
            // Most of the time the caller has hung up, and the app is about to hear of it.
            if (isActive && turn == my && said.state.open) { delay(900); if (turn == my) { Journal.add("desk", "the line was lost, ${b.info()}", true); fail(id, my, plan, Trouble.LINE) } }
        }
        // A little ahead of the caller's ear: a busy phone may then be late without a hole in the music.
        var sent = now()
        var kept = sent
        while (isActive && said.state.open) {
            val t = now()
            if (sent < t) sent = t
            // Somebody may be asked to wait for a long time.
            if (t - kept > 300_000) { kept = t; awake(true) }
            while (sent < t + AHEAD_MS && said.state.open) {
                val f = said.next()
                if (f != null) {
                    val gap = ((sent - maxOf(b.until, t)) / DeskTalk.MS).toInt().coerceIn(0, 40)
                    if (gap > 0) b.say(ShortArray(gap * DeskTalk.FRAME))
                    b.say(f)
                }
                sent += DeskTalk.MS
            }
            delay(DeskTalk.MS.toLong())
        }
    }

    /** The line of an emulator has nobody at its end: a test leaves their words in a file, see tools/device/deep.py. */
    private fun standIn(): (() -> ShortArray?)? {
        if (Build.HARDWARE != "ranchu") return null
        val s = sounds.read(File(ctx.filesDir, "caller.pcm")) ?: return null
        var i = 0
        return { if (i + DeskTalk.FRAME > s.size) null else s.copyOfRange(i, i + DeskTalk.FRAME).also { i += DeskTalk.FRAME } }
    }

    /** The way that was heard on this phone. Twice: an audio driver sometimes needs a moment after the call begins. */
    private suspend fun open(service: IRecorderService, my: Int): Bridge? = withContext(Dispatchers.IO) {
        io.github.joynix28.dialer.voice.VoiceCall.leave()
        for (chance in 1..2) {
            val b = Bridge(ctx, service)
            if (b.open(settings.assistantWay.value.coerceAtLeast(0))) {
                // The user came in, or the caller went away, while the line was being taken.
                synchronized(this@Desk) { if (turn == my) bridge = b }
                if (bridge !== b) { b.close(); return@withContext null }
                withContext(Dispatchers.Main) {
                    CallManager.setMuted(settings.assistantWay.value >= 100 || !b.redirected)
                    if (turn == my) sound = CallManager.takeSound(b.redirected) { k, asked -> if (asked && active) listen(k == RouteKind.SPEAKER) }
                }
                return@withContext b
            }
            if (turn != my) return@withContext null
            delay(400)
        }
        null
    }

    /** From the threads that play and listen. */
    private fun event(id: String, my: Int, e: DeskTalk.Event) {
        if (turn != my) return
        val st = talk?.state
        when (e) {
            DeskTalk.Event.MOVED -> {
                Logbook.add("desk", "now $st")
                if (st == DeskTalk.State.AWAY || st == DeskTalk.State.BUSY || st == DeskTalk.State.CLOSED) names?.start()
                val s = st?.let { x -> DeskUi.State.entries.firstOrNull { it.name == x.name } } ?: return
                _ui.update { if (it.callId == id) it.copy(state = s, since = now()) else it }
            }
            DeskTalk.Event.RING -> scope.launch(Dispatchers.Main) {
                // Somebody else is ringing: the two would change places under the user's finger. The music goes on meanwhile.
                CallManager.ui.first { u -> turn != my || u.calls.none { it.id != id && it.phase == CallPhase.RINGING } }
                if (turn == my && talk?.state == DeskTalk.State.RINGING) CallManager.ringFor(id)
            }
            DeskTalk.Event.REST, DeskTalk.Event.MORE -> scope.launch(Dispatchers.Main) { if (turn == my && talk?.state == DeskTalk.State.RINGING) CallManager.rest(e == DeskTalk.Event.REST) }
            DeskTalk.Event.QUIET -> scope.launch(Dispatchers.Main) { if (turn == my && active) CallManager.hold(id, CallPhase.DESK) }
            DeskTalk.Event.HANG_UP -> scope.launch {
                // The last words are still on their way.
                while (turn == my && (bridge?.until ?: 0L) > now()) delay(30)
                delay(250)
                withContext(Dispatchers.Main) { if (turn == my) CallManager.hangUp(id) }
            }
        }
    }

    /** Nobody can talk to the caller: the phone rings at once, and the user is told why it was late. */
    private suspend fun fail(id: String, my: Int, plan: DeskPlan, why: Trouble) {
        Journal.add("desk", "failed: $why, ${bridge?.info().orEmpty()}", true)
        settings.deskTrouble.value = why.name
        withContext(Dispatchers.Main) {
            if (turn != my) return@withContext
            talk = null
            shut {}
            // The call goes on without its sound: what follows belongs to it still.
            val again = turn
            _ui.update { it.copy(state = DeskUi.State.RINGING, since = now(), mute = true, listening = false) }
            CallManager.ringFor(id)
            job = scope.launch { delay(minOf(plan.ringSec, 60) * 1_000L); withContext(Dispatchers.Main) { if (turn == again && active) CallManager.hangUp(id) } }
        }
    }

    // --- Commands of the user

    /** The user comes to the phone, whatever the caller was doing. @param quiet somebody else speaks for them: the microphone stays shut. */
    fun answer(quiet: Boolean = false) {
        val id = callId ?: return
        Journal.add("desk", "the user comes in during ${_ui.value.state}")
        talk?.answer()
        talk = null
        // Before the network had connected them.
        if (!up) CallManager.pickUp(id)
        _ui.value = DeskUi(closing = true)
        CallManager.release(id)
        CallManager.setMuted(quiet)
        shut { _ui.update { it.copy(closing = false) }; CallManager.again() }
    }

    /** No time: the caller is told so, and may leave a message. */
    fun refuse() {
        val id = callId ?: return
        val t = talk
        Logbook.add("desk", "refused during ${_ui.value.state}")
        if (t == null) { CallManager.hangUp(id); return }
        t.refuse()
        // Quiet now: the thread that tells it stands in line behind what is being drawn.
        CallManager.hold(id, CallPhase.DESK)
    }

    /** Another call is answered: this one ends, and what was said so far is kept. */
    fun leave() { callId?.let { Logbook.add("desk", "left for another call"); CallManager.hangUp(it) } }

    /** Both voices on the loudspeaker, or in the headset when there is one. */
    fun listen(on: Boolean) {
        if (!active) return
        val b = bridge
        Logbook.add("desk", "listening in: $on${if (b == null) ", no line yet" else ""}")
        b?.aloud = on
        if (b == null || b.redirected) Hush.set(ctx, !on)
        _ui.update { it.copy(listening = on) }
    }

    /** For a telephone that rings while this line is open, see CallBridge.silence. Blocking. */
    fun room(on: Boolean) { bridge?.silence(on) }
    /** The line on which the phone can ring, null when none is open. */
    internal val line: Bridge? get() = bridge

    /** 0 to 1, of the message being left; and how long it is. */
    val level: Float get() = talk?.level ?: 0f
    val spokenMs: Int get() = talk?.spokenMs ?: 0

    /** Called with every change of the calls. */
    fun follow(calls: List<UiCall>) {
        val id = callId ?: return
        val c = calls.firstOrNull { it.id == id }
        if (c != null && c.connected) up = true
        if (c != null && c.phase.live) {
            // Put on hold for another call: nobody would come back to it.
            if (up && !c.connected) { up = false; leave() }
            return
        }
        val was = _ui.value.state
        val message = talk?.finish()
        talk = null
        val row = Triple(number, name, startedAt)
        shut {}
        _ui.value = DeskUi()
        Journal.add("desk", "over during $was after ${(System.currentTimeMillis() - startedAt) / 1000} s, ${if (message == null) "no message" else "a message of ${message.ms / 1000} s"}")
        messages.wrapUp(row.first, row.second, row.third, message)
    }

    /** Gives the line back. @param then on the main thread, once it is the user's again. */
    private fun shut(then: () -> Unit) {
        job?.cancel()
        job = null
        val b = synchronized(this) { turn++; bridge.also { bridge = null } }
        val s = sound
        sound = null
        names?.stop()
        names = null
        scope.launch(Dispatchers.IO) {
            if (b != null) { Journal.add("desk", "closed, ${b.info()}"); b.close() }
            Hush.set(ctx, false)
            withContext(Dispatchers.Main) { CallManager.giveSound(s); if (!active) awake(false); then() }
        }
    }

    /** With the screen off a phone may fall asleep in the middle of a sentence. */
    private fun awake(on: Boolean) {
        runCatching {
            val l = lock ?: ctx.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "telephone:desk").apply { setReferenceCounted(false) }.also { lock = it }
            if (on) l.acquire(15 * 60_000L) else if (l.isHeld) l.release()
        }
    }

    private fun now() = SystemClock.elapsedRealtime()

    private companion object {
        const val PROMISE_MS = 15_000L
        const val AHEAD_MS = 180L
    }
}
