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
        // A stranger who asks the phone app for its link, and for what only its own family may ask.
        if (intent.hasExtra("ask")) {
            for (m in listOf("link", "voice")) {
                val said = runCatching { contentResolver.call(android.net.Uri.parse("content://io.github.joynix28.phone.link"), m, null, Bundle().apply { putLong("began", 1) }) }
                android.util.Log.i("TrialAsk", "$packageName $m: ${said.fold({ if (it == null) "refused" else "ANSWERED ${it.keySet()}" }, { "refused, ${it.javaClass.simpleName}" })}")
            }
            finish(); return
        }
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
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

    override fun onDestroy() {
        track?.release()
        audio.mode = AudioManager.MODE_NORMAL
        super.onDestroy()
    }
}
