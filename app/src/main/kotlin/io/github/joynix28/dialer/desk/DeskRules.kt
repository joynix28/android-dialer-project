// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.desk

/** Which reception takes a call, and how it begins. Pure code. */
object DeskRules {
    /** @param line place of the SIM card, 0 when not known yet. @param day 0 for Monday. */
    data class Facts(val number: String, val hidden: Boolean, val contact: Boolean, val starred: Boolean, val line: Int, val day: Int, val minute: Int, val iso: String)

    /** WELCOME: then the phone rings. AWAY, CLOSED: it does not, the caller may leave a message. */
    enum class Start { WELCOME, AWAY, CLOSED }

    data class Take(val plan: DeskPlan, val start: Start)

    /** @param absent the user is away: nobody rings. */
    fun choose(plans: List<DeskPlan>, f: Facts, absent: Boolean = false): Take? = plans.mapNotNull { p ->
        if (!p.on || !whose(p, f) || p.line != 0 && f.line != 0 && p.line != f.line) return@mapNotNull null
        val open = p.open(f.day, f.minute)
        if (!open && p.outside == DeskOutside.RING) return@mapNotNull null
        val s = if (!open) Start.CLOSED else if (absent || !p.rings) Start.AWAY else Start.WELCOME
        Take(p, s) to closeness(p) * 10 + (if (open) 5 else 0) + (if (p.always) 0 else 1)
        // maxBy keeps the first of equals: the order of the list decides.
    }.maxByOrNull { it.second }?.first

    private fun whose(p: DeskPlan, f: Facts): Boolean {
        fun within(l: List<DeskNumber>) = !f.hidden && f.number.isNotBlank() && l.any { it.matches(f.number, f.iso) }
        if (f.starred && p.sparesStars || within(p.except)) return false
        return when (p.who) {
            DeskWho.EVERYONE -> true
            DeskWho.STRANGERS -> !f.contact
            DeskWho.CONTACTS -> f.contact
            DeskWho.HIDDEN -> f.hidden
            DeskWho.LISTED -> within(p.only)
        }
    }

    /** One person counts more than a group, a group more than everybody. */
    private fun closeness(p: DeskPlan): Int = when (p.who) { DeskWho.LISTED -> 3; DeskWho.HIDDEN -> 2; DeskWho.STRANGERS, DeskWho.CONTACTS -> 1; DeskWho.EVERYONE -> 0 }
}
