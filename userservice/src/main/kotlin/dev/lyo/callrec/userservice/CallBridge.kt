// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.userservice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Reads what the other person says and speaks in the user's place, through the two hooks Android 13
 * created for automatic call screening. They need CALL_AUDIO_INTERCEPTION, which the shell holds,
 * and a phone whose audio driver exposes the modem to them. Many do not: [probe] and the routes
 * checked by [start] tell, because a refused track silently falls back to the loudspeaker.
 */
@SuppressLint("NewApi", "MissingPermission", "BlockedPrivateApi", "DiscouragedPrivateApi", "SoonBlockedPrivateApi")
internal class CallBridge(private val ctx: Context) {
    private val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    @Volatile private var running = false
    private val queue = ArrayBlockingQueue<ByteArray>(1_500) // 30 s of 20 ms frames
    private var pipes: List<ParcelFileDescriptor> = emptyList()

    @Volatile var info: String? = null
        private set

    fun probe(): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) { info = "Android < 13"; return 0 }
        return runCatching { AudioManager::class.java.getMethod("isPstnCallAudioInterceptable").invoke(audio) as Boolean }
            .onFailure { info = "probe: " + cause(it) }.getOrDefault(false).let { if (it) 1 else { if (info == null) info = "not interceptable"; 0 } }
    }

    @Synchronized
    fun start(rate: Int, heard: ParcelFileDescriptor, spoken: ParcelFileDescriptor): Int {
        stop()
        info = null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) { info = "Android < 13"; heard.close(); spoken.close(); return 0 }
        pipes = listOf(heard, spoken)
        // Same reason as AudioRecorderJob: permission checks only pass on the main looper.
        val r = onMain { buildRecord(rate) }
        val t = onMain { buildTrack(rate) }
        if (r?.state != AudioRecord.STATE_INITIALIZED || t?.state != AudioTrack.STATE_INITIALIZED) {
            info = "record=${r?.state} track=${t?.state} ${info.orEmpty()}"
            r?.release(); t?.release()
            closePipes()
            return 0
        }
        record = r
        track = t
        running = true
        queue.clear()
        r.startRecording()
        t.play()
        val frame = rate / 50 * 2
        thread("bridge-in") { hear(r, heard, frame) }
        thread("bridge-pipe") { collect(spoken, frame) }
        thread("bridge-out") { speak(t, frame) }
        // The route is only known once sound flows.
        var inOk = false
        var outOk = false
        repeat(20) {
            inOk = r.routedDevice?.type == AudioDeviceInfo.TYPE_TELEPHONY
            outOk = t.routedDevice?.type == AudioDeviceInfo.TYPE_TELEPHONY
            if (inOk && outOk) return@repeat
            Thread.sleep(25)
        }
        info = "in=${r.routedDevice?.type} out=${t.routedDevice?.type}"
        Log.i(TAG, "bridge $info")
        return (if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) 1 else 0) or (if (t.playState == AudioTrack.PLAYSTATE_PLAYING) 2 else 0) or (if (inOk) 4 else 0) or (if (outOk) 8 else 0)
    }

    private fun format(rate: Int, mask: Int) = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(mask).build()

    private fun buildRecord(rate: Int): AudioRecord {
        val a = AudioAttributes.Builder()
        AudioAttributes.Builder::class.java.getMethod("setInternalCapturePreset", Int::class.javaPrimitiveType).invoke(a, MediaRecorder.AudioSource.VOICE_DOWNLINK)
        val b = AudioRecord.Builder().setContext(ctx).setAudioFormat(format(rate, AudioFormat.CHANNEL_IN_MONO)).setBufferSizeInBytes(rate / 5 * 2)
        AudioRecord.Builder::class.java.getMethod("setAudioAttributes", AudioAttributes::class.java).invoke(b, a.build())
        AudioRecord.Builder::class.java.getMethod("setCallRedirectionMode", Int::class.javaPrimitiveType).invoke(b, REDIRECT_PSTN)
        return b.build()
    }

    private fun buildTrack(rate: Int): AudioTrack {
        val a = AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        AudioAttributes.Builder::class.java.getMethod("setSystemUsage", Int::class.javaPrimitiveType).invoke(a, USAGE_CALL_ASSISTANT)
        val b = AudioTrack.Builder().setAudioAttributes(a.build()).setAudioFormat(format(rate, AudioFormat.CHANNEL_OUT_MONO)).setBufferSizeInBytes(rate / 8 * 2)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) runCatching { b.setContext(ctx) }
        AudioTrack.Builder::class.java.getMethod("setCallRedirectionMode", Int::class.javaPrimitiveType).invoke(b, REDIRECT_PSTN)
        return b.build()
    }

    private fun hear(r: AudioRecord, fd: ParcelFileDescriptor, frame: Int) {
        val buf = ByteArray(frame)
        runCatching {
            FileOutputStream(fd.fileDescriptor).use { out ->
                while (running) {
                    val n = r.read(buf, 0, buf.size, AudioRecord.READ_BLOCKING)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                }
            }
        }
        runCatching { fd.close() }
    }

    private fun collect(fd: ParcelFileDescriptor, frame: Int) {
        runCatching {
            FileInputStream(fd.fileDescriptor).use { input ->
                while (running) {
                    val b = ByteArray(frame)
                    var got = 0
                    while (got < frame) { val n = input.read(b, got, frame - got); if (n < 0) return@use; got += n }
                    queue.put(b)
                }
            }
        }
        runCatching { fd.close() }
    }

    /** Never stops feeding the modem: some drivers drop a track that runs dry. */
    private fun speak(t: AudioTrack, frame: Int) {
        val silence = ByteArray(frame)
        runCatching { while (running) { val b = queue.poll() ?: silence; if (t.write(b, 0, b.size, AudioTrack.WRITE_BLOCKING) < 0) break } }
    }

    fun flush() {
        queue.clear()
        runCatching { track?.let { it.pause(); it.flush(); it.play() } }
    }

    @Synchronized
    fun stop() {
        if (!running && record == null && track == null) return
        running = false
        queue.clear()
        runCatching { record?.stop() }
        runCatching { track?.pause() }
        closePipes()
        Thread.sleep(40)
        runCatching { record?.release() }
        runCatching { track?.release() }
        record = null
        track = null
    }

    private fun closePipes() { pipes.forEach { runCatching { it.close() } }; pipes = emptyList() }

    private fun thread(name: String, block: () -> Unit) = Thread(block, name).apply { isDaemon = true; priority = Thread.MAX_PRIORITY - 1; start() }

    private fun <T> onMain(block: () -> T): T? {
        val out = AtomicReference<T?>(null)
        val done = CountDownLatch(1)
        val work = Runnable { runCatching { out.set(block()) }.onFailure { info = cause(it); Log.w(TAG, "bridge", it) }; done.countDown() }
        if (Looper.getMainLooper().thread === Thread.currentThread()) work.run() else Handler(Looper.getMainLooper()).post(work)
        done.await(2, TimeUnit.SECONDS)
        return out.get()
    }

    private fun cause(t: Throwable): String = (t.cause ?: t).let { it.javaClass.simpleName + ": " + it.message }

    private companion object {
        const val TAG = "Callrec"
        const val REDIRECT_PSTN = 1        // AudioManager.CALL_REDIRECT_PSTN
        const val USAGE_CALL_ASSISTANT = 17 // AudioAttributes.USAGE_CALL_ASSISTANT
    }
}
