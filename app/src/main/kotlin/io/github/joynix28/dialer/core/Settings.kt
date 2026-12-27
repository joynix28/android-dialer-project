// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import android.content.Context
import android.content.SharedPreferences
import io.github.joynix28.dialer.spam.QuietHours
import io.github.joynix28.dialer.spam.SpamAction
import io.github.joynix28.dialer.spam.SpamConfig
import io.github.joynix28.dialer.spam.SpamPacks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** One preference: a hot value for the UI and a synchronous one for call-time code. */
class Setting<T> internal constructor(
    val key: String,
    val default: T,
    initial: T,
    private val encode: (T) -> String,
    private val decode: (String) -> T?,
    private val store: (String) -> Unit,
) {
    private val state = MutableStateFlow(initial)
    val flow: StateFlow<T> = state

    var value: T
        get() = state.value
        set(v) {
            state.value = v
            store(encode(v))
        }

    fun export(): String = encode(value)

    /** Ignores values this version cannot read. */
    fun import(raw: String): Boolean {
        val v = decode(raw) ?: return false
        value = v
        return true
    }
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class Accent(val argb: Long) {
    BLUE(0xFF3A66F0), GREEN(0xFF1E9E63), ORANGE(0xFFE2711D), PINK(0xFFD63E7C), VIOLET(0xFF7A52E0), GRAPHITE(0xFF59616E)
}
enum class KeypadSize(val scale: Float) { COMPACT(0.86f), NORMAL(1f), LARGE(1.16f) }
enum class KeypadScript { AUTO, LATIN, GREEK, CYRILLIC, HEBREW, ARABIC }
enum class StartTab { PHONE, CONTACTS, FAVOURITES }
enum class IncomingStyle { FULL_SCREEN, BANNER }
enum class AnswerStyle { BUTTONS, SLIDE }
enum class FloatingMode { OFF, PIP, BUBBLE }
enum class RecordMode { OFF, MANUAL, ALL, UNKNOWN, CONTACTS, CHOSEN }
enum class CallerIdMode { NETWORK, HIDE, SHOW }

/**
 * All user settings. Backed by SharedPreferences because the incoming-call path
 * needs its answers synchronously, before the first ring.
 */
class Settings(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val registry = LinkedHashMap<String, Setting<*>>()

    private fun <T> make(key: String, default: T, encode: (T) -> String, decode: (String) -> T?): Setting<T> {
        val initial = sp.getString(key, null)?.let(decode) ?: default
        return Setting(key, default, initial, encode, decode) { sp.edit().putString(key, it).apply() }
            .also { registry[key] = it }
    }
    private fun bool(key: String, d: Boolean) = make(key, d, { it.toString() }, { it.toBooleanStrictOrNull() })
    private fun int(key: String, d: Int) = make(key, d, { it.toString() }, { it.toIntOrNull() })
    private fun float(key: String, d: Float) = make(key, d, { it.toString() }, { it.toFloatOrNull() })
    private fun text(key: String, d: String) = make(key, d, { it }, { it })
    private fun lines(key: String, d: List<String>) =
        make(key, d, { l -> l.joinToString("\n") }, { s -> s.split("\n").filter { it.isNotBlank() } })
    private inline fun <reified E : Enum<E>> enum(key: String, d: E) =
        make(key, d, { it.name }, { n -> enumValues<E>().firstOrNull { it.name == n } })

    // --- Look
    val theme = enum("theme", ThemeMode.SYSTEM)
    val dynamicColor = bool("dynamic_color", false)
    val accent = enum("accent", Accent.BLUE)
    val pureBlack = bool("pure_black", false)
    val glass = bool("glass", true)
    val textScale = float("text_scale", 1f)
    val startTab = enum("start_tab", StartTab.PHONE)
    val language = text("language", "")

    // --- Keypad
    val keypadSize = enum("keypad_size", KeypadSize.NORMAL)
    val keypadScript = enum("keypad_script", KeypadScript.AUTO)
    val keypadTones = bool("keypad_tones", true)
    val keypadHaptics = bool("keypad_haptics", true)
    val keypadOpen = bool("keypad_open", true)

    // --- Calls
    val incomingStyle = enum("incoming_style", IncomingStyle.FULL_SCREEN)
    val answerStyle = enum("answer_style", AnswerStyle.SLIDE)
    val floating = enum("floating", FloatingMode.PIP)
    val proximity = bool("proximity", true)
    val pocketMode = bool("pocket_mode", true)
    val vibrateOnAnswer = bool("vibrate_on_answer", true)
    val vibrateOnEnd = bool("vibrate_on_end", false)
    val flashOnRing = bool("flash_on_ring", false)
    val flipToSilence = bool("flip_to_silence", true)
    val speakCaller = bool("speak_caller", false)
    val confirmCall = bool("confirm_call", false)
    val tapToCall = bool("tap_to_call", false)
    val callerId = enum("caller_id", CallerIdMode.NETWORK)
    val afterCallCard = bool("after_call_card", true)
    val groupCalls = bool("group_calls", true)
    val quickReplies = lines("quick_replies", emptyList())

    // --- Protection
    val spamEnabled = bool("spam_enabled", true)
    val spamListed = enum("spam_listed", SpamAction.BLOCK)
    val spamHidden = enum("spam_hidden", SpamAction.ALLOW)
    val spamUnknown = enum("spam_unknown", SpamAction.ALLOW)
    val spamForeign = enum("spam_foreign", SpamAction.ALLOW)
    val spamVerification = enum("spam_verification", SpamAction.WARN)
    val spamNeighbour = enum("spam_neighbour", SpamAction.ALLOW)
    val spamRepeatRings = bool("spam_repeat_rings", true)
    val spamNotify = bool("spam_notify", true)
    val quietEnabled = bool("quiet_enabled", false)
    val quietStart = int("quiet_start", 22 * 60)
    val quietEnd = int("quiet_end", 7 * 60)
    val busyMode = bool("busy_mode", false)
    val listUrl = text("list_url", "")
    private val packs = SpamPacks.all.associate { it.id to enum("pack_${it.id}", it.defaultAction) }
    fun pack(id: String): Setting<SpamAction> = packs.getValue(id)

    // --- Recording
    val recordMode = enum("record_mode", RecordMode.MANUAL)
    val recordConsentSeen = bool("record_consent_seen", false)
    val recordReminder = bool("record_reminder", true)
    val recordWav = bool("record_wav", false)
    val recordRemoteSubmix = bool("record_fallback_submix", true)
    val recordVoiceComm = bool("record_fallback_voicecomm", true)
    val recordRawMic = bool("record_fallback_rawmic", true)
    val recordChosen = lines("record_chosen", emptyList())
    val recordKeepDays = int("record_keep_days", 0)
    val recordNotify = bool("record_notify", true)

    // --- State that is not worth a backup
    val onboardingDone = bool("onboarding_done", false)

    fun spamConfig(homeIso: String): SpamConfig = SpamConfig(
        enabled = spamEnabled.value,
        homeIso = homeIso,
        packs = SpamPacks.forCountry(homeIso).associate { it.id to pack(it.id).value },
        listed = spamListed.value,
        hidden = spamHidden.value,
        unknown = spamUnknown.value,
        foreign = spamForeign.value,
        verificationFailed = spamVerification.value,
        neighbour = spamNeighbour.value,
        quietHours = if (quietEnabled.value) QuietHours(quietStart.value, quietEnd.value) else null,
        busyMode = busyMode.value,
        repeatedCallsRing = spamRepeatRings.value,
    )

    fun export(): Map<String, String> =
        registry.filterKeys { it !in notExported }.mapValues { it.value.export() }

    fun import(values: Map<String, String>): Int =
        values.count { (k, v) -> k !in notExported && registry[k]?.import(v) == true }

    private companion object {
        /** Consent and first-run flags must be given again on a new phone. */
        val notExported = setOf("onboarding_done", "record_consent_seen", "busy_mode")
    }
}
