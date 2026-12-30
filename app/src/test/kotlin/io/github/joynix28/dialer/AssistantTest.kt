// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.assistant.Frames
import io.github.joynix28.dialer.assistant.Pcm
import io.github.joynix28.dialer.assistant.Refit
import io.github.joynix28.dialer.assistant.SpeechCutter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.sin

class AssistantTest {
    private val rate = 16_000
    private val rnd = java.util.Random(4)
    private fun tone(level: Int) = ShortArray(320) { (level * sin(2 * PI * 220 * it / rate) + rnd.nextInt(41) - 20).toInt().toShort() }

    @Test fun cutsOneSentenceOutOfNoise() {
        val c = SpeechCutter(rate)
        val out = ArrayList<ShortArray>()
        repeat(50) { c.add(tone(60))?.let(out::add) }
        repeat(60) { c.add(tone(5000))?.let(out::add) }
        // A breath in the middle does not end the sentence.
        repeat(15) { c.add(tone(60))?.let(out::add) }
        repeat(40) { c.add(tone(5000))?.let(out::add) }
        assertTrue(out.isEmpty())
        repeat(60) { c.add(tone(60))?.let(out::add) }
        assertEquals(1, out.size)
        val ms = out[0].size * 1000 / rate
        assertTrue("$ms", ms in 2300..3500)
    }

    @Test fun clicksAreNotSpeech() {
        val c = SpeechCutter(rate)
        repeat(200) { i -> assertNull(c.add(tone(if (i % 40 == 0) 12000 else 50))) }
    }

    @Test fun neverHoldsForever() {
        val c = SpeechCutter(rate, maxMs = 2_000)
        assertNotNull((0 until 300).firstNotNullOfOrNull { i -> c.add(tone(if (i % 6 == 0) 100 else 6000)) })
    }

    /** A street, a fan, music on hold: never taken for a caller who does not stop. */
    @Test fun steadyNoiseIsNotAVoice() {
        val c = SpeechCutter(rate, 750)
        repeat(400) { c.add(tone(9000)) }
        assertFalse(c.speaking)
        // And a voice over a noisy line is still found, and its end too.
        val d = SpeechCutter(rate, 750)
        repeat(150) { assertNull(d.add(tone(900))) }
        val out = (0 until 60).mapNotNull { i -> d.add(tone(if (i % 5 == 0) 900 else 9000)) } + (0 until 80).mapNotNull { d.add(tone(900)) }
        assertEquals(1, out.size)
    }

    @Test fun wavGoesAndComesBack() {
        val s = ShortArray(1000) { (it * 31).toShort() }
        val (back, r) = Pcm.parseWav(Pcm.wav(s, 22_050))!!
        assertEquals(22_050, r)
        assertArrayEquals(s, back)
        assertNull(Pcm.parseWav(ByteArray(100)))
    }

    @Test fun resamplingKeepsDurationAndShape() {
        val s = ShortArray(2400) { (8000 * sin(2 * PI * 300 * it / 24_000)).toInt().toShort() }
        val out = Pcm.resample(s, 24_000, 16_000)
        assertEquals(1600, out.size)
        for (i in 0 until 1500) assertEquals(8000 * sin(2 * PI * 300 * i / 16_000), out[i].toDouble(), 60.0)
    }

    @Test fun framesOfEverySize() {
        for (n in listOf(0, 5, 125, 126, 4000, 65_535, 65_536, 200_000)) {
            val data = ByteArray(n) { (it * 7).toByte() }
            val o = ByteArrayOutputStream()
            Frames.write(o, Frames.TEXT, data, byteArrayOf(1, 2, 3, 4))
            val f = Frames.read(ByteArrayInputStream(o.toByteArray()))
            assertEquals(Frames.TEXT, f.op)
            assertTrue(f.last)
            assertArrayEquals(data, f.data)
        }
    }

    /** Example given in RFC 6455, section 1.3. */
    @Test fun handshake() = assertEquals("s3pPLMBiTxaQ9kYGzzhZRbK+xOo=", Frames.accept("dGhlIHNhbXBsZSBub25jZQ=="))

    /** A voice handed over in pieces sounds like the same voice in one: no seam, nothing lost, whole frames. */
    @Test fun `pieces of sound join without a seam`() {
        val whole = ShortArray(24_000) { (kotlin.math.sin(it * 0.05) * 9_000).toInt().toShort() }
        val once = Pcm.resample(whole, 24_000, 16_000)
        for (sizes in listOf(listOf(4_096), listOf(1, 7, 333, 2_000), listOf(24_000))) {
            val fit = Refit(24_000, 16_000, 320, 1_600)
            val out = ArrayList<Short>()
            var i = 0
            var k = 0
            while (i < whole.size) {
                val n = minOf(sizes[k++ % sizes.size], whole.size - i)
                val x = fit.push(whole.copyOfRange(i, i + n)); i += n
                assertEquals(0, x.size % 320)
                // Held back at first, so that a late piece leaves no hole.
                if (out.isEmpty() && x.isNotEmpty()) assertTrue(x.size >= 1_600)
                x.forEach { out += it }
            }
            fit.end().forEach { out += it }
            assertEquals(0, out.size % 320)
            assertTrue(out.size in once.size - 320..once.size + 320)
            for (j in 0 until once.size - 1) assertTrue("at $j: ${once[j]} and ${out[j]}", kotlin.math.abs(once[j] - out[j]) <= 1)
        }
    }

    @Test fun `a short sound comes out at the end`() {
        val fit = Refit(16_000, 16_000, 320, 1_600)
        assertEquals(0, fit.push(ShortArray(500) { 1 }).size)
        val e = fit.end()
        assertEquals(640, e.size)
        assertEquals(500, e.count { it == 1.toShort() })
    }

    @Test fun `every kind of sample an engine may give`() {
        assertEquals(listOf<Short>(0, 32_512, -32_768), Pcm.samples(byteArrayOf(-128, -1, 0), 3, 1).toList())
        assertEquals(listOf<Short>(1, 256), Pcm.samples(byteArrayOf(1, 0, 0, 1), 2, 1).toList())
        assertEquals(listOf<Short>(150), Pcm.samples(byteArrayOf(100, 0, -56, 0), 2, 2).toList())
        val f = java.nio.ByteBuffer.allocate(8).order(java.nio.ByteOrder.LITTLE_ENDIAN).putFloat(0.5f).putFloat(-1f).array()
        assertEquals(listOf<Short>(16_383, -32_767), Pcm.samples(f, 4, 1).toList())
    }
}
