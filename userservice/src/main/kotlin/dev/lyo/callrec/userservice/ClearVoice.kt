// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.userservice

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * A telephone voice, a little louder and a little clearer: rumble taken out, the range that carries
 * consonants raised, quiet talkers brought up, line noise left where it is, and never a crackle.
 * Pure code: one instance per call, fed ten milliseconds at a time.
 */
class ClearVoice(private val rate: Int, db: Float) {
    @Volatile private var base = factor(db)
    /** Changes while it runs, without a click: the gain glides. */
    var db: Float = db
        set(v) { field = v; base = factor(v) }

    private val low = Biquad.highPass(rate, 160.0)
    private val presence = Biquad.peak(rate, 2_600.0, 0.8, 4.0)
    private var gain = base
    private var talk = TARGET
    private var floor = 40f

    fun process(b: ShortArray, n: Int = b.size) {
        var sum = 0.0
        for (i in 0 until n) sum += b[i].toDouble() * b[i]
        val rms = sqrt(sum / n.coerceAtLeast(1)).toFloat()
        // Falls at once, climbs slowly: what stays is the noise of the line.
        floor = if (rms < floor) rms * 0.3f + floor * 0.7f else (floor * 1.004f).coerceAtMost(600f)
        val speech = rms > maxOf(90f, floor * 2.5f)
        if (speech) talk += (rms - talk) * 0.02f
        // Half of the difference only: a whisper stays quieter than a shout.
        val even = sqrt(TARGET / talk.coerceAtLeast(1f)).coerceIn(0.75f, 1.6f)
        val goal = if (speech) base * even else 1f
        // Up in a quarter of a second, down more slowly: no breathing between the words.
        val step = if (goal > gain) 0.12f else 0.015f
        val from = gain
        gain += (goal - gain) * step
        for (i in 0 until n) {
            val g = from + (gain - from) * i / n
            b[i] = limit(presence.next(low.next(b[i].toDouble())) * g)
        }
    }

    private fun limit(v: Double): Short {
        val x = abs(v) / 32_768.0
        val y = if (x <= KNEE) x else KNEE + (TOP - KNEE) * tanh((x - KNEE) / (TOP - KNEE))
        return (if (v < 0) -y * 32_768.0 else y * 32_768.0).toInt().toShort()
    }

    private companion object {
        const val TARGET = 2_600f
        const val KNEE = 0.6
        const val TOP = 0.93
        fun factor(db: Float) = 10f.pow(db / 20f)
    }
}

private class Biquad(private val b0: Double, private val b1: Double, private val b2: Double, private val a1: Double, private val a2: Double) {
    private var x1 = 0.0; private var x2 = 0.0; private var y1 = 0.0; private var y2 = 0.0
    fun next(x: Double): Double { val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2; x2 = x1; x1 = x; y2 = y1; y1 = y; return y }

    companion object {
        fun highPass(rate: Int, f: Double): Biquad {
            val w = 2 * PI * f / rate; val al = sin(w) / (2 * 0.707); val c = cos(w); val a0 = 1 + al
            return Biquad((1 + c) / 2 / a0, -(1 + c) / a0, (1 + c) / 2 / a0, -2 * c / a0, (1 - al) / a0)
        }
        fun peak(rate: Int, f: Double, q: Double, db: Double): Biquad {
            val a = 10.0.pow(db / 40); val w = 2 * PI * f / rate; val al = sin(w) / (2 * q); val c = cos(w); val a0 = 1 + al / a
            return Biquad((1 + al * a) / a0, -2 * c / a0, (1 - al * a) / a0, -2 * c / a0, (1 - al / a) / a0)
        }
    }
}
