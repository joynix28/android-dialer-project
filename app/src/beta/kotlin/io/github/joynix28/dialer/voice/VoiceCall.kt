// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Process
import android.os.SystemClock
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.assistant.Bridge
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.RouteKind
import kotlin.math.abs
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
    /** @param way which way in, counted from 1. @param late how long the voice takes, in milliseconds. */
    data class Now(val state: State = State.OFF, val way: Int = 0, val silentMic: Boolean = false, val late: Int = 0)

    private val _now = MutableStateFlow(Now())
    val now: StateFlow<Now> = _now
    val busy = MutableStateFlow(false)

    /**
     * Without the ordinary mute of a call: it would silence our own capture of the microphone too. The
     * driver's switch first, it is the only one that keeps the true voice off the line.
     */
    private val ways = listOf(10, 0, 11, 1, 12, 2, 13, 3)
    @Volatile private var bridge: Bridge? = null
    private var job: Job? = null

    /** Main thread. */
    fun start(ctx: Context, from: Int = -1) {
        stop()
        busy.value = true
        _now.value = Now(State.OPENING)
        job = Graph.scope.launch {
            try { run(ctx.applicationContext, from) } catch (e: CancellationException) { throw e } catch (t: Throwable) {
                Journal.add("voice", "stopped: ${t.javaClass.simpleName} ${t.message}")
                _now.value = Now(State.BROKEN)
            } finally { withContext(NonCancellable + Dispatchers.IO) { bridge?.close(); bridge = null }; busy.value = false }
        }
    }

    fun stop() { job?.cancel(); job = null; _now.value = Now() }

    /** The other person still hears the true voice, or nothing at all. */
    fun nextWay(ctx: Context) = start(ctx, _now.value.way % ways.size)

    private suspend fun run(ctx: Context, from: Int) = coroutineScope {
        val service = Health.helper(ctx) ?: run { _now.value = Now(State.NO_SHIZUKU); return@coroutineScope }
        val voices = Lab.voices(ctx)
        // Loaded before the line is taken: nobody waits in silence.
        val changer = withContext(Dispatchers.IO) { Changer(voices) }
        try {
            val first = if (from >= 0) from else ways.indexOf(voices.way).coerceAtLeast(0)
            var i = -1
            for (k in ways.indices) {
                val n = (first + k) % ways.size
                val b = Bridge(ctx, service).apply { solo = true; output = device() }
                if (withContext(Dispatchers.IO) { b.open(ways[n]) }) { bridge = b; i = n; break }
            }
            val b = bridge ?: run { _now.value = Now(State.NO_WAY); return@coroutineScope }
            voices.way = ways[i]
            b.aloud = true
            launch(Dispatchers.IO) { b.listen { } }
            // Earpiece, loudspeaker or headset: as chosen on the call screen.
            launch { CallManager.ui.map { it.audio.route }.distinctUntilChanged().collectLatest { b.output = device() } }
            _now.value = Now(State.ON, i + 1)
            runInterruptible(Dispatchers.IO) { talk(b, changer) { silent, late -> _now.value = _now.value.copy(silentMic = silent, late = late) } }
            if (isActive) _now.value = Now(State.NO_MIC)
        } finally { withContext(NonCancellable + Dispatchers.IO) { changer.close() } }
    }

    private fun device(): Int? = when (CallManager.ui.value.audio.route?.kind) {
        RouteKind.EARPIECE -> AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
        RouteKind.SPEAKER -> AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        else -> null
    }

    @SuppressLint("MissingPermission") // asked before the button works; refused: the state says so
    private fun talk(b: Bridge, changer: Changer, tell: (Boolean, Int) -> Unit) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        val rate = 16_000
        val r = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(rate / 5 * 2, AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)))
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return }
        val help = listOfNotNull(runCatching { AcousticEchoCanceler.create(r.audioSessionId)?.apply { enabled = true } }.getOrNull(), runCatching { NoiseSuppressor.create(r.audioSessionId)?.apply { enabled = true } }.getOrNull())
        try {
            r.startRecording()
            // Forty milliseconds: the engine works in less than half of that, and shorter blocks save little.
            val x = ShortArray(640)
            val ready = ArrayDeque<Short>()
            var quiet = 0
            var blocks = 0
            var spent = 0L
            while (!Thread.currentThread().isInterrupted) {
                var got = 0
                while (got < x.size) { val n = r.read(x, got, x.size - got, AudioRecord.READ_BLOCKING); if (n <= 0) return; got += n }
                val t0 = SystemClock.elapsedRealtimeNanos()
                quiet = if (x.maxOf { abs(it.toInt()) } == 0) quiet + 1 else 0
                changer.push(x).forEach { ready.addLast(it) }
                spent += SystemClock.elapsedRealtimeNanos() - t0
                // Late speech is worse than a gap: what piled up while the phone was busy is dropped.
                val ahead = b.until - SystemClock.elapsedRealtime()
                if (ahead > 400) b.flush()
                val whole = ready.size / Bridge.FRAME * Bridge.FRAME
                if (whole > 0) b.say(ShortArray(whole) { ready.removeFirst() })
                if (++blocks % 25 == 0) { tell(quiet > 40, 40 + 45 + (spent / 25 / 1_000_000).toInt() + ahead.coerceIn(0, 400).toInt()); spent = 0 }
            }
        } finally { help.forEach { runCatching { it.release() } }; runCatching { r.stop() }; r.release() }
    }

    /** The end of the call, a second one or the assistant: the line goes back at once. */
    suspend fun follow() = CallManager.ui.map { u -> val c = u.primary; c != null && c.phase == CallPhase.ACTIVE && u.calls.size == 1 && !c.emergency }.distinctUntilChanged().collectLatest { ok -> if (!ok) { delay(50); if (busy.value || _now.value.state != State.OFF) withContext(Dispatchers.Main) { stop() } } }
}
