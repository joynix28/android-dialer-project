// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.settings

import android.content.Context
import java.security.SecureRandom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** On-disk container choice. */
enum class RecordingFormat { WAV, AAC }

/** How the app reaches a process allowed to hear the call: Shizuku, root and the app's own link all bring the same one. MIC stays inside the app. */
enum class TransportMode { SHIZUKU, MIC }

/** What the app's own link to the phone remembers, see OwnLink. User preferences live in the dialer's own Settings. */
class AppSettings(context: Context) {
    private val sp = context.getSharedPreferences("recorder", Context.MODE_PRIVATE)

    private val _paired = MutableStateFlow(sp.getInt("adb_paired", 0) == 1)
    /** This phone has accepted the app's key once. Kept from the first versions of the link: nobody pairs twice. */
    val paired: StateFlow<Boolean> = _paired
    fun setPaired(v: Boolean) { _paired.value = v; sp.edit().putInt("adb_paired", if (v) 1 else 0).apply() }

    /** Where wireless debugging was found last time; it moves at each start. */
    var connectPort: Int
        get() = sp.getInt("adb_connect_port", 0)
        set(v) = sp.edit().putInt("adb_connect_port", v).apply()

    /** What our own process asks for before it answers: another app that finds the door does not know it. */
    val word: String
        get() = sp.getString("adb_token", null)?.takeIf { it.length >= 32 } ?: ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }.also { sp.edit().putString("adb_token", it).apply() }
}
