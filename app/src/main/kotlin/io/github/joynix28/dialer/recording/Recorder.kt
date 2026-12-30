// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.recording

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import dev.lyo.callrec.recorder.CapabilitiesStore
import dev.lyo.callrec.recorder.DaemonHealth
import dev.lyo.callrec.recorder.FallbackOptions
import dev.lyo.callrec.recorder.LocalMicClient
import dev.lyo.callrec.recorder.RecorderController
import dev.lyo.callrec.recorder.ShizukuClient
import dev.lyo.callrec.recorder.Strategy
import dev.lyo.callrec.recorder.SwitchingRecorderClient
import dev.lyo.callrec.settings.RecordingFormat
import dev.lyo.callrec.settings.TransportMode
import dev.lyo.callrec.storage.RecordingStorage
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.RecordMode
import io.github.joynix28.dialer.core.Settings
import io.github.joynix28.dialer.data.Copies
import io.github.joynix28.dialer.data.Db
import io.github.joynix28.dialer.data.Recording
import io.github.joynix28.dialer.system.MicAccessService
import io.github.joynix28.dialer.system.Notices
import io.github.joynix28.dialer.system.OwnLink
import io.github.joynix28.dialer.ui.toast
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class RecorderUi(
    val phase: Phase = Phase.IDLE,
    val startedAt: Long = 0,
    /** Only the user's side can be heard. */
    val micOnly: Boolean = false,
    val error: String? = null,
) {
    enum class Phase { IDLE, STARTING, RECORDING, FAILED }
    val busy: Boolean get() = phase == Phase.STARTING || phase == Phase.RECORDING
}

/** Which call is being recorded; copied so it survives the end of the call. */
data class RecordedCall(val number: String, val name: String?, val incoming: Boolean, /** Package of another app, when the call is one of its own. */ val app: String? = null, /** The same for everything recorded in one call. */ val id: String = "")

/**
 * Records the current call with Androcord's engine and files the result.
 *
 * Transport order: the privileged service (Shizuku, root or the app's own link), then the microphone.
 * All public functions are safe to call from any thread.
 */
class Recorder(private val ctx: Context, private val scope: CoroutineScope, private val settings: Settings, private val db: Db) {

    /** The privileged side needs Android 12 (AudioRecord.Builder.setContext). */
    val privilegedSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    private val transport = MutableStateFlow(if (privilegedSupported) TransportMode.SHIZUKU else TransportMode.MIC)
    val shizuku: ShizukuClient by lazy { ShizukuClient(ctx) }
    val capabilities: CapabilitiesStore by lazy { CapabilitiesStore(ctx) }
    private val mic by lazy { LocalMicClient(ctx) }
    private val client by lazy { SwitchingRecorderClient(transport, shizuku, mic, scope) }
    private val storage by lazy { RecordingStorage(ctx) }

    private val controller by lazy {
        RecorderController(
            client = client,
            storage = storage,
            capabilities = capabilities,
            scope = scope,
            formatProvider = { if (settings.recordWav.value) RecordingFormat.WAV else RecordingFormat.AAC },
            fallbackOptionsProvider = {
                FallbackOptions(settings.recordRemoteSubmix.value, settings.recordVoiceComm.value, settings.recordRawMic.value)
            },
            refused = ::refuse,
        ).also { observe(it) }
    }

    private val _ui = MutableStateFlow(RecorderUi())
    val ui: StateFlow<RecorderUi> = _ui
    val levels: StateFlow<RecorderController.Levels> get() = controller.levels

    private val lock = Mutex()
    private var call: RecordedCall? = null
    private var callId = ""
    private var startedWall = 0L
    private var startedTick = 0L
    private var starting: Job? = null
    private var auto = false
    /** The other person forbade it, until the end of this call. */
    @Volatile private var refused = false
    /** What this call already gave: somebody may stop and begin again. Goes with the rest when it is forbidden. */
    private val pieces = LinkedHashSet<String>()
    private var lastId = ""
    /** Being closed: the button already says so, whatever the capture still tells. */
    @Volatile private var closing = false

    private fun observe(c: RecorderController) {
        scope.launch {
            c.state.collect { s ->
                if (closing) return@collect
                when (s) {
                    is RecorderController.RecordingState.Active -> {
                        val strategy = when (val o = s.outcome) {
                            is RecorderController.Outcome.Dual -> o.strategy
                            is RecorderController.Outcome.Single -> o.strategy
                            is RecorderController.Outcome.Failed -> null
                        }
                        _ui.value = RecorderUi(RecorderUi.Phase.RECORDING, startedTick, micOnly = strategy?.micOnly == true)
                    }
                    is RecorderController.RecordingState.Failed -> _ui.value = RecorderUi(RecorderUi.Phase.FAILED, error = s.reason)
                    is RecorderController.RecordingState.Probing -> if (_ui.value.phase != RecorderUi.Phase.RECORDING) {
                        _ui.value = RecorderUi(RecorderUi.Phase.STARTING, startedTick)
                    }
                    RecorderController.RecordingState.Idle -> if (_ui.value.phase == RecorderUi.Phase.RECORDING) _ui.value = RecorderUi()
                }
            }
        }
    }

    /** Applies the automatic rules. The user must have read the legal notice first. */
    fun shouldRecord(number: String, isContact: Boolean, iso: String): Boolean {
        if (!settings.recordConsentSeen.value) return false
        return when (settings.recordMode.value) {
            RecordMode.OFF, RecordMode.MANUAL -> false
            RecordMode.ALL -> true
            RecordMode.UNKNOWN -> !isContact
            RecordMode.CONTACTS -> isContact
            RecordMode.CHOSEN -> settings.recordChosen.value.any { PhoneNumbers.same(it, number, iso) }
        }
    }

    /** @param auto nobody pressed anything: it can be taken back, see [stop]. */
    fun start(c: RecordedCall, auto: Boolean = false) {
        // The telephone rings through a call of another app: its recording ends there, and the new one has its turn.
        if (c.app == null && app != null && _ui.value.busy) { val done = stop(); scope.launch { done.join(); start(c, auto) }; return }
        if (starting?.isActive == true || _ui.value.busy) return
        if (refused) { _ui.value = RecorderUi(RecorderUi.Phase.FAILED, error = ctx.getString(R.string.rec_refused)); return }
        Logbook.add("recording", "asked for${if (auto) " by the settings" else ""}")
        this.auto = auto
        _ui.value = RecorderUi(RecorderUi.Phase.STARTING, SystemClock.elapsedRealtime())
        Graph.summaries.forgetLatest()
        starting = scope.launch {
            lock.withLock {
                call = c
                if (c.id != lastId) { lastId = c.id; pieces.clear() }
                callId = storage.newCallId() + "-" + java.lang.Long.toString(System.currentTimeMillis(), 36)
                startedWall = System.currentTimeMillis()
                startedTick = SystemClock.elapsedRealtime()
                if (!pickTransport(c.app == null)) {
                    call = null
                    _ui.value = RecorderUi(RecorderUi.Phase.FAILED, error = ctx.getString(R.string.rec_err_no_method))
                    return@withLock
                }
                awaitCallAudio()
                controller.start(callId, if (c.app != null) Strategy.AppCall else null)
            }
        }
    }

    /** First transport that answers wins; the slow ones only get a moment to connect. */
    /** @param mic our own microphone will do when there is nothing better. */
    private suspend fun pickTransport(mic: Boolean): Boolean {
        val order = buildList {
            if (privilegedSupported) add(TransportMode.SHIZUKU)
            if (mic) add(TransportMode.MIC)
        }
        for (mode in order) {
            // Without the accessibility switch Android feeds silence to our microphone during calls.
            if (mode == TransportMode.MIC && !MicAccessService.isEnabled(ctx)) continue
            // Without Shizuku, the app's own link: there in an instant when its process lives.
            if (mode == TransportMode.SHIZUKU && OwnLink.leads) OwnLink.within(ctx, 6_000)
            transport.value = mode
            client.attach()
            client.refresh()
            if (mode == TransportMode.SHIZUKU && shizuku.health.value.let { it is DaemonHealth.NotInstalled || it is DaemonHealth.NotRunning || it is DaemonHealth.NoPermission || it is DaemonHealth.Unhealthy }) {
                continue
            }
            val ready = withTimeoutOrNull(if (mode == TransportMode.MIC) 1_500L else 9_000L) {
                client.service.first { it != null }
            }
            if (ready != null) return true
            Logbook.bad("recording", "$mode does not answer")
        }
        return false
    }

    /** Opening before the modem routes audio gives silence. Up to six seconds, then try anyway. */
    private suspend fun awaitCallAudio() {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        repeat(60) {
            if (am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION) return
            delay(100)
        }
    }

    /**
     * @param summary send it to the artificial intelligence once it is saved.
     * @param byHand the user pressed stop. Soon after an automatic start it means "not this one": nothing is kept.
     */
    fun stop(summary: Boolean = false, byHand: Boolean = false): Job = close(summary, byHand, over = !byHand)

    /** Nothing of this call is kept, not even what was recorded before it was known. */
    private fun refuse() {
        if (refused) return
        refused = true
        Logbook.add("recording", "forbidden by the other person")
        close(summary = false, byHand = false, over = false)
    }

    /** Nothing stays: neither this file, nor what the same call gave before. Written over first, so that nothing is left to find again. */
    private suspend fun forget(f: File?) = withContext(Dispatchers.IO) {
        f?.let(RecordingFiles::wipe)
        if (pieces.isEmpty()) return@withContext
        val before = db.recordingsNow().filter { it.callId in pieces }
        before.forEach { if (!it.path.startsWith("content:")) RecordingFiles.wipe(File(it.path)) }
        RecordingFiles.delete(ctx, before)
        Logbook.add("recording", "${before.size} earlier of this call deleted too")
        // A summary that was still being written.
        val late = pieces.toList(); pieces.clear()
        scope.launch { delay(120_000); late.forEach { db.deleteSummary(it) } }
    }

    /** @param over the call has ended: the next one starts from nothing. */
    private fun close(summary: Boolean, byHand: Boolean, over: Boolean): Job {
        // As the person saw it: the time the capture takes to close does not count.
        val ui = _ui.value
        val lasted = if (ui.phase == RecorderUi.Phase.RECORDING) SystemClock.elapsedRealtime() - ui.startedAt else 0
        val drop = auto && byHand && !summary && Slip.drops(lasted, settings.recordSlip.value)
        if (ui.busy) Logbook.add("recording", "stopped after ${lasted / 1000} s${if (byHand) " by the user" else ""}")
        if (ui.busy) { closing = true; _ui.value = RecorderUi() }
        val opening = starting
        return scope.launch {
            opening?.join()
            try { lock.withLock {
                val c = call ?: run { if (_ui.value.phase != RecorderUi.Phase.IDLE && (over || !refused)) _ui.value = RecorderUi(); if (refused) forget(null); return@withLock }
                call = null
                val out = controller.stop()
                val (file, method, micOnly) = when (out) {
                    is RecorderController.Outcome.Dual -> Triple(out.file, out.strategy.name, false)
                    is RecorderController.Outcome.Single -> Triple(out.file, out.strategy.name, out.strategy.micOnly || out.alone)
                    // Stopped before any source was open.
                    else -> { _ui.value = RecorderUi(); client.unbind(false); if (drop) withContext(Dispatchers.Main) { ctx.toast(R.string.slip_done) }; return@withLock }
                }
                client.unbind(false)
                _ui.value = RecorderUi()
                val f = File(file.path)
                if (refused) {
                    forget(f)
                    val why = ctx.getString(R.string.rec_refused)
                    if (!over) _ui.value = RecorderUi(RecorderUi.Phase.FAILED, error = why)
                    withContext(Dispatchers.Main) { ctx.toast(why) }
                    if (settings.recordNotify.value) Notices.notRecorded(ctx, c.name ?: Labels.number(c.number))
                    return@withLock
                }
                if (drop) {
                    f.delete()
                    Journal.add("recording", "taken back after $lasted ms")
                    withContext(Dispatchers.Main) { ctx.toast(R.string.slip_done) }
                    return@withLock
                }
                val duration = SystemClock.elapsedRealtime() - startedTick
                if (!f.exists() || f.length() < MIN_BYTES || duration < MIN_MS) {
                    f.delete()
                    return@withLock
                }
                var rec = Recording(0, callId, c.number, c.name, startedWall, duration, c.incoming, f.path, null, if (c.app != null) "$method:${c.app}" else method, false)
                val folder = settings.recordFolder.value
                if (folder.isNotEmpty()) withContext(Dispatchers.IO) { RecordingFiles.moveToFolder(ctx, rec, folder) }?.let { rec = rec.copy(path = it) }
                db.saveRecording(rec)
                pieces += rec.callId
                Copies.soon(ctx)
                Logbook.add("recording", "kept: $method, ${f.length() / 1024} KB, ${duration / 1000} s${if (micOnly) ", microphone only" else ""}")
                val sent = summary || settings.aiAutoSummary.value && Graph.summaries.agreed() && Graph.summaries.ready() && duration >= AUTO_SUMMARY_MS
                if (sent) Graph.summaries.request(rec)
                else Journal.add("summary", "not asked: on=${settings.aiAutoSummary.value} agreed=${Graph.summaries.agreed()} key=${Graph.summaries.ready()} ${duration / 1000} s of call")
                // The summary brings its own notification.
                if (settings.recordNotify.value && !sent) Notices.recorded(ctx, rec, micOnly)
            } } finally { closing = false; if (over) { refused = false; pieces.clear() } }
        }
    }

    /** Package of the app whose call is being recorded, null for an ordinary call or none. */
    val app: String? get() = call?.app
    val forbidden: Boolean get() = refused

    fun toggle(c: RecordedCall) { if (_ui.value.busy) stop() else start(c) }

    /** What the settings page and the health check show. */
    enum class Readiness { BOTH_SIDES, MIC_ONLY, NOTHING }

    fun readiness(): Readiness {
        if (privilegedSupported) {
            shizuku.recompute()
            val s = shizuku.health.value
            if (s is DaemonHealth.Bound || s is DaemonHealth.Idle) return Readiness.BOTH_SIDES
        }
        val mic = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED && MicAccessService.isEnabled(ctx)
        return if (mic) Readiness.MIC_ONLY else Readiness.NOTHING
    }

    /** After a reboot. */
    fun warmUp() {
        if (!privilegedSupported || settings.recordMode.value == RecordMode.OFF) return
        scope.launch {
            runCatching { shizuku.attach() }
        }
    }

    private companion object {
        const val MIN_BYTES = 1_024L
        const val MIN_MS = 1_500L
        /** Below that nobody said anything. */
        const val AUTO_SUMMARY_MS = 5_000L
    }
}
