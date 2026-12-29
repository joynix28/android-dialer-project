// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

/** Whose calls the assistant takes without being asked. */
enum class AssistantAuto { NEVER, SUSPICIOUS, UNKNOWN, CONTACTS, EVERYONE }

/** Which of the calls of one person: some only want those who insist, others only those who do not. */
enum class AssistantCount { ALWAYS, FIRST, SECOND, THIRD }

/** At what moment. */
enum class AssistantMoment { ANY, SILENT, HOURS }

/** When the assistant answers by itself. Pure code. */
data class AnswerRules(
    val who: AssistantAuto, val count: AssistantCount = AssistantCount.ALWAYS, val moment: AssistantMoment = AssistantMoment.ANY,
    /** Minutes of the day; the end may be the next morning. */
    val from: Int = 0, val until: Int = 0,
    val sparesFavourites: Boolean = true,
) {
    /** @param earlier calls of the same number within the time the user chose, this one left out. A hidden number has none. */
    data class Facts(val contact: Boolean, val favourite: Boolean, val hidden: Boolean, val suspicious: Boolean, val earlier: Int, val silent: Boolean, val minute: Int)

    /** Worth looking up the earlier calls? */
    val counts: Boolean get() = count != AssistantCount.ALWAYS

    fun takes(f: Facts): Boolean {
        val whose = when (who) {
            AssistantAuto.NEVER -> false
            AssistantAuto.SUSPICIOUS -> !f.contact && !f.hidden && f.suspicious
            AssistantAuto.UNKNOWN -> !f.contact
            AssistantAuto.CONTACTS -> f.contact
            AssistantAuto.EVERYONE -> true
        }
        if (!whose || f.favourite && sparesFavourites) return false
        val which = when (count) {
            AssistantCount.ALWAYS -> true
            AssistantCount.FIRST -> f.earlier == 0
            AssistantCount.SECOND -> f.earlier >= 1
            AssistantCount.THIRD -> f.earlier >= 2
        }
        return which && when (moment) {
            AssistantMoment.ANY -> true
            AssistantMoment.SILENT -> f.silent
            AssistantMoment.HOURS -> if (from == until) true else if (from < until) f.minute in from until until else f.minute >= from || f.minute < until
        }
    }
}
