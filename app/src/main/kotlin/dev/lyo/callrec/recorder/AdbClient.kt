// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.recorder

import android.content.Context
import dev.lyo.callrec.adb.AdbDiscovery
import dev.lyo.callrec.adb.AdbManager
import dev.lyo.callrec.aidl.IRecorderService
import dev.lyo.callrec.core.L
import dev.lyo.callrec.core.tr
import dev.lyo.callrec.settings.AppSettings
import io.github.joynix28.dialer.R
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Integrated ADB transport. It starts the same shell recorder code as the
 * Shizuku UserService, but as an `app_process` daemon reached over loopback.
 * Once the daemon is running, calls work in 4G/offline; after a phone reboot
 * the daemon must be started again once through wireless debugging or USB.
 */
class AdbClient(
    private val ctx: Context,
    private val settings: AppSettings,
    private val scope: CoroutineScope,
) : RecorderClient {

    data class AdbStatus(
        val paired: Boolean = false,
        val connected: Boolean = false,
        val daemonAlive: Boolean = false,
        val message: String = "",
    )

    private val _health = MutableStateFlow<DaemonHealth>(DaemonHealth.NotRunning)
    override val health: StateFlow<DaemonHealth> = _health

    override val service: StateFlow<IRecorderService?> =
        _health.map { (it as? DaemonHealth.Bound)?.service }
            .stateIn(scope, SharingStarted.Eagerly, null)

    private val _status = MutableStateFlow(AdbStatus())
    val status: StateFlow<AdbStatus> = _status

    @Volatile private var token: String = ""
    @Volatile private var daemonPort: Int = AppSettings.DEFAULT_ADB_DAEMON_PORT
    private val refreshing = AtomicBoolean(false)

    private val recorderService = AdbRecorderService(
        tokenProvider = { token },
        portProvider = { daemonPort },
    )

    private val adb: AdbManager get() = AdbManager.getInstance(ctx)

    override fun attach() = refresh()

    override fun detach() {
        // The daemon intentionally stays alive between calls and while the UI
        // is closed; that is what makes 4G/offline recording possible.
    }

    override fun recompute() = refresh()

    override fun refresh() {
        if (!refreshing.compareAndSet(false, true)) return
        scope.launch {
            try {
                refreshSuspend()
            } finally {
                refreshing.set(false)
            }
        }
    }

    override suspend fun verifyHealth() {
        val bound = _health.value as? DaemonHealth.Bound
        if (bound == null) {
            refreshSuspend()
            return
        }
        val ping = withContext(Dispatchers.IO) { recorderService.pingSync() }
        if (ping == null || ping.version != EXPECTED_VERSION) {
            _health.value = DaemonHealth.Unhealthy("ping")
            refreshSuspend()
        }
    }

    override suspend fun requestPermission(): Boolean = ensureDaemon().isSuccess

    override fun bind() = refresh()

    override fun unbind(remove: Boolean) {
        scope.launch {
            if (remove) {
                withContext(Dispatchers.IO) { recorderService.shutdownDaemon() }
                _health.value = DaemonHealth.NotRunning
                _status.value = _status.value.copy(daemonAlive = false, message = tr(R.string.adb_stopped))
                return@launch
            }
            val ping = withContext(Dispatchers.IO) { recorderService.pingSync() }
            _health.value = when {
                ping != null && ping.version == EXPECTED_VERSION -> DaemonHealth.Idle
                ping != null -> DaemonHealth.Stale
                else -> _health.value
            }
            if (ping == null) refreshSuspend()
        }
    }

    suspend fun pair(host: String, port: Int, code: String): Result<String> = withContext(Dispatchers.IO) {
        val result = adb.pairLocal(host.ifBlank { "127.0.0.1" }, port, code)
        if (result.getOrDefault(false)) {
            settings.setAdbHost(host.ifBlank { "127.0.0.1" })
            settings.setAdbPairPort(port)
            settings.setAdbPaired(true)
            _status.value = _status.value.copy(paired = true, message = tr(R.string.adb_paired))
            Result.success(tr(R.string.adb_paired))
        } else {
            val msg = result.exceptionOrNull()?.message.orEmpty()
            _status.value = _status.value.copy(message = tr(R.string.adb_pair_failed, msg))
            Result.failure(IllegalStateException(tr(R.string.adb_pair_failed, msg)))
        }
    }

    suspend fun connect(host: String, port: Int): Result<String> = withContext(Dispatchers.IO) {
        val result = adb.connectLocal(host.ifBlank { "127.0.0.1" }, port)
        if (result.getOrDefault(false)) {
            settings.setAdbHost(host.ifBlank { "127.0.0.1" })
            settings.setAdbConnectPort(port)
            _status.value = _status.value.copy(connected = true, message = tr(R.string.adb_connected))
            Result.success(tr(R.string.adb_connected))
        } else {
            val msg = result.exceptionOrNull()?.message.orEmpty()
            _status.value = _status.value.copy(connected = false, message = tr(R.string.adb_connect_failed, msg))
            Result.failure(IllegalStateException(tr(R.string.adb_connect_failed, msg)))
        }
    }

    suspend fun discoverPorts(): Result<String> = withContext(Dispatchers.IO) {
        val pairing = AdbDiscovery.discoverPairing(ctx)
        val connect = AdbDiscovery.discoverConnect(ctx)
        if (pairing != null) {
            settings.setAdbHost(pairing.host)
            settings.setAdbPairPort(pairing.port)
        }
        if (connect != null) {
            settings.setAdbHost(connect.host)
            settings.setAdbConnectPort(connect.port)
        }
        val msg = when {
            pairing != null && connect != null -> tr(R.string.adb_ports_found)
            connect != null -> tr(R.string.adb_port_connect_only)
            pairing != null -> tr(R.string.adb_ports_found)
            else -> tr(R.string.adb_no_port)
        }
        _status.value = _status.value.copy(message = msg)
        if (pairing == null && connect == null) Result.failure(IllegalStateException(msg)) else Result.success(msg)
    }

    suspend fun testShell(): Result<String> = withContext(Dispatchers.IO) {
        val connected = ensureConnected()
        if (!connected.getOrDefault(false)) {
            return@withContext Result.failure(
                connected.exceptionOrNull() ?: NoConnection(tr(R.string.adb_no_port)),
            )
        }
        adb.shell("id; getprop ro.product.model; getprop ro.build.fingerprint; pm path ${ctx.packageName}")
            .map { it.trim().ifBlank { "Shell ADB OK" } }
    }

    suspend fun ensureDaemon(): Result<String> = withContext(Dispatchers.IO) {
        loadSettings()
        pingDaemon()?.let { ping ->
            if (ping.version == EXPECTED_VERSION) {
                markBound(ping)
                return@withContext Result.success(tr(R.string.adb_running))
            }
            _health.value = DaemonHealth.Stale
            return@withContext Result.failure(IllegalStateException(tr(R.string.adb_no_answer)))
        }

        val paired = settings.adbPaired.first()
        if (!paired) {
            _health.value = DaemonHealth.NoPermission
            _status.value = _status.value.copy(paired = false, daemonAlive = false, message = tr(R.string.adb_pair_needed))
            return@withContext Result.failure(IllegalStateException(tr(R.string.adb_pair_needed)))
        }

        val direct = startDaemonAttempt(useCopy = false)
        if (direct.isSuccess) return@withContext direct
        val copied = startDaemonAttempt(useCopy = true)
        if (copied.isSuccess) copied else Result.failure(
            copied.exceptionOrNull() ?: direct.exceptionOrNull()
                ?: IllegalStateException(tr(R.string.adb_no_answer)),
        )
    }

    private suspend fun refreshSuspend() {
        loadSettings()
        val ping = pingDaemon()
        if (ping != null) {
            if (ping.version == EXPECTED_VERSION) markBound(ping) else _health.value = DaemonHealth.Stale
            return
        }
        val paired = settings.adbPaired.first()
        if (!paired) {
            _health.value = DaemonHealth.NoPermission
            _status.value = _status.value.copy(paired = false, daemonAlive = false, message = tr(R.string.adb_pair_needed))
            return
        }
        val ensured = ensureDaemon()
        if (!ensured.isSuccess) {
            val cause = ensured.exceptionOrNull()
            val msg = cause?.message ?: tr(R.string.adb_no_answer)
            _health.value = if (cause is NoConnection) {
                DaemonHealth.NotRunning
            } else {
                DaemonHealth.Unhealthy(msg)
            }
            _status.value = _status.value.copy(paired = true, daemonAlive = false, message = msg)
        }
    }

    private fun markBound(ping: AdbRecorderService.Ping) {
        _health.value = DaemonHealth.Bound(recorderService)
        _status.value = _status.value.copy(
            paired = true,
            daemonAlive = true,
            message = tr(R.string.adb_running),
        )
        L.i("ADB", "daemon bound v=${ping.version} bypass=${ping.bypassHealth} state=${ping.state}")
    }

    private suspend fun pingDaemon(): AdbRecorderService.Ping? = withContext(Dispatchers.IO) {
        recorderService.pingSync()
    }

    private suspend fun loadSettings() {
        daemonPort = settings.adbDaemonPort.first()
        val savedToken = settings.adbToken.first()
        token = if (savedToken.isNotBlank()) {
            savedToken
        } else {
            generateToken().also { settings.setAdbToken(it) }
        }
        _status.value = _status.value.copy(paired = settings.adbPaired.first())
    }

    private suspend fun ensureConnected(): Result<Boolean> = withContext(Dispatchers.IO) {
        if (runCatching { adb.isConnected }.getOrDefault(false)) {
            _status.value = _status.value.copy(connected = true)
            return@withContext Result.success(true)
        }
        val savedHost = settings.adbHost.first()
        val savedPort = settings.adbConnectPort.first()
        if (savedPort > 0) {
            val saved = adb.connectLocal(savedHost, savedPort)
            if (saved.getOrDefault(false)) {
                _status.value = _status.value.copy(connected = true, message = tr(R.string.adb_connected))
                return@withContext saved
            }
        }
        val endpoint = AdbDiscovery.discoverConnect(ctx)
            ?: return@withContext Result.failure(
                NoConnection(tr(R.string.adb_no_port)),
            )
        val result = adb.connectLocal(endpoint.host, endpoint.port)
        if (result.getOrDefault(false)) {
            settings.setAdbHost(endpoint.host)
            settings.setAdbConnectPort(endpoint.port)
            _status.value = _status.value.copy(connected = true, message = tr(R.string.adb_connected))
        }
        result
    }

    private suspend fun startDaemonAttempt(useCopy: Boolean): Result<String> {
        val connected = ensureConnected()
        if (!connected.getOrDefault(false)) {
            return Result.failure(
                connected.exceptionOrNull() ?: NoConnection(tr(R.string.adb_no_port)),
            )
        }
        val command = buildString {
            append("APK=$(pm path ").append(ctx.packageName).append(" | head -1 | cut -d: -f2); ")
            if (useCopy) {
                append("cp \"${'$'}APK\" /data/local/tmp/joynix-phone.apk; chmod 644 /data/local/tmp/joynix-phone.apk; ")
                append("nohup env CLASSPATH=/data/local/tmp/joynix-phone.apk app_process /system/bin ")
            } else {
                append("nohup env CLASSPATH=\"${'$'}APK\" app_process /system/bin ")
            }
            append("dev.lyo.callrec.userservice.AdbRecorderDaemonMain ")
            append("--port ").append(daemonPort).append(' ')
            append("--token ").append(shellQuote(token)).append(' ')
            append(">/data/local/tmp/joynix-phone-daemon.log 2>&1 & echo ${'$'}!")
        }
        val result = adb.shell(command)
        if (!result.isSuccess) {
            return Result.failure(result.exceptionOrNull() ?: NoConnection(tr(R.string.adb_no_port)))
        }
        repeat(24) {
            val ping = pingDaemon()
            if (ping != null && ping.version == EXPECTED_VERSION) {
                markBound(ping)
                return Result.success(tr(R.string.adb_running))
            }
            delay(300L)
        }
        return Result.failure(IllegalStateException(tr(R.string.adb_no_answer)))
    }

    private fun generateToken(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    /** adbd cannot be reached: wireless debugging is off or its port moved. */
    private class NoConnection(message: String) : IllegalStateException(message)

    companion object {
        private const val EXPECTED_VERSION = dev.lyo.callrec.userservice.BuildConfig.VERSION_CODE_USERSERVICE
    }
}
