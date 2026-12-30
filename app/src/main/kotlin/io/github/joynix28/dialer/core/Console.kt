// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Everything that happens between the app and Shizuku, line by line, with the reasons Android gives.
 * Kept on the phone so that a failure of yesterday can still be read; the user copies or shares it, nobody
 * else does. No number, no mail, no key: see [clean].
 */
object Console {
    private const val MAX = 1_500
    private val lines = ArrayDeque<String>()
    private val _count = MutableStateFlow(0)
    /** Grows with every change: what the page watches. */
    val count: StateFlow<Int> = _count
    private var file: File? = null
    private val due = AtomicBoolean(false)
    private val writer = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "console").apply { isDaemon = true } }
    private val time = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss.SSS")

    fun open(dir: File) {
        val f = File(dir, "console.txt")
        file = f
        writer.execute { runCatching { val old = f.readLines(); synchronized(lines) { old.takeLast(MAX - lines.size).asReversed().forEach { lines.addFirst(it) } }; _count.value++ } }
    }

    /** @param from "app", "shizuku", "android" or "check". */
    fun add(from: String, text: String) {
        val now = LocalDateTime.now().format(time)
        val l = text.lines().filter { it.isNotBlank() }.map { "$now $from: ${clean(it.trimEnd()).take(400)}" }
        if (l.isEmpty()) return
        // Not the log of the phone itself: too much of it, and mostly about others.
        if (from != "android") text.lines().filter { it.isNotBlank() }.forEach { Logbook.add("shizuku", if (from == "app") it.trimEnd() else "$from: ${it.trimEnd()}") }
        synchronized(lines) { lines.addAll(l); while (lines.size > MAX) lines.removeFirst() }
        _count.value++
        save()
    }

    fun all(): List<String> = synchronized(lines) { lines.toList() }

    fun clear() { synchronized(lines) { lines.clear() }; _count.value++; save() }

    /** At most once a second: the log of the phone comes in bursts. */
    private fun save() {
        if (file == null || !due.compareAndSet(false, true)) return
        writer.schedule({ due.set(false); runCatching { file?.writeText(all().joinToString("\n")) } }, 1, TimeUnit.SECONDS)
    }

    private val key = Regex("(AIza|AQ\\.|gsk_|sk-)[A-Za-z0-9_\\-.]{6,}")
    private val mail = Regex("[\\w.+-]+@[\\w-]+\\.[\\w.]+")
    /** Only what is written like a phone number: versions, times and process numbers are what this is for. */
    private val number = Regex("(?<![\\w.])(\\+\\d|0)(?:[ .-]?\\d){7,13}(?![\\w.])|\\btel:\\S+")

    fun clean(s: String): String = s.replace(key, "(key)").replace(mail, "(mail)").replace(number, "(number)")

    private val ours = Regex("shizuku|callrec", RegexOption.IGNORE_CASE)
    private val fate = Regex("died|death|kill|crash|\\bANR\\b|freez|froze|restrict|denied|denial|exception|force.?stop|start proc|autostart|greez|not allowed|uninstall|fatal", RegexOption.IGNORE_CASE)
    /** What a phone app does all day, and where numbers would show. */
    private val noise = Regex("Telecom|Telephony|ImeTracker|InputMethod|WindowManager|InsetsController|SurfaceFlinger|BLAST|ViewRoot|Choreographer|avc: .*granted")

    /** Of the whole log of the phone, only the lines about Shizuku, and those that tell what Android did to this app. */
    fun keep(line: String, app: String): Boolean = !noise.containsMatchIn(line) && (ours.containsMatchIn(line) || app in line && fate.containsMatchIn(line))
}
