// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.assistant.Frames
import io.github.joynix28.dialer.assistant.Pcm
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
}
