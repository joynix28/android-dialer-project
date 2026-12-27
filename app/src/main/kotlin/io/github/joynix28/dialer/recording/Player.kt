// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.recording

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import io.github.joynix28.dialer.data.Recording
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUi(
    val id: Long = -1,
    val playing: Boolean = false,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val speed: Float = 1f,
    val error: Boolean = false,
)

/** Plays one recording at a time. Main thread only; create it in a composable and call [release]. */
class Player(ctx: Context, private val scope: CoroutineScope) {
    private val app = ctx.applicationContext
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attrs)
        .setOnAudioFocusChangeListener { if (it <= AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) pause() }
        .build()
    private var mp: MediaPlayer? = null
    private var ticker: Job? = null
    private val _ui = MutableStateFlow(PlayerUi())
    val ui: StateFlow<PlayerUi> = _ui

    fun toggle(r: Recording) {
        val m = mp
        when {
            m == null || _ui.value.id != r.id -> open(r)
            m.isPlaying -> pause()
            else -> play()
        }
    }

    private fun open(r: Recording) {
        close()
        val m = MediaPlayer()
        try {
            m.setAudioAttributes(attrs)
            if (r.path.startsWith("content:")) m.setDataSource(app, android.net.Uri.parse(r.path)) else m.setDataSource(r.path)
            m.setOnCompletionListener {
                ticker?.cancel()
                audio?.abandonAudioFocusRequest(focus)
                _ui.value = _ui.value.copy(playing = false, positionMs = 0)
            }
            m.prepare()
        } catch (_: Exception) {
            m.release()
            _ui.value = PlayerUi(id = r.id, error = true)
            return
        }
        mp = m
        _ui.value = PlayerUi(id = r.id, durationMs = m.duration.coerceAtLeast(0), speed = _ui.value.speed)
        play()
    }

    private fun play() {
        val m = mp ?: return
        if (audio?.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_FAILED) return
        m.start()
        applySpeed(m, _ui.value.speed)
        _ui.value = _ui.value.copy(playing = true)
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val p = mp ?: break
                _ui.value = _ui.value.copy(positionMs = p.currentPosition)
                delay(200)
            }
        }
    }

    fun pause() {
        ticker?.cancel()
        runCatching { mp?.takeIf { it.isPlaying }?.pause() }
        audio?.abandonAudioFocusRequest(focus)
        _ui.value = _ui.value.copy(playing = false)
    }

    fun seek(ms: Int) {
        mp?.seekTo(ms.toLong(), MediaPlayer.SEEK_CLOSEST)
        _ui.value = _ui.value.copy(positionMs = ms)
    }

    fun cycleSpeed() {
        val next = when (_ui.value.speed) { 1f -> 1.5f; 1.5f -> 2f; else -> 1f }
        _ui.value = _ui.value.copy(speed = next)
        mp?.takeIf { it.isPlaying }?.let { applySpeed(it, next) }
    }

    private fun applySpeed(m: MediaPlayer, s: Float) {
        runCatching { m.playbackParams = m.playbackParams.setSpeed(s) }
    }

    private fun close() {
        ticker?.cancel()
        mp?.release()
        mp = null
    }

    fun release() {
        close()
        audio?.abandonAudioFocusRequest(focus)
        _ui.value = PlayerUi()
    }
}
