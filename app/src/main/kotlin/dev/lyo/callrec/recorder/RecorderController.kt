// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.recorder

import android.media.AudioFormat
import android.os.ParcelFileDescriptor
import dev.lyo.callrec.codec.AacEncoder
import dev.lyo.callrec.codec.AudioLevelMeter
import dev.lyo.callrec.codec.PcmEncoder
import dev.lyo.callrec.codec.StereoMixSink
import dev.lyo.callrec.codec.WavEncoder
import dev.lyo.callrec.core.L
import dev.lyo.callrec.core.tr
import dev.lyo.callrec.settings.RecordingFormat
import dev.lyo.callrec.storage.RecordingFile
import dev.lyo.callrec.storage.RecordingStorage
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.recording.CallTap
import io.github.joynix28.mark.Finder
import io.github.joynix28.mark.Mine
import java.io.FileInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Smart recorder. Combines a hard-coded fallback ladder with an in-call live
 * verification loop:
 *
 *   1. Pick a [Strategy]. Order: cached preferred → ladder, skipping
 *      `knownSilent` and `knownFailedInit`.
 *   2. Open the AudioRecord(s) via Shizuku UserService.
 *   3. Pump PCM into the encoder, **and** through an [AudioLevelMeter]
 *      that updates [levels] for the UI in real time.
 *   4. After [SILENCE_GRACE_MS] of contiguous silence on EVERY active
 *      track, mark the strategy as silent in [CapabilitiesStore], stop, and
 *      try the next strategy automatically.
 *
 * The cache means once we've found the working strategy on this device, the
 * next call hits it on the first try — no audible burning of the ladder.
 */
class RecorderController(
    private val client: RecorderClient,
    private val storage: RecordingStorage,
    private val capabilities: CapabilitiesStore,
    private val scope: CoroutineScope,
    private var sampleRate: Int = 16_000,
    private val formatProvider: () -> RecordingFormat = { RecordingFormat.AAC },
    private val fallbackOptionsProvider: () -> FallbackOptions = { FallbackOptions() },
    /** The other person does not want to be recorded, see [Finder]. From a thread of the capture, perhaps more than once. */
    private val refused: () -> Unit = {},
) {

    /** Picks `wav`/`m4a` and the matching encoder based on the current setting. */
    private fun currentExt(): String = when (formatProvider()) {
        RecordingFormat.WAV -> "wav"
        RecordingFormat.AAC -> "m4a"
    }
    private fun newEncoder(file: RecordingFile): PcmEncoder = when (formatProvider()) {
        RecordingFormat.WAV -> WavEncoder(file)
        RecordingFormat.AAC -> AacEncoder(file)
    }

    sealed interface Outcome {
        /** Both voices, one per side of a single stereo file. */
        data class Dual(val file: RecordingFile, val strategy: Strategy) : Outcome
        /** @param alone of the two sides asked for, only the user's was ever heard. */
        data class Single(val file: RecordingFile, val strategy: Strategy, val alone: Boolean = false) : Outcome
        data class Failed(val reason: String) : Outcome
    }

    sealed interface RecordingState {
        data object Idle : RecordingState
        data class Probing(val attempting: Strategy) : RecordingState
        data class Active(val outcome: Outcome) : RecordingState
        data class Failed(val reason: String) : RecordingState
    }

    /** Live level snapshot. UI reads this to draw the waveform bars. */
    data class Levels(
        val uplinkRms: Float = 0f,
        val downlinkRms: Float = 0f,
        /** True iff there's an active downlink/remote-side track. */
        val hasDownlink: Boolean = false,
        val totalFrames: Long = 0L,
    )

    private val _state = MutableStateFlow<RecordingState>(RecordingState.Idle)
    val state: StateFlow<RecordingState> = _state

    private val _levels = MutableStateFlow(Levels())
    val levels: StateFlow<Levels> = _levels

    private val pumpThreads = mutableListOf<Thread>()
    private var watchdog: Job? = null

    @Volatile private var uplinkMeter: AudioLevelMeter? = null
    @Volatile private var downlinkMeter: AudioLevelMeter? = null
    @Volatile private var activeOutcome: Outcome? = null
    @Volatile private var stopping = false

    /**
     * Whether the capability cache may be mutated for the current call
     * (bypass health Full at [startInternal]). [stop] needs it too: a
     * half-silent downgrade observed under a degraded bypass must not
     * poison the cache.
     */
    @Volatile private var cacheMutable = false

    fun setSampleRate(hz: Int) { sampleRate = hz }

    /**
     * Starts the most likely strategy and verifies it produces audible PCM.
     * If the verification fails, automatically rolls down the ladder.
     *
     * The whole flow runs on [scope] — the call site fires-and-forgets and
     * subscribes to [state] / [levels].
     *
     * @param only the one way that makes sense here: no other is tried, and nothing is learned from it.
     */
    fun start(callId: String, only: Strategy? = null) {
        // Here and not in the coroutine: a stop that comes first must win.
        stopping = false
        startJob = scope.launch { startInternal(callId, only) }
    }

    private var startJob: Job? = null

    private suspend fun startInternal(callId: String, only: Strategy?) {
        if (activeOutcome != null) { L.w("Recorder", "start() while already active — ignored"); return }
        val svc = client.service.value
        if (svc == null) {
            L.e("Recorder", "UserService not bound — transport binding race?")
            _state.value = RecordingState.Failed(tr(R.string.rec_err_not_connected))
            return
        }
        _levels.value = Levels()
        // Bypass health gate — refuse early on Failed (avoids cache poison),
        // proceed but don't mutate cache on Degraded, normal flow on Full.
        val bypassHealth = try {
            svc.bypassHealth
        } catch (_: android.os.RemoteException) {
            L.e("Recorder", "bypassHealth IPC failed — daemon unreachable")
            _state.value = RecordingState.Failed(tr(R.string.rec_err_unreachable))
            return
        }
        if (bypassHealth == 0 /* Failed */) {
            L.e("Recorder", "Bypass non-functional on ${android.os.Build.FINGERPRINT}")
            _state.value = RecordingState.Failed(tr(R.string.rec_err_rom))
            return
        }
        // What a changed voice puts in the file says nothing about this phone's captures.
        val mutateCache = bypassHealth == 2 /* Full */ && !CallTap.on && only == null
        cacheMutable = mutateCache

        val caps = capabilities.current() ?: Capabilities(android.os.Build.FINGERPRINT, null)
        L.i("Recorder", "caps preferred=${caps.preferredStrategy?.name ?: "-"} silent=${caps.knownSilent.map { it.name }} failedInit=${caps.knownFailedInit.map { it.name }}")
        if (only != null) { startOnly(svc, callId, only); return }
        val ladder = orderedLadder(caps).ifEmpty {
            // All strategies blacklisted — likely the cache got polluted from
            // prior attempts that failed for transient reasons (Shizuku not
            // bound yet, etc). Fall back to the full natural ladder rather
            // than refuse — better to retry than to declare the device dead.
            L.w("Recorder", "ladder filter emptied — using full natural list as last resort")
            capabilities.update { it.copy(knownFailedInit = emptySet(), knownSilent = emptySet()) }
            Strategy.values().filter { fallbackOptionsProvider().allows(it) }
        }
        L.i("Recorder", "callId=$callId ladder=${ladder.map { it.name }}")

        // First dual found half-silent during this call's probing. Kept as
        // a fallback: if no strategy captures both sides, we reopen it
        // rather than fail — one voice beats no recording.
        var fallbackHalfSilent: Strategy? = null

        for (strategy in ladder) {
            if (stopping) return
            _state.value = RecordingState.Probing(strategy)
            L.d("Recorder", "trying ${strategy.name}…")
            when (val result = openStrategy(svc, callId, strategy)) {
                is OpenResult.Transient -> {
                    L.w("Recorder", "${strategy.name} TRANSIENT: ${result.reason}")
                    _state.value = RecordingState.Failed(result.reason)
                    return  // bail without cache mutation
                }
                is OpenResult.InitFailure -> {
                    L.w("Recorder", "${strategy.name} INIT_FAIL: ${result.reason}")
                    if (mutateCache) {
                        capabilities.update { it.copy(knownFailedInit = it.knownFailedInit + strategy) }
                    }
                    continue
                }
                is OpenResult.Success -> {
                    L.i("Recorder", "${strategy.name} opened → verifying audibility")
                    // Strategy is open — kick off pumps and watch for silence.
                    adopt(result.outcome)
                    val verdict = waitForSignalOrSilence(strategy)
                    when (verdict) {
                        Verdict.Audible -> {
                            L.i("Recorder", "${strategy.name} AUDIBLE — adopting (uplink=${uplinkMeter?.lastRms} dn=${downlinkMeter?.lastRms})")
                            if (mutateCache && !CallTap.on) {
                                capabilities.update {
                                    it.copy(
                                        preferredStrategy = strategy,
                                        // Recovery: this strategy worked, drop it from
                                        // silence list and reset its strike count.
                                        knownSilent = it.knownSilent - strategy,
                                        silentStrikes = it.silentStrikes - strategy,
                                        halfSilent = it.halfSilent - strategy,
                                    )
                                }
                            }
                            return
                        }
                        Verdict.Silent, Verdict.HalfSilent -> {
                            val halfSilent = verdict == Verdict.HalfSilent
                            L.w("Recorder", "${strategy.name} ${if (halfSilent) "HALF-SILENT" else "SILENT"} for ${SILENCE_GRACE_MS}ms (uplink=${uplinkMeter?.lastRms} dn=${downlinkMeter?.lastRms})")
                            // Special case: SingleMic is the guaranteed last resort.
                            if (strategy == Strategy.SingleMic) {
                                L.i("Recorder", "SingleMic ambient was quiet but adopting anyway (last-resort)")
                                if (mutateCache) {
                                    capabilities.update { it.copy(preferredStrategy = strategy) }
                                }
                                return
                            }
                            // Tell the daemon to stop+release this AudioRecord BEFORE
                            // we drain the pumps. Without this the next strategy fails
                            // with `state=3 not IDLE` because the previous AudioRecord
                            // is still in RECORDSTATE_RECORDING.
                            runCatching { svc.stop() }
                            // Increment the consecutive-silent counter; only blacklist
                            // after SILENT_STRIKES_BEFORE_BLACKLIST in a row. One-off
                            // silence on Samsung means "modem hadn't opened the path
                            // yet" — not a permanent capability gap. A half-silent
                            // dual is different: one side is live, the other dead —
                            // record it as half-silent (demoted next call, kept as
                            // this call's fallback) instead of striking it.
                            if (halfSilent && fallbackHalfSilent == null) {
                                fallbackHalfSilent = strategy
                            }
                            if (mutateCache) {
                                capabilities.update { caps ->
                                    if (halfSilent) {
                                        caps.copy(halfSilent = caps.halfSilent + strategy)
                                    } else {
                                        val nextStrikes = (caps.silentStrikes[strategy] ?: 0) + 1
                                        val updated = caps.silentStrikes + (strategy to nextStrikes)
                                        caps.copy(
                                            silentStrikes = updated,
                                            knownSilent = if (nextStrikes >= Capabilities.SILENT_STRIKES_BEFORE_BLACKLIST)
                                                caps.knownSilent + strategy else caps.knownSilent,
                                        )
                                    }
                                }
                            }
                            teardown()
                            // Drop the just-written silent files — only a couple of
                            // seconds of zero PCM, not worth keeping.
                            when (val out = activeOutcome) {
                                is Outcome.Dual -> runCatching { java.io.File(out.file.path).delete() }
                                is Outcome.Single -> runCatching { java.io.File(out.file.path).delete() }
                                else -> Unit
                            }
                            activeOutcome = null
                            // loop continues to next strategy
                        }
                        Verdict.UserStopped -> return
                    }
                }
            }
        }
        // No strategy captured both sides. Reopen the first half-silent
        // dual rather than fail the recording outright — one voice beats
        // none, and its live side may be the full conversation on HALs
        // whose downlink carries sidetone.
        val fallback = fallbackHalfSilent
        if (fallback != null && !stopping) {
            L.i("Recorder", "ladder exhausted — reopening half-silent fallback ${fallback.name}")
            _state.value = RecordingState.Probing(fallback)
            val reopened = openStrategy(svc, callId, fallback)
            if (reopened is OpenResult.Success) {
                adopt(reopened.outcome)
                startWatchdog()
                return
            }
            L.w("Recorder", "half-silent fallback ${fallback.name} failed to reopen")
        }
        _state.value = RecordingState.Failed(tr(R.string.rec_err_silent))
    }

    private fun startOnly(svc: dev.lyo.callrec.aidl.IRecorderService, callId: String, only: Strategy) {
        _state.value = RecordingState.Probing(only)
        when (val result = openStrategy(svc, callId, only)) {
            is OpenResult.Transient -> { L.w("Recorder", "${only.name} TRANSIENT: ${result.reason}"); _state.value = RecordingState.Failed(result.reason) }
            is OpenResult.InitFailure -> { L.w("Recorder", "${only.name} INIT_FAIL: ${result.reason}"); _state.value = RecordingState.Failed(tr(R.string.rec_err_silent)) }
            is OpenResult.Success -> { adopt(result.outcome); startWatchdog() }
        }
    }

    /**
     * Builds the strategy try-order:
     *   - Start with the cached preferred (if any), bumped to the front.
     *   - Then default ladder order.
     *   - Drop strategies known to fail init or known silent.
     */
    private fun orderedLadder(caps: Capabilities): List<Strategy> {
        val skipFailed = caps.knownFailedInit
        val skipSilent = caps.knownSilent
        val fallbackOptions = fallbackOptionsProvider()
        val natural = Strategy.values().filter { fallbackOptions.allows(it) }
        val withPreferred = caps.preferredStrategy
            ?.takeIf { fallbackOptions.allows(it) }
            ?.let { listOf(it) + natural.filter { s -> s != it } }
            ?: natural
        val usable = withPreferred.filterNot { it in skipFailed }
        // If everything is in `knownSilent`, give it one more chance: silent
        // history may be stale (HAL behaviour can flip after BT switching).
        val base = if (usable.any { it !in skipSilent }) usable.filterNot { it in skipSilent } else usable
        // Half-silent duals go last (this also un-pins a half-silent
        // preferred strategy): a dual pairing the live side with a live
        // complement must be tried before the one already known to drop
        // a voice.
        return demoteHalfSilent(base, caps.halfSilent)
    }

    private fun openStrategy(
        svc: dev.lyo.callrec.aidl.IRecorderService,
        callId: String,
        strategy: Strategy,
    ): OpenResult = try {
        val outcome = if (strategy.isDual) tryDual(svc, callId, strategy)
                      else trySingle(svc, callId, strategy)
        when {
            outcome != null -> OpenResult.Success(outcome)
            else -> OpenResult.InitFailure(runCatching { svc.lastError }.getOrNull().orEmpty().ifEmpty { "init failed" })
        }
    } catch (_: android.os.DeadObjectException) {
        OpenResult.Transient(tr(R.string.rec_err_unreachable))
    } catch (e: android.os.RemoteException) {
        OpenResult.Transient(tr(R.string.rec_err_unreachable))
    } catch (e: SecurityException) {
        // Permanent: signing pin mismatch in daemon. Surface loud, do NOT cache.
        L.e("Recorder", "verifyCaller rejected — release signature mismatch?", e)
        OpenResult.Transient(tr(R.string.rec_err_signature))
    }

    private fun tryDual(
        svc: dev.lyo.callrec.aidl.IRecorderService,
        callId: String,
        strategy: Strategy,
    ): Outcome.Dual? {
        val upPair = ParcelFileDescriptor.createReliablePipe()
        val dnPair = ParcelFileDescriptor.createReliablePipe()
        val (upRead, upWrite) = upPair[0] to upPair[1]
        val (dnRead, dnWrite) = dnPair[0] to dnPair[1]

        val mask = try {
            svc.startDualRecord(strategy.uplinkSource!!, strategy.downlinkSource!!, sampleRate, upWrite, dnWrite)
        } catch (e: android.os.RemoteException) {
            // ALL RemoteException subclasses (DeadObject, TransactionTooLarge,
            // DeadSystemRuntime, etc.) bubble to openStrategy → Transient.
            // Without this branch, `catch (_: Throwable)` below swallows them
            // and returns 0 → InitFailure → poisons the capability cache for
            // a strategy that's actually working — the daemon just hiccuped.
            runCatching { upWrite.close() }; runCatching { dnWrite.close() }
            runCatching { upRead.close() }; runCatching { dnRead.close() }
            throw e
        } catch (_: Throwable) { 0 }
        runCatching { upWrite.close() }; runCatching { dnWrite.close() }

        if (mask != 0b11) {
            runCatching { upRead.close() }; runCatching { dnRead.close() }
            runCatching { svc.stop() }
            return null
        }

        val upMeter = AudioLevelMeter(sampleRate).also { uplinkMeter = it }
        val dnMeter = AudioLevelMeter(sampleRate).also { downlinkMeter = it }
        val file = storage.create(callId, "call", currentExt())
        val encoder = runCatching { newEncoder(file).also { it.open(sampleRate, 2) } }.getOrElse {
            L.e("Recorder", "encoder open failed", it)
            runCatching { upRead.close() }; runCatching { dnRead.close() }
            runCatching { svc.stop() }
            return null
        }
        val sink = StereoMixSink(encoder, sampleRate)
        pumpThreads += spawnMixPump(upRead, sink, 0, upMeter, strategy.uplinkSource == android.media.MediaRecorder.AudioSource.VOICE_UPLINK).also { it.start() }
        pumpThreads += spawnMixPump(dnRead, sink, 1, dnMeter).also { it.start() }
        return Outcome.Dual(file, strategy)
    }

    private fun trySingle(
        svc: dev.lyo.callrec.aidl.IRecorderService,
        callId: String,
        strategy: Strategy,
    ): Outcome.Single? {
        val pair = ParcelFileDescriptor.createReliablePipe()
        val (read, write) = pair[0] to pair[1]
        val channelMask = if (strategy.stereo) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
        val ok = try {
            svc.startSingleRecord(strategy.singleSource!!, sampleRate, channelMask, write)
        } catch (e: android.os.RemoteException) {
            // See tryDual: bubble ALL RemoteException subclasses up so
            // openStrategy classifies them as Transient — without this the
            // `catch (_: Throwable)` swallows everything except DeadObject
            // and the cache learns false negatives.
            runCatching { write.close() }
            runCatching { read.close() }
            throw e
        } catch (_: Throwable) { 0 }
        runCatching { write.close() }

        if (ok == 0) { runCatching { read.close() }; return null }

        val meter = AudioLevelMeter(sampleRate).also { uplinkMeter = it }
        downlinkMeter = null
        val tag = when (strategy) {
            Strategy.SingleVoiceCallStereo -> "voicecall_stereo"
            Strategy.SingleVoiceCallMono -> "voicecall_mono"
            Strategy.DualUnprocessedRemoteSubmix, Strategy.DualMicRemoteSubmix, Strategy.SingleRemoteSubmixStereo -> "remote_submix"
            Strategy.SingleVoiceCommunication -> "voice_communication"
            Strategy.SingleUnprocessed -> "unprocessed"
            Strategy.SingleCamcorder -> "camcorder"
            Strategy.SingleMic -> "mic"
            else -> "single"
        }
        val file = storage.create(callId, tag, currentExt())
        val channels = if (strategy.stereo) 2 else 1
        pumpThreads += spawnPump(read, file, channels = channels, meter = meter).also { it.start() }
        return Outcome.Single(file, strategy)
    }

    private fun adopt(out: Outcome) {
        activeOutcome = out
        _levels.value = _levels.value.copy(
            uplinkRms = 0f,
            downlinkRms = 0f,
            hasDownlink = out is Outcome.Dual,
            totalFrames = 0L,
        )
        _state.value = RecordingState.Active(out)
    }

    private sealed interface OpenResult {
        data class Success(val outcome: Outcome) : OpenResult
        data class InitFailure(val reason: String) : OpenResult
        data class Transient(val reason: String) : OpenResult
    }

    private enum class Verdict { Audible, HalfSilent, Silent, UserStopped }

    /**
     * Watches the meters for [SILENCE_GRACE_MS]. Returns:
     *   - [Verdict.Audible] as soon as the strategy proves it captures
     *     what it should: the single track for a single strategy, BOTH
     *     tracks for a dual. Adopting a dual on one audible side alone
     *     is what lost the local voice on HALs where MIC is dead in-call
     *     but the downlink works (and vice versa): the ladder stopped
     *     at the first half-live dual and never reached the pairing
     *     that captures both voices.
     *   - [Verdict.HalfSilent] after the grace window if a dual had
     *     exactly one audible side the whole time.
     *   - [Verdict.Silent] after the grace window if every active track
     *     has been silent the whole time.
     *   - [Verdict.UserStopped] if [stop] was called externally.
     */
    private suspend fun waitForSignalOrSilence(strategy: Strategy): Verdict {
        val deadline = System.currentTimeMillis() + SILENCE_GRACE_MS
        var upSeen = false
        var dnSeen = false
        while (System.currentTimeMillis() < deadline) {
            if (stopping) return Verdict.UserStopped
            val up = uplinkMeter
            val dn = downlinkMeter
            if (up == null) return Verdict.Silent // race; shouldn't happen
            _levels.value = _levels.value.copy(
                uplinkRms = up.lastRms,
                downlinkRms = dn?.lastRms ?: 0f,
                totalFrames = up.totalFrames,
            )
            if (up.isAudible) upSeen = true
            if (dn != null && dn.isAudible) dnSeen = true
            // A changed voice: what goes into the file comes from the line itself, however quiet. The capture only has to run.
            val fed = CallTap.on && up.totalFrames > sampleRate / 4 && (dn == null || dn.totalFrames > 0)
            val proven = fed || if (strategy.isDual) upSeen && dnSeen else upSeen
            if (proven) {
                startWatchdog()
                return Verdict.Audible
            }
            delay(LEVEL_TICK_MS)
        }
        // Sustained silence (or half-silence) over the full grace window.
        startWatchdog() // even if silent we keep updating UI; caller decides what to do
        return when {
            upSeen || dnSeen -> if (strategy.isDual) Verdict.HalfSilent else Verdict.Audible
            else -> Verdict.Silent
        }
    }

    /** Background loop that just keeps [levels] flowing while we record. */
    private fun startWatchdog() {
        watchdog?.cancel()
        watchdog = scope.launch {
            while (activeOutcome != null && !stopping) {
                val up = uplinkMeter ?: break
                val dn = downlinkMeter
                _levels.value = _levels.value.copy(
                    uplinkRms = up.lastRms,
                    downlinkRms = dn?.lastRms ?: 0f,
                    hasDownlink = dn != null,
                    totalFrames = up.totalFrames,
                )
                delay(LEVEL_TICK_MS)
            }
        }
    }

    /**
     * Stop the active recording, drain pumps, finalise file headers, and
     * return the (possibly downgraded) outcome.
     *
     * Post-mortem cleanup: if a Dual outcome ended up with one side
     * permanently silent (max RMS below the audible floor over the entire
     * call), drop that file and downgrade the result to Single. On Samsung
     * this is the common case for VOICE_UPLINK — the modem refuses to
     * expose the local-mic stream even with shell UID, but VOICE_DOWNLINK
     * sums both sides via sidetone, so the downlink track has the full
     * conversation. Without this downgrade the user ends up with two files,
     * one of which is two minutes of zero PCM.
     *
     * Suspending so callers can await on a coroutine without blocking. The
     * pump threads can take up to 2 s each to drain on EOF — calling this
     * synchronously from the main thread (as the earlier `fun stop(): Outcome?`
     * did) risked an ANR up to 4 s. The join now runs on `Dispatchers.IO`.
     */
    suspend fun stop(): Outcome? {
        stopping = true
        // Still opening a source: it notices within a moment. Left alone, it would go on recording after the stop.
        withTimeoutOrNull(8_000) { startJob?.join() }
        client.service.value?.runCatching { stop() }
        // Snapshot per-side max RMS BEFORE teardown nulls out the meters.
        val upMax = uplinkMeter?.maxRms ?: 0f
        val dnMax = downlinkMeter?.maxRms ?: 0f
        val upFloor = uplinkMeter?.calibratedFloor ?: 0.001f
        val dnFloor = downlinkMeter?.calibratedFloor ?: 0.001f
        withContext(Dispatchers.IO) { teardown() }
        val rawOutcome = activeOutcome
        val out = downgradeIfHalfSilent(rawOutcome, upMax, dnMax, upFloor, dnFloor)
        // A downgrade proves this dual drops a voice on this HAL. Feed it
        // back into the cache — demote the strategy and un-pin it if it
        // was preferred — otherwise every future call repeats the same
        // one-voice recording.
        val downgradedStrategy = (rawOutcome as? Outcome.Dual)
            ?.takeIf { out is Outcome.Single }
            ?.strategy
        if (cacheMutable && downgradedStrategy != null) {
            capabilities.update { caps ->
                caps.copy(
                    halfSilent = caps.halfSilent + downgradedStrategy,
                    preferredStrategy = caps.preferredStrategy
                        ?.takeIf { it != downgradedStrategy },
                )
            }
        }
        activeOutcome = null
        watchdog?.cancel(); watchdog = null
        _levels.value = Levels()
        _state.value = RecordingState.Idle
        return out
    }

    private fun downgradeIfHalfSilent(
        out: Outcome?, upMax: Float, dnMax: Float,
        upFloor: Float, dnFloor: Float,
    ): Outcome? {
        if (out !is Outcome.Dual) return out
        val upSilent = upMax < upFloor + AUDIBLE_DELTA
        val dnSilent = dnMax < dnFloor + AUDIBLE_DELTA
        return when {
            upSilent && !dnSilent -> {
                L.i("Recorder", "downgrade: uplink silent (max=$upMax)")
                Outcome.Single(out.file, out.strategy)
            }
            dnSilent && !upSilent -> {
                L.i("Recorder", "downgrade: downlink silent (max=$dnMax)")
                Outcome.Single(out.file, out.strategy, alone = true)
            }
            else -> out
        }
    }

    private fun teardown() {
        // Pumps drain on EOF (UserService closed write end).
        // 5s gives encoder.close()'s muxer.stop() time to write the moov atom on slow storage
        pumpThreads.forEach { runCatching { it.join(5_000) } }
        pumpThreads.clear()
        uplinkMeter = null
        downlinkMeter = null
    }

    private fun spawnPump(
        pfd: ParcelFileDescriptor,
        file: RecordingFile,
        channels: Int,
        meter: AudioLevelMeter,
    ): Thread = Thread({
        var encoder: PcmEncoder? = null
        var input: FileInputStream? = null
        try {
            // open() can throw on cut-down ROMs; finally must still close the pipe so the daemon's pump stops blocking on the read end
            encoder = newEncoder(file).also { it.open(sampleRate, channels) }
            input = FileInputStream(pfd.fileDescriptor)
            val buf = ByteArray(8 * 1024)
            val finder = Finder(Mine::began)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) { if (finder.end()) refused(); break }
                CallTap.replace(buf, n, CallTap.BOTH, channels)
                if (!finder.found && finder.hear(buf, n, channels)) refused()
                encoder.writePcm(buf, 0, n)
                meter.update(buf, 0, n)
            }
        } finally {
            runCatching { encoder?.close() }
            runCatching { input?.close() }
            runCatching { pfd.close() }
        }
    }, "callrec-pump-${file.tag}").apply { isDaemon = true }

    /** One side of a dual recording; the sink closes the file once both sides ended. @param line it is what leaves for the network, not a microphone. */
    private fun spawnMixPump(pfd: ParcelFileDescriptor, sink: StereoMixSink, side: Int, meter: AudioLevelMeter, line: Boolean = false): Thread = Thread({
        var input: FileInputStream? = null
        try {
            input = FileInputStream(pfd.fileDescriptor)
            val buf = ByteArray(8 * 1024)
            val finder = Finder(Mine::began)
            // Some phones hand over both voices on the side of the user, and nothing on the other.
            fun theirs() = side == 1 || (downlinkMeter?.let { it.maxRms < it.calibratedFloor + AUDIBLE_DELTA } ?: true)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) { if (finder.end() && theirs()) refused(); break }
                if (line && CallTap.on) CallTap.raw?.invoke(buf, n)
                CallTap.replace(buf, n, side)
                if (finder.hear(buf, n) && theirs()) refused()
                sink.write(side, buf, n)
                meter.update(buf, 0, n)
            }
        } catch (t: Throwable) {
            L.w("Recorder", "pump $side ended: ${t.message}")
        } finally {
            runCatching { sink.finish(side) }
            runCatching { input?.close() }
            runCatching { pfd.close() }
        }
    }, "callrec-mix-$side").apply { isDaemon = true }

    companion object {
        /**
         * Mirrors [AudioLevelMeter.AUDIBLE_DELTA]. We can't reference it directly
         * because it's `private` over there; this duplication is intentional —
         * keeping the threshold private to the meter avoids exporting it as API.
         * Update both if either changes.
         */
        private const val AUDIBLE_DELTA = 0.008f
        /** UI tick + watchdog cadence. */
        private const val LEVEL_TICK_MS = 60L
        /**
         * Window we wait for SOME signal before declaring silence. Pixel
         * ringback fires within ~1 s, so 2.5 s would be enough — but Samsung
         * One UI takes 3-5 s after OFFHOOK before the modem actually opens
         * the audio path. With a 2.5 s window we declared SingleVoiceCallStereo
         * silent on calls that were perfectly recordable a second later. 5 s
         * is the sweet spot: still feels instant on Pixel, gives Samsung the
         * time it needs.
         */
        private const val SILENCE_GRACE_MS = 5_000L
    }
}
