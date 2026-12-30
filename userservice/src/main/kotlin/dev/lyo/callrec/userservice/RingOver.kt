// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.userservice

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.audiofx.LoudnessEnhancer
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.FileInputStream

/**
 * The ringtone of a telephone that has to ring while its line is open. Android was made for one or the other: during a
 * call it holds every other sound under the volume of the voice, sends it to the ear on some phones, and since version
 * 17 silences an app that is not on the screen. The app rings, and asks here whether it is [heard] as loud as the user
 * chose. If it is not, the ringtone is played from here, on the loudspeaker, and helped until it is.
 */
@SuppressLint("NewApi", "PrivateApi")
internal class RingOver(private val audio: () -> AudioManager?, private val room: (AudioManager) -> Unit) {
    private var player: AudioTrack? = null
    private var louder: LoudnessEnhancer? = null
    @Volatile private var turn = 0

    /** Where it comes out and how loud, for the logs. */
    @Volatile var info: String? = null
        private set

    /**
     * Blocking. Bare samples, not the ringtone itself: Android's own player looks for subtitles on the main thread, is
     * refused there to a process that is no app, and takes the whole process with it, and the line.
     * @param sound one channel, 16 bits, in a file: played again and again. @return false: it does not play, somebody else has to ring.
     */
    @Synchronized
    fun start(sound: ParcelFileDescriptor, rate: Int, volume: Float): Boolean {
        stop()
        val my = ++turn
        info = null
        var made: AudioTrack? = null
        val ok = runCatching {
            val room = maxOf(rate / 5 * 2, AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT))
            val t = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setBufferSizeInBytes(room).build()
            made = t
            check(t.state == AudioTrack.STATE_INITIALIZED)
            speaker()?.let { t.preferredDevice = it }
            t.setVolume(volume)
            t.play()
        }.onFailure { info = "ringtone: ${why(it)}" }.isSuccess
        val t = made
        if (!ok || t == null) { runCatching { t?.release() }; runCatching { sound.close() }; return false }
        player = t
        Thread({ feed(t, sound, my) }, "ring-feed").apply { isDaemon = true }.start()
        Thread({ runCatching { measure(t, my) } }, "ring-measure").apply { isDaemon = true }.start()
        return true
    }

    /** Round and round, until told to stop. */
    private fun feed(t: AudioTrack, sound: ParcelFileDescriptor, my: Int) = runCatching {
        sound.use { f ->
            val i = FileInputStream(f.fileDescriptor)
            val b = ByteArray(8_192)
            while (turn == my) {
                val n = i.read(b)
                if (n < 0) { i.channel.position(0); continue }
                if (t.write(b, 0, n / 2 * 2) < 0) break
            }
        }
    }

    fun volume(v: Float) { val p = synchronized(this) { player }; runCatching { p?.setVolume(v) } }

    @Synchronized
    fun stop() {
        turn++
        louder?.let { runCatching { it.release() } }
        louder = null
        val p = player ?: return
        player = null
        runCatching { p.pause(); p.flush() }
        runCatching { p.release() }
    }

    private fun speaker(): AudioDeviceInfo? = runCatching { audio()?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER } }.getOrNull()

    /** What the mixer really does with it: quieter than the volume of the ringtone asks for, it is helped. */
    private fun measure(p: AudioTrack, my: Int) {
        fun here() = synchronized(this) { turn == my && player === p }
        Thread.sleep(300)
        if (!here()) return
        val a = audio()
        val out = runCatching { p.routedDevice?.type }.getOrNull()
        val session = runCatching { p.audioSessionId }.getOrDefault(0)
        val asked = asked()
        var got = gain(session)
        val first = got
        fun short() = got.let { g -> g != null && asked != null && g < asked - WEAK }
        var help = ""
        if (short() && a != null && here()) { help += " room"; room(a); Thread.sleep(250); got = gain(session) }
        if (short() && here()) {
            // Louder in itself, since the volume above it is out of reach.
            val more = (asked!! - got!!).coerceAtMost(24f)
            synchronized(this) { if (turn == my) louder = runCatching { LoudnessEnhancer(session).apply { setTargetGain((more * 100).toInt()); enabled = true } }.onFailure { help += " ${why(it)}" }.getOrNull() }
            help += " +${more.toInt()}dB"
        }
        if (here()) info = "out=$out playing=${runCatching { p.playState == AudioTrack.PLAYSTATE_PLAYING }.getOrDefault(false)} asked=${asked?.toInt()}dB got=${first?.toInt()}dB${if (help.isEmpty()) "" else " then=${got?.toInt()}dB helped:$help"}"
        Log.i("Callrec", "ring $info")
    }

    /** On the curve of this phone, at the volume the user chose for its ringtone. */
    private fun asked(): Float? = runCatching { audio()!!.let { it.getStreamVolumeDb(AudioManager.STREAM_RING, it.getStreamVolume(AudioManager.STREAM_RING), AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) } }.getOrNull()?.takeIf { it.isFinite() }

    /** For a ringtone played by the app. */
    fun heard(session: Int): String {
        val asked = asked(); val got = gain(session)
        return "asked=${asked?.toInt()}dB got=${got?.toInt()}dB" + if (asked != null && got != null && got < asked - WEAK) " weak" else ""
    }

    /** The volume of this sound as mixed, in dB; null when the phone does not say. */
    private fun gain(session: Int): Float? = runCatching {
        val text = ProcessBuilder("dumpsys", "media.audio_flinger").redirectErrorStream(true).start().let { d -> d.inputStream.bufferedReader().use { it.readText() }.also { runCatching { d.destroy() } } }
        text.lineSequence().filter { l -> l.split(' ').any { it == session.toString() } }.firstNotNullOfOrNull { l -> Regex("""\s\d{4,6}\s+\d+\s+[0-9a-f]+\s+\d+\s+(-inf|-?\d+(?:\.\d+)?)\s""").find(l)?.groupValues?.get(1) }
            ?.let { if (it == "-inf") -96f else it.toFloat() }
    }.getOrNull()

    private fun why(t: Throwable) = (t.cause ?: t).let { it.javaClass.simpleName + " " + it.message }

    /** In dB. Less than this is not heard as a difference worth a change. */
    private companion object { const val WEAK = 6 }
}
