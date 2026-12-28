// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import dev.lyo.callrec.userservice.ClearVoice
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClearVoiceTest {
    /** Syllables of 1 kHz with silences between them, over a little line noise. */
    private fun talk(level: Double, seconds: Int = 6) = ShortArray(16_000 * seconds) { i ->
        val on = i / 3_200 % 3 != 2
        ((if (on) level * sin(2 * PI * 1_000 * i / 16_000) else 0.0) + (i * 7_919 % 41 - 20)).toInt().toShort()
    }
    private fun run(x: ShortArray, db: Float): ShortArray { val v = ClearVoice(16_000, db); return x.toList().chunked(160).flatMap { c -> c.toShortArray().also { v.process(it) }.toList() }.toShortArray() }
    private fun loud(x: ShortArray): Double = x.drop(x.size / 2).filterIndexed { i, _ -> (i + x.size / 2) / 3_200 % 3 == 0 }.let { l -> 20 * log10(sqrt(l.sumOf { it.toDouble() * it } / l.size)) }

    @Test fun louderByAboutWhatWasAsked() {
        val x = talk(3_700.0)
        assertEquals(5.0, loud(run(x, 5f)) - loud(x), 2.0)
        assertEquals(9.0, loud(run(x, 9f)) - loud(x), 2.0)
    }

    /** Somebody far from the phone gains more than somebody who shouts into it. */
    @Test fun quietPeopleGainMore() {
        val soft = talk(900.0); val strong = talk(9_000.0)
        assertTrue(loud(run(soft, 5f)) - loud(soft) > loud(run(strong, 5f)) - loud(strong) + 2)
    }

    @Test fun neverCrackles() {
        val y = run(talk(32_000.0), 9f)
        assertTrue(y.maxOf { abs(it.toInt()) } < 31_000)
    }

    @Test fun lineNoiseIsNotRaised() {
        val noise = ShortArray(48_000) { (it * 7_919 % 61 - 30).toShort() }
        val y = run(noise, 9f)
        assertTrue(y.drop(24_000).maxOf { abs(it.toInt()) } < 60)
        assertTrue(run(ShortArray(16_000), 9f).all { it.toInt() == 0 })
    }
}
