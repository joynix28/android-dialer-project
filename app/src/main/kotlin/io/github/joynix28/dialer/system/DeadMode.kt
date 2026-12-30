// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.widget.Widgets
import java.util.concurrent.ConcurrentHashMap

/**
 * "Dead" mode: every call is refused, with a text message if the user wants. Emergency services
 * always get through, a notification says that it is on, and it can end by itself.
 */
object DeadMode {
    /** Numbers written to, and when: a machine that insists must not cost a message each time. */
    private val told = ConcurrentHashMap<String, Long>()
    private const val ONCE_EVERY_MS = 60 * 60_000L

    /** @param minutes 0: until switched off. */
    fun set(ctx: Context, on: Boolean, minutes: Int = 0) {
        Logbook.add("app", "dead mode $on${if (minutes > 0) " for $minutes min" else ""}")
        val s = Graph.settings
        s.deadUntil.value = if (on && minutes > 0) (System.currentTimeMillis() + minutes * 60_000L).toString() else ""
        s.deadMode.value = on
        if (!on) told.clear()
        refresh(ctx)
    }

    fun toggle(ctx: Context) = set(ctx, !Graph.settings.deadNow)

    /** Puts the notification, the end and the widgets in line with the setting. Also after a restart. */
    fun refresh(ctx: Context) {
        val s = Graph.settings
        val on = s.deadNow
        if (!on && s.deadMode.value) { s.deadMode.value = false; s.deadUntil.value = "" }
        val until = s.deadUntil.value.toLongOrNull()
        Notices.dead(ctx, on, until)
        val alarms = ctx.getSystemService(AlarmManager::class.java)
        val end = action(ctx, END, 90)
        if (on && until != null) runCatching { alarms?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, until + 500, end) } else alarms?.cancel(end)
        Widgets.refresh(ctx)
        Tiles.refresh(ctx)
    }

    /**
     * The words to send to this caller, or null to refuse without a word: messages are off, the number
     * is hidden or cannot receive any, or it was told within the hour.
     */
    fun reply(ctx: Context, number: String?): String? {
        val s = Graph.settings
        if (!s.deadReply.value || number.isNullOrBlank()) return null
        val iso = Graph.sims.countryIso
        if (!PhoneNumbers.mayGetTexts(number, iso)) return null
        val key = PhoneNumbers.key(number, iso)
        val now = System.currentTimeMillis()
        if (now - (told[key] ?: 0) < ONCE_EVERY_MS) return null
        told[key] = now
        return s.deadText.value.ifBlank { ctx.getString(R.string.dead_default_text) }
    }

    fun action(ctx: Context, what: String, code: Int): PendingIntent = PendingIntent.getBroadcast(
        ctx, code, Intent(ctx, DeadModeReceiver::class.java).setAction(what), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    const val OFF = "dead.off"
    const val END = "dead.end"
}

class DeadModeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        if (intent.action == DeadMode.OFF) DeadMode.set(ctx, false) else DeadMode.refresh(ctx)
    }
}
