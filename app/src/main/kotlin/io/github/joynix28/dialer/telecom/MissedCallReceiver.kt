// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telecom.TelecomManager
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.system.Notices
import io.github.joynix28.dialer.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Telecom hands missed calls to the default phone app instead of notifying itself. */
class MissedCallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION) return
        val count = intent.getIntExtra(TelecomManager.EXTRA_NOTIFICATION_COUNT, 0)
        val number = intent.getStringExtra(TelecomManager.EXTRA_NOTIFICATION_PHONE_NUMBER)
        val pending = goAsync()
        // The app itself, not what a receiver is given: only the app keeps the language chosen for it.
        val ctx = context.applicationContext
        Graph.scope.launch(Dispatchers.IO) {
            try {
                if (count == 0) {
                    // Only our own notification: telling Telecom would make it send this broadcast again, forever.
                    Notices.hideMissed(ctx)
                } else {
                    // The call log row is sometimes written just after this broadcast.
                    delay(400)
                    Notices.missed(ctx, Graph.callLogs.missed(), count, number)
                }
                Widgets.refresh(ctx)
            } finally {
                pending.finish()
            }
        }
    }
}
