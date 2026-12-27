// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import java.util.Locale

/** One line that can place calls: a SIM, an eSIM or a SIP account. */
data class Sim(
    val handle: PhoneAccountHandle,
    val id: String,
    /** 1-based position shown to the user. */
    val position: Int,
    val label: String,
    val carrier: String,
    val number: String,
    val color: Int,
    val subId: Int,
    val embedded: Boolean,
    val video: Boolean = false,
)

/** SIM cards, calling accounts and everything the modem lets a phone app read. */
class Sims(private val ctx: Context) {
    private val telecom = ctx.getSystemService(TelecomManager::class.java)
    private val telephony = ctx.getSystemService(TelephonyManager::class.java)
    private val subs = ctx.getSystemService(SubscriptionManager::class.java)

    private fun canRead() = ctx.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    /** Country of the network, else of the SIM, else of the phone's language. */
    val countryIso: String
        get() {
            val net = runCatching { telephony?.networkCountryIso }.getOrNull().orEmpty()
            val sim = runCatching { telephony?.simCountryIso }.getOrNull().orEmpty()
            return sim.ifBlank { net }.ifBlank { Locale.getDefault().country }.uppercase()
        }

    @SuppressLint("MissingPermission")
    fun list(): List<Sim> {
        if (!canRead()) return emptyList()
        return runCatching {
            val infos = subs?.activeSubscriptionInfoList.orEmpty()
            telecom?.callCapablePhoneAccounts.orEmpty().mapIndexedNotNull { i, h ->
                val acc = telecom?.getPhoneAccount(h) ?: return@mapIndexedNotNull null
                val info = subscriptionFor(h, infos)
                Sim(
                    handle = h,
                    id = h.id,
                    position = info?.let { it.simSlotIndex + 1 }?.takeIf { it > 0 } ?: (i + 1),
                    label = (info?.displayName ?: acc.label)?.toString().orEmpty().ifBlank { "SIM ${i + 1}" },
                    carrier = info?.carrierName?.toString().orEmpty(),
                    number = numberOf(info).ifBlank { acc.address?.schemeSpecificPart.orEmpty() },
                    color = info?.iconTint ?: acc.highlightColor,
                    subId = info?.subscriptionId ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID,
                    embedded = info?.isEmbedded == true,
                    video = acc.hasCapabilities(PhoneAccount.CAPABILITY_VIDEO_CALLING),
                )
            }
        }.getOrDefault(emptyList())
    }

    @SuppressLint("MissingPermission")
    private fun subscriptionFor(h: PhoneAccountHandle, infos: List<SubscriptionInfo>): SubscriptionInfo? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sub = runCatching { telephony?.getSubscriptionId(h) }.getOrNull()
            infos.firstOrNull { it.subscriptionId == sub }?.let { return it }
        }
        // Before Android 11 the account id is the subscription id or the ICCID.
        return infos.firstOrNull { h.id == it.subscriptionId.toString() || (h.id.isNotBlank() && it.iccId.orEmpty().startsWith(h.id)) }
    }

    @SuppressLint("MissingPermission", "HardwareIds")
    private fun numberOf(info: SubscriptionInfo?): String {
        if (info == null) return ""
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ctx.checkSelfPermission(Manifest.permission.READ_PHONE_NUMBERS) == PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { subs?.getPhoneNumber(info.subscriptionId) }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }
        }
        @Suppress("DEPRECATION")
        return info.number.orEmpty()
    }

    fun find(id: String?): Sim? = if (id == null) null else list().firstOrNull { it.id == id }

    fun ownNumbers(): List<String> = list().map { it.number }.filter { it.isNotBlank() }

    /** Account the system uses without asking, if the user set one. */
    @SuppressLint("MissingPermission")
    fun defaultAccount(): PhoneAccountHandle? =
        if (!canRead()) null else runCatching { telecom?.getDefaultOutgoingPhoneAccount("tel") }.getOrNull()

    data class Radio(
        val sim: Sim,
        val operator: String,
        val roaming: Boolean,
        val voiceNetwork: String,
        val dataNetwork: String,
        /** 0..4, or -1 when unknown. */
        val bars: Int,
        val inService: Boolean,
        val voicemail: String,
        val wifiCallingReady: Boolean?,
    )

    /** Snapshot for the network page. */
    @SuppressLint("MissingPermission")
    fun radios(): List<Radio> = list().map { sim ->
        val tm = if (sim.subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) telephony?.createForSubscriptionId(sim.subId) else telephony
        Radio(
            sim = sim,
            operator = runCatching { tm?.networkOperatorName }.getOrNull().orEmpty().ifBlank { sim.carrier },
            roaming = runCatching { tm?.isNetworkRoaming }.getOrNull() == true,
            voiceNetwork = networkName(runCatching { tm?.voiceNetworkType }.getOrNull() ?: 0),
            dataNetwork = networkName(runCatching { tm?.dataNetworkType }.getOrNull() ?: 0),
            bars = runCatching { tm?.signalStrength?.level }.getOrNull() ?: -1,
            inService = runCatching { tm?.serviceState?.state }.getOrNull() == android.telephony.ServiceState.STATE_IN_SERVICE,
            voicemail = runCatching { tm?.voiceMailNumber }.getOrNull().orEmpty(),
            wifiCallingReady = runCatching { tm?.voiceNetworkType == TelephonyManager.NETWORK_TYPE_IWLAN }.getOrNull(),
        )
    }

    private fun networkName(type: Int): String = when (type) {
        TelephonyManager.NETWORK_TYPE_NR -> "5G"
        TelephonyManager.NETWORK_TYPE_LTE -> "4G"
        TelephonyManager.NETWORK_TYPE_IWLAN -> "Wi-Fi"
        TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_HSPA, TelephonyManager.NETWORK_TYPE_HSDPA,
        TelephonyManager.NETWORK_TYPE_HSUPA, TelephonyManager.NETWORK_TYPE_UMTS, TelephonyManager.NETWORK_TYPE_TD_SCDMA,
        -> "3G"
        TelephonyManager.NETWORK_TYPE_EDGE, TelephonyManager.NETWORK_TYPE_GPRS, TelephonyManager.NETWORK_TYPE_GSM -> "2G"
        else -> "—"
    }
}
