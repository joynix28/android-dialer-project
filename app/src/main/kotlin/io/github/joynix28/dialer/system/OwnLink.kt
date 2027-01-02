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
import android.os.SystemClock
import android.provider.Settings
import dev.lyo.callrec.adb.AdbDiscovery
import dev.lyo.callrec.adb.AdbLine
import dev.lyo.callrec.adb.AdbManager
import dev.lyo.callrec.aidl.IRecorderService
import dev.lyo.callrec.settings.AppSettings
import dev.lyo.callrec.userservice.RootMain
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Attempt
import io.github.joynix28.dialer.core.LinkWay
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.widget.Widgets
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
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
 *
 * Every step has an end, and so has the whole ([LONGEST], see [Attempt]): a touch on "Start" always starts something.
 */
@SuppressLint("NewApi") // [possible] is asked first
object OwnLink {
    /** Android 11 brought wireless debugging, Android 12 what the service needs. */
    val possible: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /** @param step what it is doing, while it is busy. @param why in our words, what to do about it; null while all is well. */
    data class Status(val busy: Boolean = false, val why: Trouble? = null, val detail: String = "", val step: Step? = null)
    enum class Trouble { WIFI, DEBUGGING, PAIR_AGAIN, NO_ANSWER }
    enum class Step { LOOK, CONNECT, START }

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

    @Volatile private var failedAt = 0L
    private val attempts = Attempt(Graph.scope, LONGEST, { Status(why = Trouble.NO_ANSWER, detail = "${it.javaClass.simpleName} ${it.message.orEmpty()}") }, ::over)

    private fun say(s: String) = io.github.joynix28.dialer.core.Console.add("link", s)

    private fun taken(s: IRecorderService) {
        val b = s.asBinder()
        runCatching { b.linkToDeath({ if (_service.value?.asBinder() === b) { say("our own process ended"); _service.value = null; Graph.recorder.shizuku.recompute(); shown(); soon(Graph.app) } }, 0) }
        _service.value = s
        failedAt = 0
        _status.value = Status()
        Graph.settings.shizukuUsed.value = true
        Graph.recorder.shizuku.recompute()
        shown()
        // What an update or a restart of the phone took away is put back at once.
        Graph.scope.launch { runCatching { Rights.look(Graph.app) } }
    }

    /** How an attempt ended. The service may have come in all the same, by the door. */
    private fun over(said: Status) {
        if (_service.value != null) { _status.value = Status(); return }
        val end = if (said.why == null) Status(why = Trouble.NO_ANSWER, detail = "it ended at once") else said
        failedAt = SystemClock.elapsedRealtime()
        _status.value = end
        say("not there: ${end.why} ${end.detail}")
        // Nothing to touch again once there is one.
        if (end.why == Trouble.WIFI) soon(Graph.app)
        shown()
    }

    /** The widget, the tile and the reminder say whether the link is there: ours counts as much as Shizuku's. */
    private fun shown() { Graph.scope.launch { runCatching { if (_service.value != null) ShizukuWatch.hide(Graph.app); Widgets.refresh(Graph.app); Tiles.refresh(Graph.app) } } }

    /**
     * There, or brought there. Asked every other second by the screens: after a failure it waits a minute, unless
     * [again] says that the user is looking. Whoever asks meanwhile gets the answer of the attempt under way, and
     * leaving a page does not stop it: started twice, or cut half-way, the two would be in each other's way.
     */
    suspend fun open(ctx: Context, again: Boolean = false): Boolean {
        if (_service.value == null) attempt(ctx.applicationContext, again)?.await()
        return _service.value != null
    }

    private fun attempt(ctx: Context, again: Boolean): Deferred<Status>? {
        if (!wanted || !again && !attempts.active && failedAt != 0L && SystemClock.elapsedRealtime() - failedAt < 60_000) return null
        return attempts.join({ _status.value = Status(busy = true) }) { withContext(Dispatchers.IO) { bring(ctx) } }
    }

    /** For those who cannot wait for a Wi-Fi: is it there within [ms]? What was begun goes on behind them. */
    suspend fun within(ctx: Context, ms: Long): Boolean {
        if (_service.value != null) return true
        if (!leads) return false
        val a = attempt(ctx.applicationContext, false) ?: return false
        withTimeoutOrNull(ms.coerceAtLeast(400)) { a.await() }
        return _service.value != null
    }

    /** Shown while it is the one under way: an attempt that was given up stops here. */
    private suspend fun step(s: Step) { currentCoroutineContext().ensureActive(); if (_service.value == null) _status.value = Status(busy = true, step = s) }

    /** @return without a reason when it is there. */
    private suspend fun bring(ctx: Context): Status {
        // One is there already, perhaps since before the last update.
        step(Step.LOOK)
        val made = await(4_000) { rings(ctx, "service", it, 4_000) }
        if (made == VERSION) return Status()
        if (made != null) {
            say("version $made of our own process, replaced by $VERSION")
            if (await(14_000) { rings(ctx, "again", it, 4_000) } == VERSION) return Status()
        }
        if (!onWifi(ctx) && !wireless(ctx) && plain() == null) return Status(why = Trouble.WIFI)
        val adb = AdbManager.getInstance(ctx)
        var ours = false
        var last = Status(why = Trouble.NO_ANSWER)
        try {
            // The first command after a pairing may be lost, on some phones the first ones. Each on a line of its own.
            for (n in 1..TRIES) {
                step(Step.CONNECT)
                // Looked at each time: Shizuku switches it off behind itself when both start with the phone.
                if (switch(ctx)) ours = true
                val (line, no) = connect(ctx, adb)
                if (line == null) {
                    last = no
                    if (no.why == Trouble.WIFI || no.why == Trouble.DEBUGGING) return no
                    // The phone may need a moment to know the key it has just been given.
                    if (no.why == Trouble.PAIR_AGAIN && n > 2) return no
                } else {
                    step(Step.START)
                    last = Status(why = Trouble.NO_ANSWER)
                    val came = try { await(12_000) { start(ctx, line, it, n) } } finally { line.close() }
                    if (came == VERSION) return started(ctx)
                }
                // One of the earlier ones came late: it is there, and waits at its bell.
                if (await(3_000) { rings(ctx, "service", it, 3_000) } == VERSION) return started(ctx)
                // On, and deaf: off and on again, as its own page would have the user do.
                if (n == 2 && last.why == Trouble.NO_ANSWER && canSwitch(ctx) && usbDebugging(ctx) && onWifi(ctx) && wireless(ctx)) { say("wireless debugging off and on again"); put(ctx, WIRELESS, 0); delay(1_200) }
                delay(400L * n)
            }
            return last
        } finally { if (ours && usbDebugging(ctx)) put(ctx, WIRELESS, 0) }
    }

    private fun started(ctx: Context): Status {
        say("started")
        // From now on it can do so by itself.
        if (!canSwitch(ctx)) say("protected settings: " + runCatching { _service.value?.setUp("secure") }.getOrElse { it.message }.orEmpty().ifEmpty { "allowed" })
        return Status()
    }

    /** Blocking. @return false when nothing will come of it. */
    private fun start(ctx: Context, line: AdbLine, ticket: String, n: Int): Boolean {
        // What would still hold the door without answering goes first, but not one that is only slow.
        val said = line.shell(RootMain.command(ctx.packageName, ticket, port(ctx), memory.word, replace = n == 1 || n == TRIES), 9_000)
        if (RootMain.HANDED in said && "not ${RootMain.HANDED}" !in said) return true
        say("try $n: ${said.takeLast(300).ifEmpty { "nothing said" }}")
        // Silent, it may still be on its way.
        return said.isEmpty()
    }

    /**
     * Asks with [ask], and waits for a service to come in by the door of the app: it may well come before the asking is over,
     * and then that is enough. One of the right version is taken at once.
     * @return the version of what came, null when nobody did.
     */
    private suspend fun await(ms: Long, ask: (String) -> Boolean): Int? = coroutineScope {
        val ticket = UUID.randomUUID().toString()
        val came = CompletableDeferred<IRecorderService?>()
        RootDoor.waiting[ticket] = { b: IBinder -> came.complete(IRecorderService.Stub.asInterface(b)) }
        val asking = launch {
            val hope = try { runInterruptible { ask(ticket) } } catch (e: CancellationException) { throw e } catch (e: Exception) { say("refused: ${e.javaClass.simpleName} ${e.message}"); false }
            if (!hope) came.complete(null)
        }
        try {
            val s = withTimeoutOrNull(ms) { came.await() } ?: return@coroutineScope null
            val v = runCatching { s.version }.getOrDefault(-1)
            if (v == VERSION) taken(s)
            // The shell that started it is left to finish: gone too soon, it would take it along on some phones.
            withTimeoutOrNull(2_500) { asking.join() }
            v
        } finally { RootDoor.waiting.remove(ticket); asking.cancel() }
    }

    /** @return true when the one who lives there is ours and does it. */
    private fun rings(ctx: Context, what: String, ticket: String, ms: Int): Boolean {
        val said = ask(ctx, what, ticket, ms) ?: return false
        return said.startsWith("yes").also { if (!it) say("$what: the one at the door says $said") }
    }

    /** Rings at the door of a process that is already there. @return its answer, null when nobody lives there. */
    private fun ask(ctx: Context, what: String, ticket: String, ms: Int): String? = runCatching {
        Socket().use { s ->
            s.connect(InetSocketAddress("127.0.0.1", port(ctx)), 700)
            s.soTimeout = ms
            s.getOutputStream().apply { write("$what ${memory.word} $ticket\n".toByteArray()); flush() }
            s.getInputStream().bufferedReader().readLine()
        }
    }.getOrNull()

    // --- The debugging of the phone

    /** @return a line to it, or why there is none. */
    private suspend fun connect(ctx: Context, adb: AdbManager): Pair<AdbLine?, Status> {
        suspend fun reach(port: Int, ms: Long, strict: Boolean = false): Result<AdbLine> =
            try { Result.success(runInterruptible { adb.open(port, ms, strict) }) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
        plain()?.let { p -> reach(p, 2_500, strict = true).onSuccess { return it to Status() } }
        val old = memory.connectPort
        if (old > 0) reach(old, 3_000).onSuccess { return it to Status() }
        val port = AdbDiscovery.port(ctx, AdbDiscovery.CONNECT, 8_000)
            ?: return null to Status(why = if (!onWifi(ctx)) Trouble.WIFI else if (!wireless(ctx)) Trouble.DEBUGGING else Trouble.NO_ANSWER, detail = "no port")
        memory.connectPort = port
        val why = reach(port, 6_000).fold({ return it to Status() }, { it })
        say("port $port: ${why.javaClass.simpleName} ${why.message}")
        // The phone has forgotten our key: only a new pairing helps.
        val lost = generateSequence(why) { it.cause }.any { it.javaClass.simpleName.contains("Pairing") || it is javax.net.ssl.SSLException }
        return null to Status(why = if (lost) Trouble.PAIR_AGAIN else Trouble.NO_ANSWER, detail = why.message.orEmpty())
    }

    /** Where the debugging listens without Wi-Fi as well, when somebody asked it to ("adb tcpip", or Shizuku does). */
    @SuppressLint("PrivateApi")
    private fun plain(): Int? = runCatching { Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, "service.adb.tcp.port") as String }.getOrNull()?.toIntOrNull()?.takeIf { it > 0 }

    /**
     * Pairs with the six digits the phone shows, then starts. @param accepted the code was the right one.
     * @return what was wrong with the code, null when it was taken: [service] and [status] tell the rest.
     */
    suspend fun pair(ctx: Context, port: Int, code: String, accepted: () -> Unit = {}): String? = withContext(Dispatchers.IO) {
        val no = try { if (runInterruptible { AdbManager.getInstance(ctx).pairLocal(port, code, 15_000) }) null else "refused" } catch (e: CancellationException) { throw e } catch (e: Exception) { e.message ?: e.javaClass.simpleName }
        if (no != null) { say("pairing on port $port refused: $no"); return@withContext no }
        say("paired")
        memory.setPaired(true)
        if (Graph.settings.linkWay.value == LinkWay.SHIZUKU) Graph.settings.linkWay.value = LinkWay.AUTO
        accepted()
        // Whatever began before the phone knew the key starts over.
        attempts.drop(Status())
        failedAt = 0
        open(ctx, again = true)
        null
    }

    /** The phone keeps our key in its own list, where it can be removed; the app stops using it. */
    suspend fun forget(ctx: Context) = withContext(Dispatchers.IO) {
        memory.setPaired(false)
        attempts.drop(Status())
        ask(ctx, "end", "end", 3_000)
        _service.value = null
        _status.value = Status()
        ctx.getSystemService(JobScheduler::class.java)?.cancel(JOB)
        Graph.recorder.shizuku.recompute()
        shown()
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

    /** Wireless debugging, switched on when it is off and the app may. @return true when the app did it. */
    private suspend fun switch(ctx: Context): Boolean {
        // Without Wi-Fi Android switches it off again at once.
        if (wireless(ctx) || !onWifi(ctx) || !put(ctx, WIRELESS, 1)) return false
        say("wireless debugging switched on")
        var ms = 0
        while (ms < 3_000 && !wireless(ctx)) { delay(100); ms += 100 }
        delay(600)
        return true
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

    /** Only on the phone itself. Another one than the first link used, whose process may still be running; the beta has its own, both may be installed. */
    private fun port(ctx: Context): Int = if (ctx.packageName.endsWith(".beta")) 49_330 else 49_329

    private const val WIRELESS = "adb_wifi_enabled"
    private const val JOB = 7304
    private const val TRIES = 4
    /** All the tries together. Nothing that works has ever taken a quarter of it. */
    private const val LONGEST = 75_000L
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
