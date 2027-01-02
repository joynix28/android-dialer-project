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
import kotlin.math.abs

/**
 * Reads what the other person says and speaks in the user's place, through the hooks Android 13
 * created for automatic call screening. They need CALL_AUDIO_INTERCEPTION, which the shell holds,
 * and a phone whose audio driver exposes the modem to them.
 *
 * Phones differ in how a voice reaches the modem, so there are several ways:
 *
 *     way 0   call redirected, voice marked as a call assistant
 *     way 1   call redirected, voice sent to the modem's own output
 *     way 2   ordinary call, voice marked as a call assistant
 *     way 3   ordinary call, voice sent to the modem's own output
 *
 * Ten more also asks the driver to switch the microphone itself off, a hundred more keeps the usual
 * mute of a call on. Both are asked again all along: a driver forgets them each time the mode or the
 * route of the call changes, and the caller would then hear the room behind the assistant. The usual
 * mute may silence the assistant too on some phones, so there are ways without it.
 *
 * A thousand more first gives the call another microphone than the real one, one that hears nothing: what
 * the real one catches is then for the app alone.
 *
 * Ten thousand more leaves the earpiece alone: the phone goes on playing the other person by itself.
 *
 * "Redirected" is Android's MODE_CALL_REDIRECT: the earpiece and the microphone are taken off the
 * line, so the owner of the phone hears nothing and is not heard. Some drivers only let the voice
 * through in that mode. The other two ways keep the ordinary mode and turn the earpiece down.
 *
 * A refused track silently falls back to the loudspeaker: the routes checked by [start] tell.
 */
@SuppressLint("NewApi", "MissingPermission", "BlockedPrivateApi", "DiscouragedPrivateApi", "SoonBlockedPrivateApi")
internal class CallBridge(private val ctx: Context, /** A recording of the same call that is under way, for what it hears of the other person. */ private val recording: () -> AudioRecorderJob? = { null }) {
    private val audio: AudioManager? by lazy {
        // Bound to the shell's identity: Android writes down who asked for the mode.
        runCatching { AudioManager::class.java.getConstructor(Context::class.java).newInstance(ctx) }.getOrNull() ?: ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    @Volatile private var running = false
    private val queue = ArrayBlockingQueue<ByteArray>(1_500) // 30 s of 20 ms frames
    private var pipes: List<ParcelFileDescriptor> = emptyList()

    private val modeLock = Any()
    @Volatile private var redirected = false
    private var turnedDown = false
    private var earpiece = false
    @Volatile private var micOff = false
    @Volatile private var muted = false
    private var locks = 0
    private var modeLost = 0

    // Counted for the test page: they tell a silent phone from a silent caller.
    @Volatile private var inFrames = 0L
    @Volatile private var outFrames = 0L
    @Volatile private var inPeak = 0
    @Volatile private var outPeak = 0

    @Volatile private var lentFrames = 0L
    @Volatile private var lentPeak = 0

    private var opened: String? = null
    private var note: String? = null

    val info: String?
        get() = listOfNotNull(opened, note, if (inFrames + outFrames > 0) "in=$inFrames/$inPeak out=$outFrames/$outPeak lost=$modeLost locks=$locks" else null, if (lentFrames > 0) "lent=$lentFrames/$lentPeak" else null).joinToString(" ").ifBlank { null }

    fun probe(): Int {
        opened = null; note = null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) { note = "Android < 13"; return 0 }
        val said = runCatching { AudioManager::class.java.getMethod("isPstnCallAudioInterceptable").invoke(audio) as Boolean }.onFailure { note = "probe: " + cause(it) }.getOrNull()
        // The two devices the answer is made of, in case only one is missing.
        note = listOfNotNull(note, "interceptable=$said", "tx=${sink() != null}", "rx=${source() != null}").joinToString(" ")
        return if (said == true) 1 else 0
    }

    private fun sink(): AudioDeviceInfo? = runCatching { audio?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.firstOrNull { it.type == AudioDeviceInfo.TYPE_TELEPHONY } }.getOrNull()
    private fun source(): AudioDeviceInfo? = runCatching { audio?.getDevices(AudioManager.GET_DEVICES_INPUTS)?.firstOrNull { it.type == AudioDeviceInfo.TYPE_TELEPHONY } }.getOrNull()

    @Synchronized
    fun start(rate: Int, way: Int, heard: ParcelFileDescriptor, spoken: ParcelFileDescriptor): Int {
        stop()
        opened = null; note = null
        inFrames = 0; outFrames = 0; inPeak = 0; outPeak = 0; modeLost = 0; locks = 0; lentFrames = 0; lentPeak = 0
        pipes = listOf(heard, spoken)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) { note = "Android < 13"; closePipes(); return 0 }
        val before = audio?.mode
        running = true
        earpiece = way >= 10_000
        if (way % 10_000 >= 1000) reroute()
        val quiet = if (way % 10 < 2) redirect() else turnDown()
        micOff = way % 100 >= 10
        muted = way % 1000 >= 100
        lockMic()
        // The driver needs a moment to take the earpiece and the microphone off the line.
        if (redirected) Thread.sleep(60)

        val r = firstOf(rate) { buildRecord(it) }?.takeIf { it.state == AudioRecord.STATE_INITIALIZED }
        if (r == null) { opened = "way=$way mode=$before>${audio?.mode} record=none"; stop(); return 0 }
        record = r
        r.startRecording()

        var t: AudioTrack? = null
        var outOk = false
        val tried = StringBuilder()
        for (hz in rates(rate)) {
            val x = onMain { buildTrack(hz, way % 10 % 2 == 1) } ?: continue
            if (x.state != AudioTrack.STATE_INITIALIZED) { x.release(); continue }
            x.play()
            // The route is only known once sound flows.
            val silence = ByteArray(hz / 50 * 2)
            var ms = 0
            while (ms < 400) {
                x.write(silence, 0, silence.size, AudioTrack.WRITE_NON_BLOCKING)
                if (x.routedDevice?.type == AudioDeviceInfo.TYPE_TELEPHONY) { outOk = true; break }
                Thread.sleep(20); ms += 20
            }
            tried.append(" out@").append(hz).append('=').append(x.routedDevice?.type)
            // Without a named route the first one that plays is kept: some phones never say.
            if (outOk || x.routedDevice == null) { t = x; break }
            runCatching { x.pause(); x.release() }
        }
        if (t == null) { opened = "way=$way mode=$before>${audio?.mode} rec@${r.sampleRate}$tried ${note.orEmpty()}"; stop(); return 1 }
        track = t
        queue.clear()
        thread("bridge-in") { hear(r, heard, rate) }
        thread("bridge-pipe") { collect(spoken, rate / 50 * 2) }
        thread("bridge-out") { speak(t, rate) }
        if (redirected) thread("bridge-mode") { keepMode() }
        if (micOff || muted) thread("bridge-mic") { keepMic() }
        thread("bridge-call") { watchCall() }
        var inOk = false
        for (i in 0 until 10) { inOk = r.routedDevice?.type == AudioDeviceInfo.TYPE_TELEPHONY; if (inOk) break; Thread.sleep(20) }
        opened = "way=$way mode=$before>${audio?.mode} in@${r.sampleRate}=${r.routedDevice?.type}$tried quiet=$quiet"
        Log.i(TAG, "bridge $opened")
        return (if (r.recordingState == AudioRecord.RECORDSTATE_RECORDING) 1 else 0) or (if (t.playState == AudioTrack.PLAYSTATE_PLAYING) 2 else 0) or
            (if (inOk) 4 else 0) or (if (outOk) 8 else 0) or (if (redirected) 16 else 0) or (if (quiet) 32 else 0)
    }

    // --- Nothing in the earpiece

    /** Takes the earpiece and the microphone off the line. Withdrawn by Android itself if this process dies. */
    private fun redirect(): Boolean {
        val a = audio ?: return false
        val done = synchronized(modeLock) {
            runCatching { a.mode = MODE_CALL_REDIRECT }.onFailure { note = "mode: " + cause(it) }
            // AudioService changes mode on its own thread.
            var i = 0
            while (!isRedirected(a) && i++ < 20) Thread.sleep(15)
            redirected = isRedirected(a)
            // Refused: leave nothing pending behind.
            if (!redirected) runCatching { a.mode = AudioManager.MODE_NORMAL }
            redirected
        }
        return done || turnDown()
    }

    /** Asked twice: AudioManager hides the newer modes from some callers. */
    private fun isRedirected(a: AudioManager): Boolean = a.mode == MODE_CALL_REDIRECT ||
        runCatching { Class.forName("android.media.AudioSystem").getMethod("getPhoneState").invoke(null) as Int }.getOrNull() == MODE_CALL_REDIRECT

    /** Telecom sets its own mode again when the route changes: ours has to stay the last one. */
    private fun keepMode() {
        while (running) {
            synchronized(modeLock) {
                val a = audio
                if (a != null && running && redirected && !isRedirected(a)) { modeLost++; runCatching { a.mode = MODE_CALL_REDIRECT }; lockMic() }
            }
            Thread.sleep(200)
        }
    }

    private var rerouted = false

    /** Android chooses the microphone of a call like any other: by what the capture is for. */
    private fun reroute() {
        val a = audio ?: return
        val found = runCatching { a.getDevices(AudioManager.GET_DEVICES_INPUTS).toList() }.getOrDefault(emptyList())
        // In the order of how surely they are silent.
        val d = listOf(AudioDeviceInfo.TYPE_FM_TUNER, AudioDeviceInfo.TYPE_REMOTE_SUBMIX, AudioDeviceInfo.TYPE_TV_TUNER, AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_BUS, 28 /* echo reference */).firstNotNullOfOrNull { t -> found.firstOrNull { it.type == t } }
        note = listOfNotNull(note, "inputs=" + found.joinToString(",") { it.type.toString() }, "tx=${d?.type}").joinToString(" ")
        if (d == null) return
        runCatching {
            val k = Class.forName("android.media.AudioDeviceAttributes")
            val x = k.getConstructor(AudioDeviceInfo::class.java).newInstance(d)
            val done = AudioManager::class.java.getMethod("setPreferredDeviceForCapturePreset", Int::class.javaPrimitiveType, k).invoke(a, MediaRecorder.AudioSource.VOICE_COMMUNICATION, x)
            rerouted = true
            note += " rerouted=$done"
            Thread.sleep(120)
        }.onFailure { note += " reroute: " + cause(it) }
    }

    /** No call any more and nobody said stop: the microphone of the phone would stay shut for every app. */
    private fun watchCall() {
        // Like [audio], bound to the shell's identity: Telecom checks that the name and the caller go together.
        val t = runCatching { android.telecom.TelecomManager::class.java.getDeclaredConstructor(Context::class.java).apply { isAccessible = true }.newInstance(ctx) }.getOrNull()
            ?: ctx.getSystemService(Context.TELECOM_SERVICE) as? android.telecom.TelecomManager ?: return
        var none = 0
        while (running) {
            Thread.sleep(500)
            val on = runCatching { t.isInCall }.getOrElse { note = "call: " + cause(it); return }
            none = if (on) 0 else none + 1
            if (none >= 4 && running) { Thread({ stop() }, "bridge-end").start(); return }
        }
    }

    private fun lockMic() {
        val a = audio ?: return
        if (micOff) runCatching { a.setParameters("device_mute=true;direction=tx") }
        // Telecom believes it is muted already and would not ask the driver again.
        if (muted) runCatching { a.isMicrophoneMute = true }.onFailure { note = "mute: " + cause(it) }
    }

    /** Often at first, while the call settles, then once a second. */
    private fun keepMic() {
        while (running) {
            Thread.sleep(if (locks < 12) 250 else 1_000)
            synchronized(modeLock) { if (running) { lockMic(); locks++ } }
        }
    }

    /** Second best: the call's own volume at zero, and the driver's switch where it exists. */
    private fun turnDown(): Boolean {
        if (earpiece) return false
        val a = audio ?: return false
        turnedDown = true
        runCatching { a.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL, AudioManager.ADJUST_MUTE, 0) }.onFailure { note = "volume: " + cause(it) }
        runCatching { a.setParameters("device_mute=true;direction=rx") }
        return runCatching { a.isStreamMute(AudioManager.STREAM_VOICE_CALL) }.getOrDefault(false)
    }

    private var silenced = false
    private var led = false
    private val ringer = RingOver({ audio }, ::raise)

    /** What [silence] could do, for the logs. */
    @Volatile private var room = ""

    /**
     * The call's own volume at zero, which an app may not ask for. While a call lasts Android keeps every other sound
     * under its volume: only then does a telephone that has to ring over it ring as loud as usual.
     */
    fun silence(on: Boolean): Unit = synchronized(modeLock) {
        if (on == silenced || on && !running) return@synchronized
        silenced = on
        val a = audio ?: return@synchronized
        // The ways without the redirection have done it already, for as long as they last.
        if (!turnedDown) runCatching { a.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL, if (on) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, 0) }.onFailure { note = "silence: " + cause(it) }
        if (!on) unlead()
        if (on) room = "call silent=${runCatching { a.isStreamMute(AudioManager.STREAM_VOICE_CALL) }.getOrNull()} redirected=$redirected mode=${a.mode}"
    }

    /**
     * The call goes to the loudspeaker too, without a sound: some drivers know one way out at a time, and send the
     * ringtone to the ear. Only the owner of the mode may move a call: otherwise that is up to the app, through Telecom.
     */
    private fun lead(): Unit = synchronized(modeLock) {
        val a = audio ?: return@synchronized
        if (!running || !redirected || led || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@synchronized
        led = runCatching { a.setCommunicationDevice(a.availableCommunicationDevices.first { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }) }.getOrDefault(false)
        room += " led=$led"
    }

    private fun unlead() { if (led) { led = false; if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) runCatching { audio?.clearCommunicationDevice() } } }

    /** Muted, the call held the ringtone down all the same: at its loudest it cannot, and with the line off the earpiece nobody hears it. */
    private fun raise(a: AudioManager): Unit = synchronized(modeLock) {
        if (!running || !redirected || turnedDown) return@synchronized
        runCatching { a.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL, AudioManager.ADJUST_UNMUTE, 0); a.setStreamVolume(AudioManager.STREAM_VOICE_CALL, a.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL), 0) }.onFailure { note = "raise: " + cause(it) }
    }

    /** Only while a line is open here: it falls silent with it, whatever becomes of the app. */
    fun ring(sound: ParcelFileDescriptor, rate: Int, volume: Float): Boolean = if (running) { lead(); ringer.start(sound, rate, volume) } else { runCatching { sound.close() }; false }
    fun ringHeard(session: Int): String = ringer.heard(session)
    fun ringVolume(v: Float) = ringer.volume(v)
    fun ringStop() = ringer.stop()
    val ringInfo: String get() = listOf(ringer.info, room).filter { !it.isNullOrBlank() }.joinToString(", ")

    private fun restore() = synchronized(modeLock) {
        unlead()
        if (silenced) { silenced = false; runCatching { audio?.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL, AudioManager.ADJUST_UNMUTE, 0) } }
        if (rerouted) { rerouted = false; runCatching { AudioManager::class.java.getMethod("clearPreferredDevicesForCapturePreset", Int::class.javaPrimitiveType).invoke(audio, MediaRecorder.AudioSource.VOICE_COMMUNICATION) } }
        if (muted) { muted = false; runCatching { audio?.isMicrophoneMute = false } }
        if (micOff) { micOff = false; runCatching { audio?.setParameters("device_mute=false;direction=tx") } }
        if (redirected) { redirected = false; runCatching { audio?.mode = AudioManager.MODE_NORMAL } }
        if (turnedDown) {
            turnedDown = false
            runCatching { audio?.adjustStreamVolume(AudioManager.STREAM_VOICE_CALL, AudioManager.ADJUST_UNMUTE, 0) }
            runCatching { audio?.setParameters("device_mute=false;direction=rx") }
        }
    }

    // --- Tracks

    private fun rates(wanted: Int) = listOf(wanted, 48_000, 8_000, 16_000).distinct()

    private fun <T : Any> firstOf(rate: Int, build: (Int) -> T): T? {
        // Same reason as AudioRecorderJob: permission checks only pass on the main looper.
        for (hz in rates(rate)) onMain { build(hz) }?.let { return it }
        return null
    }

    private fun format(rate: Int, mask: Int) = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(mask).build()

    private fun buildRecord(rate: Int, source: Int = MediaRecorder.AudioSource.VOICE_DOWNLINK): AudioRecord {
        val a = AudioAttributes.Builder()
        AudioAttributes.Builder::class.java.getMethod("setInternalCapturePreset", Int::class.javaPrimitiveType).invoke(a, source)
        val b = AudioRecord.Builder().setContext(ctx).setAudioFormat(format(rate, AudioFormat.CHANNEL_IN_MONO)).setBufferSizeInBytes(maxOf(rate / 5 * 2, AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)))
        AudioRecord.Builder::class.java.getMethod("setAudioAttributes", AudioAttributes::class.java).invoke(b, a.build())
        AudioRecord.Builder::class.java.getMethod("setCallRedirectionMode", Int::class.javaPrimitiveType).invoke(b, REDIRECT_PSTN)
        val r = b.build()
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); error("record $rate not initialised") }
        return r
    }

    private fun buildTrack(rate: Int, named: Boolean): AudioTrack {
        val a = AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        when {
            !named -> AudioAttributes.Builder::class.java.getMethod("setSystemUsage", Int::class.javaPrimitiveType).invoke(a, USAGE_CALL_ASSISTANT)
            // The call's own volume is at its lowest: this one is separate, and Android lets it into a call.
            else -> a.setUsage(AudioAttributes.USAGE_MEDIA)
        }
        val b = AudioTrack.Builder().setAudioAttributes(a.build()).setAudioFormat(format(rate, AudioFormat.CHANNEL_OUT_MONO))
            .setBufferSizeInBytes(maxOf(rate / 8 * 2, AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) runCatching { b.setContext(ctx) }
        if (!named) AudioTrack.Builder::class.java.getMethod("setCallRedirectionMode", Int::class.javaPrimitiveType).invoke(b, REDIRECT_PSTN)
        val t = b.build()
        if (named) t.preferredDevice = sink() ?: run { t.release(); error("no telephony output") }
        return t
    }

    // --- Sound

    private fun hear(r: AudioRecord, fd: ParcelFileDescriptor, rate: Int) {
        val from = r.sampleRate
        val buf = ByteArray(from / 50 * 2)
        var gone = false
        // Of two who listen to the same call, some phones give one of them nothing but zeros. A recording that was there first hears
        // the other person all the same: then it lends what it hears.
        val lent = ArrayBlockingQueue<ByteArray>(6)
        var lender: AudioRecorderJob? = null
        var zeros = 0
        try {
            FileOutputStream(fd.fileDescriptor).use { out ->
                while (running) {
                    val n = r.read(buf, 0, buf.size, AudioRecord.READ_BLOCKING)
                    if (n <= 0) break
                    inFrames++
                    val top = peak(buf, n)
                    if (inFrames < 3_000) inPeak = maxOf(inPeak, top)
                    zeros = if (top == 0) zeros + 1 else 0
                    if (zeros >= 10) {
                        val now = recording()
                        if (now !== lender) {
                            lender?.also = null; lender = now; lent.clear()
                            // The oldest goes first: it is the call that counts, as it is now.
                            now?.also = { b, k -> val c = if (now.sampleRate == rate) b.copyOf(k) else convert(b, k, now.sampleRate, rate); while (!lent.offer(c)) lent.poll() }
                        }
                        val c = lent.poll()
                        if (c != null) { lentFrames++; if (lentFrames < 3_000) lentPeak = maxOf(lentPeak, peak(c, c.size)); out.write(c); continue }
                    }
                    val b = if (from == rate) buf else convert(buf, n, from, rate)
                    out.write(b, 0, if (from == rate) n else b.size)
                }
            }
        } catch (_: java.io.IOException) { gone = running } finally { lender?.also = null }
        runCatching { fd.close() }
        // The app is gone: the line goes back to the earpiece and the microphone.
        if (gone) Thread({ stop() }, "bridge-end").start()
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
    private fun speak(t: AudioTrack, rate: Int) {
        val to = t.sampleRate
        val silence = ByteArray(to / 50 * 2)
        runCatching {
            while (running) {
                val said = queue.poll()
                val b = if (said == null) silence else { outFrames++; if (outFrames < 3_000) outPeak = maxOf(outPeak, peak(said, said.size)); if (to == rate) said else convert(said, said.size, rate, to) }
                if (t.write(b, 0, b.size, AudioTrack.WRITE_BLOCKING) < 0) break
            }
        }
    }

    private fun peak(b: ByteArray, n: Int): Int { var p = 0; var i = 0; while (i + 1 < n) { p = maxOf(p, abs(sample(b, i))); i += 2 }; return p }
    private fun sample(b: ByteArray, i: Int): Int = (b[i + 1].toInt() shl 8) or (b[i].toInt() and 0xFF)

    /** Linear interpolation: plenty for a telephone line. */
    private fun convert(b: ByteArray, n: Int, from: Int, to: Int): ByteArray {
        val count = n / 2
        val out = ByteArray((count.toLong() * to / from).toInt() * 2)
        for (k in 0 until out.size / 2) {
            val x = k.toLong() * from
            val i = (x / to).toInt().coerceAtMost(count - 1)
            val a = sample(b, i * 2)
            val z = sample(b, minOf(i + 1, count - 1) * 2)
            val v = a + ((z - a) * (x % to) / to).toInt()
            out[k * 2] = v.toByte(); out[k * 2 + 1] = (v shr 8).toByte()
        }
        return out
    }

    /** What leaves the phone, for a second: after somebody said they hear nothing, it tells whether the voice got as far as the modem. */
    fun uplink(): Int {
        if (!running) return -1
        val r = firstOf(16_000) { buildRecord(it, MediaRecorder.AudioSource.VOICE_UPLINK) } ?: return -1
        return try {
            r.startRecording()
            val buf = ByteArray(r.sampleRate / 50 * 2)
            var top = 0
            repeat(60) { val n = r.read(buf, 0, buf.size, AudioRecord.READ_BLOCKING); if (n > 0) top = maxOf(top, peak(buf, n)) }
            top
        } catch (_: Throwable) { -1 } finally { runCatching { r.stop() }; r.release() }
    }

    fun flush() {
        queue.clear()
        runCatching { track?.let { it.pause(); it.flush(); it.play() } }
    }

    @Synchronized
    fun stop() {
        if (!running && record == null && track == null && !redirected && !turnedDown && !micOff && !muted && !silenced) return
        running = false
        ringer.stop()
        queue.clear()
        runCatching { record?.stop() }
        runCatching { track?.pause() }
        closePipes()
        Thread.sleep(40)
        runCatching { record?.release() }
        runCatching { track?.release() }
        record = null
        track = null
        restore()
    }

    private fun closePipes() { pipes.forEach { runCatching { it.close() } }; pipes = emptyList() }

    /** One that stumbles ends alone: the others still hold the line. */
    private fun thread(name: String, block: () -> Unit) = Thread({ runCatching(block).onFailure { note = "$name: " + cause(it); Log.w(TAG, name, it) } }, name).apply { isDaemon = true; priority = Thread.MAX_PRIORITY - 1; start() }

    private fun <T> onMain(block: () -> T): T? {
        val out = AtomicReference<T?>(null)
        val done = CountDownLatch(1)
        val work = Runnable { runCatching { out.set(block()) }.onFailure { note = cause(it); Log.w(TAG, "bridge", it) }; done.countDown() }
        if (Looper.getMainLooper().thread === Thread.currentThread()) work.run() else Handler(Looper.getMainLooper()).post(work)
        done.await(2, TimeUnit.SECONDS)
        return out.get()
    }

    private fun cause(t: Throwable): String = (t.cause ?: t).let { it.javaClass.simpleName + ": " + it.message }

    private companion object {
        const val TAG = "Callrec"
        const val REDIRECT_PSTN = 1        // AudioManager.CALL_REDIRECT_PSTN
        const val USAGE_CALL_ASSISTANT = 17 // AudioAttributes.USAGE_CALL_ASSISTANT
        const val MODE_CALL_REDIRECT = 5   // AudioManager.MODE_CALL_REDIRECT
    }
}
