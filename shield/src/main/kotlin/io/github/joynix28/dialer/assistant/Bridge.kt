// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import dev.lyo.callrec.aidl.IRecorderService
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.telecom.RouteKind
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.Executors

/** The app's end of the two pipes laid by the privileged service, see CallBridge in the userservice module. */
internal class Bridge(private val ctx: Context, private val service: IRecorderService) {
    private var ears: ParcelFileDescriptor? = null
    private var mouth: ParcelFileDescriptor? = null
    private var out: FileOutputStream? = null
    private val writer = Executors.newSingleThreadExecutor()
    /** On an emulator a test reads what went to the modem, see tools/device/deep.py. */
    private val trace = if (android.os.Build.HARDWARE == "ranchu") java.io.File(ctx.filesDir, "said.pcm").takeIf { it.exists() } else null

    /** When the last word said so far will have been heard, on the elapsed-time clock. */
    @Volatile var until = 0L
        private set
    /** The driver was asked to take the real microphone off the line with its own switch. */
    @Volatile var switched = false
        private set
    /** Earpiece and microphone are off the line: nothing to mute. */
    @Volatile var redirected = false
        private set

    /** Blocking. True only when the voice really goes to the modem: elsewhere it would come out of the loudspeaker. */
    fun open(way: Int): Boolean {
        val heard = ParcelFileDescriptor.createPipe()
        val spoken = ParcelFileDescriptor.createPipe()
        ears = heard[0]
        mouth = spoken[1]
        out = FileOutputStream(spoken[1].fileDescriptor)
        val t0 = SystemClock.elapsedRealtime()
        val r = runCatching { service.startBridge(RATE, way, heard[1], spoken[0]) }.onFailure { Journal.add("assistant", "way $way: ${it.javaClass.simpleName} ${it.message}") }.getOrDefault(0)
        heard[1].close()
        spoken[0].close()
        redirected = r and 16 != 0
        switched = way % 100 >= 10
        // Bits: 1 hearing, 2 speaking, 8 speaking confirmed on the modem. Some phones do not name the route at all.
        val ok = r and 3 == 3 && (r and 8 != 0 || info().contains("=null"))
        Journal.add("assistant", "way $way ${if (ok) "open" else "refused"} in ${SystemClock.elapsedRealtime() - t0} ms, $r, ${info()}")
        if (ok) now = this else close()
        return ok
    }

    /** Loudest sound leaving the phone within a second, -1 unknown. Blocking. */
    fun uplink(): Int = runCatching { service.bridgeUplink() }.getOrDefault(-1)
    fun info(): String = runCatching { service.bridgeInfo() }.getOrNull().orEmpty()

    /** Blocking until the line closes. */
    fun listen(onFrame: (ShortArray) -> Unit) {
        val fd = ears ?: return
        val b = ByteArray(FRAME * 2)
        runCatching {
            FileInputStream(fd.fileDescriptor).use { i ->
                while (true) {
                    var got = 0
                    while (got < b.size) { val n = i.read(b, got, b.size - got); if (n < 0) break; got += n }
                    if (got < b.size) break
                    val f = Pcm.shorts(b)
                    onFrame(f)
                    relay(f)
                }
            }
        }
        synchronized(this) { shut() }
    }

    fun say(pcm: ShortArray) {
        if (pcm.isEmpty()) return
        val now = SystemClock.elapsedRealtime()
        until = maxOf(until, now) + pcm.size * 1000L / RATE
        // Whole frames only: the other side reads them so.
        val whole = if (pcm.size % FRAME == 0) pcm else pcm.copyOf((pcm.size / FRAME + 1) * FRAME)
        synchronized(mine) { for (i in 0 until whole.size / FRAME) mine.addLast(whole.copyOfRange(i * FRAME, (i + 1) * FRAME)) }
        val b = Pcm.bytes(whole)
        runCatching { writer.execute { runCatching { out?.write(b); trace?.appendBytes(b) } } }
    }

    /** The call's own volume at zero, while the phone rings over it. Blocking. */
    fun silence(on: Boolean) { runCatching { service.silenceCall(on) }.onFailure { Logbook.bad("sound", "silence of the call", it) } }

    /**
     * The phone rings over this line, played by the part that holds it. Blocking.
     * @param sound bare samples, one channel. @return false: the phone does not let it play.
     */
    fun ring(sound: java.io.File, rate: Int, volume: Float): Boolean = runCatching { ParcelFileDescriptor.open(sound, ParcelFileDescriptor.MODE_READ_ONLY).use { service.startRing(it, rate, volume) } }
        .onFailure { Logbook.bad("ring", "by the part that holds the line", it) }.getOrDefault(false)
    fun ringVolume(v: Float) { runCatching { service.setRing(v) } }
    fun ringStop() { runCatching { service.stopRing() } }
    fun ringInfo(): String = runCatching { service.ringInfo() }.getOrNull().orEmpty()
    /** What the phone makes of a ringtone the app plays itself, "weak" in it when it is held down. Blocking. */
    fun ringHeard(session: Int): String = runCatching { service.ringHeard(session) }.getOrNull().orEmpty()

    fun flush() { until = SystemClock.elapsedRealtime(); synchronized(mine) { mine.clear() }; runCatching { service.flushBridge() } }

    fun close() { runCatching { service.stopBridge() }; forget() }

    /** Lets go of its own pipes only: another bridge already took the line over. */
    fun forget() {
        if (now === this) now = null
        writer.shutdownNow()
        runCatching { out?.close() }
        runCatching { mouth?.close() }
        runCatching { ears?.close() }
        ears = null; mouth = null; out = null
    }

    // --- Listening in. The earpiece is off the line, so both voices are played here, and only when asked.

    /**
     * Moves what the owner of the phone hears, at once.
     * @param self some phones go on playing the other person by themselves, at the ear: nothing is added there. But the
     * loudspeaker stays out of their reach as long as the line is ours, and is played from here.
     * @param selfLoud this one reaches the loudspeaker too.
     */
    fun hearOn(kind: RouteKind?, self: Boolean, selfLoud: Boolean) {
        output = when (kind) { RouteKind.EARPIECE -> AudioDeviceInfo.TYPE_BUILTIN_EARPIECE; RouteKind.SPEAKER -> AudioDeviceInfo.TYPE_BUILTIN_SPEAKER; else -> null }
        aloud = if (redirected && kind == RouteKind.SPEAKER) !selfLoud else !self
        Logbook.add("sound", "own sound: ${if (aloud) "on $kind" else "none, the phone plays by itself"}")
    }

    /** The owner of the phone hears the conversation. */
    @Volatile var aloud = false
    /** Only the other person is played: nobody wants to hear themselves a moment late. */
    @Volatile var solo = false
    /** Where, an AudioDeviceInfo type; null: a headset if there is one, else the loudspeaker. */
    @Volatile var output: Int? = null
        set(v) { if (field != v) { field = v; moved = true } }
    @Volatile private var moved = false
    /** Of the loudspeaker played from here, whose volume the keys of the phone do not reach. */
    @Volatile var gain = 1f
        set(v) { field = v.coerceIn(0.1f, 1f); synchronized(this) { runCatching { speaker?.setVolume(field) } } }
    /** The loudspeaker is played from here right now. */
    val loud: Boolean get() = aloud && redirected && speaker != null && output != AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
    /** Changes what the owner of the phone is about to hear. */
    @Volatile var shape: ((ShortArray) -> Unit)? = null
    /** Everything that goes over the line, at its pace: the other person, and what is said to them. */
    @Volatile var tap: ((ShortArray, ShortArray?) -> Unit)? = null
    private val mine = ArrayDeque<ShortArray>()
    private var speaker: AudioTrack? = null

    /** Paced by the caller's voice, which arrives 50 times a second. */
    @Synchronized
    private fun relay(heard: ShortArray) {
        val also = tap
        val out = synchronized(mine) { if (solo && also == null) { mine.clear(); null } else mine.removeFirstOrNull() }
        also?.invoke(heard, out)
        val said = if (solo) null else out
        if (moved) { moved = false; shut() }
        if (!aloud) { shut(); return }
        // Refused a moment ago: not fifty times a second.
        if (speaker == null && SystemClock.elapsedRealtime() < again) return
        val t = speaker ?: track()?.also { speaker = it; played = 0 } ?: run { again = SystemClock.elapsedRealtime() + 1_000; return }
        val mix = if (said == null) heard else ShortArray(FRAME) { i -> (heard[i] + said[i]).coerceIn(-32768, 32767).toShort() }
        shape?.invoke(mix)
        val n = t.write(mix, 0, mix.size, AudioTrack.WRITE_NON_BLOCKING)
        // The output Android gave is only known once sound flows. A dead one is made again.
        if (++played == 25) Logbook.add("sound", "own sound: asked for ${output ?: "a headset or the loudspeaker"}, comes out of ${runCatching { t.routedDevice?.type }.getOrNull()}, volume ${(gain * 100).toInt()} %")
        if (n < 0) { Logbook.bad("sound", "own sound: refused, $n"); shut(); again = SystemClock.elapsedRealtime() + 300 }
    }

    private var played = 0
    private var again = 0L

    /** Silent within the same 20 ms: what was still in the buffer goes with it. */
    private fun shut() {
        val t = speaker ?: return
        speaker = null
        runCatching { t.pause(); t.flush() }
        runCatching { t.release() }
        Logbook.add("sound", "own sound: stopped after ${played / 50} s")
    }

    private fun track(): AudioTrack? = runCatching {
        val am = ctx.getSystemService(AudioManager::class.java)
        // Without the redirection the call's own volume was turned down: music has another one.
        val usage = if (redirected) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA
        AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(RATE / 5 * 2, AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT))).build().also { t ->
                val all = am?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
                val own = listOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET)
                // With a headset Android's own choice is the right one.
                val wanted = output?.let { w -> all.firstOrNull { it.type == w } }
                if (wanted != null) t.preferredDevice = wanted
                else if (all.none { it.type in own }) all.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.let { t.preferredDevice = it }
                t.setVolume(gain)
                t.play()
            }
    }.onFailure { Logbook.bad("sound", "own sound", it) }.getOrNull()

    companion object {
        const val RATE = 16_000
        const val FRAME = RATE / 50
        @Volatile private var now: Bridge? = null

        /** The volume keys, while the loudspeaker is played from here: Android would turn that of the earpiece. @return the new volume, null when they are Android's business. */
        fun key(up: Boolean): Int? {
            val b = now?.takeIf { it.loud } ?: return null
            if (up && b.gain >= 1f) return null
            b.gain += if (up) 0.12f else -0.12f
            return (b.gain * 100).toInt().also { Logbook.add("sound", "own sound: volume $it %") }
        }
    }
}
