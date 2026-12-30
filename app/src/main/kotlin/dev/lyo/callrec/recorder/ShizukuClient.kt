// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.recorder

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import dev.lyo.callrec.aidl.IRecorderService
import dev.lyo.callrec.core.L
import dev.lyo.callrec.core.tr
import dev.lyo.callrec.userservice.RecorderService
import dev.lyo.callrec.userservice.RootMain
import io.github.joynix28.dialer.BuildConfig
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Console
import io.github.joynix28.dialer.core.ShizukuWay
import io.github.joynix28.dialer.system.RootDoor
import io.github.joynix28.dialer.system.OwnLink
import io.github.joynix28.dialer.system.RootLink
import io.github.joynix28.dialer.system.ShizukuShell
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

class ShizukuClient(private val ctx: Context) : RecorderClient {

    private val _health = MutableStateFlow<DaemonHealth>(DaemonHealth.NotRunning)
    override val health: StateFlow<DaemonHealth> = _health

    /** Backward-compat accessor used by existing callers (CallMonitorService, RecorderController). */
    @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
    override val service: StateFlow<IRecorderService?> =
        _health.map { (it as? DaemonHealth.Bound)?.service }
            .stateIn(GlobalScope, SharingStarted.Eagerly, null)

    private val args: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(ctx.packageName, RecorderService::class.java.name),
        )
            .daemon(true)
            .processNameSuffix("recorder")
            .debuggable(BuildConfig.DEBUG)
            .version(USER_SERVICE_VERSION)
            .tag("callrec-recorder")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Set when the last attempt to reach our own part failed, with the reason; null when it is there or was not tried. */
    private val _trouble = MutableStateFlow<String?>(null)
    val trouble: StateFlow<String?> = _trouble
    /** An attempt is under way. */
    private val _linking = MutableStateFlow(false)
    val linking: StateFlow<Boolean> = _linking
    /** How the present link was made, null without one. */
    @Volatile var way: ShizukuWay? = null
        private set
    @Volatile private var stale = false
    private var opening: Job? = null
    private var failures = 0
    private var retryAt = 0L
    /** Links lost lately: a part that dies each time is not started for ever. */
    private val losses = ArrayDeque<Long>()

    private val conn = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            val svc = IRecorderService.Stub.asInterface(binder)
            val daemonVersion = runCatching { svc.version }.getOrDefault(-1)
            L.i("Shizuku", "service connected, version $daemonVersion (we want $USER_SERVICE_VERSION)")
            // The other way was faster: one is enough.
            if (way == ShizukuWay.DIRECT) { runCatching { Shizuku.unbindUserService(args, this, true) }; return }
            if (daemonVersion != USER_SERVICE_VERSION) {
                L.w("Shizuku", "it is the one of an older version of the app: replaced")
                runCatching { Shizuku.unbindUserService(args, this, /* remove = */ true) }
                _health.value = DaemonHealth.Stale
                stale = true
                return
            }
            linked(svc, ShizukuWay.SERVICE)
        }
        override fun onServiceDisconnected(name: ComponentName) { if (way == ShizukuWay.SERVICE) lost("the service") }
    }

    private fun linked(s: IRecorderService, by: ShizukuWay) {
        way = by
        failures = 0; retryAt = 0
        _trouble.value = null
        _health.value = DaemonHealth.Bound(s)
        val b = s.asBinder()
        runCatching { b.linkToDeath({ if ((_health.value as? DaemonHealth.Bound)?.service?.asBinder() === b) lost("our part ($by)") }, 0) }
        L.i("Shizuku", "linked, $by")
    }

    /** Our part died while Shizuku goes on, or both. */
    private fun lost(what: String) {
        if (_health.value !is DaemonHealth.Bound) return
        L.w("Shizuku", "$what ended")
        way = null
        started = null
        _health.value = if (Shizuku.pingBinder()) DaemonHealth.Idle else if (isShizukuInstalled()) DaemonHealth.NotRunning else DaemonHealth.NotInstalled
        val now = SystemClock.elapsedRealtime()
        val often = synchronized(losses) { losses.addLast(now); while (losses.isNotEmpty() && now - losses.first() > 120_000) losses.removeFirst(); losses.size }
        if (often > 4) { retryAt = now + 60_000; L.w("Shizuku", "lost $often times in two minutes: next attempt in a minute") }
        scope.launch { delay(700); recompute() }
    }

    // --- The two ways to our own part

    /** The command that runs it. Its input stays open: it ends when this end closes, with the app. */
    private var started: Process? = null

    /** One attempt at a time. @param now also when the last ones failed a moment ago. */
    @Synchronized private fun open(now: Boolean = false) {
        if (opening?.isActive == true) return
        if (!now && SystemClock.elapsedRealtime() < retryAt) return
        _linking.value = true
        opening = scope.launch {
            try {
                val order = order()
                L.i("Shizuku", "opening the link, ${order.joinToString(" then ")}")
                var why = ""
                for (w in order) {
                    val said = if (w == ShizukuWay.DIRECT) direct() else service()
                    if (said == null) {
                        // Known from now on: no more seconds lost on the way that does not work here.
                        if (w == ShizukuWay.DIRECT && order.first() == ShizukuWay.SERVICE) Graph.settings.shizukuDirect.value = Build.FINGERPRINT
                        if (w == ShizukuWay.SERVICE) Graph.settings.shizukuDirect.value = ""
                        return@launch
                    }
                    why = said
                    if (!Shizuku.pingBinder()) break
                }
                failures++
                retryAt = SystemClock.elapsedRealtime() + (15_000L shl failures.coerceAtMost(5))
                _trouble.value = why
                _health.value = if (Shizuku.pingBinder()) DaemonHealth.Unhealthy(why) else if (isShizukuInstalled()) DaemonHealth.NotRunning else DaemonHealth.NotInstalled
                L.w("Shizuku", "no link after $failures attempts: $why")
            } finally { _linking.value = false }
        }
    }

    /**
     * The usual way first, except where it is known to crash. The framework of MediaTek phones asks for the name
     * of the process while Shizuku builds our service, there is none yet, and it dies before we hear of it
     * (RikkaApps/Shizuku#1198). A plain command does not go through there.
     */
    @SuppressLint("NewApi") // RootLink.possible is Android 12
    private fun order(): List<ShizukuWay> {
        if (!RootLink.possible) return listOf(ShizukuWay.SERVICE)
        val s = Graph.settings
        val both = listOf(ShizukuWay.SERVICE, ShizukuWay.DIRECT)
        return when (s.shizukuWay.value) {
            ShizukuWay.SERVICE -> both.take(1)
            ShizukuWay.DIRECT -> both.drop(1)
            ShizukuWay.AUTO -> if (s.shizukuDirect.value == Build.FINGERPRINT || Build.SOC_MANUFACTURER.contains("mediatek", true) || Build.HARDWARE.startsWith("mt", true)) both.reversed() else both
        }
    }

    /** @return null when it is there, else why not. */
    private suspend fun service(): String? {
        repeat(2) {
            stale = false
            val t = SystemClock.elapsedRealtime()
            runCatching { Shizuku.bindUserService(args, conn) }.onFailure { L.e("Shizuku", "bindUserService refused", it); return "bindUserService: ${it.message}" }
            while (SystemClock.elapsedRealtime() - t < 6_000 && _health.value !is DaemonHealth.Bound && !stale && Shizuku.pingBinder()) delay(100)
            if (_health.value is DaemonHealth.Bound) { L.i("Shizuku", "there after ${SystemClock.elapsedRealtime() - t} ms"); return null }
            if (!stale) {
                L.w("Shizuku", "the service did not come in ${SystemClock.elapsedRealtime() - t} ms")
                runCatching { Shizuku.unbindUserService(args, conn, true) }
                ShizukuShell.recent(ctx.packageName, 40).forEach { Console.add("android", it) }
                return "the service does not start"
            }
            delay(500)
        }
        return "the older service stays"
    }

    private suspend fun direct(): String? {
        close()
        val app = ctx.packageName
        val ticket = java.util.UUID.randomUUID().toString()
        val t = SystemClock.elapsedRealtime()
        val said = StringBuffer()
        val came = CompletableDeferred<Boolean>()
        RootDoor.waiting[ticket] = { b ->
            val s = IRecorderService.Stub.asInterface(b)
            val v = runCatching { s.version }.getOrDefault(-1)
            L.i("Shizuku", "our own process is there, version $v, after ${SystemClock.elapsedRealtime() - t} ms")
            linked(s, ShizukuWay.DIRECT)
            came.complete(true)
        }
        val p = runCatching { ShizukuShell.start("CLASSPATH=${ctx.applicationInfo.sourceDir} exec app_process /system/bin --nice-name=$app:direct ${RootMain::class.java.name} $app $ticket 2>&1") }
            .getOrElse { RootDoor.waiting.remove(ticket); L.e("Shizuku", "command refused", it); return "command refused: ${it.message}" }
        started = p
        // Taken now and kept: closed with the object, it would end the process.
        val input = p.outputStream
        thread(isDaemon = true, name = "shizuku-direct") {
            runCatching { p.inputStream.bufferedReader().forEachLine { if (said.length < 2_000) said.append(it).append(' '); Console.add("shizuku", it) } }
            Console.add("app", "our own process ended")
            runCatching { input.close() }
            came.complete(false)
        }
        val ok = withTimeoutOrNull(12_000) { came.await() } ?: false
        RootDoor.waiting.remove(ticket)
        if (ok) return null
        close()
        return "our own process did not start: ${said.toString().trim().take(200).ifEmpty { "no answer" }}"
    }

    private fun close() { started?.let { p -> runCatching { p.outputStream.close() }; runCatching { p.destroy() } }; started = null }

    /** Our part, opened when needed. @return null when it did not come in [ms]. */
    suspend fun link(ms: Long): IRecorderService? {
        if (other == null && OwnLink.leads) withTimeoutOrNull(ms) { OwnLink.open(ctx) }
        recompute()
        return withTimeoutOrNull(ms) {
            while (true) {
                service.value?.let { return@withTimeoutOrNull it }
                if (!_linking.value && _trouble.value != null) return@withTimeoutOrNull null
                delay(60)
            }
            @Suppress("UNREACHABLE_CODE") null
        }
    }

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, result ->
        recompute()
        if (result == PackageManager.PERMISSION_GRANTED) {
            permissionContinuation?.resume(true)
        } else {
            permissionContinuation?.resume(false)
        }
        permissionContinuation = null
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        L.i("Shizuku", "server there: " + runCatching { "version ${Shizuku.getVersion()}, uid ${Shizuku.getUid()}, ${if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) "allowed" else "not allowed"}" }.getOrElse { it.message.orEmpty() })
        failures = 0; retryAt = 0; _trouble.value = null
        // Somebody waited for it: linked again at once.
        if (_health.value !is DaemonHealth.Bound) recompute()
    }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        L.w("Shizuku", "server gone")
        recompute()
    }

    @Volatile private var permissionContinuation: kotlin.coroutines.Continuation<Boolean>? = null

    private var attached = false

    override fun attach() {
        if (!attached) listen()
        recompute()
    }

    /** Hears Shizuku come and go, without starting anything. */
    @Synchronized fun listen() {
        if (attached) return
        attached = true
        Shizuku.addRequestPermissionResultListener(permissionListener)
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
    }

    override fun detach() {
        attached = false
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
    }

    /** The same service, brought by root or by the app itself: the rest of the app need not know which of them it is. */
    private val other: IRecorderService? get() = RootLink.service.value ?: OwnLink.service.value

    /** Re-derive [health] from current Shizuku/binding state. Idempotent; safe to call often. */
    override fun recompute() {
        other?.let { s -> if ((_health.value as? DaemonHealth.Bound)?.service !== s) _health.value = DaemonHealth.Bound(s); return }
        val current = _health.value
        // A Bound state is only trustworthy while the Shizuku binder itself
        // still answers. When the phone kills wireless ADB, the Shizuku
        // server dies without always delivering onServiceDisconnected, and
        // keeping Bound would display "associated" for a dead service.
        // What the others had brought is gone with them.
        if (current is DaemonHealth.Bound && way == null) _health.value = DaemonHealth.Idle
        else if (current is DaemonHealth.Bound) {
            val alive = runCatching { current.service.asBinder().isBinderAlive }.getOrDefault(false)
            if (alive && Shizuku.pingBinder()) return
            L.w("Shizuku", if (alive) "server gone, link dropped" else "our part is dead, link dropped")
            if (way == ShizukuWay.DIRECT) close() else runCatching { Shizuku.unbindUserService(args, conn, false) }
            way = null
            _health.value = DaemonHealth.Idle
        }

        val s = when {
            // Distinguish "Shizuku app not installed" from "installed but not
            // running" — the notification + onboarding card render different
            // copy and CTA for each. pingBinder() returns false in both
            // cases, so we probe PackageManager to disambiguate.
            !Shizuku.pingBinder() -> if (isShizukuInstalled()) DaemonHealth.NotRunning else DaemonHealth.NotInstalled
            @Suppress("DEPRECATION") Shizuku.isPreV11() -> DaemonHealth.NotRunning
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> DaemonHealth.NoPermission
            else -> { open(); if (_health.value is DaemonHealth.Bound || _trouble.value != null) _health.value else DaemonHealth.Idle }
        }
        if (_health.value != s && _health.value !is DaemonHealth.Bound) {
            L.i("Shizuku", "state ${_health.value} -> $s")
            _health.value = s
        }
    }

    /** Verify a currently-Bound daemon still answers AIDL. Call from RESUMED lifecycle. */
    override suspend fun verifyHealth() {
        val bound = _health.value as? DaemonHealth.Bound ?: return
        val ok = withContext(Dispatchers.IO) {
            runCatching { bound.service.version == USER_SERVICE_VERSION }.getOrDefault(false)
        }
        if (!ok) {
            L.w("Shizuku", "verifyHealth ping failed — dropping stale daemon")
            drop()
            recompute()
        }
    }

    /** Whatever there was is ended, so that the next attempt starts from nothing. */
    private fun drop() {
        if (way == ShizukuWay.DIRECT) close()
        runCatching { Shizuku.unbindUserService(args, conn, true) }
        way = null
        _health.value = DaemonHealth.Idle
    }

    /**
     * User-triggered live test: re-derives the real state, re-asks the
     * Shizuku permission when it is missing, and rebinds a fresh daemon
     * when the previous binding is a zombie. Returns a result line
     * for the UI.
     */
    suspend fun testAndRepair(): String {
        if (RootLink.wanted && RootLink.open(ctx, again = true)) { recompute(); return tr(R.string.root_works) }
        if (OwnLink.leads && OwnLink.open(ctx, again = true)) { recompute(); return tr(R.string.own_works) }
        if (!Shizuku.pingBinder() && isShizukuInstalled()) { ShizukuShell.ask(ctx); var ms = 0; while (ms < 2_000 && !Shizuku.pingBinder()) { delay(100); ms += 100 } }
        if (!Shizuku.pingBinder()) {
            _health.value = if (isShizukuInstalled()) DaemonHealth.NotRunning else DaemonHealth.NotInstalled
            return if (isShizukuInstalled()) {
                tr(R.string.shizuku_not_running)
            } else {
                tr(R.string.shizuku_not_installed)
            }
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            val granted = requestPermission()
            recompute()
            return if (granted) {
                tr(R.string.shizuku_granted)
            } else {
                tr(R.string.shizuku_denied)
            }
        }
        val bound = _health.value as? DaemonHealth.Bound
        val alive = bound != null && withContext(Dispatchers.IO) {
            runCatching { bound.service.version == USER_SERVICE_VERSION }.getOrDefault(false)
        }
        if (alive) return tr(R.string.shizuku_ok)
        // Permission looks granted but nothing answers: from the beginning, now, by every way.
        L.w("Shizuku", "test: nothing answers, starting again")
        return tr(if (again() != null) R.string.shizuku_ok else R.string.shizuku_no_answer)
    }

    /** From nothing, now. @return our part, or null when no way works. */
    suspend fun again(): IRecorderService? {
        opening?.join()
        if (_health.value is DaemonHealth.Bound || started != null) drop()
        failures = 0; retryAt = 0; _trouble.value = null
        open(now = true)
        opening?.join()
        return service.value ?: (_health.value as? DaemonHealth.Bound)?.service
    }

    override suspend fun requestPermission(): Boolean = suspendCancellableCoroutine { cont ->
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            cont.resume(true); return@suspendCancellableCoroutine
        }
        permissionContinuation = cont
        Shizuku.requestPermission(REQUEST_CODE)
        cont.invokeOnCancellation { permissionContinuation = null }
    }

    override fun bind() = recompute()

    /**
     * Drop our own [conn] binding. Called at the end of every call from
     * `CallMonitorService.onDestroy`, so the state left behind here is what
     * the user stares at between calls — it must not describe a fault that
     * isn't there.
     *
     * Voluntarily unbinding says nothing about Shizuku: `daemon(true)` keeps
     * the privileged process running and our permission grant is untouched.
     * So re-derive the real state the same way [recompute] does, and land on
     * [DaemonHealth.Idle] when the answer is "nothing is wrong".
     */
    override fun unbind(remove: Boolean) {
        // Our own process lives with the app: started again for each call it would cost more than it does.
        if (other != null || way == ShizukuWay.DIRECT) { recompute(); return }
        way = null
        runCatching { Shizuku.unbindUserService(args, conn, remove) }
        _health.value = when {
            !Shizuku.pingBinder() ->
                if (isShizukuInstalled()) DaemonHealth.NotRunning else DaemonHealth.NotInstalled
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> DaemonHealth.NoPermission
            else -> DaemonHealth.Idle
        }
    }

    override fun refresh() = recompute()

    /**
     * Cheap PackageManager probe used by [recompute] to tell `NotInstalled`
     * apart from `NotRunning`. The manifest declares `<queries>` for the
     * canonical `moe.shizuku.privileged.api` package — without it,
     * Android 11+ would return NameNotFoundException even on installed
     * devices.
     */
    private fun isShizukuInstalled(): Boolean = runCatching {
        ctx.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
    }.isSuccess

    companion object {
        private const val REQUEST_CODE = 0xCA11
        private const val USER_SERVICE_VERSION = dev.lyo.callrec.userservice.BuildConfig.VERSION_CODE_USERSERVICE
    }
}
