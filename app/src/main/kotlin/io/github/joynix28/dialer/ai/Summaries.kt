// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ai

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Settings
import io.github.joynix28.dialer.data.Db
import io.github.joynix28.dialer.data.Recording
import io.github.joynix28.dialer.data.SummaryRow
import io.github.joynix28.dialer.recording.RecordingFiles
import io.github.joynix28.dialer.system.Notices
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Sends a recording to the service the user chose, and keeps the answer on the phone. */
class Summaries(private val ctx: Context, private val settings: Settings, private val db: Db) {
    sealed interface State {
        data object Working : State
        data class Failed(val why: AiException) : State
    }

    private val _states = MutableStateFlow<Map<String, State>>(emptyMap())
    /** By call id; absent when nothing is going on. */
    val states: StateFlow<Map<String, State>> = _states

    private fun set(id: String, s: State?) { _states.value = if (s == null) _states.value - id else _states.value + (id to s) }

    /** The work belongs to a job: it survives the end of the call, and waits for a network. */
    fun request(r: Recording) {
        set(r.callId, State.Working)
        val b = JobInfo.Builder(BASE + (r.callId.hashCode() and 0xFFFF), ComponentName(ctx, SummaryJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setExtras(PersistableBundle().apply { putString(SummaryJob.CALL, r.callId) })
            .setBackoffCriteria(30_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) b.setExpedited(true)
        val js = ctx.getSystemService(JobScheduler::class.java)
        // Refused when the daily allowance of expedited work is used up: an ordinary job then.
        if (js?.schedule(b.build()) != JobScheduler.RESULT_SUCCESS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) js?.schedule(b.setExpedited(false).build())
    }

    /** @return true when it is worth trying again later. */
    suspend fun run(callId: String, last: Boolean): Boolean {
        val r = withContext(Dispatchers.IO) { db.recordingsNow() }.firstOrNull { it.callId == callId } ?: run { set(callId, null); return false }
        set(callId, State.Working)
        try {
            val client = AiClient.current() ?: throw AiException(AiException.Kind.KEY)
            val at = Instant.ofEpochMilli(r.startedAt).atZone(ZoneId.systemDefault()).toLocalDateTime()
            val locale = ctx.resources.configuration.locales[0]
            val s = withContext(Dispatchers.IO) {
                val copy = if (r.path.startsWith("content:")) File(ctx.cacheDir, "ai-$callId").also { f -> RecordingFiles.open(ctx, r.path)?.use { i -> f.outputStream().use { i.copyTo(it) } } } else null
                try { client.summarise(copy ?: File(r.path), RecordingFiles.mime(r.path), Prompts.summary(locale, r.name, r.incoming, at)) } finally { copy?.delete() }
            }
            db.saveSummary(SummaryRow(0, callId, r.number, r.name, r.startedAt, r.durationMs, s.title, s.summary, s.toJson().toString(), false))
            set(callId, null)
            Notices.summary(ctx, callId, r.name, r.number, s)
            return false
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            val why = AiException.of(t)
            val again = !last && (why.kind == AiException.Kind.NETWORK || why.kind == AiException.Kind.QUOTA)
            if (!again) { set(callId, State.Failed(why)); Notices.summaryFailed(ctx, callId, ctx.getString(why.kind.text)) }
            return again
        }
    }

    /** The assistant's own transcript: only text is sent. */
    suspend fun fromAssistant(callId: String, number: String, name: String?, startedAt: Long, durationMs: Long, turns: List<CallSummary.Turn>, important: Boolean): CallSummary {
        val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(startedAt), ZoneId.systemDefault())
        val text = turns.joinToString("\n") { (if (it.who == CallSummary.Who.ASSISTANT) "Assistant: " else "Caller: ") + it.text }
        val made = runCatching {
            CallSummary.parse(AiClient.current()!!.chat(listOf("system" to Prompts.assistantSummary(ctx.resources.configuration.locales[0], name, at), "user" to text), true))
        }.getOrNull()
        val said = turns.filter { it.who == CallSummary.Who.OTHER }
        // Without the service, the caller's own words are the summary.
        val s = (made ?: CallSummary("", said.joinToString(" ") { it.text }.take(400))).let { it.copy(transcript = turns, importance = if (important) 2 else it.importance) }
        db.saveSummary(SummaryRow(0, callId, number, name, startedAt, durationMs, s.title, s.summary, s.toJson().toString(), true))
        return s
    }

    private companion object { const val BASE = 0x5000_0000 }
}

class SummaryJob : JobService() {
    private var job: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val id = params.extras.getString(CALL) ?: return false
        job = Graph.scope.launch {
            val tries = attempts.merge(id, 1, Int::plus) ?: 1
            val again = Graph.summaries.run(id, last = tries >= 4)
            if (!again) attempts.remove(id)
            jobFinished(params, again)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean { job?.cancel(); return true }

    companion object {
        const val CALL = "call"
        private val attempts = java.util.concurrent.ConcurrentHashMap<String, Int>()
    }
}
