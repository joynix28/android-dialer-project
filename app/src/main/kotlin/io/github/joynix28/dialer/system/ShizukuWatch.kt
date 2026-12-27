// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.annotation.StringRes
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/**
 * Shizuku stops at every reboot unless it is started again. The app looks after a reboot, a few
 * times a day and after calls, and says so once, with a button to open it and one to test. It only
 * asks whether the service answers: no work, no wake-up of its own.
 */
object ShizukuWatch {
    enum class State(@StringRes val text: Int, @StringRes val brief: Int) {
        NOT_INSTALLED(R.string.shizuku_state_missing, R.string.shizuku_brief_missing), STOPPED(R.string.shizuku_state_stopped, R.string.shizuku_brief_stopped),
        NOT_ALLOWED(R.string.shizuku_state_refused, R.string.shizuku_brief_refused), READY(R.string.shizuku_state_ready, R.string.shizuku_brief_ready)
    }

    private const val PACKAGE = "moe.shizuku.privileged.api"

    fun installed(ctx: Context): Boolean = runCatching { ctx.packageManager.getPackageInfo(PACKAGE, 0) }.isSuccess
    fun openIntent(ctx: Context): Intent? = ctx.packageManager.getLaunchIntentForPackage(PACKAGE)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    fun installIntent(): Intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** The service introduces itself a moment after this app starts: [waitMs] leaves it the time. */
    suspend fun state(ctx: Context, waitMs: Long = 0): State = withContext(Dispatchers.IO) {
        if (!installed(ctx)) return@withContext State.NOT_INSTALLED
        var left = waitMs
        while (left > 0 && !Shizuku.pingBinder()) { delay(250); left -= 250 }
        when {
            !runCatching { Shizuku.pingBinder() }.getOrDefault(false) -> State.STOPPED
            runCatching { Shizuku.checkSelfPermission() }.getOrNull() != PackageManager.PERMISSION_GRANTED -> State.NOT_ALLOWED
            else -> State.READY
        }
    }

    /** Only people who used Shizuku with this app are reminded of it. */
    suspend fun check(ctx: Context) {
        val s = Graph.settings
        val state = state(ctx, 4_000)
        if (state == State.READY) { s.shizukuUsed.value = true; hide(ctx); return }
        if (s.shizukuUsed.value && s.shizukuReminder.value && state != State.NOT_INSTALLED) Notices.shizuku(ctx, state) else hide(ctx)
    }

    fun hide(ctx: Context) = Notices.hideShizuku(ctx)

    private const val JOB = 7302
    private const val JOB_SOON = 7303

    fun schedule(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java) ?: return
        if (!Graph.settings.shizukuReminder.value || !Graph.settings.shizukuUsed.value) { js.cancel(JOB); return }
        if (js.getPendingJob(JOB) != null) return
        js.schedule(JobInfo.Builder(JOB, ComponentName(ctx, ShizukuJob::class.java)).setPeriodic(4 * 3600_000L).setPersisted(true).build())
    }

    /** A few minutes after a reboot: Shizuku may be started by its own automation in the meantime. */
    fun soon(ctx: Context, minutes: Int) {
        if (!Graph.settings.shizukuReminder.value || !Graph.settings.shizukuUsed.value) return
        val t = minutes * 60_000L
        ctx.getSystemService(JobScheduler::class.java)?.schedule(
            JobInfo.Builder(JOB_SOON, ComponentName(ctx, ShizukuJob::class.java)).setMinimumLatency(t).setOverrideDeadline(t + 120_000L).build(),
        )
    }
}

class ShizukuJob : JobService() {
    private var job: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        job = Graph.scope.launch { runCatching { ShizukuWatch.check(applicationContext) }; jobFinished(params, false) }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean { job?.cancel(); return false }
}

/** "Test" button of the reminder. */
class ShizukuTestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Graph.scope.launch {
            try {
                val s = ShizukuWatch.state(context, 3_000)
                if (s == ShizukuWatch.State.READY) Notices.shizukuBack(context) else Notices.shizuku(context, s)
            } finally { pending.finish() }
        }
    }
}
