// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import dev.lyo.callrec.core.L
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** Finds the port where this phone's own wireless debugging listens. It is announced on the network, like those of the other phones around. */
object AdbDiscovery {
    const val PAIRING = "_adb-tls-pairing._tcp"
    const val CONNECT = "_adb-tls-connect._tcp"

    /** @return the port, null when nothing was announced in [ms]. */
    suspend fun port(context: Context, service: String, ms: Long): Int? {
        val app = context.applicationContext
        val nsd = app.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return null
        val lock = runCatching { (app.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.createMulticastLock("telephone-adb")?.apply { setReferenceCounted(false); acquire() } }.getOrNull()
        val found = CompletableDeferred<Int?>()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onServiceLost(s: NsdServiceInfo) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onStartDiscoveryFailed(type: String, code: Int) { L.w("ADB", "discovery refused: $code"); found.complete(null) }
            override fun onStopDiscoveryFailed(type: String, code: Int) = Unit
            // One listener for each: Android refuses the same one twice.
            @Suppress("DEPRECATION")
            override fun onServiceFound(s: NsdServiceInfo) = runCatching {
                nsd.resolveService(s, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(s: NsdServiceInfo, code: Int) = Unit
                    override fun onServiceResolved(s: NsdServiceInfo) { if (mine(s.host) && open(s.port)) found.complete(s.port) }
                })
            }.let { }
        }
        return try {
            runCatching { nsd.discoverServices(service, NsdManager.PROTOCOL_DNS_SD, listener) }.onFailure { found.complete(null) }
            withTimeoutOrNull(ms) { found.await() }
        } finally {
            runCatching { nsd.stopServiceDiscovery(listener) }
            runCatching { lock?.release() }
        }
    }

    /** Somebody else's phone, on the same Wi-Fi, announces itself just the same. */
    private fun mine(a: InetAddress?): Boolean = a != null && (a.isLoopbackAddress || runCatching { NetworkInterface.getByInetAddress(a) != null }.getOrDefault(false))

    /** An announcement outlives what it announces: a port that can still be taken is not listened to. */
    private fun open(port: Int): Boolean = runCatching { ServerSocket().use { it.reuseAddress = false; it.bind(InetSocketAddress(LOOPBACK, port), 1) } }.isFailure

    const val LOOPBACK = "127.0.0.1"
}
