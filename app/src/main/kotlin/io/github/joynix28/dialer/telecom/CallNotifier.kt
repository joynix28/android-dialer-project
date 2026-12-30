// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.telecom

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.graphics.drawable.IconCompat
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.recording.RecorderUi
import io.github.joynix28.dialer.spam.SpamAction
import io.github.joynix28.dialer.system.Avatars
import io.github.joynix28.dialer.system.Notices
import io.github.joynix28.dialer.ui.call.CallActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The one notification of the call in progress, attached to [InCall] as a foreground service. */
class CallNotifier(private val service: Service) {
    /** Incoming call without heads-up: the call screen is already in front, or the call is filtered. */
    var quiet = false

    private var calls = CallsUi()
    private var rec = RecorderUi()
    private var shown = false
    private var avatarKey = ""
    private var avatar: Bitmap? = null

    fun update(c: CallsUi, r: RecorderUi) {
        calls = c
        rec = r
        refresh()
    }

    fun refresh() {
        val call = calls.primary
        if (call == null || !call.phase.live) { clear(); return }
        loadAvatar(call)
        post(build(call), call)
    }

    fun clear() {
        if (!shown) return
        shown = false
        service.stopForeground(Service.STOP_FOREGROUND_REMOVE)
    }

    private fun loadAvatar(c: UiCall) {
        val key = c.id + "|" + c.name + "|" + c.caller?.photoUri
        if (key == avatarKey) return
        avatarKey = key
        avatar = null
        Graph.scope.launch(Dispatchers.IO) {
            val b = Avatars.bitmap(service, c.name ?: c.number, c.caller?.photoUri, Avatars.NOTIFICATION_PX)
            withContext(Dispatchers.Main) {
                if (key == avatarKey) { avatar = b; if (shown) calls.primary?.let { post(build(it), it) } }
            }
        }
    }

    private fun build(c: UiCall): Notification {
        val ringing = c.phase == CallPhase.RINGING
        val title = Labels.callTitle(service, c)
        val person = Person.Builder().setName(title).setImportant(true)
            .apply { avatar?.let { setIcon(IconCompat.createWithBitmap(it)) }; if (c.number.isNotBlank()) setUri("tel:${c.number}") }
            .build()
        val screen = PendingIntent.getActivity(
            service, 1, CallActivity.intent(service), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val hangUp = CallActionReceiver.intent(service, if (ringing) CallActionReceiver.DECLINE else CallActionReceiver.HANG_UP)
        val b = NotificationCompat.Builder(service, if (ringing && !quiet) Notices.CH_INCOMING else Notices.CH_ONGOING)
            .setSmallIcon(R.drawable.ic_call)
            .setContentTitle(title)
            .setContentText(statusText(c))
            .setContentIntent(screen)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(!ringing)
            .setColor(0xFF178A54.toInt())
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addPerson(person)

        // Opens the screen and answers there: the screen must exist before audio starts.
        val answer = PendingIntent.getActivity(
            service, 2, CallActivity.intent(service).setAction(CallActivity.ACTION_ANSWER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (c.phase == CallPhase.DESK) {
            // The switchboard is talking: one may come in, or end it.
            b.setPriority(NotificationCompat.PRIORITY_LOW)
            if (c.connectedAt > 0) b.setUsesChronometer(true).setWhen(c.connectedAt).setShowWhen(true)
            b.setStyle(NotificationCompat.CallStyle.forScreeningCall(person, hangUp, answer))
        } else if (ringing) {
            b.setPriority(NotificationCompat.PRIORITY_MAX)
            if ((c.verdict?.action ?: SpamAction.ALLOW) < SpamAction.SILENCE) b.setFullScreenIntent(screen, true)
            b.setStyle(NotificationCompat.CallStyle.forIncomingCall(person, hangUp, answer).setIsVideo(false))
        } else {
            b.setPriority(NotificationCompat.PRIORITY_LOW)
            if (c.connectedAt > 0 && c.phase == CallPhase.ACTIVE) b.setUsesChronometer(true).setWhen(c.connectedAt).setShowWhen(true)
            b.setStyle(NotificationCompat.CallStyle.forOngoingCall(person, hangUp))
            b.addAction(
                R.drawable.ic_mic_off,
                service.getString(if (calls.audio.muted) R.string.unmute else R.string.mute),
                CallActionReceiver.intent(service, CallActionReceiver.MUTE),
            )
            b.addAction(
                R.drawable.ic_volume_up,
                service.getString(if (calls.audio.speaker) R.string.earpiece else R.string.speaker),
                CallActionReceiver.intent(service, CallActionReceiver.SPEAKER),
            )
            // Android 16+: shown as a live chip in the status bar.
            b.setRequestPromotedOngoing(true)
        }
        return b.build()
    }

    private fun statusText(c: UiCall): String {
        val status = Labels.callStatus(service, c)
        return if (rec.phase == RecorderUi.Phase.RECORDING) status + " · " + service.getString(R.string.recording) else status
    }

    private fun post(n: Notification, c: UiCall) {
        // Android only opens the screen of a call for a notification that is new: one that was there, for the switchboard, is not.
        val id = if (c.greeted && c.phase == CallPhase.RINGING) Notices.ID_RINGING else Notices.ID_CALL
        // CallStyle is refused outside a foreground service, hence no plain notify() here.
        val ok = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                val mic = service.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (mic && rec.busy) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                service.startForeground(id, n, type)
            } else {
                service.startForeground(id, n)
            }
        }.recoverCatching {
            // Without it Android 17 takes the sound away from an app that is not on screen.
            Logbook.bad("call", "service not in the foreground as asked", it)
            service.startForeground(id, n)
        }.isSuccess
        shown = shown || ok
    }
}
