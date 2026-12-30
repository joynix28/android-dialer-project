// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.spam.ListUpdateJob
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
        val ctx = context.applicationContext
        val pending = goAsync()
        Graph.scope.launch(Dispatchers.IO) {
            try {
                if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) Updates.replaced(ctx)
                Reminders.restore(ctx)
                ListUpdateJob.schedule(ctx)
                Graph.recorder.warmUp()
                OwnLink.soon(ctx)
                io.github.joynix28.dialer.recording.AppCalls.follow(ctx)
                runCatching { Rights.look(ctx, told = true) }
                ShizukuWatch.schedule(ctx)
                ShizukuWatch.soon(ctx, if (intent.action == Intent.ACTION_BOOT_COMPLETED) 4 else 1)
                DeadMode.refresh(ctx)
            } finally {
                pending.finish()
            }
        }
    }
}
