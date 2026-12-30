// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import dev.lyo.callrec.adb.AdbDiscovery
import dev.lyo.callrec.adb.AdbManager
import dev.lyo.callrec.aidl.IRecorderService
import dev.lyo.callrec.settings.AppSettings
import dev.lyo.callrec.userservice.RootMain
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.LinkWay
import io.github.joynix28.dialer.core.Logbook
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

/**
 * What Shizuku does, done by the app itself: the very same privileged service, started through the wireless debugging
 * of this phone. Paired once, on the phone, without a computer. From then on the service lives by itself: it goes on
 * without the app and without Wi-Fi, and opens to the app when it rings (see Doorbell in RootMain).
 *
 * Android ends it at each restart of the phone. Allowed once to change protected settings, the app then switches the
 * wireless debugging on by itself at the first Wi-Fi, starts the service, and puts the switch back as it was.
 */
@SuppressLint("NewApi") // [possible] is asked first
object OwnLink {
    /** Android 11 brought wireless debugging, Android 12 what the service needs. */
    val possible: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /** @param why in our words, what to do about it; null while all is well. */
    data class Status(val busy: Boolean = false, val why: Trouble? = null, val detail: String = "")
    enum class Trouble { WIFI, DEBUGGING, PAIR_AGAIN, NO_ANSWER }

    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status
    private val _service = MutableStateFlow<IRecorderService?>(null)
    val service: StateFlow<IRecorderService?> = _service

    private val memory: AppSettings by lazy { AppSettings(Graph.app) }
    val paired: StateFlow<Boolean> get() = memory.paired

    val wanted: Boolean get() = possible && paired.value && Graph.settings.linkWay.value != LinkWay.SHIZUKU
    /** Before Shizuku: by choice, or because Shizuku could not help now. */
    val leads: Boolean get() = wanted && (Graph.settings.linkWay.value == LinkWay.OWN || !shizukuHelps())

    private fun shizukuHelps() = runCatching { Shizuku.pingBinder() && Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    private val lock = Mutex()
    @Volatile private var failedAt = 0L

    private fun say(s: String) = io.github.joynix28.dialer.core.Console.add("link", s)

    private fun taken(s: IRecorderService) {
        val b = s.asBinder()
        runCatching { b.linkToDeath({ if (_service.value?.asBinder() === b) { say("our own process ended"); _service.value = null; Graph.recorder.shizuku.recompute(); soon(Graph.app) } }, 0) }
        _service.value = s
        failedAt = 0
        _status.value = Status()
        Graph.recorder.shizuku.recompute()
    }

    /**
     * There, or brought there. Asked every other second by the screens: after a failure it waits a minute, unless
     * [again] says that the user is looking. Off the main thread by itself.
     */
    suspend fun open(ctx: Context, again: Boolean = false): Boolean {
        if (_service.value != null) return true
        if (!wanted || !again && failedAt != 0L && System.currentTimeMillis() - failedAt < 60_000) return false
        return lock.withLock {
            if (_service.value != null) return@withLock true
            _status.value = Status(busy = true)
            withContext(Dispatchers.IO) {
                val why = runCatching { bring(ctx) }.getOrElse { say("${it.javaClass.simpleName} ${it.message}"); Status(why = Trouble.NO_ANSWER, detail = it.message.orEmpty()) }
                if (why == null) { Graph.settings.shizukuUsed.value = true; true }
                else { failedAt = System.currentTimeMillis(); _status.value = why; say("not there: ${why.why} ${why.detail}"); false }
            }
        }
    }

    private var trying: Job? = null

    /** For those who cannot wait for a Wi-Fi: is it there within [ms]? What was begun goes on behind them. */
    suspend fun within(ctx: Context, ms: Long): Boolean {
        if (_service.value != null) return true
        if (!leads) return false
        val j = synchronized(this) { trying?.takeIf { it.isActive } ?: Graph.scope.launch { open(ctx) }.also { trying = it } }
        withTimeoutOrNull(ms.coerceAtLeast(400)) { j.join() }
        return _service.value != null
    }

    /** @return null when it is there. */
    private suspend fun bring(ctx: Context): Status? {
        // One is there already, perhaps since before the last update.
        var made: Int? = null
        if (await(3_000) { t -> made = ask("service", t)?.split(' ')?.takeIf { it[0] == "yes" }?.getOrNull(1)?.toIntOrNull(); made == VERSION }) return null
        if (made != null && made != VERSION) {
            say("version $made of our own process, replaced by $VERSION")
            if (await { ask("again", it)?.startsWith("yes") == true }) return null
        }
        if (!onWifi(ctx) && !wireless(ctx)) return Status(why = Trouble.WIFI)
        val had = switch(ctx)
        try {
            val adb = AdbManager.getInstance(ctx)
            connect(ctx, adb)?.let { return it }
            // A second try from a copy would bring nothing: what the shell may read of an app, it may run.
            val there = await { ticket -> adb.shell(RootMain.command(ctx.packageName, ticket, PORT, memory.word)).onFailure { say("command refused: ${it.message}") }.isSuccess }
            runCatching { adb.disconnect() }
            if (!there) return Status(why = Trouble.NO_ANSWER)
            say("started")
            // From now on it can do so by itself.
            if (!canSwitch(ctx)) say("protected settings: " + runCatching { _service.value?.setUp("secure") }.getOrElse { it.message }.orEmpty().ifEmpty { "allowed" })
            return null
        } finally { if (had == false && usbDebugging(ctx)) put(ctx, WIRELESS, 0) }
    }

    /** Asks with [ask], then waits for our service to come in by the door of the app. */
    private suspend fun await(ms: Long = 12_000, ask: (String) -> Boolean): Boolean {
        val ticket = UUID.randomUUID().toString()
        val came = CompletableDeferred<IRecorderService>()
        RootDoor.waiting[ticket] = { b: IBinder -> came.complete(IRecorderService.Stub.asInterface(b)) }
        try {
            if (!ask(ticket)) return false
            val s = withTimeoutOrNull(ms) { came.await() } ?: return false
            taken(s)
            return true
        } finally { RootDoor.waiting.remove(ticket) }
    }

    /** Rings at the door of a process that is already there. @return its answer, null when nobody lives there. */
    private fun ask(what: String, ticket: String): String? = runCatching {
        Socket().use { s ->
            s.connect(InetSocketAddress("127.0.0.1", PORT), 700)
            s.soTimeout = 8_000
            s.getOutputStream().apply { write("$what ${memory.word} $ticket\n".toByteArray()); flush() }
            s.getInputStream().bufferedReader().readLine()
        }
    }.getOrNull()

    // --- The debugging of the phone

    private suspend fun connect(ctx: Context, adb: AdbManager): Status? {
        if (runCatching { adb.isConnected }.getOrDefault(false)) return null
        fun to(port: Int): Throwable? = adb.connectLocal(AdbDiscovery.LOOPBACK, port).let { r -> if (r.getOrDefault(false)) null else r.exceptionOrNull() ?: IllegalStateException("refused") }
        val old = memory.connectPort
        if (old > 0 && to(old) == null) return null
        val port = AdbDiscovery.port(ctx, AdbDiscovery.CONNECT, 9_000)
            ?: return Status(why = if (!onWifi(ctx)) Trouble.WIFI else if (!wireless(ctx)) Trouble.DEBUGGING else Trouble.NO_ANSWER)
        memory.connectPort = port
        val why = to(port) ?: return null
        say("port $port: ${why.javaClass.simpleName} ${why.message}")
        // The phone has forgotten our key: only a new pairing helps.
        val lost = generateSequence(why) { it.cause }.any { it.javaClass.simpleName.contains("Pairing") || it is javax.net.ssl.SSLException }
        return Status(why = if (lost) Trouble.PAIR_AGAIN else Trouble.NO_ANSWER, detail = why.message.orEmpty())
    }

    /** Pairs with the six digits the phone shows, then starts. @return what went wrong, null when it works. */
    suspend fun pair(ctx: Context, port: Int, code: String): String? = withContext(Dispatchers.IO) {
        val adb = AdbManager.getInstance(ctx)
        val r = adb.pairLocal(AdbDiscovery.LOOPBACK, port, code)
        if (!r.getOrDefault(false)) return@withContext (r.exceptionOrNull()?.message ?: "refused").also { say("pairing on port $port refused: $it") }
        say("paired")
        memory.setPaired(true)
        if (Graph.settings.linkWay.value == LinkWay.SHIZUKU) Graph.settings.linkWay.value = LinkWay.AUTO
        failedAt = 0
        open(ctx, again = true)
        null
    }

    /** The phone keeps our key in its own list, where it can be removed; the app stops using it. */
    suspend fun forget(ctx: Context) = withContext(Dispatchers.IO) {
        ask("end", "end")
        memory.setPaired(false)
        _service.value = null
        _status.value = Status()
        ctx.getSystemService(JobScheduler::class.java)?.cancel(JOB)
        Graph.recorder.shizuku.recompute()
    }

    fun wireless(ctx: Context): Boolean = Settings.Global.getInt(ctx.contentResolver, WIRELESS, 0) == 1
    /** What keeps our process alive once the wireless one is off. No cable is needed. */
    fun usbDebugging(ctx: Context): Boolean = Settings.Global.getInt(ctx.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
    fun developer(ctx: Context): Boolean = Settings.Global.getInt(ctx.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
    fun canSwitch(ctx: Context): Boolean = Health.granted(ctx, Manifest.permission.WRITE_SECURE_SETTINGS)
    fun onWifi(ctx: Context): Boolean = runCatching { val cm = ctx.getSystemService(ConnectivityManager::class.java); cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true } }.getOrDefault(false)

    private fun put(ctx: Context, key: String, v: Int): Boolean = canSwitch(ctx) && runCatching { Settings.Global.putInt(ctx.contentResolver, key, v) }.onFailure { say("$key: ${it.message}") }.getOrDefault(false)

    /** Asked for by the user on the page of the link. */
    fun useUsb(ctx: Context): Boolean = put(ctx, Settings.Global.ADB_ENABLED, 1)

    /** Wireless debugging, switched on when the app may. @return how it was. */
    private suspend fun switch(ctx: Context): Boolean {
        val had = wireless(ctx)
        // Without Wi-Fi Android switches it off again at once.
        if (had || !onWifi(ctx) || !put(ctx, WIRELESS, 1)) return had
        say("wireless debugging switched on")
        var ms = 0
        while (ms < 3_000 && !wireless(ctx)) { delay(100); ms += 100 }
        delay(600)
        return false
    }

    // --- By itself after a restart of the phone

    /** At the next Wi-Fi, whether it leads to the internet or not. */
    fun soon(ctx: Context, minutes: Int = 0) {
        if (!wanted || _service.value != null) return
        val wifi = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        ctx.getSystemService(JobScheduler::class.java)?.schedule(
            JobInfo.Builder(JOB, ComponentName(ctx, OwnLinkJob::class.java)).setRequiredNetwork(wifi).setMinimumLatency(TimeUnit.MINUTES.toMillis(minutes.toLong())).setBackoffCriteria(60_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL).build(),
        )
    }

    private const val WIRELESS = "adb_wifi_enabled"
    private const val JOB = 7304
    /** Only on the phone itself. Another one than the first link used, whose process may still be running. */
    private const val PORT = 49_329
    private const val VERSION = dev.lyo.callrec.userservice.BuildConfig.VERSION_CODE_USERSERVICE
}

class OwnLinkJob : JobService() {
    private var job: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        job = Graph.scope.launch {
            val ok = runCatching { OwnLink.open(applicationContext, again = true) }.getOrDefault(false)
            Logbook.add("link", if (ok) "there again by itself" else "not yet: ${OwnLink.status.value.why}")
            runCatching { ShizukuWatch.check(applicationContext) }
            // What only the user can do is not tried all day long.
            jobFinished(params, !ok && OwnLink.wanted && OwnLink.canSwitch(applicationContext) && OwnLink.status.value.why != OwnLink.Trouble.PAIR_AGAIN)
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean { job?.cancel(); return true }
}
