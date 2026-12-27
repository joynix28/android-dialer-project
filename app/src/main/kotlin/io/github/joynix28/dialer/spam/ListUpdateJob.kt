// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.spam

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.recording.RecordingCleanup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Daily upkeep: refreshes subscribed lists and applies the recording retention period. */
class ListUpdateJob : JobService() {
    private var job: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        job = Graph.scope.launch(Dispatchers.IO) {
            var retry = false
            Graph.db.listsNow().filter { it.url.isNotBlank() }.forEach { l ->
                if (runCatching { Graph.spam.download(l.url) }.isFailure) retry = true
            }
            runCatching { RecordingCleanup.run(applicationContext) }
            jobFinished(params, retry)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        job?.cancel()
        return true
    }

    companion object {
        private const val ID = 7301

        fun schedule(ctx: Context) {
            val js = ctx.getSystemService(JobScheduler::class.java) ?: return
            if (js.getPendingJob(ID) != null) return
            js.schedule(
                JobInfo.Builder(ID, ComponentName(ctx, ListUpdateJob::class.java))
                    .setPeriodic(24L * 3600 * 1000)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setRequiresBatteryNotLow(true)
                    .setPersisted(true)
                    .build(),
            )
        }
    }
}
