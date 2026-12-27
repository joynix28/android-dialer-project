// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.userservice

import android.annotation.SuppressLint
import android.os.IBinder
import android.util.Log

/** The "calling over Wi-Fi" and "calling over 4G" switches of one SIM, as the system settings store them. */
@SuppressLint("PrivateApi")
internal object ImsSettings {
    const val WIFI = 0
    const val VOLTE = 1

    private val phone: Any? by lazy {
        runCatching {
            val b = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "phone") as IBinder
            Class.forName("com.android.internal.telephony.ITelephony\$Stub").getMethod("asInterface", IBinder::class.java).invoke(null, b)
        }.onFailure { Log.w("Callrec", "ITelephony", it) }.getOrNull()
    }

    private fun name(what: Int, set: Boolean) = when (what) {
        WIFI -> if (set) "setVoWiFiSettingEnabled" else "isVoWiFiSettingEnabled"
        else -> if (set) "setAdvancedCallingSettingEnabled" else "isAdvancedCallingSettingEnabled"
    }

    fun get(subId: Int, what: Int): Int = runCatching {
        val p = phone ?: return -1
        val m = Class.forName("com.android.internal.telephony.ITelephony").getMethod(name(what, false), Int::class.javaPrimitiveType)
        if (m.invoke(p, subId) as Boolean) 1 else 0
    }.getOrDefault(-1)

    fun set(subId: Int, what: Int, on: Boolean): Boolean = runCatching {
        val p = phone ?: return false
        Class.forName("com.android.internal.telephony.ITelephony").getMethod(name(what, true), Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType).invoke(p, subId, on)
        get(subId, what) == (if (on) 1 else 0)
    }.onFailure { Log.w("Callrec", "ims", it) }.getOrDefault(false)
}
