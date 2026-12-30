// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import android.telephony.TelephonyManager
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.CallerIdMode
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.data.Sim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Every outgoing call goes through here. */
object Placer {

    sealed interface Result {
        data object Done : Result
        /** Several SIM cards and no preference. */
        data class PickSim(val sims: List<Sim>) : Result
        data object NoPermission : Result
        data object Invalid : Result
    }

    fun isEmergency(number: String): Boolean {
        if (number.isBlank()) return false
        val tm = Graph.app.getSystemService(TelephonyManager::class.java)
        @Suppress("DEPRECATION")
        val said = runCatching { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tm?.isEmergencyNumber(number) else android.telephony.PhoneNumberUtils.isEmergencyNumber(number).takeIf { it } }.getOrNull()
        return said ?: (number in setOf("112", "911", "15", "17", "18", "114"))
    }

    /** @param sim forces a line; null follows the per-number choice, then the system default. */
    suspend fun place(ctx: Context, raw: String, sim: PhoneAccountHandle? = null, video: Boolean = false): Result = withContext(Dispatchers.IO) {
        val number = PhoneNumbers.dialable(raw)
        if (number.isEmpty()) return@withContext Result.Invalid
        if (handleSpecial(ctx, number)) return@withContext Result.Done

        val emergency = isEmergency(number)
        Logbook.add("call", "to be placed${if (emergency) ", emergency" else ""}, line ${if (sim == null) "not chosen" else "chosen"}${if (video) ", video" else ""}")
        var line = sim
        if (line == null && !emergency) {
            val all = Graph.sims.list()
            if (all.size > 1) {
                val wanted = Graph.db.simChoice(PhoneNumbers.key(number, Graph.sims.countryIso))
                line = all.firstOrNull { it.id == wanted }?.handle ?: Graph.sims.defaultAccount()
                if (line == null) return@withContext Result.PickSim(all)
            }
        }
        val dialled = if (emergency) number else applyCallerId(number)
        send(ctx, dialled, line, video)
    }

    @SuppressLint("MissingPermission")
    private fun send(ctx: Context, number: String, line: PhoneAccountHandle?, video: Boolean): Result {
        val uri = Uri.fromParts("tel", number, null)
        if (ctx.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) return Result.NoPermission
        val extras = Bundle()
        if (line != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, line)
        if (video) extras.putInt(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, VideoProfile.STATE_BIDIRECTIONAL)
        return runCatching { ctx.getSystemService(TelecomManager::class.java).placeCall(uri, extras) }.onFailure { Logbook.bad("call", "Android refused to place it", it) }
            .fold({ Result.Done }, { Result.NoPermission })
    }

    /** Calls the voicemail of [line], whose number the system knows. */
    @SuppressLint("MissingPermission")
    fun voicemail(ctx: Context, line: PhoneAccountHandle? = null): Result {
        if (ctx.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) return Result.NoPermission
        val extras = Bundle()
        if (line != null) extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, line)
        return runCatching { ctx.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("voicemail", "", null), extras) }
            .fold({ Result.Done }, { Result.Invalid })
    }

    /** GSM prefix: #31# hides the number for one call, *31# shows it. */
    private fun applyCallerId(number: String): String {
        if (PhoneNumbers.isServiceCode(number) || number.length < 5) return number
        return when (Graph.settings.callerId.value) {
            CallerIdMode.NETWORK -> number
            CallerIdMode.HIDE -> "#31#$number"
            CallerIdMode.SHOW -> "*31#$number"
        }
    }

    /** Codes that act as soon as they are typed, without the call button. */
    fun actsAlone(number: String): Boolean =
        number == "*#06#" || secret.matches(number) || pinChange.matches(number)

    private val pinChange = Regex("\\*\\*0(4|42|5|52)\\*\\d{4,8}\\*\\d{4,8}\\*\\d{4,8}#")
    private val secret = Regex("\\*#\\*#(\\d+)#\\*#\\*")

    /** `*#*#4636#*#*`, `*#06#`, PIN and PUK codes. Other codes are ordinary calls for the network. */
    @SuppressLint("MissingPermission")
    private fun handleSpecial(ctx: Context, number: String): Boolean {
        secret.matchEntire(number)?.let { m ->
            return runCatching { ctx.getSystemService(TelephonyManager::class.java).sendDialerSpecialCode(m.groupValues[1]) }.isSuccess
        }
        val telecom = ctx.getSystemService(TelecomManager::class.java)
        if (number == "*#06#") {
            if (runCatching { telecom.handleMmi(number) }.getOrDefault(false)) return true
            return runCatching { ctx.startActivity(Intent(ACTION_DEVICE_INFO_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        }
        if ((number.startsWith("**04") || number.startsWith("**05")) && number.endsWith("#")) {
            return runCatching { telecom.handleMmi(number) }.getOrDefault(false)
        }
        return false
    }
}
