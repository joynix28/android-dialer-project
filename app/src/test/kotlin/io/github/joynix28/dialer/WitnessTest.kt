// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.voice.Witness
import io.github.joynix28.dialer.voice.Witness.Says
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WitnessTest {
    private val r = Random(7)
    private fun sound(top: Int, ms: Int = 260) = ByteArray(ms * 32).also { b -> for (i in 0 until b.size / 2) { val v = if (top == 0) 0 else r.nextInt(-top, top + 1); b[i * 2] = v.toByte(); b[i * 2 + 1] = (v shr 8).toByte() } }
    private fun Witness.room(from: Long, to: Long, top: Int) { var t = from; while (t < to) { val b = sound(top); hear(b, b.size, t); t += 260 } }
    private fun Witness.talk(from: Long, to: Long, top: Int) { var t = from; while (t < to) { val quiet = (t / 20) % 3 == 0L; speaks(ShortArray(320) { r.nextInt(-top, top + 1).let { v -> if (quiet && top > 2_000) v / 20 else v }.toShort() }, t); t += 20 } }

    @Test fun `a recording that gives nothing proves nothing`() {
        val w = Witness(); assertFalse(w.alive(0))
        w.room(0, 2_000, 0); assertFalse(w.alive(0))
        // It came to life since.
        w.room(2_000, 3_000, 30); assertTrue(w.alive(2_000))
    }

    @Test fun `the switch silences the line, and nobody has to speak for it to be seen`() {
        val w = Witness(); w.room(0, 1_000, 25); assertTrue(w.alive(0))
        w.room(1_000, 1_400, 25); assertEquals(Says.NOTHING, w.says(1_500))
        w.room(1_500, 2_100, 0); assertEquals(Says.OFF, w.says(1_500))
    }

    @Test fun `the user is still on the line`() {
        val w = Witness(); w.room(0, 1_000, 40); assertTrue(w.alive(0))
        w.room(1_500, 2_500, 40); assertEquals("a quiet room says nothing", Says.NOTHING, w.says(1_500))
        w.talk(2_500, 3_000, 5_000); w.room(2_500, 3_300, 6_000); assertEquals(Says.ON, w.says(1_500))
    }

    @Test fun `a breath in place of the microphone takes a few words`() {
        val w = Witness(); w.room(0, 1_000, 90); assertTrue(w.alive(0))
        w.room(1_500, 2_500, 12); assertEquals(Says.NOTHING, w.says(1_500))
        w.talk(2_500, 3_000, 5_000); w.room(2_500, 3_400, 12); assertEquals(Says.OFF, w.says(1_500))
    }

    @Test fun `silent between the words, a line proves nothing by being silent`() {
        val w = Witness(); w.room(0, 1_000, 0); assertFalse(w.alive(0))
        w.talk(1_000, 1_800, 5_000); w.room(1_000, 2_000, 6_000); assertTrue("as soon as there is a word, however long it took", w.alive(0))
        w.room(2_000, 2_800, 0); w.room(2_800, 3_400, 5_000); assertTrue(w.alive(0))
        // The switch, and nobody speaks: it would be as silent with the microphone on it.
        w.room(4_000, 5_000, 0); assertEquals(Says.NOTHING, w.says(4_000))
        w.talk(5_000, 5_500, 5_000); w.room(5_000, 6_200, 0); assertEquals(Says.OFF, w.says(4_000))
        assertFalse(w.deaf(0))
    }

    @Test fun `the noise of a street is no word`() {
        val w = Witness(); w.talk(0, 3_000, 1_600); w.talk(0, 800, 9_000); w.room(0, 1_000, 6_000); w.room(1_000, 2_000, 0); w.room(2_000, 2_600, 6_000); assertTrue(w.alive(0))
        w.talk(4_000, 6_000, 1_600); w.room(4_000, 6_400, 0); assertEquals(Says.NOTHING, w.says(4_000))
    }

    @Test fun `heard only while the user speaks, its silence means nothing yet`() {
        // One breath, from the first check to the second: nobody knows yet what this line does between the words.
        val w = Witness(); w.talk(0, 3_000, 5_000); w.room(0, 3_000, 6_000); assertTrue(w.alive(0)); assertTrue(w.alive(1_500))
        w.room(3_500, 5_000, 0); assertEquals(Says.NOTHING, w.says(3_500))
    }

    @Test fun `spoken to, a recording that gives nothing is deaf`() {
        val w = Witness(); w.room(0, 1_000, 0); assertFalse("nobody spoke", w.deaf(0))
        w.talk(1_000, 1_500, 5_000); w.room(1_000, 2_200, 0); assertTrue(w.deaf(0))
    }

    @Test fun `silent between the words and still on the line`() {
        val w = Witness(); w.talk(0, 800, 5_000); w.room(0, 1_000, 6_000); w.room(1_000, 1_600, 0); w.room(1_600, 2_200, 6_000); assertTrue(w.alive(0))
        w.room(3_000, 3_600, 0); assertEquals(Says.NOTHING, w.says(3_000))
        w.talk(3_600, 4_200, 5_000); w.room(3_600, 4_600, 6_000); assertEquals(Says.ON, w.says(3_000))
    }

    @Test fun `one word on the line is enough to say nothing`() {
        val w = Witness(); w.room(0, 1_000, 30); assertTrue(w.alive(0))
        w.talk(1_500, 2_000, 5_000); w.room(1_500, 1_700, 250); w.room(1_760, 2_600, 30)
        assertEquals(Says.NOTHING, w.says(1_500))
    }
}
