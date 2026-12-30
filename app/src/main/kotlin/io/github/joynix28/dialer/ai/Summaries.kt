// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ai

import android.app.Service
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PersistableBundle
import android.os.PowerManager
import android.os.SystemClock
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.Locales
import io.github.joynix28.dialer.core.Settings
import io.github.joynix28.dialer.data.Db
import io.github.joynix28.dialer.data.Recording
import io.github.joynix28.dialer.data.SummaryRow
import io.github.joynix28.dialer.desk.DeskMessages
import io.github.joynix28.dialer.recording.AppCalls
import io.github.joynix28.dialer.recording.RecordingFiles
import io.github.joynix28.dialer.system.Net
import io.github.joynix28.dialer.system.Notices
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Sends a recording to the service the user chose, and keeps the answer on the phone.
 *
 * The work starts at the end of the call and has [LIMIT_MS] to finish. Some phones hold back what an
 * app does in the background: a visible service keeps this one awake for that minute. A job only
 * comes in when there is no network, to try again once it is back.
 */
class Summaries(private val ctx: Context, private val settings: Settings, private val db: Db) {
    sealed interface State {
        /** @param since on the elapsed-time clock. @param part of the call already written down, by the phone itself; null when a service does it, in one go. */
        data class Working(val since: Long, val part: Float? = null) : State
        /** @param again the app tries again by itself when the network is back. */
        data class Failed(val why: AiException, val again: Boolean = false) : State
    }

    private val _states = MutableStateFlow<Map<String, State>>(emptyMap())
    /** By call id; absent when nothing is going on. */
    val states: StateFlow<Map<String, State>> = _states

    private val _latest = MutableStateFlow<String?>(null)
    /** The last call sent, for the screen shown when it ends. */
    val latest: StateFlow<String?> = _latest

    private val running = ConcurrentHashMap.newKeySet<String>()

    private fun set(id: String, s: State?) = _states.update { if (s == null) it - id else it + (id to s) }

    fun ready(): Boolean = LocalEar.on || AiClient.ready(Graph.keys.counts.value)
    /** What stays on the phone asks for nobody's agreement. */
    fun agreed(): Boolean = LocalEar.on || settings.aiConsentSeen.value

    /** A new call begins: the end of the previous one is no longer the news. */
    fun forgetLatest() { _latest.value = null }

    /** Starts at once. Safe from any thread. */
    fun request(r: Recording) {
        _latest.value = r.callId
        if (!ready()) { fail(r.callId, AiException(if (Net.closed) AiException.Kind.OFFLINE else AiException.Kind.NONE)); return }
        set(r.callId, State.Working(SystemClock.elapsedRealtime(), if (LocalEar.on) 0f else null))
        Journal.add("summary", "asked, ${r.durationMs / 1000} s of call, ${if (LocalEar.on) settings.earModel.value else settings.aiProvider.value}")
        SummaryService.start(ctx, r.callId, r.name)
    }

    private fun fail(id: String, why: AiException, again: Boolean = false) {
        Journal.add("summary", "failed: ${why.kind} ${why.detail}" + if (again) ", tried again later" else "", true)
        set(id, State.Failed(why, again))
        Notices.summaryFailed(ctx, id, ctx.getString(why.kind.text) + if (again) " " + ctx.getString(R.string.ai_again) else if (why.detail.isBlank()) "" else " (${why.detail})")
    }

    /** @param last nothing will try again after this. */
    suspend fun run(callId: String, last: Boolean = false) {
        if (!running.add(callId)) return
        try {
            val t0 = SystemClock.elapsedRealtime()
            set(callId, State.Working(t0, if (LocalEar.on) 0f else null))
            var why = AiException(AiException.Kind.NETWORK)
            while (true) {
                try {
                    once(callId, LIMIT_MS - (SystemClock.elapsedRealtime() - t0))
                    Journal.add("summary", "ready in ${(SystemClock.elapsedRealtime() - t0) / 1000} s")
                    return
                } catch (e: CancellationException) { throw e } catch (t: Throwable) { why = AiException.of(t) }
                // The network often changes as a call ends: a few seconds are enough to find the next one.
                if (why.kind != AiException.Kind.NETWORK || SystemClock.elapsedRealtime() - t0 > LIMIT_MS / 2) break
                delay(4_000)
            }
            val again = !last && why.passing
            fail(callId, why, again)
            // A crowd takes longer to go away than a network takes to come back.
            if (again) SummaryJob.later(ctx, callId, if (why.kind == AiException.Kind.NETWORK) 20_000 else 4 * 60_000L)
        } finally { running.remove(callId) }
    }

    private suspend fun once(callId: String, left: Long) {
        val r = withContext(Dispatchers.IO) { db.recordingsNow() }.firstOrNull { it.callId == callId } ?: throw AiException(AiException.Kind.FILE)
        val at = Instant.ofEpochMilli(r.startedAt).atZone(ZoneId.systemDefault()).toLocalDateTime()
        val message = r.method == DeskMessages.METHOD
        val locale = ctx.resources.configuration.locales[0]
        val prompt = if (message) Prompts.message(locale, r.name, at) else Prompts.summary(locale, r.name.takeIf { AppCalls.appOf(r.method) == null }, r.incoming, at, words = r.durationMs < WORDS_MS)
        val s = if (LocalEar.on) own(r, message, prompt) else withContext(Dispatchers.IO + Deadline.after(left)) {
            val client = AiClient.current() ?: throw AiException(AiException.Kind.NONE)
            val copy = if (r.path.startsWith("content:")) File(ctx.cacheDir, "ai-$callId").also { f -> RecordingFiles.open(ctx, r.path)?.use { i -> f.outputStream().use { i.copyTo(it) } } } else null
            val f = copy ?: File(r.path)
            try {
                if (!f.exists() || f.length() < 1_000) throw AiException(AiException.Kind.FILE)
                client.summarise(f, RecordingFiles.mime(r.path), prompt)
            } finally { copy?.delete() }
        }
        // Written here and nothing more: the first words stand for the summary in the lists.
        val text = s.summary.ifBlank { s.transcript.firstOrNull { it.who != CallSummary.Who.ME }?.text.orEmpty().take(200) }
        db.saveSummary(SummaryRow(0, callId, r.number, r.name, r.startedAt, r.durationMs, s.title, text, s.toJson().toString(), false))
        set(callId, null)
        // Of a message one wants to read what was said; its notification already has the rest.
        if (message) Notices.messageWritten(ctx, r, s.transcript.joinToString(" ") { it.text }.ifBlank { s.summary }) else Notices.summary(ctx, callId, r.name, r.number, s.copy(summary = text))
    }

    /** Written down by the phone. The words, not the sound, then go to the service for a summary, if there is one and the user agreed. */
    private suspend fun own(r: Recording, message: Boolean, prompt: String): CallSummary {
        val turns = LocalEar.write(ctx, r, if (message) CallSummary.Who.OTHER else null) { set(r.callId, State.Working(SystemClock.elapsedRealtime(), it)) }
        val made = if (!settings.earThenAi.value || !settings.aiConsentSeen.value) null else AiClient.current()?.let { c ->
            try {
                withContext(Deadline.after(LIMIT_MS)) { CallSummary.parse(c.chat(listOf("system" to prompt, "user" to "Transcript, ME is the user of this phone:\n" + turns.joinToString("\n") { (if (it.who == CallSummary.Who.UNKNOWN) "" else it.who.name + ": ") + it.text }), true)) }
            } catch (e: CancellationException) { throw e } catch (t: Throwable) { Journal.add("summary", "words only: ${AiException.of(t).kind}", true); null }
        }
        return (made ?: CallSummary(ctx.getString(R.string.ear_written), "")).copy(transcript = turns)
    }

    /** A call held in writing: kept as it is, nothing is asked of any service. */
    suspend fun fromTyped(callId: String, number: String, name: String?, startedAt: Long, durationMs: Long, turns: List<CallSummary.Turn>) {
        val s = CallSummary(ctx.getString(R.string.text_kept), "", transcript = turns)
        db.saveSummary(SummaryRow(0, callId, number, name, startedAt, durationMs, s.title, turns.firstOrNull { it.who == CallSummary.Who.OTHER }?.text.orEmpty().take(200), s.toJson().toString(), false))
    }

    /** The assistant's own transcript: only text is sent. */
    suspend fun fromAssistant(callId: String, number: String, name: String?, startedAt: Long, durationMs: Long, turns: List<CallSummary.Turn>, important: Boolean): CallSummary {
        val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(startedAt), ZoneId.systemDefault())
        val text = turns.joinToString("\n") { (if (it.who == CallSummary.Who.ASSISTANT) "Assistant: " else "Caller: ") + it.text }
        val made = runCatching {
            withContext(Deadline.after(LIMIT_MS)) { CallSummary.parse(AiClient.current()!!.chat(listOf("system" to Prompts.assistantSummary(ctx.resources.configuration.locales[0], name, at), "user" to text), true)) }
        }.getOrNull()
        val said = turns.filter { it.who == CallSummary.Who.OTHER }
        // Without the service, the caller's own words are the summary.
        val s = (made ?: CallSummary("", said.joinToString(" ") { it.text }.take(400))).let { it.copy(transcript = turns, importance = if (important) 2 else it.importance) }
        db.saveSummary(SummaryRow(0, callId, number, name, startedAt, durationMs, s.title, s.summary, s.toJson().toString(), true))
        return s
    }

    companion object {
        /** From the end of the call to the answer. */
        const val LIMIT_MS = 85_000L
        private const val WORDS_MS = 12 * 60_000L
    }
}

/** Keeps the app running, in plain sight, for the minute a summary takes. */
class SummaryService : Service() {
    private var left = 0
    private var lock: PowerManager.WakeLock? = null
    /** The phone writes by itself: minutes, and more than Android gives to a short service. */
    private var long = false

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Locales.own(base))
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra(CALL)
        // Android ends an app that promised a visible service and shows nothing.
        val shown = runCatching {
            long = long || LocalEar.on
            val n = Notices.summaryWorking(this, intent?.getStringExtra(NAME), long)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) startForeground(Notices.ID_WORKING, n, if (long) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE) else startForeground(Notices.ID_WORKING, n)
        }.onFailure { Journal.add("summary", "service hidden: ${it.javaClass.simpleName}", true) }.isSuccess
        if (id == null) { if (left == 0) stopSelf(); return START_NOT_STICKY }
        left++
        if (lock == null) lock = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "telephone:summary")?.apply { setReferenceCounted(false) }
        lock?.acquire(if (long) 3 * 3_600_000L else Summaries.LIMIT_MS + 15_000)
        Graph.scope.launch {
            try { Graph.summaries.run(id) } finally {
                withContext(Dispatchers.Main) { if (--left == 0) { lock?.release(); if (shown) stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() } }
            }
        }
        return START_NOT_STICKY
    }

    /** Three minutes are Android's limit for this kind of service; the work has half of that. */
    override fun onTimeout(startId: Int) { stopSelf() }

    override fun onDestroy() { runCatching { lock?.release() }; super.onDestroy() }

    companion object {
        private const val CALL = "call"
        private const val NAME = "name"

        fun start(ctx: Context, callId: String, name: String?) {
            val i = Intent(ctx, SummaryService::class.java).putExtra(CALL, callId).putExtra(NAME, name)
            runCatching { ctx.startForegroundService(i) }.onFailure {
                Journal.add("summary", "service refused: ${it.javaClass.simpleName}", true)
                // Right now anyway, and once more by a job in case Android stops the app halfway.
                SummaryJob.soon(ctx, callId)
                Graph.scope.launch { Graph.summaries.run(callId) }
            }
        }
    }
}

/** For later: no network, or an app Android would not leave awake. */
class SummaryJob : JobService() {
    private var job: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val id = params.extras.getString(CALL) ?: return false
        val tries = params.extras.getInt(TRIES)
        if (Net.closed && !LocalEar.on) return false
        job = Graph.scope.launch {
            // The first try may have succeeded in the meantime.
            if (withContext(Dispatchers.IO) { Graph.db.summaryNow(id) } == null) Graph.summaries.run(id, last = tries >= 3)
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean { job?.cancel(); return true }

    companion object {
        private const val CALL = "call"
        private const val TRIES = "tries"
        private const val BASE = 0x5000_0000
        private val tries = ConcurrentHashMap<String, Int>()

        private fun job(ctx: Context, id: String) = JobInfo.Builder(BASE + (id.hashCode() and 0xFFFF), ComponentName(ctx, SummaryJob::class.java))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setExtras(PersistableBundle().apply { putString(CALL, id); putInt(TRIES, tries.merge(id, 1, Int::plus) ?: 1) })

        fun later(ctx: Context, id: String, wait: Long) { ctx.getSystemService(JobScheduler::class.java)?.schedule(job(ctx, id).setMinimumLatency(wait).build()) }

        fun soon(ctx: Context, id: String) {
            val js = ctx.getSystemService(JobScheduler::class.java) ?: return
            val b = job(ctx, id)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) b.setExpedited(true)
            // Refused when the daily allowance of expedited work is used up: an ordinary job then.
            if (js.schedule(b.build()) != JobScheduler.RESULT_SUCCESS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) js.schedule(b.setExpedited(false).build())
        }
    }
}
