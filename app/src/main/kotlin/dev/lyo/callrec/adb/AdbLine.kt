// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.adb

import io.github.muntashirakon.adb.AdbConnection
import io.github.muntashirakon.adb.AdbStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.security.PrivateKey
import java.security.cert.Certificate
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread

/**
 * One conversation with the debugging of this phone: opened for one attempt and closed with it, so that nothing of it can be
 * in the way of the next.
 *
 * The library waits without an end in three places: when the last words of a command come together with its end, when a
 * command is refused at once, and when the connection dies while it opens one. An attempt caught there once held back all
 * those after it until the app was restarted. Here every wait has an end, nobody reads before there is something to read, and
 * the command says itself when it is over. No Android in this file: AdbLineTest plays the phone.
 */
class AdbLine private constructor(private val link: AdbConnection) : Closeable {
    /**
     * Off the main thread. @return what [command] printed, perhaps only the beginning of it once [ms] are over.
     * @throws Exception when it was refused, or not taken in time.
     */
    fun shell(command: String, ms: Long): String {
        val from = System.nanoTime()
        // The library may miss that the command has begun, and only comes back when it is over: all the words are there by then.
        val s = timed(ms) { link.open("shell:$command; echo $OVER") }
        val left = (ms - (System.nanoTime() - from) / 1_000_000).coerceAtLeast(300)
        try { return read(s, left) } finally { thread(isDaemon = true, name = "adb-end") { runCatching { s.close() } } }
    }

    private fun read(s: AdbStream, ms: Long): String {
        val end = System.nanoTime() + ms * 1_000_000
        val said = ByteArrayOutputStream()
        val some = ByteArray(4_096)
        while (System.nanoTime() < end) {
            // Asked first: to read without knowing is what never comes back.
            val n = try { s.available() } catch (_: IOException) { break }
            if (n > 0) { val got = s.read(some, 0, n.coerceAtMost(some.size)); if (got > 0) said.write(some, 0, got) }
            else if (OVER in said.toString()) break
            else Thread.sleep(20)
        }
        return said.toString().substringBefore(OVER).trim()
    }

    /** Waits for nobody: the library itself may not come back from it. */
    override fun close() { thread(isDaemon = true, name = "adb-close") { runCatching { link.close() } } }

    companion object {
        /** The last word of each command. */
        private const val OVER = "--that-is-all--"

        /**
         * @param strict give up when the phone does not know the key, in place of the question it would put on the screen.
         * @throws Exception why it does not open.
         */
        fun open(port: Int, key: PrivateKey, card: Certificate, api: Int, name: String, ms: Long, strict: Boolean = false): AdbLine {
            val c = timed(ms) { AdbConnection.Builder(AdbDiscovery.LOOPBACK, port).setApi(api).setPrivateKey(key).setCertificate(card).setDeviceName(name).build() }
            val line = AdbLine(c)
            val there = try { timed(ms + 1_000) { c.connect(ms, TimeUnit.MILLISECONDS, strict) } } catch (t: Throwable) { line.close(); throw t }
            if (!there) { line.close(); throw TimeoutException("no answer in $ms ms") }
            return line
        }

        /** Work that may never come back, on a thread of its own. After [ms] it is called back, and left behind if it does not listen. */
        fun <T> timed(ms: Long, work: () -> T): T {
            val f = FutureTask(work)
            thread(isDaemon = true, name = "adb") { f.run() }
            return try { f.get(ms, TimeUnit.MILLISECONDS) } catch (e: ExecutionException) { throw e.cause ?: e } catch (_: TimeoutException) { throw TimeoutException("nothing in $ms ms") } finally { f.cancel(true) }
        }
    }
}
