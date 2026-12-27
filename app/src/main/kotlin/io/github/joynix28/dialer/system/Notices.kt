// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.data.CallEntry
import io.github.joynix28.dialer.data.Recording
import io.github.joynix28.dialer.spam.SpamVerdict
import io.github.joynix28.dialer.ui.MainActivity
import io.github.joynix28.dialer.ui.PlaceCallActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Every notification except the call in progress. */
object Notices {
    const val CH_INCOMING = "incoming"
    const val CH_ONGOING = "ongoing"
    private const val CH_MISSED = "missed"
    private const val CH_FILTERED = "filtered"
    private const val CH_RECORDINGS = "recordings"

    const val ID_CALL = 1
    private const val ID_MISSED = 2
    private const val ID_FILTERED = 3
    private const val ID_RECORDED = 4
    private const val ID_REMINDER = 0x10000

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        fun ch(id: String, name: Int, importance: Int, block: NotificationChannel.() -> Unit = {}) =
            NotificationChannel(id, ctx.getString(name), importance).apply(block)
        nm.createNotificationChannels(
            listOf(
                // Android rings and vibrates by itself; a second sound here would overlap.
                ch(CH_INCOMING, R.string.channel_incoming, NotificationManager.IMPORTANCE_HIGH) {
                    setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC; setShowBadge(false)
                },
                ch(CH_ONGOING, R.string.channel_ongoing, NotificationManager.IMPORTANCE_DEFAULT) {
                    setSound(null, null); enableVibration(false); lockscreenVisibility = Notification.VISIBILITY_PUBLIC; setShowBadge(false)
                },
                ch(CH_MISSED, R.string.channel_missed, NotificationManager.IMPORTANCE_DEFAULT) { setShowBadge(true) },
                ch(CH_FILTERED, R.string.channel_filtered, NotificationManager.IMPORTANCE_LOW) { setShowBadge(false) },
                ch(CH_RECORDINGS, R.string.channel_recordings, NotificationManager.IMPORTANCE_LOW) { setShowBadge(false) },
            ),
        )
    }

    private fun allowed(ctx: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission") // allowed() checks it
    private fun show(ctx: Context, id: Int, b: NotificationCompat.Builder) {
        if (allowed(ctx)) NotificationManagerCompat.from(ctx).notify(id, b.build())
    }

    private fun open(ctx: Context, code: Int, target: String): PendingIntent = PendingIntent.getActivity(
        ctx, code, MainActivity.intent(ctx, target), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Blocking lookups inside: call off the main thread. */
    fun missed(ctx: Context, calls: List<CallEntry>, count: Int, fallbackNumber: String?) {
        val last = calls.firstOrNull()
        val number = last?.number?.takeIf { !last.hidden } ?: fallbackNumber
        fun who(c: CallEntry): String = if (c.hidden) ctx.getString(R.string.hidden_number)
        else Graph.contacts.callerNow(c.number)?.name ?: c.cachedName?.takeIf { it.isNotBlank() } ?: Labels.number(c.number)
        val name = last?.let { who(it) } ?: number?.let { Graph.contacts.callerNow(it)?.name ?: Labels.number(it) } ?: ctx.getString(R.string.hidden_number)

        val b = NotificationCompat.Builder(ctx, CH_MISSED)
            .setSmallIcon(R.drawable.ic_call_missed)
            .setColor(0xFFC93A3A.toInt())
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setAutoCancel(true)
            .setNumber(count)
            .setContentIntent(open(ctx, 20, MainActivity.TARGET_MISSED))
            .setDeleteIntent(
                PendingIntent.getBroadcast(
                    ctx, 21, Intent(ctx, SeenReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        if (count <= 1) {
            b.setContentTitle(ctx.getString(R.string.missed_call)).setContentText(name)
            last?.let { b.setWhen(it.dateMillis).setShowWhen(true) }
        } else {
            b.setContentTitle(ctx.resources.getQuantityString(R.plurals.missed_calls, count, count))
                .setContentText(calls.map { who(it) }.distinct().take(4).joinToString(", ").ifBlank { name })
            val style = NotificationCompat.InboxStyle()
            calls.take(6).forEach { style.addLine(who(it) + "  " + Labels.time(ctx, it.dateMillis)) }
            if (calls.isNotEmpty()) b.setStyle(style)
        }
        if (!number.isNullOrBlank()) {
            b.setLargeIcon(Avatars.bitmap(ctx, name, Graph.contacts.callerNow(number)?.photoUri, Avatars.NOTIFICATION_PX))
            b.addAction(
                R.drawable.ic_call, ctx.getString(R.string.call_back),
                PendingIntent.getActivity(ctx, 22, PlaceCallActivity.intent(ctx, number), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
            )
            b.addAction(
                R.drawable.ic_message, ctx.getString(R.string.message),
                PendingIntent.getActivity(
                    ctx, 23, Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }
        show(ctx, ID_MISSED, b)
    }

    fun hideMissed(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(ID_MISSED)

    /** The user has seen the missed calls: tell Telecom too. It answers with a broadcast, see MissedCallReceiver. */
    @SuppressLint("MissingPermission")
    fun cancelMissed(ctx: Context) {
        hideMissed(ctx)
        runCatching { ctx.getSystemService(TelecomManager::class.java)?.cancelMissedCallsNotification() }
    }

    fun filtered(ctx: Context, number: String?, v: SpamVerdict) {
        val who = number?.let { Labels.number(it) } ?: ctx.getString(R.string.hidden_number)
        show(
            ctx, ID_FILTERED,
            NotificationCompat.Builder(ctx, CH_FILTERED)
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle(ctx.getString(if (v.action == io.github.joynix28.dialer.spam.SpamAction.BLOCK) R.string.notif_blocked else R.string.notif_silenced, who))
                .setContentText(Labels.reason(ctx, v.reason, v.detail))
                .setAutoCancel(true)
                .setContentIntent(open(ctx, 30, MainActivity.TARGET_FILTERED)),
        )
    }

    /** Blocking photo lookup inside. */
    fun reminder(ctx: Context, number: String, name: String?) {
        val who = name ?: Labels.number(number)
        val call = PendingIntent.getActivity(
            ctx, 50, PlaceCallActivity.intent(ctx, number), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        show(
            ctx, ID_REMINDER + (number.hashCode() and 0xFFFF),
            NotificationCompat.Builder(ctx, CH_MISSED)
                .setSmallIcon(R.drawable.ic_schedule)
                .setContentTitle(ctx.getString(R.string.reminder_title, who))
                .setContentText(ctx.getString(R.string.reminder_text))
                .setLargeIcon(Avatars.bitmap(ctx, who, Graph.contacts.callerNow(number)?.photoUri, Avatars.NOTIFICATION_PX))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(call)
                .addAction(R.drawable.ic_call, ctx.getString(R.string.call), call),
        )
    }

    fun recorded(ctx: Context, r: Recording, micOnly: Boolean) {
        show(
            ctx, ID_RECORDED,
            NotificationCompat.Builder(ctx, CH_RECORDINGS)
                .setSmallIcon(R.drawable.ic_record)
                .setContentTitle(ctx.getString(R.string.notif_recorded, r.name ?: Labels.number(r.number).ifBlank { ctx.getString(R.string.hidden_number) }))
                .setContentText(Labels.clock(r.durationMs / 1000) + if (micOnly) " · " + ctx.getString(R.string.rec_method_mic) else "")
                .setAutoCancel(true)
                .setContentIntent(open(ctx, 40, MainActivity.TARGET_RECORDINGS)),
        )
    }
}

/** The missed-call notification was swiped away: the calls count as seen. */
class SeenReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Graph.scope.launch(Dispatchers.IO) {
            try {
                Graph.callLogs.markSeen()
                Notices.cancelMissed(context)
            } finally {
                pending.finish()
            }
        }
    }
}
