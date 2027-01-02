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
import io.github.joynix28.dialer.ai.CallSummary
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.recording.AppCalls
import io.github.joynix28.dialer.data.CallEntry
import io.github.joynix28.dialer.data.Recording
import io.github.joynix28.dialer.desk.MessagePlayer
import io.github.joynix28.dialer.spam.SpamVerdict
import io.github.joynix28.dialer.ui.MainActivity
import io.github.joynix28.dialer.ui.PlaceCallActivity
import io.github.joynix28.dialer.ui.ShizukuCheckActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Every notification except the call in progress. */
object Notices {
    const val CH_INCOMING = "incoming"
    const val CH_ONGOING = "ongoing"
    private const val CH_MISSED = "missed"
    private const val CH_FILTERED = "filtered"
    private const val CH_RECORDINGS = "recordings"
    private const val CH_VOICEMAIL = "voicemail"
    private const val CH_SERVICE = "service"
    private const val CH_ASSISTANT = "assistant"
    private const val CH_SUMMARIES = "summaries"
    private const val CH_MESSAGES = "messages"
    private const val CH_LINK = "link"

    const val ID_CALL = 1
    const val ID_RINGING = 11
    private const val ID_MISSED = 2
    private const val ID_FILTERED = 3
    private const val ID_RECORDED = 4
    private const val ID_SHIZUKU = 5
    private const val ID_VOICEMAIL = 6
    private const val ID_ASSISTANT = 7
    const val ID_WORKING = 8
    private const val ID_DEAD = 9
    private const val ID_UPDATE = 10
    const val ID_PAIRING = 12
    const val ID_PAIRED = 13
    const val ID_APPS = 14
    const val ID_COPY = 15
    private const val ID_APP_CALL = 16
    private const val ID_SUMMARY = 0x20000
    private const val ID_REMINDER = 0x10000
    private const val ID_MESSAGE = 0x30000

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
                // Shown on top of the screen without a sound: the answer to something just asked.
                ch(CH_SUMMARIES, R.string.channel_summaries, NotificationManager.IMPORTANCE_HIGH) { setSound(null, null); enableVibration(false); setShowBadge(true) },
                ch(CH_MESSAGES, R.string.desk_messages, NotificationManager.IMPORTANCE_HIGH) { setShowBadge(true) },
                ch(CH_VOICEMAIL, R.string.voicemail, NotificationManager.IMPORTANCE_DEFAULT) { setShowBadge(true) },
                ch(CH_ASSISTANT, R.string.channel_assistant, NotificationManager.IMPORTANCE_HIGH) { enableVibration(true); vibrationPattern = longArrayOf(0, 400, 150, 400, 150, 400) },
                // The code is typed in it, over the settings of the phone: it has to come forward.
                ch(CH_LINK, R.string.link_title, NotificationManager.IMPORTANCE_HIGH) { setSound(null, null); enableVibration(false); setShowBadge(false) },
                ch(CH_SERVICE, R.string.channel_service, NotificationManager.IMPORTANCE_LOW) { setShowBadge(false) },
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

    /** Shizuku stopped, usually after a reboot. */
    fun shizuku(ctx: Context, state: ShizukuWatch.State) {
        // Both lead to a screen of this app, which then opens Shizuku: HyperOS lets no notification open another app, and says nothing.
        val page = open(ctx, 52, MainActivity.TARGET_SHIZUKU)
        val go = PendingIntent.getActivity(ctx, 53, ShizukuCheckActivity.intent(ctx), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        show(
            ctx, ID_SHIZUKU,
            NotificationCompat.Builder(ctx, CH_SERVICE).setSmallIcon(R.drawable.ic_bolt).setContentTitle(ctx.getString(if (state == ShizukuWatch.State.OWN_OFF) R.string.own_reminder_title else R.string.shizuku_reminder_title))
                .setContentText(ctx.getString(state.text)).setStyle(NotificationCompat.BigTextStyle().bigText(ctx.getString(state.text) + "\n" + ctx.getString(R.string.shizuku_reminder_text)))
                .setContentIntent(page).setOnlyAlertOnce(true).setAutoCancel(true)
                .addAction(R.drawable.ic_bolt, ctx.getString(if (state == ShizukuWatch.State.NOT_ALLOWED) R.string.allow else if (state == ShizukuWatch.State.OWN_OFF) R.string.open else R.string.shizuku_open), go),
        )
    }

    /** While the settings of the phone show the six digits, see PairService. */
    fun pairing(ctx: Context, step: PairService.Step): Notification {
        val (title, text) = when (step) {
            PairService.Step.WAITING -> R.string.pair_waiting to R.string.pair_waiting_text
            PairService.Step.WORKING -> R.string.pair_working to R.string.pair_working_text
            PairService.Step.STARTING -> R.string.pair_good to R.string.pair_good_text
            PairService.Step.REFUSED -> R.string.pair_refused to R.string.pair_refused_text
            else -> R.string.pair_code to R.string.pair_code_text
        }
        val b = NotificationCompat.Builder(ctx, CH_LINK).setSmallIcon(R.drawable.ic_bolt).setContentTitle(ctx.getString(title)).setContentText(ctx.getString(text)).setStyle(NotificationCompat.BigTextStyle().bigText(ctx.getString(text)))
            .setOngoing(true).setShowWhen(false).setPriority(NotificationCompat.PRIORITY_MAX).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).setContentIntent(open(ctx, 55, MainActivity.TARGET_LINK))
        if (step == PairService.Step.WORKING || step == PairService.Step.STARTING) b.setProgress(0, 0, true)
        if (step == PairService.Step.CODE) b.addAction(
            NotificationCompat.Action.Builder(
                R.drawable.ic_edit, ctx.getString(R.string.pair_type),
                // What was typed is put into it by Android: it has to be open to changes.
                PendingIntent.getForegroundService(ctx, 56, PairService.intent(ctx), PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0),
            ).addRemoteInput(androidx.core.app.RemoteInput.Builder(PairService.CODE).setLabel(ctx.getString(R.string.pair_code)).build()).build(),
        )
        return b.build()
    }

    fun paired(ctx: Context, step: PairService.Step) = show(
        ctx, ID_PAIRED,
        NotificationCompat.Builder(ctx, CH_LINK).setSmallIcon(if (step == PairService.Step.DONE) R.drawable.ic_verified else R.drawable.ic_bolt)
            .setContentTitle(ctx.getString(when (step) { PairService.Step.DONE -> R.string.own_works; PairService.Step.LATE -> R.string.pair_late; else -> R.string.pair_failed }))
            .setContentText(ctx.getString(when (step) { PairService.Step.DONE -> R.string.own_works_text; PairService.Step.LATE -> R.string.pair_late_text; else -> R.string.pair_failed_text }))
            .setAutoCancel(true).setContentIntent(open(ctx, 55, MainActivity.TARGET_LINK)),
    )

    /** Stays as long as the phone refuses calls: nobody should find out by accident. */
    fun dead(ctx: Context, on: Boolean, until: Long?) {
        if (!on) { NotificationManagerCompat.from(ctx).cancel(ID_DEAD); return }
        val b = NotificationCompat.Builder(ctx, CH_SERVICE).setSmallIcon(R.drawable.ic_offline).setContentTitle(ctx.getString(R.string.dead_on_title))
            .setContentText(if (until == null) ctx.getString(R.string.dead_on_text) else ctx.getString(R.string.dead_on_until, Labels.time(ctx, until)))
            .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setContentIntent(open(ctx, 91, MainActivity.TARGET_DEAD))
            .addAction(R.drawable.ic_close, ctx.getString(R.string.turn_off), DeadMode.action(ctx, DeadMode.OFF, 92))
        if (until != null) b.setTimeoutAfter((until - System.currentTimeMillis()).coerceAtLeast(1))
        show(ctx, ID_DEAD, b)
    }

    fun update(ctx: Context, version: String) = show(
        ctx, ID_UPDATE,
        NotificationCompat.Builder(ctx, CH_SERVICE).setSmallIcon(R.drawable.ic_download).setContentTitle(ctx.getString(R.string.update_there, version)).setContentText(ctx.getString(R.string.update_touch))
            .setAutoCancel(true).setContentIntent(open(ctx, 54, MainActivity.TARGET_UPDATES)),
    )

    fun updated(ctx: Context, version: String) = show(
        ctx, ID_UPDATE,
        NotificationCompat.Builder(ctx, CH_SERVICE).setSmallIcon(R.drawable.ic_verified).setContentTitle(ctx.getString(R.string.update_done, version)).setContentText(ctx.getString(R.string.update_keeps))
            .setAutoCancel(true).setContentIntent(open(ctx, 54, MainActivity.TARGET_UPDATES)),
    )

    fun hideShizuku(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(ID_SHIZUKU)

    /** @param count 0 removes it, -1 when the operator does not say how many. */
    fun voicemail(ctx: Context, count: Int, number: String?, call: PendingIntent?) {
        if (count == 0) { NotificationManagerCompat.from(ctx).cancel(ID_VOICEMAIL); return }
        show(
            ctx, ID_VOICEMAIL,
            NotificationCompat.Builder(ctx, CH_VOICEMAIL).setSmallIcon(R.drawable.ic_voicemail).setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setContentTitle(if (count > 0) ctx.resources.getQuantityString(R.plurals.voicemails_n, count, count) else ctx.getString(R.string.voicemail_new))
                .setContentText(number?.takeIf { it.isNotBlank() }?.let { Labels.number(it) }).setAutoCancel(true)
                .setContentIntent(call ?: PendingIntent.getActivity(ctx, 60, PlaceCallActivity.voicemail(ctx), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)),
        )
    }

    // --- Messages left with the switchboard, see desk/DeskMessages.kt

    fun messageId(callId: String) = ID_MESSAGE + (callId.hashCode() and 0xFFFF)

    /** Blocking photo lookup inside. @param again it was listened to: no sound this time. */
    fun message(ctx: Context, r: Recording, again: Boolean = false) = show(ctx, messageId(r.callId), message(ctx, r).setOnlyAlertOnce(again).setSilent(again).setAutoCancel(true)
        .addAction(R.drawable.ic_play_arrow, ctx.getString(R.string.desk_play), player(ctx, r, MessagePlayer.PLAY)).also { callBack(ctx, it, r) })

    /** The same, with what was said. Nobody is called back to a message they have put away. */
    fun messageWritten(ctx: Context, r: Recording, words: String) {
        val there = runCatching { ctx.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == messageId(r.callId) } }.getOrDefault(false)
        if (!there || words.isBlank()) return
        show(ctx, messageId(r.callId), message(ctx, r).setOnlyAlertOnce(true).setSilent(true).setAutoCancel(true).setContentText(words).setStyle(NotificationCompat.BigTextStyle().bigText(words))
            .addAction(R.drawable.ic_play_arrow, ctx.getString(R.string.desk_play), player(ctx, r, MessagePlayer.PLAY)).also { callBack(ctx, it, r) })
    }

    private fun message(ctx: Context, r: Recording): NotificationCompat.Builder {
        val who = r.name ?: Labels.number(r.number).ifBlank { ctx.getString(R.string.hidden_number) }
        return NotificationCompat.Builder(ctx, CH_MESSAGES).setSmallIcon(R.drawable.ic_voicemail).setColor(0xFF178A54.toInt()).setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentTitle(ctx.getString(R.string.desk_message_from, who)).setContentText(ctx.getString(R.string.desk_message_long, Labels.clock((r.durationMs / 1000).coerceAtLeast(1)))).setWhen(r.startedAt).setShowWhen(true)
            .setLargeIcon(Avatars.bitmap(ctx, who, if (r.number.isBlank()) null else Graph.contacts.callerNow(r.number)?.photoUri, Avatars.NOTIFICATION_PX))
            .setContentIntent(PendingIntent.getActivity(ctx, messageId(r.callId), MainActivity.message(ctx, r.callId), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
    }

    private fun player(ctx: Context, r: Recording, what: String) =
        PendingIntent.getForegroundService(ctx, messageId(r.callId) * 2 + (if (what == MessagePlayer.PLAY) 0 else 1), MessagePlayer.intent(ctx, r.callId, what), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun callBack(ctx: Context, b: NotificationCompat.Builder, r: Recording) {
        if (r.number.isNotBlank()) b.addAction(
            R.drawable.ic_call, ctx.getString(R.string.call_back),
            PendingIntent.getActivity(ctx, messageId(r.callId), PlaceCallActivity.intent(ctx, r.number), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
        )
    }

    fun messagePlaying(ctx: Context, r: Recording, playing: Boolean, at: Int, of: Int): Notification = message(ctx, r).setOnlyAlertOnce(true).setSilent(true).setOngoing(playing)
        .setContentText(Labels.clock(at / 1000L) + " / " + Labels.clock((of / 1000L).coerceAtLeast(1))).setProgress(of.coerceAtLeast(1), at, false).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .addAction(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow, ctx.getString(if (playing) R.string.pause else R.string.desk_play), player(ctx, r, if (playing) MessagePlayer.PAUSE else MessagePlayer.PLAY))
        .also { callBack(ctx, it, r) }.build()

    /** For the moment it takes to open the file. */
    fun messageWaiting(ctx: Context): Notification = NotificationCompat.Builder(ctx, CH_MESSAGES).setSmallIcon(R.drawable.ic_voicemail).setContentTitle(ctx.getString(R.string.desk_messages)).setSilent(true)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).build()

    fun hideMessage(ctx: Context, callId: String) = NotificationManagerCompat.from(ctx).cancel(messageId(callId))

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

    /** The content only shows once the phone is unlocked. */
    fun summary(ctx: Context, callId: String, name: String?, number: String, s: CallSummary, assistant: Boolean = false) {
        val who = name ?: Labels.number(number).ifBlank { ctx.getString(R.string.hidden_number) }
        val title = ctx.getString(if (assistant) R.string.notif_assistant_done else R.string.notif_summary, who)
        val b = NotificationCompat.Builder(ctx, if (s.importance >= 2) CH_ASSISTANT else CH_SUMMARIES).setSmallIcon(if (assistant) R.drawable.ic_assistant else R.drawable.ic_ai)
            .setContentTitle(title).setContentText(s.title).setStyle(NotificationCompat.BigTextStyle().bigText(listOf(s.title, s.summary).filter { it.isNotBlank() }.joinToString("\n")))
            .setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(NotificationCompat.Builder(ctx, CH_SUMMARIES).setSmallIcon(R.drawable.ic_ai).setContentTitle(ctx.getString(R.string.notif_summary_ready)).build())
            .setContentIntent(PendingIntent.getActivity(ctx, callId.hashCode(), MainActivity.summary(ctx, callId), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        if (number.isNotBlank()) b.addAction(
            R.drawable.ic_call, ctx.getString(R.string.call_back),
            PendingIntent.getActivity(ctx, callId.hashCode() + 1, PlaceCallActivity.intent(ctx, number), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
        )
        show(ctx, ID_SUMMARY + (callId.hashCode() and 0xFFFF), b)
    }

    /** For the minute a summary takes. Without a name: it may be read on a locked phone. */
    fun summaryWorking(ctx: Context, name: String?, here: Boolean): Notification = NotificationCompat.Builder(ctx, CH_RECORDINGS).setSmallIcon(R.drawable.ic_ai)
        .setContentTitle(if (name.isNullOrBlank()) ctx.getString(R.string.summary_working) else ctx.getString(R.string.notif_summary, name)).setContentText(ctx.getString(if (here) R.string.ear_wait else R.string.summary_wait))
        .setProgress(0, 0, true).setOngoing(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .setContentIntent(open(ctx, 42, MainActivity.TARGET_RECORDINGS)).build()

    fun summaryFailed(ctx: Context, callId: String, why: String) = show(
        ctx, ID_SUMMARY + (callId.hashCode() and 0xFFFF),
        NotificationCompat.Builder(ctx, CH_SUMMARIES).setSmallIcon(R.drawable.ic_ai).setContentTitle(ctx.getString(R.string.notif_summary_failed)).setContentText(why)
            .setStyle(NotificationCompat.BigTextStyle().bigText(why)).setAutoCancel(true).setContentIntent(open(ctx, 41, MainActivity.TARGET_RECORDINGS)),
    )

    /** The caller says it cannot wait: this one makes noise. */
    fun urgent(ctx: Context, name: String?, number: String, reason: String) = show(
        ctx, ID_ASSISTANT,
        NotificationCompat.Builder(ctx, CH_ASSISTANT).setSmallIcon(R.drawable.ic_assistant).setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_CALL)
            .setContentTitle(ctx.getString(R.string.notif_urgent, name ?: Labels.number(number).ifBlank { ctx.getString(R.string.hidden_number) })).setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason)).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(ctx, 70, io.github.joynix28.dialer.ui.call.CallActivity.intent(ctx), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)),
    )

    /** As long as calls of other apps are watched for. @param at when the recording began, on the clock that never jumps; 0 without one. */
    fun appCalls(ctx: Context, state: AppCalls.State, app: String?, at: Long, action: PendingIntent?): Notification {
        val b = NotificationCompat.Builder(ctx, CH_SERVICE).setSmallIcon(R.drawable.ic_record).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(at > 0).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentTitle(if (at > 0) ctx.getString(R.string.app_calls_recording, app ?: ctx.getString(R.string.app_calls)) else if (app != null) ctx.getString(R.string.app_call_of, app) else ctx.getString(R.string.app_calls))
            .setContentText(ctx.getString(when (state) { AppCalls.State.READY -> R.string.app_calls_ready; AppCalls.State.REFUSED -> R.string.app_calls_refused; AppCalls.State.ASLEEP -> R.string.app_calls_asleep; AppCalls.State.OFF -> R.string.app_calls_starting }))
            .setContentIntent(open(ctx, 57, MainActivity.TARGET_APPS))
        if (at > 0) b.setUsesChronometer(true).setWhen(System.currentTimeMillis() - (android.os.SystemClock.elapsedRealtime() - at))
        if (action != null) b.addAction(if (at > 0) R.drawable.ic_close else R.drawable.ic_record, ctx.getString(if (at > 0) R.string.stop else R.string.record), action)
        return b.build()
    }

    fun appCallAsk(ctx: Context, app: String?, record: PendingIntent) = show(
        ctx, ID_APP_CALL,
        NotificationCompat.Builder(ctx, CH_LINK).setSmallIcon(R.drawable.ic_record).setContentTitle(ctx.getString(R.string.app_call_of, app ?: "")).setContentText(ctx.getString(R.string.app_call_ask)).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_MAX).setTimeoutAfter(30_000).setContentIntent(record).addAction(R.drawable.ic_record, ctx.getString(R.string.record), record),
    )
    fun hideAppCallAsk(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(ID_APP_CALL)

    /** @param who name or number, empty for a hidden one. */
    fun notRecorded(ctx: Context, who: String) = show(
        ctx, ID_RECORDED,
        NotificationCompat.Builder(ctx, CH_RECORDINGS).setSmallIcon(R.drawable.ic_record).setContentTitle(who.ifBlank { ctx.getString(R.string.hidden_number) }).setContentText(ctx.getString(R.string.rec_refused)).setAutoCancel(true),
    )

    fun recorded(ctx: Context, r: Recording, micOnly: Boolean) {
        show(
            ctx, ID_RECORDED,
            NotificationCompat.Builder(ctx, CH_RECORDINGS)
                .setSmallIcon(R.drawable.ic_record)
                .setContentTitle(ctx.getString(R.string.notif_recorded, r.name ?: Labels.number(r.number).ifBlank { ctx.getString(R.string.hidden_number) }))
                .setContentText(Labels.clock(r.durationMs / 1000) + if (micOnly) " · " + ctx.getString(if (AppCalls.appOf(r.method) != null) R.string.app_call_alone else R.string.rec_method_mic) else "")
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
