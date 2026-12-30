// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.trialcall

import android.app.Activity
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.widget.TextView
import kotlin.math.PI
import kotlin.math.sin

/** A call over the internet as every app makes one: the mode of the phone, and a voice played as such. The voice is a note at 440 Hz, easy to find again in the recording. */
class Main : Activity() {
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private var track: AudioTrack? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(TextView(this).apply { text = "In a call"; textSize = 30f; setPadding(80, 300, 80, 80) })
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        listen()
        // Somebody's words instead of the note, when the test has put them there.
        val words = java.io.File(getExternalFilesDir(null), "other.raw")
        if (words.exists()) { speak(words.readBytes()); return }
        val rate = 48_000
        // One second goes round without a seam.
        val note = ShortArray(rate) { (sin(2 * PI * 440 * it / rate) * 9_000).toInt().toShort() }
        track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(note.size * 2).build().also {
                it.write(note, 0, note.size); it.setLoopPoints(0, note.size, -1); it.play()
            }
    }

    @Volatile private var going = true

    private fun speak(b: ByteArray) {
        track = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(16_000).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(b.size).build().also { it.write(b, 0, b.size); it.play() }
    }

    /** What leaves this phone, as the app of the call gets it: kept in a file. */
    @android.annotation.SuppressLint("MissingPermission")
    private fun listen() {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        Thread {
            val r = android.media.AudioRecord(intent.getIntExtra("source", android.media.MediaRecorder.AudioSource.VOICE_COMMUNICATION), 16_000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, 32_000)
            r.startRecording(); val b = ByteArray(3_200)
            java.io.File(getExternalFilesDir(null), "mic.raw").outputStream().use { o -> while (going) { val n = r.read(b, 0, b.size); if (n > 0) o.write(b, 0, n) else break } }
            r.release()
        }.start()
    }

    override fun onDestroy() {
        going = false
        track?.release()
        audio.mode = AudioManager.MODE_NORMAL
        super.onDestroy()
    }
}
