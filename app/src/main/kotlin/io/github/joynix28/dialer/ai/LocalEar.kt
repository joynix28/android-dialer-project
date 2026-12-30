// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ai

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.assistant.Pcm
import io.github.joynix28.dialer.assistant.Piece
import io.github.joynix28.dialer.core.EarModel
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.data.Recording
import io.github.joynix28.dialer.recording.SoundFile
import io.github.joynix28.dialer.system.Net
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.hearing.Hearing
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Calls written down by the phone itself, with Whisper: no key, no internet, no limit, and nobody else hears them.
 * It takes a file fetched once, and time: a phone is not a data centre.
 */
object LocalEar {
    sealed interface State {
        data object Still : State
        data class Fetching(val model: EarModel, val part: Float) : State
        /** @param broken the file is not the one that was asked for; else the network. */
        data class Failed(val model: EarModel, val broken: Boolean) : State
    }

    private const val RATE = 16_000
    private val _state = MutableStateFlow<State>(State.Still)
    val state: StateFlow<State> = _state
    private val _here = MutableStateFlow(EarModel.entries.filter { file(Graph.app, it).exists() }.toSet())
    /** Those that are on the phone, whole. */
    val here: StateFlow<Set<EarModel>> = _here
    private val one = Mutex()

    val possible: Boolean get() = Hearing.possible
    /** The user wants it, and it can. */
    val on: Boolean get() = possible && Graph.settings.ear.value && Graph.settings.earModel.value in _here.value

    private fun dir(ctx: Context) = File(ctx.filesDir, "ear").apply { mkdirs() }
    private fun file(ctx: Context, m: EarModel) = File(dir(ctx), m.file)
    private fun part(ctx: Context, m: EarModel) = File(dir(ctx), m.file + ".part")

    // --- The file

    /** By a job: Android lets it end when the user goes elsewhere, and starts it again after a cut. */
    fun fetch(ctx: Context, m: EarModel) {
        if (Net.missing()) return
        _state.value = State.Fetching(m, 0f)
        Graph.settings.earModel.value = m
        EarJob.start(ctx)
    }

    fun stop(ctx: Context) { EarJob.stop(ctx); _state.value = State.Still }

    fun drop(ctx: Context, m: EarModel) {
        file(ctx, m).delete(); part(ctx, m).delete()
        _here.value -= m
        if (m == Graph.settings.earModel.value) _here.value.maxByOrNull { it.mega }?.let { Graph.settings.earModel.value = it } ?: run { Graph.settings.ear.value = false }
    }

    /** @return false to be tried again later. */
    internal suspend fun download(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        val m = Graph.settings.earModel.value
        if (m in _here.value) { _state.value = State.Still; return@withContext true }
        val p = part(ctx, m)
        _state.value = State.Fetching(m, 0f)
        try {
            Http.download("https://huggingface.co/ggerganov/whisper.cpp/resolve/main/${m.file}", p, m.mega * 1_000_000L, on = true) { _state.value = State.Fetching(m, it) }
            val sum = MessageDigest.getInstance("SHA-256").also { d -> p.inputStream().use { i -> val b = ByteArray(1 shl 16); while (true) { val n = i.read(b); if (n < 0) break; d.update(b, 0, n) } } }.digest().joinToString("") { "%02x".format(it) }
            if (sum != m.sha) { p.delete(); Logbook.bad("ear", "${m.file} is not the one expected"); _state.value = State.Failed(m, true); return@withContext true }
            p.renameTo(file(ctx, m))
            _here.value += m
            Graph.settings.ear.value = true
            _state.value = State.Still
            Logbook.add("ear", "${m.file} is there")
            true
        } catch (e: CancellationException) { throw e } catch (t: Throwable) { Logbook.bad("ear", "fetch: ${t.javaClass.simpleName} ${t.message}"); _state.value = State.Failed(m, false); false }
    }

    // --- The work

    private class Side(val who: CallSummary.Who, val file: File) {
        val levels = ArrayList<Float>()
        private val out = file.outputStream().buffered(1 shl 16)
        private var rest = ShortArray(0)
        fun add(s: ShortArray) {
            out.write(Pcm.bytes(s))
            val all = rest + s
            val step = RATE * EarPlan.STEP_MS / 1000
            var i = 0
            while (i + step <= all.size) { levels += Pcm.rms(all.copyOfRange(i, i + step)); i += step }
            rest = all.copyOfRange(i, all.size)
        }
        fun close() = out.close()
    }

    /** @param only whoever speaks in a message, null for a call. @param told the part already written. Throws an [AiException]. */
    suspend fun write(ctx: Context, r: Recording, only: CallSummary.Who?, told: (Float) -> Unit): List<CallSummary.Turn> = one.withLock { withContext(Dispatchers.Default) {
        val t0 = System.currentTimeMillis()
        val sides = ArrayList<Side>()
        try {
            // On disk, not in memory: an hour of two voices weighs 230 MB.
            val found = try {
                SoundFile.read(ctx, SoundFile.uri(r.path), RATE, sides = only == null) { now ->
                    if (sides.isEmpty()) now.indices.forEach { i ->
                        // The recorder puts the user on the left.
                        sides += Side(if (now.size == 1) only ?: CallSummary.Who.UNKNOWN else if (i == 0) CallSummary.Who.ME else CallSummary.Who.OTHER, File(ctx.cacheDir, "ear-${r.callId}-$i"))
                    }
                    now.forEachIndexed { i, s -> sides[i].add(s) }
                    true
                }
            } catch (t: Exception) { throw AiException(AiException.Kind.FILE, t.javaClass.simpleName) }
            sides.forEach { it.close() }
            if (!found) throw AiException(AiException.Kind.FILE)
            val work = sides.flatMap { s -> EarPlan.pieces(s.levels.toFloatArray()).map { s to it } }.sortedBy { it.second.first }
            if (work.isEmpty()) throw AiException(AiException.Kind.SILENCE)
            val said = listen(ctx, work, told)
            Logbook.add("ear", "${r.durationMs / 1000} s of call, ${work.size} pieces, ${(System.currentTimeMillis() - t0) / 1000} s of work with ${Graph.settings.earModel.value}")
            EarPlan.turns(said).ifEmpty { throw AiException(AiException.Kind.SILENCE) }
        } finally { sides.forEach { it.file.delete() } }
    } }

    private suspend fun listen(ctx: Context, work: List<Pair<Side, IntRange>>, told: (Float) -> Unit): List<EarPlan.Said> {
        val s = Graph.settings
        val ear = Hearing.open(file(ctx, s.earModel.value)) ?: throw AiException(AiException.Kind.EAR)
        val language = s.earLanguage.value.ifEmpty { "auto" }
        // The strongest cores of a phone are four at most; one more waits for the slowest.
        val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
        val all = work.sumOf { it.second.count() }.toFloat()
        var done = 0
        val out = ArrayList<EarPlan.Said>()
        try {
            coroutineScope {
                // A piece takes seconds: whoever cancels does not wait for its end.
                val guard = launch { try { awaitCancellation() } finally { ear.stop() } }
                for ((side, piece) in work) {
                    // The phone belongs to whoever is talking.
                    while (CallManager.ui.value.calls.isNotEmpty()) delay(2_000)
                    currentCoroutineContext().ensureActive()
                    val lines = ear.listen(sound(side, piece), language, threads)
                    currentCoroutineContext().ensureActive()
                    if (lines == null) throw AiException(AiException.Kind.EAR)
                    val at = piece.first.toLong() * EarPlan.STEP_MS
                    lines.forEach { out += EarPlan.Said(at + it.at * 10, side.who, Piece(it.text, it.sure, it.nobody, 1.0)) }
                    done += piece.count()
                    told(done / all)
                }
                guard.cancelAndJoin()
            }
        } finally { ear.close() }
        return out
    }

    /** At least one second: the engine refuses less. */
    private fun sound(side: Side, piece: IntRange): FloatArray {
        val step = RATE * EarPlan.STEP_MS / 1000
        val b = ByteArray(piece.count() * step * 2)
        RandomAccessFile(side.file, "r").use { it.seek(piece.first.toLong() * step * 2); it.readFully(b) }
        val s = Pcm.shorts(b)
        return FloatArray(maxOf(s.size, RATE * 11 / 10)) { if (it < s.size) s[it] / 32_768f else 0f }
    }
}

class EarJob : JobService() {
    private var job: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        job = Graph.scope.launch { val ok = LocalEar.download(applicationContext); jobFinished(params, !ok) }
        return true
    }
    /** What is there stays: the next one goes on from it. */
    override fun onStopJob(params: JobParameters): Boolean { job?.cancel(); return true }

    companion object {
        private const val ID = 7307
        fun start(ctx: Context) { ctx.getSystemService(JobScheduler::class.java)?.schedule(JobInfo.Builder(ID, ComponentName(ctx, EarJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setBackoffCriteria(30_000, JobInfo.BACKOFF_POLICY_LINEAR).build()) }
        fun stop(ctx: Context) { ctx.getSystemService(JobScheduler::class.java)?.cancel(ID) }
    }
}
