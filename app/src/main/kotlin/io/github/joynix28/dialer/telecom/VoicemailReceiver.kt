// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.telecom

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.TelephonyManager
import io.github.joynix28.dialer.system.Notices

/** The phone service leaves "new voicemail" to the default phone app that asks for it. */
class VoicemailReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_SHOW_VOICEMAIL_NOTIFICATION) return
        @Suppress("DEPRECATION")
        val call = intent.getParcelableExtra<PendingIntent>(TelephonyManager.EXTRA_CALL_VOICEMAIL_INTENT)
        Notices.voicemail(context.applicationContext, intent.getIntExtra(TelephonyManager.EXTRA_NOTIFICATION_COUNT, -1), intent.getStringExtra(TelephonyManager.EXTRA_VOICEMAIL_NUMBER), call)
    }
}
