// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import android.app.ActivityManager
import android.content.Context
import android.content.SharedPreferences
import io.github.joynix28.dialer.spam.DeadPass
import io.github.joynix28.dialer.spam.QuietHours
import io.github.joynix28.dialer.spam.SpamAction
import io.github.joynix28.dialer.spam.SpamConfig
import io.github.joynix28.dialer.spam.SpamPacks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/** One preference: a hot value for the UI and a synchronous one for call-time code. */
class Setting<T> internal constructor(
    val key: String,
    val default: T,
    initial: T,
    private val encode: (T) -> String,
    private val decode: (String) -> T?,
    private val store: (String) -> Unit,
    /** Words of the user, names, numbers, addresses: never written down anywhere else. */
    private val secret: Boolean = false,
) {
    private val state = MutableStateFlow(initial)
    val flow: StateFlow<T> = state

    var value: T
        get() = state.value
        set(v) {
            if (v != state.value) Logbook.add("setting", "$key = " + if (!secret) v.toString() else when (v) { is String -> if (v.isEmpty()) "nothing" else "(${v.length} letters)"; is List<*> -> "(${v.size})"; else -> "(hidden)" })
            state.value = v
            store(encode(v))
        }

    fun export(): String = encode(value)

    fun reset() { value = default }

    /** Ignores values this version cannot read. */
    fun import(raw: String): Boolean {
        val v = decode(raw) ?: return false
        value = v
        return true
    }
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class Accent(val argb: Long) {
    GREEN(0xFF16A34A), MINT(0xFF0D9488), SKY(0xFF0284C7), BLUE(0xFF3A66F0), INDIGO(0xFF4B45D6), VIOLET(0xFF7A52E0),
    PLUM(0xFFA21CAF), PINK(0xFFD63E7C), RED(0xFFDC3545), ORANGE(0xFFE2711D), GOLD(0xFFB98A0A), GRAPHITE(0xFF59616E)
}
enum class KeypadSize(val scale: Float) { COMPACT(0.86f), NORMAL(1f), LARGE(1.16f) }
enum class KeypadScript { AUTO, LATIN, GREEK, CYRILLIC, HEBREW, ARABIC }
enum class StartTab { PHONE, CONTACTS, FAVOURITES }
enum class IncomingStyle { FULL_SCREEN, BANNER }
enum class AnswerStyle { BUTTONS, SLIDE, WIDE }
enum class FloatingMode { OFF, PIP, BUBBLE }
enum class RecordMode { OFF, MANUAL, ALL, UNKNOWN, CONTACTS, CHOSEN }
/** Calls of other apps, WhatsApp and the like: nothing, a question in a notification, or all of them. */
enum class AppCallMode { OFF, ASK, ALL }
enum class CallerIdMode { NETWORK, HIDE, SHOW }

/** @param blur radius in dp of what shows through; @param veil opacity of the tint above it. */
enum class GlassLevel(val blur: Float, val veil: Float) { OFF(0f, 1f), LIGHT(2.5f, 0.16f), MEDIUM(6f, 0.4f), STRONG(18f, 0.7f) }
/** How numbers are written on screen. The number dialled never changes. */
enum class NumberStyle { NATIONAL, INTERNATIONAL, AS_WRITTEN }
/** What a locked phone shows about the caller. */
enum class LockInfo { ALL, NAME, NOTHING }
enum class RingVibration { PHONE, OFF, SHORT, LONG, HEARTBEAT, QUICK }
/** Typefaces every Android phone carries. */
enum class AppFont(val family: String?) { SYSTEM(null), CONDENSED("sans-serif-condensed"), LIGHT("sans-serif-light"), SERIF("serif"), MONO("monospace"), HAND("casual") }
enum class Corners(val scale: Float) { SHARP(0.4f), SOFT(1f), ROUND(1.35f) }
/** @param room added above and under each row, in dp. */
enum class Density(val room: Float) { COMPACT(-4f), NORMAL(0f), AIRY(5f) }
enum class AvatarShape { CIRCLE, SQUIRCLE, SQUARE, FLOWER, HEXAGON, CLOVER, SUN, LEAF, BUBBLE }
enum class AvatarInk { PERSON, ACCENT, GREY }
/** What stands behind the lists. */
enum class Backdrop { PLAIN, GLOW, AURORA, MESH }
enum class BarLabels { ALWAYS, SELECTED, NEVER }
/** From edge to edge, or no wider than it needs. */
enum class BarShape { WIDE, PILL }
/** What rows lie on: a plate, a thin line around them, or the background itself. */
enum class CardStyle { FILLED, OUTLINED, BARE }
/** Pictures of the menus: each subject its colour, that of the app, or none. */
enum class IconInk { COLOUR, ACCENT, PLAIN }
/** A call in the list: all of it, or a name and an hour. */
enum class RowStyle { FULL, LIGHT }
/** What sorts the calls: a line of words, or one button. */
enum class FilterStyle { WORDS, BUTTON }
/** The buttons of a call: on a pane of glass, or alone. */
enum class CallPanel { GLASS, BARE, SMOKE }
/** Where the person stands on the call screen: the name above all, the picture above all, a band at the top, or a card of glass. */
enum class CallLayout { NAME, PORTRAIT, BAND, CARD }
enum class CallKeys { ROUND, SQUARE, WIDE }
enum class HangUpShape { PILL, ROUND, WIDE }
/** How much there is to see at once, see ui/theme/Level.kt. */
enum class Level { RICH, CALM, LIGHT }
enum class BarSize(val height: Float) { COMPACT(58f), NORMAL(68f), LARGE(78f) }
/** @param dp narrowest a tile may be. */
enum class FavouriteSize(val dp: Int) { SMALL(104), NORMAL(148), LARGE(260) }
/** Which part of a name comes first. */
enum class NameOrder { FIRST, LAST }
enum class RowSwipe { TABS, ACTIONS }
enum class KeyShape { NONE, PILL, ROUND, SQUARE }
enum class KeyWeight { THIN, NORMAL, BOLD }
enum class KeySound { TONES, CLICK, NONE }
enum class KeyBuzz { OFF, LIGHT, NORMAL, STRONG }
/** What the call screen is painted with when there is no photo. */
enum class CallScene { PERSON, ACCENT, NIGHT, SUNSET, OCEAN, FOREST, CANDY, EMBER, LAGOON, LAVENDER, PICTURE }
enum class CallAvatar(val scale: Float) { NONE(0f), SMALL(0.7f), NORMAL(1f), LARGE(1.25f) }
/** Buttons above the slider while the phone rings. */
enum class Louder { OFF, LITTLE, MORE }
enum class RingButton { MESSAGE, REMIND, ASSISTANT, SILENCE, TEXT }
/** Who speaks the typed words, and who writes down what is heard. */
enum class Speaker { PHONE, AI }
enum class Writer { NONE, PHONE, AI }
/** How the part that Shizuku runs is started: found out by the app, by Shizuku itself, or by a command of ours. */
enum class ShizukuWay { AUTO, SERVICE, DIRECT }
/** Who brings the privileged service: Shizuku when it is there and the app itself otherwise, or only one of them. See system/OwnLink.kt. */
enum class LinkWay { AUTO, SHIZUKU, OWN }
enum class WidgetLook { AUTO, LIGHT, DARK, BLACK, ACCENT, SUNSET, CLEAR }
enum class WidgetDisc { ROUND, SOFT, FLOWER, NONE }
/** Names are those of the entry points in the manifest, see tools/icons/launcher.py. */
/** What is done each day about new versions. */
enum class UpdateMode { TELL, SELF, OFF }
enum class LauncherIcon { GREEN, BLUE, SUNSET, VIOLET, NIGHT, SNOW, PINK, TEAL, GOLD, RED }
enum class LauncherLogo { DISC, HANDSET, WAVES, BUBBLE, KEYPAD, DIAL, HEART, STAR, CAT, GHOST, ROCKET, CROWN }

enum class AiProvider { NONE, GEMINI, GROQ, MISTRAL, CLOUDFLARE, GROK }
/** What writes calls down on the phone itself, from the lightest to the best. @param mega its size, in millions of bytes. */
enum class EarModel(val file: String, val mega: Int, val sha: String) {
    LIGHT("ggml-base-q5_1.bin", 60, "422f1ae452ade6f30a004d7e5c6a43195e4433bc370bf23fac9cc591f01a8898"),
    GOOD("ggml-small-q5_1.bin", 190, "ae85e4a935d7a567bd102fe55afc16bb595bdb618e11b2fc7591bc08120411bb"),
    BEST("ggml-large-v3-turbo-q5_0.bin", 574, "394221709cd5ad1f40c46e6031ca61bce88931e6e088c188294c6d5a55ffa7e2"),
}
/** How long a silence means that the caller has finished. */
enum class AssistantPace(val silenceMs: Int) { QUICK(450), CALM(750), PATIENT(1_300) }
/** Voices of the service that speaks by itself. */
enum class AssistantVoice(val id: String) { KORE("Kore"), AOEDE("Aoede"), PUCK("Puck"), CHARON("Charon") }

/**
 * All user settings. Backed by SharedPreferences because the incoming-call path
 * needs its answers synchronously, before the first ring.
 */
class Settings(context: Context) {
    private val sp: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val registry = LinkedHashMap<String, Setting<*>>()

    private fun <T> make(key: String, default: T, encode: (T) -> String, decode: (String) -> T?, secret: Boolean = false): Setting<T> {
        val initial = sp.getString(key, null)?.let(decode) ?: default
        return Setting(key, default, initial, encode, decode, { sp.edit().putString(key, it).apply() }, secret)
            .also { registry[key] = it }
    }
    private fun bool(key: String, d: Boolean) = make(key, d, { it.toString() }, { it.toBooleanStrictOrNull() })
    private fun int(key: String, d: Int) = make(key, d, { it.toString() }, { it.toIntOrNull() })
    private fun float(key: String, d: Float) = make(key, d, { it.toString() }, { it.toFloatOrNull() })
    private fun text(key: String, d: String) = make(key, d, { it }, { it }, true)
    private fun lines(key: String, d: List<String>) =
        make(key, d, { l -> l.joinToString("\n") }, { s -> s.split("\n").filter { it.isNotBlank() } }, true)
    private inline fun <reified E : Enum<E>> enum(key: String, d: E) =
        make(key, d, { it.name }, { n -> enumValues<E>().firstOrNull { it.name == n } })

    // --- Look
    val theme = enum("theme", ThemeMode.SYSTEM)
    val dynamicColor = bool("dynamic_color", false)
    val accent = enum("accent", Accent.GREEN)
    /** A colour of the user's own, as an ARGB number; 0: one of [accent]. */
    val accentOwn = int("accent_own", 0)
    val font = enum("font", AppFont.SYSTEM)
    val corners = enum("corners", Corners.SOFT)
    val density = enum("density", Density.NORMAL)
    val avatarShape = enum("avatar_shape", AvatarShape.CIRCLE)
    val avatarInk = enum("avatar_ink", AvatarInk.PERSON)
    val listPhotos = bool("list_photos", true)
    val backdrop = enum("backdrop", Backdrop.GLOW)
    val barLabels = enum("bar_labels", BarLabels.ALWAYS)
    val barSize = enum("bar_size", BarSize.NORMAL)
    val barShape = enum("bar_shape", BarShape.WIDE)
    val cards = enum("cards", CardStyle.FILLED)
    val iconInk = enum("icon_ink", IconInk.COLOUR)
    val rowStyle = enum("row_style", RowStyle.FULL)
    val filterStyle = enum("filter_style", FilterStyle.WORDS)
    val callPanel = enum("call_panel", CallPanel.GLASS)
    val callLayout = enum("call_layout", CallLayout.NAME)
    val callKeys = enum("call_keys", CallKeys.ROUND)
    val hangUpShape = enum("hang_up_shape", HangUpShape.PILL)
    /** The settings as a few headings that open, instead of everything at once. */
    val menuShort = bool("menu_short", false)
    val level = enum("level", Level.RICH)
    /** What a lighter level replaced, to give it back. */
    val levelBefore = text("level_before", "")
    /** The look before the last style was taken, for one step back. */
    val lookBefore = text("look_before", "")
    /** Looks of the user's own, one a line, see core/Styles.kt. */
    val ownStyles = lines("own_styles", emptyList())
    /** Strength of the lights behind the lists, in percent; and their second colour, 0 for one drawn from the first. */
    val backdropForce = int("backdrop_force", 100)
    val backdropSecond = int("backdrop_second", 0)
    /** Tabs from the first to the last, by name; the settings always close the line. */
    val barOrder = lines("bar_order", listOf("PHONE", "CONTACTS", "FAVOURITES"))
    /** Screens change at once, nothing swells or stretches. */
    val calm = bool("calm", false)
    /** The card that says the glass is off was sent away. */
    val glassHintSeen = bool("glass_hint_seen", false)
    /** A second back button where the thumb already is. */
    val backLow = bool("back_low", true)
    val launcherIcon = enum("launcher_icon", LauncherIcon.GREEN)
    val launcherLogo = enum("launcher_logo", LauncherLogo.DISC)
    /** The icon made by the user: the version of the picture, 0 for none; the colour; what stands under it. */
    val iconPicture = int("icon_picture", 0)
    val updateMode = enum("update_mode", UpdateMode.TELL)
    /** When the list of versions was last read, and the version last told. */
    val updateLooked = text("update_looked", "")
    val updateTold = text("update_told", "")
    /** What the user made in the studio, see system/OwnIcon.kt. */
    val iconDesign = text("icon_design", "")
    val iconName = text("icon_name", "")
    val widgetLook = enum("widget_look", WidgetLook.AUTO)
    val widgetDisc = enum("widget_disc", WidgetDisc.ROUND)
    val widgetCorners = enum("widget_corners", Corners.SOFT)
    /** Percent. */
    val widgetVeil = int("widget_veil", 100)
    val pureBlack = bool("pure_black", false)
    /** Phones with little memory start without it. */
    val glass = enum("glass_level", if (context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true) GlassLevel.OFF else GlassLevel.MEDIUM)
    val strongContrast = bool("strong_contrast", false)
    val numberStyle = enum("number_style", NumberStyle.NATIONAL)
    val favouriteSize = enum("favourite_size", FavouriteSize.NORMAL)
    /** "Often called", and the numbers its owner took out of it. */
    val oftenShown = bool("often_shown", true)
    val oftenHidden = lines("often_hidden", emptyList())
    val nameSort = enum("name_sort", NameOrder.FIRST)
    val nameShown = enum("name_shown", NameOrder.FIRST)
    /** What the simple display replaced, to give it back. Empty: it is off. */
    val simpleBefore = text("simple_before", "")
    val rowSwipe = enum("row_swipe", RowSwipe.TABS)
    val textScale = float("text_scale", 1f)
    val startTab = enum("start_tab", StartTab.PHONE)
    val language = text("language", "")

    // --- Keypad
    val keypadSize = enum("keypad_size", KeypadSize.NORMAL)
    val keypadScript = enum("keypad_script", KeypadScript.AUTO)
    val keySound = enum("key_sound", if (sp.getString("keypad_tones", null) == "false") KeySound.NONE else KeySound.TONES)
    val keyBuzz = enum("key_buzz", if (sp.getString("keypad_haptics", null) == "false") KeyBuzz.OFF else KeyBuzz.NORMAL)
    val keyShape = enum("key_shape", KeyShape.PILL)
    val keyWeight = enum("key_weight", KeyWeight.NORMAL)
    val keyLetters = bool("key_letters", true)
    val keyTint = bool("key_tint", false)
    val keypadOpen = bool("keypad_open", true)
    val keypadFull = bool("keypad_full", false)

    // --- Calls
    val incomingStyle = enum("incoming_style", IncomingStyle.FULL_SCREEN)
    val answerStyle = enum("answer_style", AnswerStyle.SLIDE)
    val floating = enum("floating", FloatingMode.PIP)
    val proximity = bool("proximity", true)
    /** What the other person says, louder. */
    val louder = enum("louder", Louder.OFF)
    /** Where the volume keys left it last time, in hundredths. */
    val louderLevel = int("louder_level", 80)
    /** Volume of the music to give back after the call, -1 when nothing was changed. */
    val louderBefore = int("louder_before", -1)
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
    /** False: the SMS app opens with the text, to be read again before sending. */
    val replyAtOnce = bool("reply_at_once", true)
    /** Minutes offered by "Remind me". */
    val remindMinutes = lines("remind_minutes", listOf("10", "30", "60", "180"))
    val remindTell = bool("remind_tell", false)
    val callPhoto = bool("call_photo", true)
    val callScene = enum("call_scene", CallScene.PERSON)
    /** Version of the picture kept in the app's files, 0: none. A new one changes the number, and the screen. */
    val callPicture = int("call_picture", 0)
    val callAvatar = enum("call_avatar", CallAvatar.NORMAL)
    val callWaves = bool("call_waves", true)
    val ringButtons = lines("ring_buttons", RingButton.entries.filter { it != RingButton.SILENCE }.map { it.name })
    /** Answer on the left, for people who hold the phone in the other hand. */
    val answerLeft = bool("answer_left", false)
    val lockInfo = enum("lock_info", LockInfo.ALL)
    val warnPremium = bool("warn_premium", true)

    // --- Ringtones. Empty: the phone's own. "silent": none. Otherwise a sound address.
    val ringContacts = text("ring_contacts", "")
    val ringFavourites = text("ring_favourites", "")
    val ringUnknown = text("ring_unknown", "")
    val ringSuspicious = text("ring_suspicious", "")
    val ringSim1 = text("ring_sim1", "")
    val ringSim2 = text("ring_sim2", "")
    val ringRise = bool("ring_rise", false)
    val ringVibration = enum("ring_vibration", RingVibration.PHONE)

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
    /** Every call is refused. Read it through [deadNow]: it may have an end. */
    val deadMode = bool("dead_mode", false)
    /** Time in milliseconds at which it ends by itself; empty: never. */
    val deadUntil = text("dead_until", "")
    val deadPass = enum("dead_pass", DeadPass.NOBODY)
    val deadRepeatedPass = bool("dead_repeated", false)
    val deadReply = bool("dead_reply", false)
    /** Empty: the app's own words. */
    val deadText = text("dead_text", "")
    val listUrl = text("list_url", "")
    /** Official ranges of automated calls, refreshed every day. */
    val arcepUpdates = bool("arcep_updates", true)
    val arcepPrefixes = lines("arcep_prefixes", emptyList())
    val arcepUpdatedAt = text("arcep_updated_at", "")
    val phoneBlock = bool("phone_block", false)
    val usList = bool("us_list", false)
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
    /** An automatic recording stopped by hand before that many seconds leaves nothing. 0: always kept. */
    val recordSlip = int("record_slip", 3)
    val recordNotify = bool("record_notify", true)
    /** Folder picked by the user (document tree); empty: inside the app. */
    val recordFolder = text("record_folder", "")
    /** The folder of copies (document tree), see data/Copies.kt; empty: none. */
    val copyFolder = text("copy_folder", "")
    val copyRecordings = bool("copy_recordings", true)
    val copySettings = bool("copy_settings", true)
    val copyWifi = bool("copy_wifi", true)
    /** When all of it was last there, in milliseconds. */
    val copyAt = text("copy_at", "")
    val shizukuReminder = bool("shizuku_reminder", true)
    /** Calls of other apps, see recording/AppCalls.kt; and the packages left alone. */
    val appCalls = enum("app_calls", AppCallMode.OFF)
    val appCallsSkip = lines("app_calls_skip", emptyList())

    // --- Artificial intelligence. Keys live in [io.github.joynix28.dialer.ai.Keys], never here.
    // On from the start: the key is the switch. Without one nothing is sent.
    val aiProvider = enum("ai_provider", AiProvider.GEMINI)
    val aiAutoSummary = bool("ai_auto_summary", true)
    /** Model that answered the last check of the key; empty after a change. */
    val aiVerified = text("ai_verified", "")
    /** Keys already tried once, as "GEMINI#1". Never the keys themselves. */
    val aiTried = lines("ai_tried", emptyList())
    /** Calls written down by the phone itself, see LocalEar: nothing of their sound leaves it. */
    val ear = bool("ear", false)
    val earModel = enum("ear_model", EarModel.LIGHT)
    /** "" for the language heard, whichever it is. */
    val earLanguage = text("ear_language", "")
    /** The words, once written here, may go to the service of the key for a summary. */
    val earThenAi = bool("ear_then_ai", true)
    val assistant = bool("assistant", false)
    val assistantAuto = enum("assistant_auto", AssistantAuto.NEVER)
    /** Which of the calls of one person, counted over so many minutes. */
    val assistantCount = enum("assistant_count", AssistantCount.ALWAYS)
    val assistantWindow = int("assistant_window", 60)
    val assistantMoment = enum("assistant_moment", AssistantMoment.ANY)
    val assistantFrom = int("assistant_from", 22 * 60)
    val assistantUntil = int("assistant_until", 7 * 60)
    val assistantSpares = bool("assistant_spares", true)
    /** Seconds of ringing left to the user first. */
    val assistantAfter = int("assistant_after", 3)
    /** Who leads the conversation and who writes it down; NONE: the app chooses. */
    val assistantMind = enum("assistant_mind", AiProvider.NONE)
    val assistantWriter = enum("assistant_writer", AiProvider.NONE)
    val assistantName = text("assistant_name", "")
    val assistantQuestion = text("assistant_question", "")
    val assistantMinutes = int("assistant_minutes", 5)
    val assistantPace = enum("assistant_pace", AssistantPace.CALM)
    val assistantBeep = bool("assistant_beep", true)
    val assistantVoice = enum("assistant_voice", AssistantVoice.KORE)

    /** Those the user expects in calls; empty: the ones of the app and of the phone. See core/Languages.kt. */
    val languages = lines("languages", emptyList())
    val languageFirst = text("language_first", "")

    val linkWay = enum("link_way", LinkWay.AUTO)
    val shizukuWay = enum("shizuku_way", ShizukuWay.AUTO)
    /** The phone (its fingerprint) where only the second way worked. */
    val shizukuDirect = text("shizuku_direct", "")
    /** Permissions come back by themselves after an update or a reboot; which, and whether it is time. */
    val rightsKeep = bool("rights_keep", false)
    val rightsHeld = lines("rights_held", emptyList())
    val rightsDue = bool("rights_due", false)
    /** Version of the app and number of the start of the phone they were last seen with. */
    val rightsSeen = text("rights_seen", "")
    /** The installation that Android was last asked to make fast, see system/Tune. */
    val tunedFor = text("tuned_for", "")

    // --- Typed words, spoken in a call
    val textCall = bool("text_call", false)
    val textSpeaker = enum("text_speaker", Speaker.PHONE)
    val textWriter = enum("text_writer", Writer.PHONE)
    val textHello = bool("text_hello", true)
    /** The user's own first sentence; empty: the app's. */
    val textHelloOwn = text("text_hello_own", "")
    val textLoud = bool("text_loud", false)
    val textBeep = bool("text_beep", true)
    val textKeep = bool("text_keep", true)
    val textPhrases = lines("text_phrases", emptyList())

    // --- The switchboard, see desk/Desk.kt
    val desk = bool("desk", false)
    /** Nobody rings: every caller is told so, and may leave a message. */
    val deskAway = bool("desk_away", false)
    /** One line each, see DeskPlan. Empty: the usual one. */
    val deskPlans = lines("desk_plans", emptyList())
    val deskSpeaker = enum("desk_speaker", Speaker.PHONE)
    /** Of the phone's own voices, one for each language: "fr=…". */
    val deskVoices = lines("desk_voices", emptyList())
    /** Pace and height of the phone's voice, in percent. */
    val deskSpeed = int("desk_speed", 100)
    val deskPitch = int("desk_pitch", 100)
    /** Messages are put in writing by the user's AI service. */
    val deskWrite = bool("desk_write", false)
    /** Of messages nobody has listened to yet, by call id. */
    val deskNew = lines("desk_new", emptyList())
    /** Why the last call could not be greeted, a Desk.Trouble; empty: it was. */
    val deskTrouble = text("desk_trouble", "")
    /** Tied to a car, the phone rings there at once. */
    val deskCar = bool("desk_car", true)
    val deskConsentSeen = bool("desk_consent_seen", false)
    /** Somebody put on hold in a call hears the app, see desk/HoldLine.kt; and what they hear, a DeskPlan. */
    val holdSound = bool("hold_sound", false)
    val holdPlan = text("hold_plan", "")

    /** Everything the app does is written down on the phone, see core/Logbook.kt. */
    val logs = bool("logs", true)

    // --- State that is not worth a backup
    /** The app talks to nobody, see system/Net.kt. */
    val noInternet = bool("no_internet", false)
    val onboardingDone = bool("onboarding_done", false)
    val aiConsentSeen = bool("ai_consent_seen", false)
    /** Shizuku worked once on this phone: from then on, its absence is worth a reminder. */
    val shizukuUsed = bool("shizuku_used", false)
    /** On a rooted phone: `su` in place of Shizuku. */
    val useRoot = bool("use_root", false)
    /** System version (Build.FINGERPRINT) on which the assistant was heard alone in a call, or could not speak. An update asks the question again. */
    val assistantProven = text("assistant_alone", "")
    val assistantRefused = text("assistant_refused", "")
    /** How its voice reaches the caller on this phone, see CallBridge: the first way that was heard. */
    val assistantWay = int("assistant_path", -1)
    /** The microphone of the phone stays open whatever is tried: the user has to keep quiet. */
    val assistantOpenMic = bool("assistant_open_mic", false)
    /** The voices of the phone as they were seen last, "fr-FR=engine/voice/rate/pitch": what was kept in another one is said again. */
    val phoneVoices = lines("phone_voices", emptyList())
    /** Call volume to give back if the app was stopped while the assistant held it down; -1: nothing to give back. */
    val heldVolume = int("held_volume", -1)
    /** Account for new contacts to put back after a copy to the phone, see Transfer. */
    val heldPlace = text("held_place", "")
    /** When help was last called from this phone, see [Rescue]; empty: never. */
    val helpAt = text("help_at", "")
    /** System version on which the user said the restricted settings are allowed: Android does not tell the app. */
    val restrictedDone = text("restricted_done", "")

    val accentColour: Int get() = accentOwn.value.takeIf { it != 0 } ?: accent.value.argb.toInt()

    val helpAwaited: Boolean get() = Rescue.awaited(helpAt.value.toLongOrNull(), System.currentTimeMillis())

    val deadNow: Boolean get() = deadMode.value && (deadUntil.value.toLongOrNull()?.let { System.currentTimeMillis() < it } ?: true)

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
        dead = if (deadNow) deadPass.value else null,
        deadRepeatedPass = deadRepeatedPass.value,
        repeatedCallsRing = spamRepeatRings.value,
    )

    fun export(): Map<String, String> =
        registry.filterKeys { it !in notExported }.mapValues { it.value.export() }

    /** Sets aside what [keys] hold, in [where], until [back]. */
    fun keep(where: Setting<String>, keys: Set<String>) { where.value = JSONObject(registry.filterKeys { it in keys }.mapValues { it.value.export() } as Map<*, *>).toString() }
    fun back(where: Setting<String>) {
        val o = runCatching { JSONObject(where.value) }.getOrDefault(JSONObject())
        o.keys().forEach { registry[it]?.import(o.getString(it)) }
        where.value = ""
    }
    fun reset(keys: Set<String>) = keys.forEach { registry[it]?.reset() }

    fun import(values: Map<String, String>): Int =
        values.count { (k, v) -> k !in notExported && registry[k]?.import(v) == true }

    private companion object {
        /** Consent and first-run flags must be given again on a new phone. */
        val notExported = setOf(
            // A backup never opens the door to the internet by itself.
            "no_internet",
            "onboarding_done", "record_consent_seen", "app_calls", "busy_mode", "dead_mode", "dead_until", "call_picture", "launcher_icon", "ai_consent_seen", "ai_verified", "shizuku_used", "assistant_alone", "assistant_refused", "assistant_path", "assistant_open_mic", "simple_before", "held_place", "held_volume", "help_at", "restricted_done", "arcep_prefixes", "arcep_updated_at",
            // Nobody's phone starts to answer by itself because a backup was read.
            "desk", "desk_away", "desk_new", "desk_trouble", "desk_consent_seen",
            // Addresses that only mean something on this phone.
            "phone_voices", "desk_voices", "link_way", "shizuku_way", "shizuku_direct", "rights_keep", "rights_held", "rights_due", "rights_seen", "tuned_for", "record_folder", "copy_folder", "copy_at", "ring_contacts", "ring_favourites", "ring_unknown", "ring_suspicious", "ring_sim1", "ring_sim2",
        )
    }
}
