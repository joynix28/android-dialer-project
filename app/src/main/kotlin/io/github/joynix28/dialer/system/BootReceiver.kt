// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.spam.ListUpdateJob
import io.github.joynix28.dialer.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * After a reboot or an update. Calls need nothing from here: Telecom starts the app
 * by itself. This only revives the reminders, the recorder link, the widgets and the daily job.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Logbook.add("app", if (intent.action == Intent.ACTION_BOOT_COMPLETED) "the phone has started" else "the app was updated")
        val pending = goAsync()
        Graph.scope.launch(Dispatchers.IO) {
            try {
                if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) Updates.replaced(context)
                Reminders.restore(context)
                ListUpdateJob.schedule(context)
                Graph.recorder.warmUp()
                runCatching { Rights.look(context, told = true) }
                ShizukuWatch.schedule(context)
                ShizukuWatch.soon(context, if (intent.action == Intent.ACTION_BOOT_COMPLETED) 4 else 1)
                DeadMode.refresh(context)
            } finally {
                pending.finish()
            }
        }
    }
}
