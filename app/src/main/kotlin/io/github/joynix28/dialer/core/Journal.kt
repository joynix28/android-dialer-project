// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

/**
 * The last steps of the parts that only a real phone and a real service can prove: summaries,
 * the assistant, saving a contact. Shown in the report of the test page, never sent anywhere.
 * No name, no number, no key, not a word of a call: [clean] removes what looks like one.
 */
object Journal {
    private const val MAX = 150
    private val lines = ArrayDeque<String>()
    private var file: File? = null
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "journal").apply { isDaemon = true } }
    private val time = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")

    fun open(dir: File) {
        val f = File(dir, "journal.txt")
        file = f
        writer.execute { runCatching { val old = f.readLines(); synchronized(lines) { old.takeLast(MAX - lines.size).asReversed().forEach { lines.addFirst(it) } } } }
    }

    /** @param bad it did not go as it should. */
    fun add(subject: String, text: String, bad: Boolean = false) {
        if (bad) Logbook.bad(subject, text) else Logbook.add(subject, text)
        val l = LocalDateTime.now().format(time) + " " + subject + ": " + clean(text).take(320)
        synchronized(lines) { lines.addLast(l); while (lines.size > MAX) lines.removeFirst() }
        writer.execute { runCatching { file?.writeText(text()) } }
    }

    fun text(): String = synchronized(lines) { lines.joinToString("\n") }

    private val key = Regex("(AIza|AQ\\.|gsk_|sk-)[A-Za-z0-9_\\-.]{6,}")
    private val mail = Regex("[\\w.+-]+@[\\w-]+\\.[\\w.]+")
    private val digits = Regex("\\+?\\d[\\d .-]{7,}\\d")

    fun clean(s: String): String = s.replace(key, "(key)").replace(mail, "(mail)").replace(digits, "(number)").replace('\n', ' ')
}
