// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.assistant.EchoGate
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Test

class EchoGateTest {
    private val r = Random(7)
    private var last: EchoGate? = null
    /** Syllables of uneven length and strength, as loudness by frame. */
    private fun talk(frames: Int, level: Double, seed: Int): DoubleArray { val q = Random(seed); val o = DoubleArray(frames); var i = 0; while (i < frames) { val n = 4 + q.nextInt(9); val l = if (q.nextInt(4) == 0) 0.0 else level * (0.4 + q.nextDouble()); for (k in 0 until n) if (i + k < frames) o[i + k] = l * sin(PI * (k + 0.5) / n); i += n }; return o }
    private fun frame(l: Double, hz: Double) = ShortArray(320) { (l * 1.41 * sin(2 * PI * hz * it / 16_000) + r.nextInt(-20, 21)).toInt().toShort() }

    /** @return share of frames let through, among those where [what] is loud, after two seconds of learning. */
    private fun run(far: DoubleArray, near: DoubleArray, coupling: Double, lag: Int, what: DoubleArray): Double {
        val g = EchoGate(30).also { last = it }; var let = 0; var all = 0
        for (i in far.indices) {
            g.reference(frame(far[i], 300.0))
            val e = if (i >= lag) far[i - lag] * coupling else 0.0
            val own = g.own(frame(e + near[i], 500.0))
            if (i > 100 && what[(i - if (what === far) lag else 0).coerceAtLeast(0)] > 800) { all++; if (own) let++ }
        }
        return let.toDouble() / all
    }

    @Test fun theOtherVoiceDoesNotGoBack() {
        val far = talk(1_500, 5_000.0, 1); val none = DoubleArray(1_500)
        for (c in listOf(0.05, 0.2, 0.6)) for (lag in listOf(4, 12, 25)) { val s = run(far, none, c, lag, far); assertTrue("coupling $c lag $lag: $s", s < 0.06) }
    }

    @Test fun ourOwnVoiceGoesThrough() { val near = talk(1_500, 5_000.0, 2); val s = run(DoubleArray(1_500), near, 0.2, 10, near); assertTrue("$s", s > 0.97) }

    /** Most phones take the echo away by themselves: then a soft voice must not pay for one that never comes. */
    @Test fun aSoftVoiceWhereNothingComesBack() {
        val far = talk(3_000, 5_000.0, 5); val near = talk(3_000, 1_400.0, 6)
        for (i in near.indices) if (i / 75 % 2 == 0) near[i] = 0.0 else if (i % 75 > 12) far[i] = 0.0
        val s = run(far, near, 0.0, 10, near); println("soft voice: $s, ${last?.coupling}"); assertTrue("$s, ${last?.coupling}", s > 0.9)
    }

    /** Taking turns, and now and then both at once: at the ear, one's own voice is far louder than the echo. */
    @Test fun speakingOverTheOther() {
        val far = talk(1_500, 3_000.0, 3); val near = talk(1_500, 6_000.0, 4)
        for (i in near.indices) if (i / 100 % 2 == 0) near[i] = 0.0
        val s = run(far, near, 0.08, 8, near); assertTrue("$s, ${last?.coupling}", s > 0.75)
    }
}
