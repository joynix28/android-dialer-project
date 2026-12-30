// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.desk

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import dev.lyo.callrec.codec.AacEncoder
import dev.lyo.callrec.storage.RecordingStorage
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.assistant.Pcm
import io.github.joynix28.dialer.core.Locales
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.Settings
import io.github.joynix28.dialer.data.CallGroup
import io.github.joynix28.dialer.data.Copies
import io.github.joynix28.dialer.data.Recording
import io.github.joynix28.dialer.system.Notices
import io.github.joynix28.dialer.widget.Widgets
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What callers left with the switchboard. They live among the recordings, under a method of their own. */
class DeskMessages(private val ctx: Context, private val scope: CoroutineScope, private val settings: Settings) {
    /** The newest first. */
    val all: Flow<List<Recording>> get() = Graph.db.recordings.combine(settings.deskNew.flow) { l, _ -> l.filter { it.method == METHOD } }
    fun now(): List<Recording> = Graph.db.recordingsNow().filter { it.method == METHOD }

    fun unheard(callId: String): Boolean = callId in settings.deskNew.value

    /** Listened to, or gone. */
    fun heard(callId: String) {
        if (!unheard(callId)) return
        settings.deskNew.value = settings.deskNew.value - callId
        Widgets.refresh(ctx)
    }

    /** After every call the user did not come to: the message is kept, the call counts as missed, and the user is told. */
    internal fun wrapUp(number: String, name: String?, startedAt: Long, message: DeskTalk.Message?) {
        scope.launch(Dispatchers.IO) {
            val r = message?.let { runCatching { save(it.sound(), number, name, startedAt) }.onFailure { e -> Logbook.bad("desk", "the message could not be saved", e) }.getOrNull() }
            // First the message: the call list takes Android a moment.
            if (r != null) Notices.message(ctx, r)
            val found = Graph.callLogs.turnMissed(number, startedAt)
            if (!found) Logbook.bad("desk", "not found in the call log")
            if (r == null) { val l = Graph.callLogs.missed(); Notices.missed(ctx, l, l.size.coerceAtLeast(1), number.ifBlank { null }) }
            Widgets.refresh(ctx)
            if (r != null && settings.deskWrite.value && Graph.summaries.agreed() && Graph.summaries.ready()) Graph.summaries.request(r)
        }
    }

    private suspend fun save(sound: ShortArray, number: String, name: String?, startedAt: Long): Recording = withContext(Dispatchers.IO) {
        val callId = "m" + java.lang.Long.toString(startedAt, 36)
        val f = RecordingStorage(ctx).create(callId, "message", "m4a")
        val b = Pcm.bytes(sound)
        AacEncoder(f).use { e ->
            e.open(DeskTalk.RATE, 1)
            var i = 0
            while (i < b.size) { val n = minOf(8_192, b.size - i); e.writePcm(b, i, n); i += n }
        }
        val size = File(f.path).length()
        if (size < 200) error("an empty file")
        val r = Recording(0, callId, number, name, startedAt, sound.size * 1000L / DeskTalk.RATE, true, f.path, null, METHOD, false)
        Graph.db.saveRecording(r)
        Copies.soon(ctx)
        settings.deskNew.value = (settings.deskNew.value + callId).takeLast(200)
        Logbook.add("desk", "message kept: ${r.durationMs / 1000} s, ${size / 1024} kB")
        Graph.db.recordingsNow().firstOrNull { it.callId == callId } ?: r
    }

    companion object {
        const val METHOD = "DESK"

        fun byCaller(all: List<Recording>, iso: String): Map<String, List<Recording>> = all.groupBy { if (it.number.isBlank()) "" else PhoneNumbers.key(it.number, iso) }

        /** The newest message left during one of these calls. Android dates a call from its first ring, the message begins with the welcome. */
        fun leftIn(g: CallGroup, all: Map<String, List<Recording>>, iso: String): Recording? {
            val his = all[if (g.first.hidden) "" else PhoneNumbers.key(g.first.number, iso)] ?: return null
            return g.entries.firstNotNullOfOrNull { e -> his.firstOrNull { it.startedAt - e.dateMillis in -5_000L..40_000L } }
        }
    }
}

/** Plays a message from its notification, without opening anything. */
class MessagePlayer : Service() {
    private val scope = Graph.scope
    private var player: MediaPlayer? = null
    private var ticker: Job? = null
    private var now: Recording? = null
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs).setOnAudioFocusChangeListener { if (it < 0) pause() }.build()

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Locales.own(base))
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra(CALL)
        Logbook.add("desk", "message, from the notification: ${intent?.action}")
        val r = now
        if (r != null && r.callId == id && player != null) { show(r); if (intent.action == PAUSE) pause() else play(); return START_NOT_STICKY }
        // Android wants something to be seen within seconds of the touch: the notification first, the sound after it.
        if (id != null) front(Notices.messageWaiting(this), id)
        scope.launch(Dispatchers.IO) {
            val x = Graph.desk.messages.now().firstOrNull { it.callId == id }
            withContext(Dispatchers.Main) { if (x == null || intent?.action == PAUSE) end() else open(x) }
        }
        return START_NOT_STICKY
    }

    private fun front(n: android.app.Notification, id: String) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) startForeground(Notices.messageId(id), n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(Notices.messageId(id), n)
        }.onFailure { Logbook.bad("desk", "message player not in the foreground", it) }
    }

    private fun open(r: Recording) {
        release()
        now = r
        val p = MediaPlayer()
        val ok = runCatching {
            p.setAudioAttributes(attrs)
            if (r.path.startsWith("content:")) p.setDataSource(this, Uri.parse(r.path)) else p.setDataSource(r.path)
            p.setOnCompletionListener { end() }
            p.prepare()
        }.onFailure { Logbook.bad("desk", "message cannot be played", it) }.isSuccess
        if (!ok) { p.release(); end(); return }
        player = p
        Graph.desk.messages.heard(r.callId)
        play()
    }

    private fun play() {
        val p = player ?: return
        getSystemService(AudioManager::class.java)?.requestAudioFocus(focus)
        runCatching { p.start() }
        ticker?.cancel()
        ticker = scope.launch(Dispatchers.Main) { while (isActive && player === p && p.isPlaying) { now?.let(::show); delay(500) } }
        now?.let(::show)
    }

    private fun pause() {
        ticker?.cancel()
        runCatching { player?.pause() }
        getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(focus)
        now?.let(::show)
    }

    private fun show(r: Recording) { val p = player; front(Notices.messagePlaying(this, r, p?.isPlaying == true, p?.currentPosition ?: 0, p?.duration ?: r.durationMs.toInt()), r.callId) }

    /** The notification stays, as one that was listened to. */
    private fun end() {
        val r = now
        release()
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (r != null) scope.launch(Dispatchers.IO) { Notices.message(applicationContext, r, again = true) }
        stopSelf()
    }

    private fun release() {
        ticker?.cancel()
        player?.release()
        player = null
        now = null
        getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(focus)
    }

    override fun onDestroy() { release(); super.onDestroy() }

    companion object {
        const val PLAY = "play"
        const val PAUSE = "pause"
        private const val CALL = "call"
        fun intent(ctx: Context, callId: String, what: String): Intent = Intent(ctx, MessagePlayer::class.java).setAction(what).putExtra(CALL, callId)
    }
}
