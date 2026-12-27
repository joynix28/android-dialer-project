// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.settings

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** On-disk container choice. */
enum class RecordingFormat { WAV, AAC }

/** How the app reaches a process allowed to hear the call. MIC stays inside the app. */
enum class TransportMode { SHIZUKU, ADB, MIC }

/**
 * Transport state of the built-in ADB link. Reduced from Androcord's DataStore
 * settings; user preferences live in the dialer's own Settings.
 */
class AppSettings(context: Context) {
    private val sp = context.getSharedPreferences("recorder", Context.MODE_PRIVATE)

    private inner class Text(val key: String, default: String) {
        val state = MutableStateFlow(sp.getString(key, default) ?: default)
        fun set(v: String) { state.value = v; sp.edit().putString(key, v).apply() }
    }
    private inner class Number(val key: String, default: Int) {
        val state = MutableStateFlow(sp.getInt(key, default))
        fun set(v: Int) { state.value = v; sp.edit().putInt(key, v).apply() }
    }

    private val host = Text("adb_host", LOOPBACK)
    private val token = Text("adb_token", "")
    private val pairPort = Number("adb_pair_port", 0)
    private val connectPort = Number("adb_connect_port", 0)
    private val daemonPort = Number("adb_daemon_port", DEFAULT_ADB_DAEMON_PORT)
    private val paired = Number("adb_paired", 0)
    private val pairedFlow = MutableStateFlow(paired.state.value == 1)

    val adbHost: Flow<String> get() = host.state
    fun setAdbHost(v: String) = host.set(v.ifBlank { LOOPBACK })
    val adbPairPort: Flow<Int> get() = pairPort.state
    fun setAdbPairPort(v: Int) = pairPort.set(v)
    val adbConnectPort: Flow<Int> get() = connectPort.state
    fun setAdbConnectPort(v: Int) = connectPort.set(v)
    val adbPaired: Flow<Boolean> get() = pairedFlow
    fun setAdbPaired(v: Boolean) { paired.set(if (v) 1 else 0); pairedFlow.value = v }
    val adbDaemonPort: Flow<Int> get() = daemonPort.state
    val adbToken: Flow<String> get() = token.state
    fun setAdbToken(v: String) = token.set(v)

    companion object {
        private const val LOOPBACK = "127.0.0.1"
        /** Differs from Androcord's port so both apps can run side by side. */
        const val DEFAULT_ADB_DAEMON_PORT = 49_328
    }
}
