// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.joynix28.dialer.Graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** "Remind me to call back": one alarm per number, replaced when asked again. */
object Reminders {
    private const val EXTRA_NAME = "name"

    /** Minutes kept in the settings, cleaned up. */
    fun delays(raw: List<String>): List<Int> = raw.mapNotNull { it.toIntOrNull() }.filter { it in 1..7 * 1440 }.distinct().sorted().ifEmpty { listOf(60) }

    fun schedule(ctx: Context, number: String, name: String?, minutes: Int) {
        if (number.isBlank()) return
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        // Inexact on purpose: a few minutes late is fine, and it needs no special permission.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + minutes * 60_000L, pending(ctx, number, name))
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
        val pending = goAsync()
        Graph.scope.launch(Dispatchers.IO) {
            try {
                Notices.reminder(context, number, Graph.contacts.callerNow(number)?.name ?: Reminders.nameOf(intent))
            } finally {
                pending.finish()
            }
        }
    }
}
