// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import java.io.File
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Everything the app does, as it does it: screens, touches, settings, each step of a call, where its sound goes,
 * requests, refusals. A fault can then be told by somebody who no longer knows what they pressed.
 *
 * It stays on the phone until its owner copies or shares it. Never a name, a number, a key, nor a word that was
 * said, typed or dialled: callers write what happened, not to whom, and [clean] removes what would still look like it.
 */
object Logbook {
    private const val MAX = 4_000
    /** Of each of the two files: the older one goes when the newer is full. */
    private const val FULL = 1_000_000L

    private val lines = ArrayDeque<String>()
    private val _count = MutableStateFlow(0)
    /** Grows with every change: what the page watches. */
    val count: StateFlow<Int> = _count
    @Volatile var on = true

    private var now: File? = null
    private var before: File? = null
    private val waiting = StringBuilder()
    private val due = AtomicBoolean(false)
    private val writer = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "logbook").apply { isDaemon = true } }
    private val time = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss.SSS")

    fun open(dir: File) {
        val d = File(dir, "log").apply { mkdirs() }
        val n = File(d, "now.txt")
        val b = File(d, "before.txt")
        now = n; before = b
        writer.execute {
            runCatching {
                val old = (if (n.length() < FULL / 4 && b.exists()) b.readLines() else emptyList()) + if (n.exists()) n.readLines() else emptyList()
                synchronized(lines) { old.takeLast((MAX / 2 - lines.size).coerceAtLeast(0)).asReversed().forEach { lines.addFirst(it) } }
                _count.value++
            }
        }
    }

    /** @param subject one word: call, sound, text, assistant, voice, ai, recording, screen, touch, setting, shizuku, app… */
    fun add(subject: String, text: String) = put(subject, text)

    /** Something did not go as it should. */
    fun bad(subject: String, text: String, t: Throwable? = null) = put("!$subject", text + if (t == null) "" else ": ${t.javaClass.simpleName} ${t.message.orEmpty()}")

    private fun put(subject: String, text: String) {
        if (!on) return
        val l = LocalDateTime.now().format(time) + " " + subject + ": " + clean(text).replace('\n', ' ').take(500)
        synchronized(lines) { lines.addLast(l); while (lines.size > MAX) lines.removeFirst() }
        synchronized(waiting) { waiting.append(l).append('\n') }
        _count.value++
        if (now != null && due.compareAndSet(false, true)) runCatching { writer.schedule({ due.set(false); save() }, 400, TimeUnit.MILLISECONDS) }
    }

    /** Also from a thread that is about to die. */
    fun save() {
        val f = now ?: return
        val t = synchronized(waiting) { waiting.toString().also { waiting.setLength(0) } }
        if (t.isEmpty()) return
        runCatching {
            synchronized(this) {
                if (f.length() > FULL) { before?.delete(); before?.let { f.renameTo(it) } }
                FileOutputStream(f, true).use { it.write(t.toByteArray()) }
            }
        }
    }

    fun all(): List<String> = synchronized(lines) { lines.toList() }

    /** Both files, the oldest first. */
    fun whole(): String { save(); return listOfNotNull(before, now).filter { it.exists() }.joinToString("") { runCatching { it.readText() }.getOrDefault("") } }

    fun clear() {
        synchronized(lines) { lines.clear() }
        synchronized(waiting) { waiting.setLength(0) }
        runCatching { now?.delete(); before?.delete() }
        _count.value++
    }

    /** What a line is about, without the mark of trouble. Lines of an older session have the same form. */
    fun subject(line: String): String = line.drop(19).substringBefore(':').removePrefix("!")
    fun wrong(line: String): Boolean = line.length > 19 && line[19] == '!'

    private val key = Regex("(AIza|AQ\\.|gsk_|sk-)[A-Za-z0-9_\\-.]{6,}|[A-Za-z0-9]{32,}")
    private val mail = Regex("[\\w.+-]+@[\\w-]+\\.[\\w.]+")
    /** Written like a phone number, or simply too long to be anything else. */
    private val number = Regex("(?<![\\w.])(\\+\\d|0)(?:[ .-]?\\d){7,13}(?![\\w.])|(tel|sip|sms|smsto):\\S+|(?<!\\d)\\d{9,}(?!\\d)", RegexOption.IGNORE_CASE)

    fun clean(s: String): String = s.replace(key, "(key)").replace(mail, "(mail)").replace(number, "(number)")
}
