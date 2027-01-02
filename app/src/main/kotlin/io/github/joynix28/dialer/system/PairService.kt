// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import dev.lyo.callrec.adb.AdbDiscovery
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Locales
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The six digits are shown in a window of Android's settings that closes as soon as one leaves it. So they are typed in
 * a notification, over that window: this service finds the port meanwhile, and stays for the three minutes Android gives it.
 */
class PairService : Service() {
    enum class Step { WAITING, CODE, WORKING, STARTING, REFUSED, DONE, FAILED, LATE }

    private var search: Job? = null
    @Volatile private var port = 0
    @Volatile private var step = Step.WAITING

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Locales.own(base))
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val code = intent?.let { RemoteInput.getResultsFromIntent(it) }?.getCharSequence(CODE)?.filter { it.isDigit() }?.toString()
        show(if (code != null) Step.WORKING else if (port > 0) Step.CODE else Step.WAITING)
        if (code != null) pair(code) else look()
        return START_NOT_STICKY
    }

    private fun show(step: Step) {
        this.step = step
        val n = Notices.pairing(this, step)
        runCatching { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) startForeground(Notices.ID_PAIRING, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE) else startForeground(Notices.ID_PAIRING, n) }
    }

    /** The window may be closed and opened again: its port is then another one. */
    private fun look() {
        if (search?.isActive == true) return
        search = Graph.scope.launch {
            while (isActive) {
                val p = AdbDiscovery.port(this@PairService, AdbDiscovery.PAIRING, 20_000)
                if (p != null && p != port) { port = p; show(Step.CODE) }
                kotlinx.coroutines.delay(1_500)
            }
        }
    }

    private fun pair(code: String) {
        search?.cancel()
        Graph.scope.launch {
            val refused = code.length != 6 || port == 0 || OwnLink.pair(this@PairService, port, code) { show(Step.STARTING) } != null
            if (refused) { port = 0; show(Step.REFUSED); look() } else end(if (OwnLink.service.value != null) Step.DONE else Step.FAILED)
        }
    }

    private fun end(step: Step) {
        search?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        Notices.paired(this, step)
        stopSelf()
    }

    /** Too late for a code only when none was given: the right one is never said to be missing. */
    override fun onTimeout(startId: Int) = end(if (step == Step.STARTING) Step.FAILED else Step.LATE)

    override fun onDestroy() { search?.cancel(); super.onDestroy() }

    companion object {
        const val CODE = "code"
        fun intent(ctx: Context) = Intent(ctx, PairService::class.java)
        fun start(ctx: Context): Boolean = runCatching { NotificationManagerCompat.from(ctx).cancel(Notices.ID_PAIRED); ctx.startForegroundService(intent(ctx)) }.isSuccess
        fun stop(ctx: Context) { ctx.stopService(intent(ctx)) }
    }
}
