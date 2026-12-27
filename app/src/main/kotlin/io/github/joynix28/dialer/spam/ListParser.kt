// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.spam

import io.github.joynix28.dialer.core.PhoneNumbers

/**
 * Reads block lists: one entry per line (`0162*`, `+33948`, `0612345678;Label`), CSV,
 * or JSON holding numbers under any common key. Unreadable lines are counted, not fatal.
 */
object ListParser {

    data class Entry(val pattern: String, val type: RuleType, val label: String)
    data class Result(val entries: List<Entry>, val skipped: Int)

    private val jsonNumber = Regex("\"(?:number|phone|prefix|pattern|numero|num|tel)\"\\s*:\\s*\"([^\"]{2,40})\"", RegexOption.IGNORE_CASE)
    private val jsonString = Regex("\"(\\+?[0-9*?xX .\\-()]{2,40})\"")
    private val allowed = Regex("\\+?[0-9*?xX#]{2,24}")

    fun parse(text: String, limit: Int = 500_000): Result {
        val t = text.trim().removePrefix("\uFEFF")
        if (t.startsWith("{") || t.startsWith("[")) {
            val keyed = jsonNumber.findAll(t).map { it.groupValues[1] }.toList()
            val raw = keyed.ifEmpty { jsonString.findAll(t).map { it.groupValues[1] }.toList() }
            val ok = raw.asSequence().mapNotNull { entry(it, "") }.distinctBy { it.pattern }.take(limit).toList()
            return Result(ok, raw.size - ok.size)
        }
        val out = LinkedHashMap<String, Entry>()
        var skipped = 0
        for (line in t.lineSequence()) {
            val l = line.substringBefore("//").trim()
            if (l.isEmpty() || l.startsWith("#")) continue
            val cells = l.split(';', ',', '\t').map { it.trim().trim('"', '\'') }
            val i = cells.indexOfFirst { entry(it, "") != null }
            if (i < 0) { skipped++; continue }
            val label = cells.drop(i + 1).firstOrNull { it.isNotBlank() }.orEmpty().take(60)
            entry(cells[i], label)?.let { out.putIfAbsent(it.pattern, it) }
            if (out.size >= limit) break
        }
        return Result(out.values.toList(), skipped)
    }

    private fun entry(cell: String, label: String): Entry? {
        val c = cell.filterNot { it == ' ' || it == '.' || it == '-' || it == '(' || it == ')' || it == '/' || it == '\u00A0' }
        if (!allowed.matches(c) || c.count { it.isDigit() } < 2 || PhoneNumbers.isServiceCode(c)) return null
        val stars = c.count { it == '*' }
        return when {
            c.any { it == '?' || it == 'x' || it == 'X' || it == '#' } ->
                // "0162######" is the notation used by several French lists.
                if (c.trimEnd('#', '?', 'x', 'X').all { it.isDigit() || it == '+' }) {
                    Entry(c.trimEnd('#', '?', 'x', 'X'), RuleType.PREFIX, label)
                } else {
                    Entry(c.replace('#', '?'), RuleType.WILDCARD, label)
                }
            stars == 1 && c.endsWith("*") -> Entry(c.dropLast(1), RuleType.PREFIX, label)
            stars > 0 -> Entry(c, RuleType.WILDCARD, label)
            c.count { it.isDigit() } <= 7 -> Entry(c, RuleType.PREFIX, label)
            else -> Entry(c, RuleType.EXACT, label)
        }
    }
}
