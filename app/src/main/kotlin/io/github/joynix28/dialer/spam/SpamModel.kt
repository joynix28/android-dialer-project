// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.spam

/** What happens to a call. Order matters: a later value is stricter. */
enum class SpamAction {
    /** Rings normally. */
    ALLOW,
    /** Rings, with a warning on the call screen. */
    WARN,
    /** Does not ring, stays in the call log, can reach voicemail. */
    SILENCE,
    /** Rejected. */
    BLOCK,
}

enum class SpamReason {
    NONE, RULE, LIST, PACK, HIDDEN, UNKNOWN, FOREIGN, VERIFICATION_FAILED, NEIGHBOUR, QUIET_HOURS, BUSY_MODE, DEAD_MODE,
}

/** Who still gets through when every call is refused. Emergency services always do. */
enum class DeadPass { NOBODY, FAVOURITES, CONTACTS }

enum class RuleType { EXACT, PREFIX, WILDCARD, REGEX }

data class SpamRule(
    val id: Long = 0,
    val pattern: String,
    val type: RuleType,
    val action: SpamAction,
    val label: String = "",
    val enabled: Boolean = true,
)

data class SpamVerdict(
    val action: SpamAction,
    val reason: SpamReason = SpamReason.NONE,
    /** Rule label, list name or pack id, depending on [reason]. */
    val detail: String = "",
) {
    companion object { val Allowed = SpamVerdict(SpamAction.ALLOW) }
}

/** Minutes since midnight; a window may cross midnight. */
data class QuietHours(val startMinute: Int, val endMinute: Int) {
    fun contains(minute: Int): Boolean =
        if (startMinute == endMinute) false
        else if (startMinute < endMinute) minute in startMinute until endMinute
        else minute >= startMinute || minute < endMinute
}

data class SpamConfig(
    val enabled: Boolean = true,
    val homeIso: String = "",
    /** Pack id -> action. Packs absent from the map are off. */
    val packs: Map<String, SpamAction> = emptyMap(),
    val listed: SpamAction = SpamAction.BLOCK,
    val hidden: SpamAction = SpamAction.ALLOW,
    val unknown: SpamAction = SpamAction.ALLOW,
    val foreign: SpamAction = SpamAction.ALLOW,
    val verificationFailed: SpamAction = SpamAction.WARN,
    val neighbour: SpamAction = SpamAction.ALLOW,
    val quietHours: QuietHours? = null,
    /** Only contacts ring. */
    val busyMode: Boolean = false,
    /** Every call is refused, except these people; null: off. */
    val dead: DeadPass? = null,
    /** Someone refused who calls again within minutes gets through. */
    val deadRepeatedPass: Boolean = false,
    /** A silenced number that insists rings the second time. */
    val repeatedCallsRing: Boolean = true,
)

data class IncomingInfo(
    val number: String?,
    val hidden: Boolean = false,
    val isContact: Boolean = false,
    val isFavourite: Boolean = false,
    val isEmergency: Boolean = false,
    /** Help was called from this phone a short while ago, see core/Rescue.kt. */
    val helpAwaited: Boolean = false,
    val verificationFailed: Boolean = false,
    /** Name of the imported list holding this number, if any. */
    val listedIn: String? = null,
    val minuteOfDay: Int = 12 * 60,
    /** The same number already tried within the last minutes. */
    val repeated: Boolean = false,
    val ownNumbers: List<String> = emptyList(),
)
