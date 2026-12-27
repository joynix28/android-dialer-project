// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import java.text.Normalizer

/** Keypad search: typing 5-6-9 finds "Joy", in several alphabets. */
object T9 {

    enum class Script(val rows: List<String>) {
        LATIN(listOf("ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ")),
        GREEK(listOf("ΑΒΓ", "ΔΕΖ", "ΗΘΙ", "ΚΛΜ", "ΝΞΟ", "ΠΡΣ", "ΤΥΦ", "ΧΨΩ")),
        CYRILLIC(listOf("АБВГ", "ДЕЖЗ", "ИЙКЛ", "МНОП", "РСТУ", "ФХЦЧ", "ШЩЪЫ", "ЬЭЮЯ")),
        HEBREW(listOf("דהו", "אבג", "מםנן", "יכךל", "זחט", "רשת", "צץק", "סעפף")),
        ARABIC(listOf("بتةث", "اأإآء", "سشصض", "دذرز", "جحخ", "نهوي", "فقكلم", "طظعغ")),
    }

    private val table: Map<Char, Char> = buildMap {
        for (script in Script.entries) {
            script.rows.forEachIndexed { i, letters ->
                val key = '2' + i
                for (c in letters) { put(c, key); put(c.lowercaseChar(), key) }
            }
        }
        // Letters that decomposition does not split.
        for ((c, k) in mapOf(
            'ß' to '7', 'ø' to '6', 'ł' to '5', 'đ' to '3', 'ð' to '3', 'þ' to '8', 'æ' to '2', 'œ' to '6',
            'ı' to '4', 'ς' to '7', 'ё' to '3', 'і' to '4', 'ї' to '4', 'є' to '3', 'ґ' to '2', 'ى' to '7', 'ؤ' to '7', 'ئ' to '7',
        )) put(c, k)
    }

    fun digitOf(c: Char): Char? {
        if (c in '0'..'9') return c
        table[c]?.let { return it }
        table[c.lowercaseChar()]?.let { return it }
        val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).firstOrNull() ?: return null
        return table[base] ?: table[base.lowercaseChar()]
    }

    /** Position of the letters to highlight, best match first. Empty = no match. */
    data class Match(val ranges: List<IntRange>, val score: Int)

    /**
     * Matches [query] (digits) against [name]:
     * a run starting at a word, running over word breaks, or the initials.
     */
    fun match(name: String, query: String): Match? {
        if (query.isEmpty() || query.any { it !in '0'..'9' } || name.isBlank()) return null
        val idx = ArrayList<Int>(name.length)
        val dig = StringBuilder(name.length)
        val wordStart = ArrayList<Boolean>(name.length)
        var boundary = true
        for ((i, c) in name.withIndex()) {
            val d = digitOf(c)
            if (d == null) {
                // Combining marks stay inside their word.
                if (Character.getType(c) != Character.NON_SPACING_MARK.toInt()) boundary = true
                continue
            }
            idx += i; dig.append(d); wordStart += boundary; boundary = false
        }
        // 1. contiguous run from a word start
        var word = 0
        for (s in 0..(dig.length - query.length)) {
            if (!wordStart[s]) continue
            if (dig.regionMatches(s, query, 0, query.length)) {
                return Match(toRanges(idx.subList(s, s + query.length)), word * 10 + (if (s == 0) 0 else 1))
            }
            word++
        }
        // 2. initials: "Jean Paul Dupont" for 5-7-3
        val initials = wordStart.indices.filter { wordStart[it] }
        if (query.length in 2..initials.size) {
            for (o in 0..(initials.size - query.length)) {
                if (query.indices.all { dig[initials[o + it]] == query[it] }) {
                    return Match(toRanges(query.indices.map { idx[initials[o + it]] }), 100 + o)
                }
            }
        }
        return null
    }

    private fun toRanges(positions: List<Int>): List<IntRange> {
        val out = ArrayList<IntRange>()
        for (p in positions) {
            val last = out.lastOrNull()
            if (last != null && p <= last.last + 1) out[out.lastIndex] = last.first..p else out += p..p
        }
        return out
    }
}
