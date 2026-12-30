// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** "Remind me to call back": one alarm per number, replaced when asked again, dropped once the person was reached. */
object Reminders {
    private const val EXTRA_NAME = "name"

    /** number -> "time|name". Android forgets alarms when the phone restarts. */
    private fun store(ctx: Context) = ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    /** Minutes kept in the settings, cleaned up. */
    fun delays(raw: List<String>): List<Int> = raw.mapNotNull { it.toIntOrNull() }.filter { it in 1..7 * 1440 }.distinct().sorted().ifEmpty { listOf(60) }

    fun schedule(ctx: Context, number: String, name: String?, minutes: Int) {
        if (number.isBlank()) return
        val at = System.currentTimeMillis() + minutes * 60_000L
        store(ctx).edit().putString(number, "$at|" + name.orEmpty()).apply()
        set(ctx, number, name, at)
        Widgets.refresh(ctx)
    }

    private fun set(ctx: Context, number: String, name: String?, at: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val p = pending(ctx, number, name)
        // "In 5 minutes" means 5 minutes. Without the right to be exact, Android may come some minutes late.
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (!exact || runCatching { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p) }.isFailure) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
    }

    /** After a restart of the phone. Those that came due meanwhile are shown at once. */
    fun restore(ctx: Context) {
        val soon = System.currentTimeMillis() + 5_000
        store(ctx).all.forEach { (number, v) ->
            val at = (v as? String)?.substringBefore('|')?.toLongOrNull() ?: return@forEach
            set(ctx, number, v.substringAfter('|').ifBlank { null }, maxOf(at, soon))
        }
    }

    data class Planned(val number: String, val name: String?, val at: Long)

    /** Those still to come, the next one first. */
    fun all(ctx: Context): List<Planned> = store(ctx).all.mapNotNull { (n, v) ->
        val t = (v as? String)?.substringBefore('|')?.toLongOrNull() ?: return@mapNotNull null
        Planned(n, v.substringAfter('|').ifBlank { null }, t)
    }.sortedBy { it.at }

    internal fun forget(ctx: Context, number: String) = store(ctx).edit().remove(number).apply()

    /** The person was reached: there is nothing left to remind. */
    fun done(ctx: Context, number: String) {
        val key = store(ctx).all.keys.firstOrNull { PhoneNumbers.same(it, number, Graph.sims.countryIso) } ?: return
        ctx.getSystemService(AlarmManager::class.java)?.cancel(pending(ctx, key, null))
        forget(ctx, key)
    }

    private fun pending(ctx: Context, number: String, name: String?): PendingIntent = PendingIntent.getBroadcast(
        ctx, number.hashCode(),
        Intent(ctx, ReminderReceiver::class.java).setData(Uri.fromParts("tel", number, null)).putExtra(EXTRA_NAME, name),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    internal fun nameOf(i: Intent): String? = i.getStringExtra(EXTRA_NAME)
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val number = intent.data?.schemeSpecificPart ?: return
        val ctx = context.applicationContext
        Reminders.forget(ctx, number)
        Widgets.refresh(ctx)
        val pending = goAsync()
        Graph.scope.launch(Dispatchers.IO) {
            try {
                Notices.reminder(ctx, number, Graph.contacts.callerNow(number)?.name ?: Reminders.nameOf(intent))
            } finally {
                pending.finish()
            }
        }
    }
}
