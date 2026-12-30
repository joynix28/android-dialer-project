// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.telecom

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.joynix28.dialer.core.Logbook

/** Buttons of the call notification and of the picture-in-picture window. Not exported. */
class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Logbook.add("touch", "in the notification or the small window: ${intent.action?.substringAfterLast('.')}")
        when (intent.action) {
            DECLINE -> CallManager.decline()
            HANG_UP -> CallManager.hangUp()
            MUTE -> CallManager.setMuted(!CallManager.ui.value.audio.muted)
            SPEAKER -> CallManager.toggleSpeaker()
        }
    }

    companion object {
        const val DECLINE = "io.github.joynix28.dialer.DECLINE"
        const val HANG_UP = "io.github.joynix28.dialer.HANG_UP"
        const val MUTE = "io.github.joynix28.dialer.MUTE"
        const val SPEAKER = "io.github.joynix28.dialer.SPEAKER"

        fun intent(ctx: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
            ctx, action.hashCode(), Intent(ctx, CallActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
