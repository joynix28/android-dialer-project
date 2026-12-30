// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.desk

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.SystemClock
import io.github.joynix28.dialer.core.Logbook
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RATE = DeskTalk.RATE

/** On this phone, piece by piece: it stops the moment it is told to. */
internal suspend fun playHere(next: () -> ShortArray?) = withContext(Dispatchers.IO) {
    val t = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setBufferSizeInBytes(maxOf(RATE / 5 * 2, AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT))).build()
    try {
        t.play()
        while (currentCoroutineContext().isActive) {
            val f = next() ?: break
            if (t.write(f, 0, f.size, AudioTrack.WRITE_BLOCKING) < 0) break
        }
        // What is still in the buffer is heard to its end, unless somebody pressed stop.
        if (currentCoroutineContext().isActive) t.stop() else { t.pause(); t.flush() }
    } finally { t.release() }
}

/** The microphone of the phone, for a greeting in one's own voice and for the message of a rehearsal. */
internal class MicTake {
    private var record: AudioRecord? = null
    private val frames = ArrayList<ShortArray>()
    @Volatile var level = 0f
        private set
    val ms: Int get() = synchronized(frames) { frames.size } * DeskTalk.MS

    /** @param give each piece as it comes; null: kept for [stop]. @return false when the microphone is not to be had. */
    @SuppressLint("MissingPermission") // asked for before
    fun start(give: ((ShortArray) -> Unit)? = null): Boolean {
        val r = runCatching {
            AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(RATE / 5 * 2, AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)))
        }.onFailure { Logbook.bad("desk", "microphone", it) }.getOrNull() ?: return false
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return false }
        record = r
        r.startRecording()
        Thread({
            val b = ShortArray(DeskTalk.FRAME)
            while (record === r) {
                val n = r.read(b, 0, b.size)
                if (n <= 0) break
                val f = b.copyOf()
                var e = 0.0
                for (v in f) e += v.toDouble() * v
                level = level * 0.6f + sqrt(sqrt(e / f.size).toFloat() / 6_000f).coerceIn(0f, 1f) * 0.4f
                if (give != null) give(f) else synchronized(frames) { if (frames.size < LONGEST) frames += f }
            }
        }, "mic-take").start()
        return true
    }

    fun stop(): ShortArray {
        val r = record
        record = null
        runCatching { r?.stop() }
        runCatching { r?.release() }
        level = 0f
        return synchronized(frames) { val o = ShortArray(frames.sumOf { it.size }); var i = 0; for (f in frames) { f.copyInto(o, i); i += f.size }; frames.clear(); o }
    }

    private companion object { const val LONGEST = 3 * 60 * 50 }
}

/**
 * The whole course of a call without a call: the user hears on their own phone what a caller hears, answers, refuses
 * or lets it ring, and leaves a message through the microphone. The same [DeskTalk] as on the line does the work.
 */
internal class Rehearsal(private val sounds: DeskSounds, private val scope: CoroutineScope) {
    /** @param waiting the sounds are not ready yet. @param left there is a message, @param message is its sound, a moment later. */
    data class Ui(val state: DeskTalk.State? = null, val since: Long = 0, val waiting: Boolean = true, val left: Boolean = false, val message: ShortArray? = null, val noMic: Boolean = false) {
        val over: Boolean get() = state == DeskTalk.State.OVER || state == DeskTalk.State.TAKEN
    }

    private val _ui = MutableStateFlow(Ui())
    val ui: StateFlow<Ui> = _ui
    private var job: Job? = null
    @Volatile private var talk: DeskTalk? = null
    @Volatile private var mic: MicTake? = null
    /** Keys pressed on the screen, as the sound they would make on the line. */
    private val keys = ConcurrentLinkedQueue<ShortArray>()

    val level: Float get() = talk?.level ?: 0f
    val spokenMs: Int get() = talk?.spokenMs ?: 0

    fun start(plan: DeskPlan, how: DeskRules.Start, language: String, listens: Boolean) {
        stop()
        _ui.value = Ui()
        Logbook.add("desk", "rehearsal, $how, in $language, ${if (listens) "with" else "without"} the microphone")
        job = scope.launch {
            val t = DeskTalk(sounds.script(plan, how, language)) { e -> if (e == DeskTalk.Event.MOVED) moved(listens) }
            talk = t
            _ui.update { it.copy(waiting = false) }
            playHere {
                if (!t.state.open) null else {
                    val f = t.next() ?: ShortArray(DeskTalk.FRAME)
                    // While a message is left the microphone speaks for the caller, otherwise there is only silence between two keys.
                    val k = keys.poll()
                    if (k != null) t.hear(k) else if (mic == null) t.hear(ShortArray(DeskTalk.FRAME))
                    f
                }
            }
            finish()
        }
    }

    private fun moved(listens: Boolean) {
        val s = talk?.state ?: return
        Logbook.add("desk", "rehearsal: $s")
        _ui.update { it.copy(state = s, since = SystemClock.elapsedRealtime()) }
        if (s == DeskTalk.State.MESSAGE && listens) {
            val m = MicTake()
            val t = talk
            // A key covers what is said at that moment, as it does on the line.
            if (m.start { f -> if (keys.isEmpty()) t?.hear(f) }) mic = m else _ui.update { it.copy(noMic = true) }
        } else mic?.let { mic = null; it.stop() }
    }

    fun key(c: Char) { Keys.tone(c, RATE, 200).let { t -> for (i in 0 until t.size / DeskTalk.FRAME) keys += t.copyOfRange(i * DeskTalk.FRAME, (i + 1) * DeskTalk.FRAME) } }
    /** On to what comes next. */
    fun pass() { talk?.pass() }
    fun answer() { talk?.answer() }
    fun refuse() { talk?.refuse() }

    /** The caller hangs up. */
    fun hangUp() { finish() }

    private fun finish() {
        val t = talk ?: return
        mic?.let { mic = null; it.stop() }
        val taken = t.state == DeskTalk.State.TAKEN
        val m = t.finish()
        _ui.update { it.copy(state = if (taken) DeskTalk.State.TAKEN else DeskTalk.State.OVER, left = m != null) }
        // Two minutes of sound to be made even: the screen does not wait for them.
        if (m != null) scope.launch(Dispatchers.Default) { val s = m.sound(); if (talk === t) _ui.update { it.copy(message = s) } }
    }

    fun stop() {
        job?.cancel()
        job = null
        mic?.let { mic = null; it.stop() }
        talk?.finish()
        talk = null
        keys.clear()
    }
}
