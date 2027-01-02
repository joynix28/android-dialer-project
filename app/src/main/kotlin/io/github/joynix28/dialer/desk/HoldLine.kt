// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.desk

import android.content.Context
import android.os.Build
import android.os.SystemClock
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.assistant.Bridge
import io.github.joynix28.dialer.assistant.Tongues
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.core.Settings
import io.github.joynix28.dialer.recording.CallTap
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.Hush
import io.github.joynix28.dialer.telecom.RouteKind
import io.github.joynix28.dialer.telecom.UiCall
import io.github.joynix28.dialer.voice.Lab
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Somebody put on hold in the middle of a call hears what the user chose. The network would play its own tone or
 * nothing at all: for it the call simply goes on, and the app takes the line the way the switchboard does, see [Bridge].
 * When the line is not to be had, or a second call needs it, the network holds the call as it always did.
 * Main thread unless it says otherwise.
 */
class HoldLine(private val ctx: Context, private val scope: CoroutineScope, private val settings: Settings) {
    private val _callId = MutableStateFlow<String?>(null)
    /** Null: nobody hears the app. */
    val callId: StateFlow<String?> = _callId
    val active: Boolean get() = _callId.value != null

    private var job: Job? = null
    @Volatile private var bridge: Bridge? = null
    @Volatile private var turn = 0
    private var sound: Any? = null
    private var wasMuted = false
    private var woken: String? = null

    /** What is heard, and how. The usual one: music, and nobody speaks. */
    fun plan(line: String = settings.holdPlan.value): DeskPlan = DeskPlan.read(line)?.copy(id = DeskPlan.HOLD) ?: usual()
    private fun usual(): DeskPlan = Tongues.known(ctx).first().let { l -> DeskPlan(id = DeskPlan.HOLD, message = false, keys = false).with(DeskSlot.WELCOME, l, l, listOf(DeskSound.None)) }

    /** For this call, right now. */
    fun offered(c: UiCall): Boolean = settings.holdSound.value && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && Graph.assistant.supported() && Graph.assistant.proven() && !settings.assistantOpenMic.value &&
        c.phase == CallPhase.ACTIVE && !c.emergency && !c.conference && !Graph.assistant.ui.value.active && !Graph.text.active && !Graph.desk.active && !Graph.desk.busy && !(Lab.busy.value && Lab.changed.value)

    fun start(c: UiCall) {
        if (active) return
        val my = ++turn
        _callId.value = c.id
        wasMuted = CallManager.ui.value.audio.muted
        CallManager.setMuted(true)
        CallManager.pause(c.id, true)
        job = scope.launch {
            try { run(c, my) } catch (e: CancellationException) { throw e } catch (e: Throwable) { Logbook.bad("hold", "stopped", e); fail(c.id, my, "an error") }
        }
    }

    private suspend fun run(c: UiCall, my: Int) = coroutineScope {
        val t0 = now()
        val p = plan()
        val l = Tongues.greet(ctx, c.number, c.name != null)
        val sounds = async(Dispatchers.IO) { Graph.desk.sounds.waiting(p, l) }
        val service = withTimeoutOrNull(6_000) { Health.helper(ctx) } ?: run { fail(c.id, my, "Shizuku does not answer"); return@coroutineScope }
        // Given back by the signed voice, the microphone is not to be open while they wait.
        io.github.joynix28.dialer.voice.VoiceCall.leave()
        withContext(Dispatchers.Main) { CallManager.setMuted(true) }
        withContext(Dispatchers.IO) { Hush.set(ctx, true) }
        val b = withContext(Dispatchers.IO) {
            Bridge(ctx, service).apply { solo = true; tap = { heard, mine -> CallTap.heard(heard); CallTap.said(mine ?: ShortArray(Bridge.FRAME)) } }.takeIf { it.open(settings.assistantWay.value.coerceAtLeast(0)) }
        } ?: run { fail(c.id, my, "no line"); return@coroutineScope }
        synchronized(this@HoldLine) { if (turn == my) bridge = b }
        if (bridge !== b) { withContext(Dispatchers.IO) { b.close() }; return@coroutineScope }
        // A recording goes on, with the music in it.
        CallTap.open()
        withContext(Dispatchers.Main) {
            CallManager.setMuted(settings.assistantWay.value >= 100 || !b.redirected)
            // The loudspeaker lets the user hear whether they are still there.
            if (turn == my) sound = CallManager.takeSound(b.redirected) { k, asked -> if (asked) { b.aloud = k == RouteKind.SPEAKER; if (b.redirected) Hush.set(ctx, !b.aloud) } }
        }
        val talk = DeskTalk(sounds.await(), { Logbook.add("hold", it) })
        Journal.add("hold", "on the line after ${now() - t0} ms, in $l, ${b.info()}")
        launch(Dispatchers.IO) { b.listen { }; if (isActive && turn == my) { delay(900); fail(c.id, my, "the line was lost") } }
        var sent = now()
        while (isActive) {
            val t = now()
            if (sent < t) sent = t
            while (sent < t + AHEAD_MS) {
                talk.next()?.let { f ->
                    val gap = ((sent - maxOf(b.until, t)) / DeskTalk.MS).toInt().coerceIn(0, 40)
                    if (gap > 0) b.say(ShortArray(gap * DeskTalk.FRAME))
                    b.say(f)
                }
                sent += DeskTalk.MS
            }
            delay(DeskTalk.MS.toLong())
        }
    }

    /** The network holds the call then, as it always did. */
    private suspend fun fail(id: String, my: Int, why: String) = withContext(Dispatchers.Main) {
        if (turn != my) return@withContext
        Journal.add("hold", "left to the network: $why, ${bridge?.info().orEmpty()}", true)
        close(wasMuted)
        CallManager.holdByNetwork(id)
    }

    /** The user is back. */
    fun stop() { if (active) { Logbook.add("hold", "taken up again"); close(wasMuted) } }

    /** Called with every change of the calls: over, or held by the network for another one. */
    fun follow(calls: List<UiCall>) {
        // The helper takes a second to wake up: not while somebody waits in silence.
        val talks = calls.firstOrNull { it.phase == CallPhase.ACTIVE }?.id
        if (talks != woken) { woken = talks; if (talks != null && settings.holdSound.value) scope.launch(Dispatchers.IO) { runCatching { Health.helper(ctx) } } }
        val id = _callId.value ?: return
        val c = calls.firstOrNull { it.id == id }
        if (c == null || !c.phase.live) close(false) else if (!c.connected) { Logbook.add("hold", "another call needs the line"); close(wasMuted) }
    }

    private fun close(muted: Boolean) {
        val id = _callId.value
        job?.cancel()
        job = null
        val b = synchronized(this) { turn++; bridge.also { bridge = null } }
        val s = sound
        sound = null
        CallTap.close()
        scope.launch(Dispatchers.IO) {
            if (b != null) { Journal.add("hold", "closed, ${b.info()}"); b.close() }
            Hush.set(ctx, false)
            // First the line, then the voice: nobody talks into the music.
            withContext(Dispatchers.Main) { CallManager.giveSound(s); if (!active) CallManager.setMuted(muted) }
        }
        _callId.value = null
        if (id != null) CallManager.pause(id, false)
    }

    private fun now() = SystemClock.elapsedRealtime()

    private companion object { const val AHEAD_MS = 180L }
}
