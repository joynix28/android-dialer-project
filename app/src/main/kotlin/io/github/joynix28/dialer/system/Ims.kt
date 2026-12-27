// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import dev.lyo.callrec.aidl.IRecorderService
import io.github.joynix28.dialer.Graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Calling over Wi-Fi and over 4G. Android reserves these switches to its own settings: Shizuku reaches them. */
object Ims {
    data class State(val wifi: Boolean?, val volte: Boolean?)

    /** Null when Shizuku is not there: the page then only offers the system settings. */
    suspend fun read(subId: Int): State? = use { s ->
        fun flag(what: Int) = when (s.getImsSetting(subId, what)) { 1 -> true; 0 -> false; else -> null }
        State(flag(0), flag(1)).takeIf { it.wifi != null || it.volte != null }
    }

    suspend fun setWifi(subId: Int, on: Boolean): Boolean = use { it.setImsSetting(subId, 0, on) } ?: false
    suspend fun setVolte(subId: Int, on: Boolean): Boolean = use { it.setImsSetting(subId, 1, on) } ?: false

    private suspend fun <T> use(block: (IRecorderService) -> T): T? = withContext(Dispatchers.IO) {
        if (!Graph.recorder.privilegedSupported || ShizukuWatch.state(Graph.app) != ShizukuWatch.State.READY) return@withContext null
        runCatching {
            Graph.recorder.shizuku.recompute()
            withTimeoutOrNull(4_000) { Graph.recorder.shizuku.service.first { it != null } }?.let(block)
        }.getOrNull()
    }
}
