// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import java.text.Normalizer

/** Accent- and case-insensitive text matching for the search fields. */
object TextSearch {
    private val marks = Regex("\\p{Mn}+")

    fun fold(s: String): String =
        marks.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "").lowercase().trim()

    /** Every word of [query] must appear in [text]. */
    fun matches(text: String, query: String): Boolean {
        val t = fold(text)
        return fold(query).split(' ').filter { it.isNotEmpty() }.all { it in t }
    }

    /** First letter used for section headers; '#' for anything that is not a letter. */
    fun section(name: String): String {
        val c = fold(name).firstOrNull() ?: return "#"
        return if (c.isLetter()) c.uppercaseChar().toString() else "#"
    }
}
