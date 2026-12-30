// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.recorder

import android.content.Context
import android.media.MediaRecorder.AudioSource
import android.os.Build
import io.github.joynix28.dialer.R
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Persisted knowledge about which capture strategy actually worked on this
 * exact device + OS build. Critical for two reasons:
 *
 *   1. Avoids burning ~3 seconds of every call on the fallback ladder when
 *      we already know the answer.
 *   2. Acts as the "we observed silence on strategy X — don't try it again
 *      this OS build" memory, so a one-time HAL refusal doesn't haunt every
 *      future call.
 *
 * Cache is keyed on [Build.FINGERPRINT] so an OS update auto-invalidates it.
 */
data class Capabilities(
    val fingerprint: String,
    /** Last strategy we *successfully* recorded with (audible). */
    val preferredStrategy: Strategy?,
    /** Strategies we observed produce silence on this build — skip them. */
    val knownSilent: Set<Strategy> = emptySet(),
    /** Strategies whose AudioRecord ctor failed outright on the device. */
    val knownFailedInit: Set<Strategy> = emptySet(),
    /**
     * Dual strategies observed with exactly one side silent for a whole
     * call (e.g. MIC dead in-call on some Xiaomi HALs while the downlink
     * works). Not blacklisted — the live side may still be the best
     * fallback — but demoted below every other strategy so a dual pairing
     * the live side with a live complement gets its chance first.
     */
    val halfSilent: Set<Strategy> = emptySet(),
    /**
     * Per-strategy count of consecutive silent probes. We only promote to
     * [knownSilent] after [SILENT_STRIKES_BEFORE_BLACKLIST] in a row, because
     * Samsung modems are non-deterministically slow to open the audio path —
     * one silent probe may simply mean "we sampled before the path was hot".
     * Audible verdict resets the counter for that strategy.
     */
    val silentStrikes: Map<Strategy, Int> = emptyMap(),
) {
    companion object {
        const val SILENT_STRIKES_BEFORE_BLACKLIST = 3
    }
}

/** Optional fallback families tried after the cellular VOICE_* sources. */
enum class FallbackGroup { CORE, REMOTE_SUBMIX, VOICE_COMMUNICATION, RAW_MIC, MIC, /** Never tried by itself, see [Strategy.AppCall]. */ APP }

data class FallbackOptions(
    val remoteSubmix: Boolean = true,
    val voiceCommunication: Boolean = true,
    val rawMic: Boolean = true,
) {
    fun allows(strategy: Strategy): Boolean = when (strategy.fallbackGroup) {
        FallbackGroup.CORE, FallbackGroup.MIC -> true
        FallbackGroup.REMOTE_SUBMIX -> remoteSubmix
        FallbackGroup.VOICE_COMMUNICATION -> voiceCommunication
        FallbackGroup.RAW_MIC -> rawMic
        FallbackGroup.APP -> false
    }
}

/**
 * Moves [halfSilent] strategies to the end of [ladder], preserving the
 * relative order of everything else. Pure function so the ordering rule
 * is unit-testable without Android.
 */
internal fun demoteHalfSilent(ladder: List<Strategy>, halfSilent: Set<Strategy>): List<Strategy> =
    if (halfSilent.isEmpty()) ladder
    else ladder.filterNot { it in halfSilent } + ladder.filter { it in halfSilent }

/** A capture attempt, ordered from most-preferred to last-resort. */
enum class Strategy(
    val uplinkSource: Int?,
    val downlinkSource: Int?,
    val singleSource: Int?,
    val stereo: Boolean,
    val isDual: Boolean,
    val fallbackGroup: FallbackGroup = FallbackGroup.CORE,
) {
    DualUplinkDownlink(AudioSource.VOICE_UPLINK, AudioSource.VOICE_DOWNLINK, null, false, true),
    DualMicDownlink(AudioSource.MIC, AudioSource.VOICE_DOWNLINK, null, false, true),
    // Sur certains HAL (Xiaomi), MIC est muet pendant un appel alors que le
    // micro brut UNPROCESSED capte encore la voix locale : le jumeler à la
    // descente avant de passer aux sources uniques.
    DualUnprocessedDownlink(AudioSource.UNPROCESSED, AudioSource.VOICE_DOWNLINK, null, false, true),
    SingleVoiceCallStereo(null, null, AudioSource.VOICE_CALL, true, false),
    SingleVoiceCallMono(null, null, AudioSource.VOICE_CALL, false, false),

    // Secours hors VOICE_* : REMOTE_SUBMIX capte le mix de sortie système.
    // Sur certains appareils/VoIP il contient la voix distante ; sur un appel
    // cellulaire il peut être silencieux, donc l’échelle le vérifie comme les
    // autres stratégies avant de l’adopter.
    // REMOTE_SUBMIX ne contient que la voix distante. Le jumeler au micro
    // brut (qui capte la voix locale même quand MIC est muet pendant
    // l’appel) pour ne pas perdre son propre côté.
    DualUnprocessedRemoteSubmix(AudioSource.UNPROCESSED, AudioSource.REMOTE_SUBMIX, null, false, true, FallbackGroup.REMOTE_SUBMIX),
    DualMicRemoteSubmix(AudioSource.MIC, AudioSource.REMOTE_SUBMIX, null, false, true, FallbackGroup.REMOTE_SUBMIX),
    SingleRemoteSubmixStereo(null, null, AudioSource.REMOTE_SUBMIX, true, false, FallbackGroup.REMOTE_SUBMIX),

    // Secours micro optimisé communication : annulation d’écho/réduction de
    // bruit orientées VoIP. Utile si le HAL expose mieux cette voie que MIC.
    SingleVoiceCommunication(null, null, AudioSource.VOICE_COMMUNICATION, false, false, FallbackGroup.VOICE_COMMUNICATION),

    // Secours micro brut : moins de traitement, meilleur en haut-parleur pour
    // capter acoustiquement les deux côtés quand les sources d’appel refusent.
    SingleUnprocessed(null, null, AudioSource.UNPROCESSED, false, false, FallbackGroup.RAW_MIC),
    SingleCamcorder(null, null, AudioSource.CAMCORDER, false, false, FallbackGroup.RAW_MIC),

    SingleMic(null, null, AudioSource.MIC, false, false, FallbackGroup.MIC),

    /** A call of another app: the microphone on one side, the copy of what that app plays on the other. The number is AppCallTap.SOURCE. */
    AppCall(AudioSource.MIC, 1_001, null, false, true, FallbackGroup.APP);

    /** Short description shown next to a recording. */
    val label: Int get() = when (this) {
        DualUplinkDownlink -> R.string.rec_method_dual
        DualMicDownlink, DualUnprocessedDownlink -> R.string.rec_method_mic_downlink
        SingleVoiceCallStereo, SingleVoiceCallMono -> R.string.rec_method_call
        DualUnprocessedRemoteSubmix, DualMicRemoteSubmix, SingleRemoteSubmixStereo -> R.string.rec_method_submix
        SingleVoiceCommunication, SingleUnprocessed, SingleCamcorder, SingleMic -> R.string.rec_method_mic
        AppCall -> R.string.rec_method_app
    }

    /** Only the microphone was heard: the other person is missing unless on speaker. */
    val micOnly: Boolean get() = !isDual && singleSource != AudioSource.VOICE_CALL && singleSource != AudioSource.REMOTE_SUBMIX
}

/** Capability cache. Written only from the recorder coroutine, hence the plain mutex. */
class CapabilitiesStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("recorder_capabilities", Context.MODE_PRIVATE)
    private val lock = Mutex()

    private fun parse(key: String): Set<Strategy> =
        sp.getStringSet(key, null).orEmpty().mapNotNull { n -> Strategy.entries.firstOrNull { it.name == n } }.toSet()

    private fun read(): Capabilities? {
        if (sp.getString("fingerprint", null) != Build.FINGERPRINT) return null
        val strikes = sp.getStringSet("strikes", null).orEmpty().mapNotNull { e ->
            val (n, c) = e.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            val st = Strategy.entries.firstOrNull { it.name == n } ?: return@mapNotNull null
            st to (c.toIntOrNull() ?: return@mapNotNull null)
        }.toMap()
        return Capabilities(
            fingerprint = Build.FINGERPRINT,
            preferredStrategy = sp.getString("preferred", null)?.let { n -> Strategy.entries.firstOrNull { it.name == n } },
            knownSilent = parse("silent"),
            knownFailedInit = parse("failed"),
            halfSilent = parse("half"),
            silentStrikes = strikes,
        )
    }

    suspend fun current(): Capabilities? = lock.withLock { read() }

    suspend fun update(transform: (Capabilities) -> Capabilities) = lock.withLock {
        val next = transform(read() ?: Capabilities(Build.FINGERPRINT, null))
        fun names(s: Set<Strategy>) = s.map { it.name }.toSet()
        sp.edit()
            .putString("fingerprint", next.fingerprint)
            .putString("preferred", next.preferredStrategy?.name)
            .putStringSet("silent", names(next.knownSilent))
            .putStringSet("failed", names(next.knownFailedInit))
            .putStringSet("half", names(next.halfSilent))
            .putStringSet("strikes", next.silentStrikes.map { "${it.key.name}=${it.value}" }.toSet())
            .apply()
    }

    fun clear() = sp.edit().clear().apply()
}
