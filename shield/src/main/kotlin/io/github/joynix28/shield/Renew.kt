// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.shield

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import io.github.joynix28.dialer.core.Journal
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** New versions of this app, from the releases of the project. Installed over this one: Android refuses any other signature, and so does [check]. */
object Renew {
    private const val LIST = "https://api.github.com/repos/joynix28/yet-another-dialer/releases?per_page=50"
    const val TAG = "protector-v"

    class Release(val version: String, val url: String, val size: Long)
    enum class State { NOTHING, LOOKING, LATEST, FOUND, FETCHING, INSTALLING, FAILED }
    val state = MutableStateFlow(State.NOTHING)
    val part = MutableStateFlow(0f)
    var release: Release? = null
        private set

    private fun newer(a: String, b: String): Boolean {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }; val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) { val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }; if (d != 0) return d > 0 }
        return false
    }

    private fun connect(url: String) = (URL(url).openConnection() as HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 30_000 }

    suspend fun look() = withContext(Dispatchers.IO) {
        if (state.value in setOf(State.LOOKING, State.FETCHING, State.INSTALLING)) return@withContext
        state.value = State.LOOKING
        runCatching {
            val a = JSONArray(connect(LIST).apply { setRequestProperty("Accept", "application/vnd.github+json") }.inputStream.use { it.readBytes().decodeToString() })
            release = (0 until a.length()).map { a.getJSONObject(it) }.filter { !it.optBoolean("draft") && it.getString("tag_name").startsWith(TAG) }.mapNotNull { r ->
                val f = r.getJSONArray("assets"); (0 until f.length()).map { f.getJSONObject(it) }.firstOrNull { it.getString("name").endsWith(".apk") }?.let { Release(r.getString("tag_name").removePrefix(TAG), it.getString("browser_download_url"), it.optLong("size")) }
            }.filter { newer(it.version, BuildConfig.VERSION_NAME) }.reduceOrNull { x, y -> if (newer(y.version, x.version)) y else x }
            Shield.looked = System.currentTimeMillis()
            state.value = if (release == null) State.LATEST else State.FOUND
        }.onFailure { Journal.add("update", "${it.javaClass.simpleName} ${it.message}", true); state.value = State.FAILED }
        Unit
    }

    suspend fun daily(ctx: Context) {
        if (System.currentTimeMillis() - Shield.looked in 0 until 20 * 3_600_000L) return
        look()
        if (state.value == State.FAILED) state.value = State.NOTHING
    }

    suspend fun install(ctx: Context) = withContext(Dispatchers.IO) {
        val r = release ?: return@withContext
        val f = File(ctx.cacheDir, "update.apk")
        runCatching {
            state.value = State.FETCHING; part.value = 0f
            connect(r.url).inputStream.use { i -> f.outputStream().use { o -> val b = ByteArray(1 shl 16); var got = 0L; while (true) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); got += n; part.value = (got.toFloat() / r.size.coerceAtLeast(1)).coerceAtMost(1f) } } }
            check(check(ctx, f)) { "not this app, not newer, or of another hand" }
            state.value = State.INSTALLING
            val pi = ctx.packageManager.packageInstaller
            pi.mySessions.forEach { runCatching { pi.abandonSession(it.sessionId) } }
            val id = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(ctx.packageName); setSize(f.length()); setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED) })
            pi.openSession(id).use { s ->
                s.openWrite("base.apk", 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o) }; s.fsync(o) }
                s.commit(PendingIntent.getBroadcast(ctx, 7, Intent(ctx, Renewed::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE).intentSender)
            }
        }.onFailure { Journal.add("update", "${it.javaClass.simpleName} ${it.message}", true); state.value = State.FAILED }
        Unit
    }

    private fun check(ctx: Context, f: File): Boolean {
        val pm = ctx.packageManager
        val new = pm.getPackageArchiveInfo(f.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: return false
        val now = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        fun hands(p: PackageInfo) = p.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
        return new.packageName == ctx.packageName && new.longVersionCode > now.longVersionCode && hands(new).isNotEmpty() && hands(new) == hands(now)
    }
}

class Renewed : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val s = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION") val ask = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else intent.getParcelableExtra(Intent.EXTRA_INTENT)
                ask?.let { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                Renew.state.value = Renew.State.FOUND
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_FAILURE_ABORTED -> Renew.state.value = Renew.State.FOUND
            else -> { Journal.add("update", "refused $s ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}", true); Renew.state.value = Renew.State.FAILED }
        }
    }
}
