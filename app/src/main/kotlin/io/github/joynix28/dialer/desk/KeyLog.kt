// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.desk

import android.os.SystemClock
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.system.ShizukuShell
import kotlin.concurrent.thread
import rikka.shizuku.Shizuku

/**
 * The keys a phone is told about by name, see [KeyNames]: read in its own log, with Shizuku, and only while a caller
 * is asked to press one. What the log looks like is written down once or twice without what was pressed: phones differ.
 */
internal class KeyLog(private val onKey: (Char) -> Unit) {
    @Volatile private var process: Process? = null
    @Volatile private var open = false
    private var written = 0

    /** Any thread. */
    @Synchronized
    fun start() {
        if (open) return
        open = true
        thread(isDaemon = true, name = "key-log") {
            if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return@thread
            val t0 = SystemClock.elapsedRealtime()
            val p = runCatching { ShizukuShell.start("exec logcat -b all -v brief -T 1 -e '[Dd][Tt][Mm][Ff]'") }.getOrNull() ?: return@thread
            process = p
            if (!open) { runCatching { p.destroy() }; return@thread }
            runCatching {
                p.inputStream.bufferedReader().forEachLine { l ->
                    // The first line is one from before.
                    if (!open || SystemClock.elapsedRealtime() - t0 < 350) return@forEachLine
                    val k = KeyNames.find(l)
                    if (written++ < 12) Logbook.add("desk", "the phone writes about keys${if (k == null) "" else ", read as ${if (k == '#' || k == '1') k else "another one"}"}: ${KeyNames.shape(l)}")
                    if (k != null) onKey(k)
                }
            }
        }
    }

    @Synchronized
    fun stop() { open = false; process?.let { p -> thread(isDaemon = true) { runCatching { p.destroy() } } }; process = null }
}
