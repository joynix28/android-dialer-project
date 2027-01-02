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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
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
        val seen = Channel<NsdServiceInfo>(Channel.UNLIMITED)
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onServiceLost(s: NsdServiceInfo) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onStartDiscoveryFailed(type: String, code: Int) { L.w("ADB", "discovery refused: $code"); seen.close() }
            override fun onStopDiscoveryFailed(type: String, code: Int) = Unit
            override fun onServiceFound(s: NsdServiceInfo) { seen.trySend(s) }
        }
        return try {
            runCatching { nsd.discoverServices(service, NsdManager.PROTOCOL_DNS_SD, listener) }.onFailure { L.w("ADB", "discovery: ${it.message}"); seen.close() }
            withTimeoutOrNull(ms) {
                // One after the other: Android refuses two at a time, and the right one was sometimes the second.
                for (s in seen) address(nsd, s)?.let { if (mine(it.host) && open(it.port)) return@withTimeoutOrNull it.port }
                null
            }
        } finally {
            runCatching { nsd.stopServiceDiscovery(listener) }
            runCatching { lock?.release() }
        }
    }

    private class Found(val host: InetAddress?, val port: Int)

    private suspend fun address(nsd: NsdManager, s: NsdServiceInfo): Found? {
        repeat(5) {
            val said = CompletableDeferred<Any>()
            // One listener for each: Android refuses the same one twice.
            @Suppress("DEPRECATION")
            runCatching {
                nsd.resolveService(s, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(s: NsdServiceInfo, code: Int) { said.complete(code) }
                    override fun onServiceResolved(s: NsdServiceInfo) { said.complete(Found(s.host, s.port)) }
                })
            }.onFailure { return null }
            val r = withTimeoutOrNull(2_500) { said.await() }
            if (r is Found) return r
            // Another app is being answered: again in a moment.
            if (r != NsdManager.FAILURE_ALREADY_ACTIVE) return null
            delay(200)
        }
        return null
    }

    /** Somebody else's phone, on the same Wi-Fi, announces itself just the same. */
    private fun mine(a: InetAddress?): Boolean = a != null && (a.isLoopbackAddress || runCatching { NetworkInterface.getByInetAddress(a) != null }.getOrDefault(false))

    /** An announcement outlives what it announces: a port that can still be taken is not listened to. */
    private fun open(port: Int): Boolean = runCatching { ServerSocket().use { it.reuseAddress = false; it.bind(InetSocketAddress(LOOPBACK, port), 1) } }.isFailure

    const val LOOPBACK = "127.0.0.1"
}
