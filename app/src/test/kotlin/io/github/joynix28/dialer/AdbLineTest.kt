// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import dev.lyo.callrec.adb.AdbLine
import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.cert.Certificate
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The debugging of a phone, played by this test, with the real library on the other side. What the phone does here is what
 * phones do: answer and hang up in one breath, refuse at once, say nothing, die in the middle.
 */
class AdbLineTest {
    private class Phone(val onOpen: (Talk) -> Unit, val greets: Boolean = true) : AutoCloseable {
        private val door = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port get() = door.localPort
        init {
            thread(isDaemon = true) {
                while (!door.isClosed) runCatching {
                    val s = door.accept()
                    s.tcpNoDelay = true
                    thread(isDaemon = true) {
                        runCatching {
                            val i = DataInputStream(s.getInputStream())
                            while (true) {
                                val h = ByteArray(24); i.readFully(h)
                                val b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN)
                                val what = b.int; val id = b.int; b.int
                                val words = ByteArray(b.int); i.readFully(words)
                                if (what == word("CNXN") && greets) s.getOutputStream().write(packet("CNXN", 0x01000001, 256 * 1024, "device::".toByteArray()))
                                else if (what == word("OPEN")) onOpen(Talk(s.getOutputStream(), id, String(words)) { s.close() })
                            }
                        }
                    }
                }
            }
        }
        override fun close() = door.close()
    }

    private class Talk(val out: OutputStream, val id: Int, val asked: String, val die: () -> Unit) {
        /** The last word the app waits for, as the shell would print it. */
        val last = asked.substringAfterLast("echo ").trim { it <= ' ' || it == '\u0000' } + "\n"
        fun okay() = out.write(packet("OKAY", 7, id))
        fun says(t: String) = packet("WRTE", 7, id, t.toByteArray())
        fun over() = packet("CLSE", 7, id)
    }

    private val key: KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val card = object : Certificate("X.509") {
        override fun getEncoded() = ByteArray(0)
        override fun verify(k: PublicKey?) = Unit
        override fun verify(k: PublicKey?, p: String?) = Unit
        override fun toString() = "card"
        override fun getPublicKey() = key.public
    }
    private fun line(p: Phone, ms: Long = 4_000) = AdbLine.open(p.port, key.private, card, 36, "test", ms)
    private fun <T> within(ms: Long, work: () -> T): T { val t = System.nanoTime(); return work().also { val took = (System.nanoTime() - t) / 1_000_000; assertTrue("$took ms", took < ms) } }

    /** Told as one packet of the network, this stopped the link for a whole morning. Many times: it was a race. */
    @Test fun `words that come together with the end are all heard, each time`() = Phone({ t -> t.okay(); Thread.sleep(3); t.out.write(t.says("handed over as 2000\n" + t.last) + t.over()) }).use { p ->
        repeat(60) { line(p).use { l -> assertEquals("handed over as 2000", within(3_000) { l.shell("x", 4_000) }) } }
    }

    @Test fun `an end that comes later loses no word`() = Phone({ t -> t.okay(); t.out.write(t.says("handed ")); Thread.sleep(30); t.out.write(t.says("over\n" + t.last)); Thread.sleep(40); t.out.write(t.over()) }).use { p ->
        repeat(15) { line(p).use { l -> assertEquals("handed over", within(3_000) { l.shell("x", 4_000) }) } }
    }

    @Test fun `a command refused at once is an answer`() = Phone({ t -> t.out.write(t.over()) }).use { p ->
        repeat(40) { line(p).use { l -> try { within(3_000) { l.shell("x", 600) }; fail("accepted?") } catch (_: Exception) { } } }
    }

    @Test fun `a phone that says nothing any more is left in time`() = Phone({}).use { p ->
        line(p).use { l -> try { within(3_500) { l.shell("x", 400) }; fail("heard?") } catch (_: TimeoutException) { } }
    }

    @Test fun `what was said is kept when the rest does not come`() = Phone({ t -> Thread.sleep(60); t.okay(); t.out.write(t.says("half a word")) }).use { p ->
        line(p).use { l -> assertEquals("half a word", within(4_000) { l.shell("x", 1_000) }) }
    }

    /** Whether the library had seen the command begin or not, it is over now. */
    @Test fun `a phone that dies in the middle ends it`() = Phone({ t -> t.okay(); Thread.sleep(30); t.die() }).use { p ->
        repeat(10) { line(p).use { l -> within(3_000) { try { assertEquals("", l.shell("x", 5_000)) } catch (_: java.io.IOException) { } } } }
    }

    @Test fun `somebody else at that port is not waited for`() = Phone({}, greets = false).use { p ->
        try { within(4_000) { line(p, 400) }; fail("opened?") } catch (_: TimeoutException) { }
    }

    @Test fun `nobody at that port`() {
        val port = ServerSocket(0).use { it.localPort }
        try { AdbLine.open(port, key.private, card, 36, "test", 1_000); fail("opened?") } catch (_: java.io.IOException) { }
    }

    private companion object {
        fun word(s: String) = s.toByteArray().let { it[0].toInt() or (it[1].toInt() shl 8) or (it[2].toInt() shl 16) or (it[3].toInt() shl 24) }
        fun packet(what: String, a: Int, b: Int, words: ByteArray = ByteArray(0)): ByteArray = ByteBuffer.allocate(24 + words.size).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(word(what)).putInt(a).putInt(b).putInt(words.size).putInt(words.sumOf { it.toInt() and 255 }).putInt(word(what).inv()).put(words).array()
    }
}
