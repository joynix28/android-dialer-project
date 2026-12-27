// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import dev.lyo.callrec.codec.PcmEncoder
import dev.lyo.callrec.codec.StereoMixSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class StereoMixSinkTest {
    private class Capture : PcmEncoder {
        val out = ByteArrayOutputStream()
        var closed = 0
        override fun open(sampleRateHz: Int, channelCount: Int) = Unit
        override fun writePcm(buf: ByteArray, off: Int, len: Int) { check(closed == 0); out.write(buf, off, len) }
        override fun close() { closed++ }
        fun samples(): List<Int> = out.toByteArray().toList().chunked(2).map { (a, b) -> (a.toInt() and 0xFF) or (b.toInt() shl 8) }
    }

    private fun pcm(vararg s: Int) = ByteArray(s.size * 2) { i -> (s[i / 2] shr (8 * (i % 2))).toByte() }

    @Test fun eachVoiceLeansToItsSide() {
        val c = Capture()
        val m = StereoMixSink(c, 8_000)
        m.write(0, pcm(1000, -1000), 4)
        assertEquals(0, c.out.size()) // waits for the other side
        m.write(1, pcm(0, 400), 4)
        assertEquals(listOf(750, 250, -650, 50), c.samples())
    }

    @Test fun survivesOddChunksAndNegativeSamples() {
        val c = Capture()
        val m = StereoMixSink(c, 8_000)
        val a = pcm(-32768, 32767)
        m.write(0, a.copyOfRange(0, 3), 3); m.write(0, a.copyOfRange(3, 4), 1)
        m.write(1, a, 4)
        assertEquals(listOf(-32768, -32768, 32767, 32767), c.samples())
    }

    @Test fun stalledSideBecomesSilenceNotDelay() {
        val c = Capture()
        val m = StereoMixSink(c, 100)
        m.write(0, ByteArray(500 * 2), 1000)
        assertEquals(400 * 4, c.out.size()) // all but one second
    }

    @Test fun closesOnceWhenBothEnd() {
        val c = Capture()
        val m = StereoMixSink(c, 8_000)
        m.write(0, pcm(400), 2)
        m.finish(0)
        assertEquals(0, c.closed)
        m.write(1, pcm(0, 800), 4)
        m.finish(1); m.finish(1)
        assertEquals(1, c.closed)
        m.write(1, pcm(1), 2) // ignored after the end
        assertEquals(4, c.samples().size)
        assertTrue(c.samples().take(2) == listOf(300, 100))
    }
}
