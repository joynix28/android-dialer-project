// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import io.github.joynix28.dialer.BuildConfig
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.ai.Http
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.UpdateMode
import io.github.joynix28.dialer.core.Versions
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.ui.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/**
 * New versions, from the releases of the project: looked for once a day, fetched and installed over this one when the
 * user says so. Android keeps the settings, the lists and the recordings of an app that is replaced by a newer one
 * bearing the same signature, and refuses any other; the signature is also checked here, before anything is asked.
 */
object Updates {
    private const val URL_RELEASES = "https://api.github.com/repos/joynix28/yet-another-dialer/releases?per_page=30"
    private const val DAY = 20L * 3600 * 1000

    class Release(val version: String, val url: String, val size: Long, val page: String)
    enum class Problem { NETWORK, FILE, SIGNATURE, INSTALL }
    sealed interface State {
        data object Unknown : State
        data object Looking : State
        data object Latest : State
        class Found(val release: Release) : State
        class Fetching(val release: Release, val part: Float) : State
        /** Handed to Android, which may ask its own question. */
        class Installing(val release: Release) : State
        class Failed(val release: Release?, val why: Problem) : State
    }

    private val _state = MutableStateFlow<State>(State.Unknown)
    val state: StateFlow<State> = _state
    private var work: Job? = null

    private val beta get() = Versions.isBeta(BuildConfig.VERSION_NAME)

    /** A store that installed the app is the one that renews it. */
    fun byStore(ctx: Context): Boolean = runCatching {
        val pm = ctx.packageManager
        val from = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) pm.getInstallSourceInfo(ctx.packageName).installingPackageName else @Suppress("DEPRECATION") pm.getInstallerPackageName(ctx.packageName)
        from in setOf("org.fdroid.fdroid", "com.android.vending")
    }.getOrDefault(false)

    val release: Release? get() = when (val s = _state.value) { is State.Found -> s.release; is State.Fetching -> s.release; is State.Installing -> s.release; is State.Failed -> s.release; else -> null }

    /** Blocking. */
    private fun fetchList(): Release? {
        val a = JSONArray(Http.send("GET", URL_RELEASES, mapOf("Accept" to "application/vnd.github+json"), timeoutMs = 20_000).body)
        val all = (0 until a.length()).mapNotNull { i ->
            val r = a.getJSONObject(i)
            val files = r.getJSONArray("assets")
            val apk = (0 until files.length()).map { files.getJSONObject(it) }.firstOrNull { it.getString("name").endsWith(".apk") }
            if (r.optBoolean("draft") || apk == null) null else Release(r.getString("tag_name").removePrefix("v"), apk.getString("browser_download_url"), apk.optLong("size"), r.optString("body"))
        }
        return Versions.best(all, BuildConfig.VERSION_NAME, beta) { it.version }
    }

    private fun busy() = _state.value.let { it is State.Looking || it is State.Fetching || it is State.Installing }

    suspend fun look() {
        if (busy()) return
        val before = _state.value
        _state.value = State.Looking
        _state.value = withContext(Dispatchers.IO) {
            try {
                val r = fetchList()
                Graph.settings.updateLooked.value = System.currentTimeMillis().toString()
                Journal.add("update", if (r == null) "nothing newer than ${BuildConfig.VERSION_NAME}" else "${r.version} is there")
                if (r == null) State.Latest else State.Found(r)
            } catch (e: CancellationException) { _state.value = before; throw e
            } catch (e: Exception) { Journal.add("update", "look: ${e.message}"); State.Failed(null, Problem.NETWORK) }
        }
    }

    /** Once a day at most, from the daily job or when the app starts. */
    suspend fun daily(ctx: Context) {
        val s = Graph.settings
        if (s.updateMode.value == UpdateMode.OFF || byStore(ctx)) return
        if (System.currentTimeMillis() - (s.updateLooked.value.toLongOrNull() ?: 0) in 0 until DAY) return
        look()
        val r = (_state.value as? State.Found)?.release ?: run { if (_state.value is State.Failed) _state.value = State.Unknown; return }
        // By itself: without a call, without anybody looking at the app, and not on the user's mobile data.
        if (s.updateMode.value == UpdateMode.SELF && silent(ctx) && !MainActivity.shown.value && free(ctx) && !ctx.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered) { install(ctx, r); return }
        if (s.updateTold.value != r.version) { s.updateTold.value = r.version; Notices.update(ctx, r.version) }
    }

    /** Android 12 lets an app renew itself without a question, once the user has allowed it to install. */
    fun silent(ctx: Context): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && allowed(ctx)
    fun allowed(ctx: Context): Boolean = runCatching { ctx.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    fun free(ctx: Context): Boolean = CallManager.ui.value.calls.isEmpty() && ctx.getSystemService(android.media.AudioManager::class.java).mode == android.media.AudioManager.MODE_NORMAL

    fun start(ctx: Context, r: Release) {
        if (busy()) return
        val app = ctx.applicationContext
        work = Graph.scope.launch(Dispatchers.IO) { install(app, r) }
    }

    fun cancel() { work?.cancel(); work = null; release?.let { _state.value = State.Found(it) } }

    private suspend fun install(ctx: Context, r: Release) = withContext(Dispatchers.IO) {
        _state.value = State.Fetching(r, 0f)
        val f = File(ctx.cacheDir, "update.apk")
        try {
            download(r, f)
            val why = check(ctx, f)
            if (why != null) { f.delete(); _state.value = State.Failed(r, why); return@withContext }
            // A call that came meanwhile must not be cut.
            if (!free(ctx)) { _state.value = State.Found(r); return@withContext }
            _state.value = State.Installing(r)
            commit(ctx, f)
        } catch (e: CancellationException) { f.delete(); throw e
        } catch (e: IOException) { Journal.add("update", "fetch: ${e.message}"); _state.value = State.Failed(r, Problem.NETWORK)
        } catch (e: Exception) { Journal.add("update", "install: $e"); _state.value = State.Failed(r, Problem.INSTALL) }
    }

    private suspend fun download(r: Release, f: File) {
        val c = URL(r.url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000; c.readTimeout = 30_000
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val all = c.contentLengthLong.takeIf { it > 0 } ?: r.size
            var got = 0L; var told = 0
            c.inputStream.use { i -> f.outputStream().use { o ->
                val b = ByteArray(64 * 1024)
                while (true) {
                    val n = i.read(b); if (n < 0) break
                    coroutineContext.ensureActive()
                    o.write(b, 0, n); got += n
                    val pc = if (all > 0) (got * 100 / all).toInt() else 0
                    if (pc != told) { told = pc; _state.value = State.Fetching(r, pc / 100f) }
                }
            } }
            if (all > 0 && got != all) throw IOException("$got of $all bytes")
        } finally { c.disconnect() }
    }

    /** @return null when it is this app, newer, signed by the same hand. */
    private fun check(ctx: Context, f: File): Problem? {
        val pm = ctx.packageManager
        val signs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0
        val new = pm.getPackageArchiveInfo(f.path, signs) ?: return Problem.FILE
        val now = pm.getPackageInfo(ctx.packageName, signs)
        if (new.packageName != ctx.packageName || new.longVersionCode <= now.longVersionCode) { Journal.add("update", "${new.packageName} ${new.longVersionCode} over ${now.longVersionCode}"); return Problem.FILE }
        fun hands(p: PackageInfo) = p.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet().orEmpty()
        val h = hands(new)
        return if (h.isEmpty() || h != hands(now)) Problem.SIGNATURE else null
    }

    private fun commit(ctx: Context, f: File) {
        val pi = ctx.packageManager.packageInstaller
        // What an earlier attempt left behind.
        pi.mySessions.forEach { runCatching { pi.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName); setSize(f.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("base.apk", 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o) }; s.fsync(o) }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            s.commit(PendingIntent.getBroadcast(ctx, 71, Intent(ctx, UpdateReceiver::class.java), flags).intentSender)
        }
    }

    internal fun answered(ctx: Context, i: Intent) {
        val r = release ?: Release("", "", 0, "")
        when (val status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION") val ask = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) i.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) else i.getParcelableExtra(Intent.EXTRA_INTENT)
                // Behind another app Android opens nothing: the notification leads back to the page, which has the button.
                if (ask != null && MainActivity.shown.value) runCatching { ctx.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } else Notices.update(ctx, r.version)
                _state.value = State.Found(r)
            }
            PackageInstaller.STATUS_SUCCESS -> Journal.add("update", "done")
            PackageInstaller.STATUS_FAILURE_ABORTED -> _state.value = State.Found(r)
            else -> { Journal.add("update", "refused $status ${i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}"); _state.value = State.Failed(r, Problem.INSTALL) }
        }
    }

    /** The new version runs for the first time. */
    fun replaced(ctx: Context) {
        runCatching { File(ctx.cacheDir, "update.apk").delete() }
        Journal.add("update", "now ${BuildConfig.VERSION_NAME}")
        if (Graph.settings.updateMode.value != UpdateMode.OFF) Notices.updated(ctx, BuildConfig.VERSION_NAME)
    }
}

class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Updates.answered(context.applicationContext, intent)
}
