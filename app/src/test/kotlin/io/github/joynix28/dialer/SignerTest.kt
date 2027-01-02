// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.voice.Level
import io.github.joynix28.dialer.voice.Pause
import io.github.joynix28.dialer.voice.Signer
import io.github.joynix28.dialer.voice.dead
import io.github.joynix28.mark.Finder
import io.github.joynix28.mark.Mine
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The voice of the user, signed for Protector on its way out. */
class SignerTest {
    private val rate = 16_000
    private var clock = 1_000L

    /** As in MarkTest: a buzz through wandering resonances, in syllables and pauses. */
    private fun voice(seconds: Int, seed: Long, loud: Float = 1f): ShortArray {
        val r = Random(seed); val out = ShortArray(seconds * rate)
        val at = floatArrayOf(500f, 1500f, 2600f); val to = at.copyOf(); val low = Array(3) { FloatArray(2) }
        var phase = 0.0; var pitch = 120.0; var now = 0f; var wish = 0f
        for (i in out.indices) {
            if (i % 2_400 == 0) { to[0] = 300 + r.nextFloat() * 600; to[1] = 900 + r.nextFloat() * 1_400; to[2] = 2_300 + r.nextFloat() * 900; wish = if (r.nextInt(5) == 0) 0f else 0.3f + r.nextFloat(); pitch = 95 + r.nextDouble() * 70 }
            now += (wish - now) * 0.002f
            phase += pitch / rate
            var x = r.nextGaussian().toFloat() * 0.03f; if (phase >= 1) { phase -= 1.0; x += 1f }
            var y = 0f
            for (k in 0..2) { at[k] += (to[k] - at[k]) * 0.0008f; val q = exp(-PI * 90 / rate).toFloat(); val l = low[k]; val v = x + 2 * q * sin(PI / 2 - 2 * PI * at[k] / rate).toFloat() * l[0] - q * q * l[1]; l[1] = l[0]; l[0] = v; y += v / (k + 1) }
            out[i] = (y * now * 2_500 * loud).toInt().coerceIn(-32_000, 32_000).toShort()
        }
        return out
    }

    private fun bytes(s: ShortArray) = ByteArray(s.size * 2) { (s[it / 2].toInt() shr 8 * (it % 2)).toByte() }
    private fun rms(s: ShortArray) = sqrt(s.sumOf { it.toDouble() * it } / s.size)

    /** @return seconds until [f] finds it, -1 never. What comes back of the voice is [late] frames late and [share] as loud. */
    private fun run(x: ShortArray, signer: Signer, f: Finder, late: Int = 0, share: Float = 1f): Float {
        val line = ArrayDeque<ShortArray>(); repeat(late) { line.addLast(ShortArray(320)) }
        for (k in 0 until x.size / 320) {
            line.addLast(signer.push(x.copyOfRange(k * 320, k * 320 + 320)))
            val b = bytes(ShortArray(320).also { o -> val y = line.removeFirst(); for (i in o.indices) o[i] = (y[i] * share).toInt().toShort() })
            clock += 20
            if (f.hear(b, b.size)) return k / 50f
        }
        return -1f
    }

    @Test fun theOtherPhoneStops() { for (seed in 1L..4L) { val t = run(voice(40, seed), Signer(null, false, { false }) { clock }, Finder()); println("found after $t s"); assertTrue("$seed: $t", t > 0) } }

    /** Our own recording goes on, though our voice comes back from the other end, and though the pattern moves. */
    @Test fun ourOwnGoesOn() { for (late in listOf(5, 40)) { val s = Signer(null, false, { true }) { clock }; assertEquals(-1f, run(voice(100, 7), s, Finder(Mine::began) { clock }, late, 0.5f), 0f) } }

    @Test fun nothingIsAddedToSilence() {
        val s = Signer(null, false, { true }) { clock }
        for (k in 0 until 200) { val y = s.push(ShortArray(320)); assertEquals(320, y.size); assertTrue(y.all { it.toInt() == 0 }); clock += 20 }
    }

    /** What our own recording keeps is the voice itself. */
    @Test fun theRecordingHasTheBareVoice() {
        val x = voice(6, 3); val s = Signer(null, false, { true }) { clock }
        for (k in 0 until x.size / 320) { val b = x.copyOfRange(k * 320, k * 320 + 320); s.push(b); for (i in b.indices) assertTrue("$k $i", abs(s.clean[i] - b[i]) <= abs(b[i].toInt()) * 0.35f + 1); clock += 20 }
    }

    @Test fun aSentenceIsSaidInItsPlace() {
        val s = Signer(null, false, { false }) { clock }
        s.say(ShortArray(800) { 1_000 })
        s.push(ShortArray(640) { 5 }); assertTrue(s.clean.all { it.toInt() == 1_000 })
        s.push(ShortArray(640) { 5 }); assertEquals(160, s.clean.count { it.toInt() == 1_000 }); assertEquals(0, s.clean[200].toInt())
        s.push(ShortArray(640) { 5 }); assertTrue(s.clean.all { abs(it.toInt() - 5) <= 15 })
    }

    /** The signal raises some bands: a shout must not go over the top for it. Real voices at full scale: two samples in ten million. */
    @Test fun aShoutDoesNotCrackle() {
        val x = voice(12, 8, 3f); val s = Signer(null, false, { false }) { clock }; var over = 0
        for (k in 0 until x.size / 320) { val y = s.push(x.copyOfRange(k * 320, k * 320 + 320)); over += y.count { abs(it.toInt()) >= 32_767 }; clock += 20 }
        println("over the top: $over"); assertTrue("$over", over < x.size / 200)
    }

    @Test fun aSoftVoiceIsRaisedAndALoudOneIsNot() {
        fun after(loud: Float): Double { val x = voice(20, 5, loud); val l = Level(); for (k in 0 until x.size / 320) { val b = x.copyOfRange(k * 320, k * 320 + 320); l.even(b); b.copyInto(x, k * 320) }; return rms(x.copyOfRange(10 * rate, 20 * rate)) / rms(voice(20, 5, loud).copyOfRange(10 * rate, 20 * rate)) }
        val loud = after(1.5f); assertTrue("$loud", loud in 0.7..1.05)
        val soft = after(0.1f); println("raised $soft times"); assertTrue("$soft", soft in 2.0..4.05)
    }

    @Test fun pausesAreSeen() {
        val p = Pause(); val r = Random(1)
        fun noise(a: Int) = ShortArray(320) { (r.nextGaussian() * a).toInt().toShort() }
        repeat(50) { p.here(noise(40)) }
        assertTrue(p.here(noise(40))); assertFalse(p.here(noise(900)))
        assertTrue(dead(ShortArray(320))); assertFalse(dead(noise(8)))
    }
}
