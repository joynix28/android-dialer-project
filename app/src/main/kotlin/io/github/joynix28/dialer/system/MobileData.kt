// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.provider.Settings
import io.github.joynix28.dialer.core.Journal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume

/** Everything here works on mobile data as on Wi-Fi, unless Android or the maker holds this app back. */
object MobileData {
    /** The data saver of Android: closed to this app as soon as it leaves the screen, right when a summary is asked for. */
    fun heldBack(ctx: Context): Boolean = ctx.getSystemService(ConnectivityManager::class.java)?.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED

    fun pages(ctx: Context): List<Intent> = listOf(Intent(Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)), Device.appInfo(ctx))

    enum class Answer { WORKS, NO_SIGNAL, CLOSED }

    /** Goes through the mobile network even when Wi-Fi is there: some makers close it app by app and tell nobody. */
    @SuppressLint("MissingPermission")
    suspend fun test(ctx: Context): Answer = withContext(Dispatchers.IO) {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return@withContext Answer.NO_SIGNAL
        var back: ConnectivityManager.NetworkCallback? = null
        try {
            val n = withTimeoutOrNull(12_000) {
                suspendCancellableCoroutine<Network> { k ->
                    val cb = object : ConnectivityManager.NetworkCallback() { override fun onAvailable(network: Network) { if (k.isActive) k.resume(network) } }
                    back = cb
                    cm.requestNetwork(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), cb)
                }
            } ?: return@withContext Answer.NO_SIGNAL
            val said = runCatching {
                val c = n.openConnection(URL("https://github.com/robots.txt")) as HttpURLConnection
                c.connectTimeout = 10_000; c.readTimeout = 10_000
                try { c.responseCode } finally { c.disconnect() }
            }
            Journal.add("network", "mobile data: ${said.getOrNull() ?: said.exceptionOrNull()?.javaClass?.simpleName}, saver ${heldBack(ctx)}")
            if (said.isSuccess) Answer.WORKS else Answer.CLOSED
        } catch (t: SecurityException) {
            Journal.add("network", "mobile data: ${t.message}"); Answer.CLOSED
        } finally { back?.let { runCatching { cm.unregisterNetworkCallback(it) } } }
    }
}
