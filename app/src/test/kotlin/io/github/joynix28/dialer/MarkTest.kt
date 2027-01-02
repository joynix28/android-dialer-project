// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.mark.Finder
import io.github.joynix28.mark.Mark
import io.github.joynix28.mark.Marker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** The real measure is made on hours of real voices. This one only makes sure that both sides still agree. */
class MarkTest {
    /** Something that moves like a voice: a buzz, through three resonances that wander, in syllables and pauses. */
    private fun voice(seconds: Int, seed: Long): ShortArray {
        val r = Random(seed)
        val n = seconds * Mark.RATE
        val out = ShortArray(n)
        val at = floatArrayOf(500f, 1500f, 2600f); val to = at.copyOf()
        val low = Array(3) { FloatArray(2) }
        var phase = 0.0; var pitch = 120.0; var loud = 0f; var wish = 0f
        for (i in 0 until n) {
            if (i % 2_400 == 0) {
                to[0] = 300 + r.nextFloat() * 600; to[1] = 900 + r.nextFloat() * 1_400; to[2] = 2_300 + r.nextFloat() * 900
                wish = if (r.nextInt(5) == 0) 0f else 0.3f + r.nextFloat(); pitch = 95 + r.nextDouble() * 70
            }
            loud += (wish - loud) * 0.002f
            phase += pitch / Mark.RATE
            var x = 0f
            if (phase >= 1) { phase -= 1.0; x = 1f }
            x += r.nextGaussian().toFloat() * 0.03f
            var y = 0f
            for (k in 0..2) {
                at[k] += (to[k] - at[k]) * 0.0008f
                val q = exp(-PI * 90 / Mark.RATE).toFloat(); val l = low[k]
                val v = x + 2 * q * sin(PI / 2 - 2 * PI * at[k] / Mark.RATE).toFloat() * l[0] - q * q * l[1]
                l[1] = l[0]; l[0] = v; y += v / (k + 1)
            }
            out[i] = (y * loud * 2_500).toInt().coerceIn(-32_000, 32_000).toShort()
        }
        return out
    }

    private fun bytes(s: ShortArray) = ByteArray(s.size * 2) { (s[it / 2].toInt() shr 8 * (it % 2)).toByte() }

    private fun heard(s: ShortArray): Finder = Finder().also { f -> val b = bytes(s); for (i in b.indices step 4_000) { val c = b.copyOfRange(i, minOf(i + 4_000, b.size)); f.hear(c, c.size) }; f.end() }

    private fun marked(s: ShortArray, start: Int) = s.copyOf().also { val m = Marker(); m.write(ShortArray(start)); m.write(it) }

    @Test fun foundAsItBegins() {
        // A call begins: a little more than usual.
        for (seed in 1L..6L) { val s = voice(12, seed); Marker(3f).apply { open(); move() }.write(s); val f = heard(s); assertTrue("$seed: ${f.best} ${f.most}", f.found) }
        // Asked for, the breath of the line says it before anybody speaks.
        val s = ShortArray(3 * Mark.RATE); Marker(2.5f, 50f).apply { open() }.write(s); assertTrue(heard(s).found)
    }

    /** Nobody speaks: nothing at all is sent, unless it was asked for. */
    @Test fun silenceStaysSilent() { val s = ShortArray(5 * Mark.RATE); Marker(3f).apply { open() }.write(s); assertTrue(s.all { it.toInt() == 0 }) }

    @Test fun foundWhereItIs() {
        for (seed in 1L..4L) { val f = heard(marked(voice(30, seed), (seed * 23_456).toInt())); assertTrue("${f.best}", f.found) }
    }

    @Test fun foundOnAPoorLine() {
        val r = Random(5)
        val s = marked(voice(40, 9), 40_000)
        // One sample out of two, eight bits, noise.
        for (i in s.indices step 2) { val v = (((s[i] + (if (i + 1 < s.size) s[i + 1] else 0)) / 2 + r.nextGaussian() * 60).toInt() / 256 * 256).toShort(); s[i] = v; if (i + 1 < s.size) s[i + 1] = v }
        val f = heard(s); assertTrue("${f.best}", f.found)
    }

    @Test fun neverFoundWhereItIsNot() {
        for (seed in 20L..29L) { val f = heard(voice(60, seed)); assertFalse("${f.best}", f.found) }
        assertFalse(heard(ShortArray(Mark.RATE * 20)).found)
    }

    /** What the ear gets is the voice, 32 ms late, hardly louder or softer anywhere. */
    @Test fun theVoiceStaysTheVoice() {
        val a = voice(10, 3); val b = marked(a, 0)
        var signal = 0.0; var change = 0.0
        for (i in 0 until a.size - 512) { val d = (b[i + 512] - a[i]).toDouble(); change += d * d; signal += a[i].toDouble() * a[i] }
        assertTrue("${signal / change}", signal > 8 * change)
        assertTrue(abs(b.sumOf { it.toLong() * it }.toDouble() / a.sumOf { it.toLong() * it } - 1) < 0.25)
    }

    /**
     * This phone writes the mark itself while it records, moves it after eleven seconds, and says so a tenth of a second late.
     * @param other the other person writes it too, at first at the very same place. @return seconds until it was found, -1 never.
     */
    private fun both(seconds: Int, other: Boolean, late: Int, mine: Float = 1f, seed: Long = 1): Float {
        val a = voice(seconds, seed); val b = voice(seconds, seed + 7)
        val x = Marker(2.5f, 20f).apply { open(); move() }; val y = Marker(2.5f, 20f).apply { open() }
        var clock = 0L; var said: Long? = null; val soon = ArrayDeque<Pair<Long, Long>>()
        // The other one is brought to where ours will appear.
        while (Math.floorMod(x.began(0) + late - y.began(0), 7_680L) > 40) y.skip(320)
        val f = Finder({ said }, { clock }); val line = ArrayDeque<ShortArray>(); repeat(late / 20) { line.addLast(ShortArray(320)) }
        for (k in 0 until seconds * 50) {
            clock = k * 20L
            if (k == 550) x.move()
            if (k % 150 == 0 || k == 550) soon.addLast(clock + 100 to x.began(clock))
            while (soon.isNotEmpty() && soon.first().first <= clock) said = soon.removeFirst().second
            val p = a.copyOfRange(k * 320, k * 320 + 320); x.write(p); line.addLast(p)
            val q = if (other) b.copyOfRange(k * 320, k * 320 + 320).also { y.write(it) } else ShortArray(320)
            val own = line.removeFirst()
            val m = ByteArray(640); for (i in 0 until 320) { val v = (own[i] * mine + q[i]).toInt() / 2; m[2 * i] = v.toByte(); m[2 * i + 1] = (v shr 8).toByte() }
            if (f.hear(m, 640)) return k / 50f
        }
        return -1f
    }

    @Test fun ourOwnIsPassedOver() { for (late in listOf(100, 500, 1_200)) assertEquals(-1f, both(60, false, late), 0f) }

    @Test fun theirsCountsEvenAtTheSamePlace() { for (late in listOf(100, 500, 1_200)) for (mine in listOf(0.1f, 1f)) { val t = both(60, true, late, mine); println("$late ms, ours at $mine: $t s"); assertTrue("$late $mine: $t", t > 0) } }
}
