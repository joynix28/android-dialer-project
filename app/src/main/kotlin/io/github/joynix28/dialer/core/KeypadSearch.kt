// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import io.github.joynix28.dialer.data.Contact

/** What the keypad finds while digits are typed: by name (T9) or by number. Pure code. */
object KeypadSearch {

    data class Hit(
        val contactId: Long?,
        val name: String?,
        val photoUri: String?,
        val number: String,
        val label: String,
        /** Letters of [name] that match. */
        val nameRanges: List<IntRange>,
        val score: Int,
        /** Set when the company matched, not the name. */
        val company: String = "",
    )

    /** @param recent numbers of the call log that belong to nobody, latest first. */
    fun run(query: String, contacts: List<Contact>, recent: List<String>, iso: String, limit: Int = 50): List<Hit> {
        val q = PhoneNumbers.digits(query)
        if (q.isEmpty() || PhoneNumbers.isServiceCode(query)) return emptyList()
        val byName = '+' !in query
        val out = ArrayList<Hit>()
        for (c in contacts) {
            if (c.phones.isEmpty()) continue
            val m = if (byName) T9.match(c.name, q) else null
            if (m != null) {
                val star = if (c.starred) 0 else 5
                val main = c.phones.firstOrNull { it.primary } ?: c.phones.first()
                out += Hit(c.id, c.name, c.photoUri, main.number, main.label, m.ranges, m.score + star)
                continue
            }
            val p = c.phones.firstOrNull { holds(it.number, q, iso) }
            if (p != null) {
                out += Hit(c.id, c.name, c.photoUri, p.number, p.label, emptyList(), 200 + if (c.starred) 0 else 5)
            } else if (byName && q.length >= 2 && c.company.isNotBlank() && T9.match(c.company, q) != null) {
                val main = c.phones.firstOrNull { it.primary } ?: c.phones.first()
                out += Hit(c.id, c.name, c.photoUri, main.number, main.label, emptyList(), 250, c.company)
            }
        }
        for (n in recent) {
            if (!holds(n, q, iso)) continue
            if (out.any { PhoneNumbers.same(it.number, n, iso) }) continue
            out += Hit(null, null, null, n, "", emptyList(), 300)
        }
        // sortedBy is stable: contacts stay alphabetical and calls stay in date order inside a score.
        return out.sortedBy { it.score }.take(limit)
    }

    private fun holds(number: String, q: String, iso: String): Boolean =
        q in PhoneNumbers.digits(number) || q in PhoneNumbers.national(number, iso)

    /** Where the typed digits appear in a formatted number, e.g. "639" in "+33 6 39 98 12 40". */
    fun digitRange(shown: String, query: String): IntRange? {
        val q = PhoneNumbers.digits(query)
        if (q.isEmpty()) return null
        val at = ArrayList<Int>(shown.length)
        val digits = StringBuilder(shown.length)
        shown.forEachIndexed { i, c -> if (c.isDigit()) { at += i; digits.append(c) } }
        var from = digits.indexOf(q)
        var len = q.length
        // National "06…" typed, international "+33 6…" shown.
        if (from < 0 && q.length > 1 && q[0] == '0') { from = digits.indexOf(q.drop(1)); len-- }
        return if (from < 0) null else at[from]..at[from + len - 1]
    }
}
