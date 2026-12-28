// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.userservice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/**
 * The other person, a little louder. The sound of a call goes from the modem to the earpiece without
 * passing through Android: only a copy can be read, and only by the shell. That copy is made louder
 * here and played in the same earpiece, while the app turns the original down.
 *
 * What the user says is never touched, and the mode of the call never changes: if any of this fails,
 * the call goes on as it was.
 */
@SuppressLint("NewApi", "MissingPermission", "BlockedPrivateApi", "DiscouragedPrivateApi", "SoonBlockedPrivateApi")
internal class CallBooster(private val ctx: Context) {
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private var voice: ClearVoice? = null
    private var owner: IBinder? = null
    @Volatile private var running = false
    @Volatile private var open = false
    @Volatile private var top = 0
    @Volatile var info: String = ""
        private set

    /** The app died in the middle of a call: nobody else would turn the call's own volume up again. */
    private val orphan = IBinder.DeathRecipient {
        runCatching {
            val a = AudioManager::class.java.getConstructor(Context::class.java).newInstance(ctx)
            a.setStreamVolume(AudioManager.STREAM_VOICE_CALL, a.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL), 0)
        }
        stop()
    }

    @Synchronized
    fun start(db: Int, device: Int, by: IBinder): Int {
        if (running) { voice?.db = db.toFloat(); return 7 }
        val r = onMain { buildRecord() } ?: return 0
        record = r
        val t = onMain { buildTrack(device) }
        if (t == null) { stop(); return 1 }
        track = t
        runCatching { by.linkToDeath(orphan, 0); owner = by }.onFailure { stop(); return 0 }
        voice = ClearVoice(RATE, db.toFloat())
        open = false; top = 0; running = true
        r.startRecording(); t.play()
        Thread({ pump(r, t) }, "boost").apply { isDaemon = true; priority = Thread.MAX_PRIORITY; start() }
        // The route is only known once sound flows; until the app opens it, that sound is silence.
        var right = false
        for (i in 0 until 25) { Thread.sleep(20); right = t.routedDevice?.type == device; if (right) break }
        info = "rec=${r.recordingState == AudioRecord.RECORDSTATE_RECORDING} from=${r.routedDevice?.type} to=${t.routedDevice?.type} wanted=$device"
        Log.i("Callrec", "boost $info")
        return (if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) 1 else 0) or 2 or (if (right) 4 else 0)
    }

    fun open(on: Boolean) { open = on }

    /** Loudest sample received since the last time it was asked, -1 when nothing runs. */
    fun peak(): Int { if (!running) return -1; val v = top; top = 0; return v }

    private fun pump(r: AudioRecord, t: AudioTrack) {
        val b = ShortArray(RATE / 100)
        val v = voice ?: return
        while (running) {
            val n = r.read(b, 0, b.size, AudioRecord.READ_BLOCKING)
            if (n <= 0) break
            var p = 0
            for (i in 0 until n) p = maxOf(p, abs(b[i].toInt()))
            top = maxOf(top, p)
            v.process(b, n)
            if (!open) b.fill(0)
            // Late sound is worse than a missing hundredth of a second: never wait for room.
            if (t.write(b, 0, n, AudioTrack.WRITE_NON_BLOCKING) < 0) break
        }
        running = false
    }

    private fun format(mask: Int) = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(mask).build()

    private fun buildRecord(): AudioRecord {
        val a = AudioAttributes.Builder()
        AudioAttributes.Builder::class.java.getMethod("setInternalCapturePreset", Int::class.javaPrimitiveType).invoke(a, MediaRecorder.AudioSource.VOICE_DOWNLINK)
        val b = AudioRecord.Builder().setContext(ctx).setAudioFormat(format(AudioFormat.CHANNEL_IN_MONO))
            .setBufferSizeInBytes(maxOf(RATE / 10 * 2, AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)))
        AudioRecord.Builder::class.java.getMethod("setAudioAttributes", AudioAttributes::class.java).invoke(b, a.build())
        val r = b.build()
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); error("record not initialised") }
        return r
    }

    private fun buildTrack(device: Int): AudioTrack {
        val b = AudioTrack.Builder()
            // The call's own volume is turned down meanwhile: this one is separate.
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(format(AudioFormat.CHANNEL_OUT_MONO)).setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setBufferSizeInBytes(maxOf(RATE / 25 * 2, AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) runCatching { b.setContext(ctx) }
        val t = b.build()
        val d = (ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.firstOrNull { it.type == device }
        if (t.state != AudioTrack.STATE_INITIALIZED || d == null || !t.setPreferredDevice(d)) { t.release(); error("no output of type $device") }
        return t
    }

    @Synchronized
    fun stop() {
        running = false; open = false
        owner?.let { runCatching { it.unlinkToDeath(orphan, 0) } }; owner = null
        runCatching { record?.stop() }
        runCatching { track?.pause() }
        if (record != null || track != null) Thread.sleep(30)
        runCatching { record?.release() }
        runCatching { track?.release() }
        record = null; track = null; voice = null
    }

    /** Permission checks of the audio classes only pass on the main looper, see AudioRecorderJob. */
    private fun <T> onMain(block: () -> T): T? {
        val out = AtomicReference<T?>(null)
        val done = CountDownLatch(1)
        val work = Runnable { runCatching { out.set(block()) }.onFailure { info = (it.cause ?: it).toString(); Log.w("Callrec", "boost", it) }; done.countDown() }
        if (Looper.getMainLooper().thread === Thread.currentThread()) work.run() else Handler(Looper.getMainLooper()).post(work)
        done.await(2, TimeUnit.SECONDS)
        return out.get()
    }

    private companion object { const val RATE = 16_000 }
}
