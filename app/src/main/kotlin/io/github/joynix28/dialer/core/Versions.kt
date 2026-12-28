// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

/** Versions as this project writes them: 1.7.0, or 1.7.0-beta2 before it. */
object Versions {
    private val shape = Regex("""v?(\d+)\.(\d+)(?:\.(\d+))?(?:-beta(\d+))?""")

    fun isBeta(v: String): Boolean = "-beta" in v

    private fun parts(v: String): List<Int>? = shape.matchEntire(v.trim())?.groupValues?.let { g -> listOf(g[1].toInt(), g[2].toInt(), g[3].toIntOrNull() ?: 0, g[4].toIntOrNull() ?: Int.MAX_VALUE) }

    /** Something that cannot be read is never newer. */
    fun newer(a: String, than: String): Boolean {
        val x = parts(a) ?: return false; val y = parts(than) ?: return false
        for (i in x.indices) if (x[i] != y[i]) return x[i] > y[i]
        return false
    }

    /** The two apps are published in the same place, and each follows its own. */
    fun <T> best(all: List<T>, now: String, beta: Boolean, version: (T) -> String): T? =
        all.filter { isBeta(version(it)) == beta && newer(version(it), now) }.reduceOrNull { a, b -> if (newer(version(b), version(a))) b else a }

    /** What changed, out of the page of a version: French or English, without the tables that follow and without the marks of the format. */
    fun notes(page: String, french: Boolean): String {
        val lines = page.replace("\r", "").lines()
        val head = if (french) "**Français**" else "**English**"
        val from = lines.indexOfFirst { it.trim() == head }
        val part = (if (from < 0) lines else lines.drop(from + 1)).takeWhile { val l = it.trim(); !l.startsWith("#") && !l.startsWith("|") && l != "**English**" && l != "**Français**" && !l.startsWith("---") }
        return part.joinToString("\n") { it.replace("**", "").replace("`", "").replace(Regex("""\[([^\]]+)\]\([^)]*\)"""), "$1").replace(Regex("^\\s*[-*] "), "• ") }.trim()
    }
}
