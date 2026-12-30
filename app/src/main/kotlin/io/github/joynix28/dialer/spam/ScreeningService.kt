// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.spam

import android.os.Build
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import android.telecom.TelecomManager
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.system.Notices
import io.github.joynix28.dialer.telecom.Ringer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Asked by Telecom before the phone rings. Must answer within five seconds. */
class ScreeningService : CallScreeningService() {

    override fun onScreenCall(details: Call.Details) {
        // Android 9 only asks about calls that come in.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && details.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondToCall(details, CallResponse.Builder().build())
            return
        }
        val t0 = SystemClock.elapsedRealtime()
        Graph.scope.launch(Dispatchers.IO) {
            val number = details.handle?.schemeSpecificPart
            val hidden = number.isNullOrBlank() || details.handlePresentation != TelecomManager.PRESENTATION_ALLOWED
            val failed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                details.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_FAILED
            val emergency = details.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL) ||
                details.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE)
            // Separate coroutine: blocking queries ignore cancellation, the answer must not wait for them.
            val work = Graph.scope.async(Dispatchers.IO) { Graph.spam.evaluateNow(number, hidden, failed, emergency) }
            val verdict = withTimeoutOrNull(ANSWER_WITHIN_MS) { work.await() } ?: SpamVerdict.Allowed
            Logbook.add("spam", "a call comes in: ${verdict.action}, ${verdict.reason}${if (hidden) ", hidden number" else ""}${if (failed) ", number not verified" else ""}${if (!work.isCompleted) ", the check took too long" else ""}")

            val r = CallResponse.Builder()
            when (verdict.action) {
                // Let in without a sound: [InCall] refuses it at once, with the message.
                SpamAction.BLOCK -> if (verdict.reason == SpamReason.DEAD_MODE && Graph.settings.deadReply.value && !hidden && Health.isDefaultApp(applicationContext)) r.silent()
                else r.setDisallowCall(true).setRejectCall(true).setSkipCallLog(false).setSkipNotification(true)
                SpamAction.SILENCE -> r.silent()
                SpamAction.WARN, SpamAction.ALLOW -> {
                    val from = if (hidden) "" else number.orEmpty()
                    val caller = if (hidden) null else Graph.contacts.callerNow(number)
                    // The switchboard answers it, see desk/Desk.kt. Should it change its mind, the app rings: Android will not.
                    if (!emergency && Health.isDefaultApp(applicationContext) && Graph.desk.wants(from, hidden, caller, LATEST_MS - (SystemClock.elapsedRealtime() - t0))) { Ringer.promise(from); r.silent() }
                    // Somebody else is with the switchboard: Android would only beep in an earpiece nobody holds.
                    else if (Graph.desk.active) { Ringer.promise(from); r.silent() }
                    // A sound chosen in the app: Android stays silent and the app rings, see Ringer.
                    else if (Ringer.takesOver(applicationContext, from, caller, verdict)) r.silent()
                }
            }
            runCatching { respondToCall(details, r.build()) }
            if (verdict.action == SpamAction.BLOCK || verdict.action == SpamAction.SILENCE) {
                Graph.db.addFiltered(if (hidden) "" else number.orEmpty(), verdict.action, verdict.reason, verdict.detail)
                if (Graph.settings.spamNotify.value) Notices.filtered(applicationContext, if (hidden) null else number, verdict)
            }
        }
    }

    /** Before Android 10 a call cannot come in silent: [InCall] hushes it as soon as it is there. */
    private fun CallResponse.Builder.silent() { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setSilenceCall(true) }

    private companion object {
        const val ANSWER_WITHIN_MS = 3_500L
        /** Android gives five seconds, and then lets the phone ring. */
        const val LATEST_MS = 4_300L
    }
}
