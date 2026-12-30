// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.desk

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** Sounds from anywhere, brought to the same loudness. Pure code. */
internal object Levels {
    /** Of a voice, and of the music, in decibels below the loudest a sample can be. */
    const val VOICE = -20.0
    const val MUSIC = -25.0

    /** Loudness of what is really heard: silences and pauses are left out. Null: there is nothing. */
    fun of(s: ShortArray, rate: Int): Double? {
        val n = rate / 50
        val blocks = (0 until s.size / n).map { b -> var e = 0.0; for (i in b * n until (b + 1) * n) e += s[i].toDouble() * s[i]; e / n }.filter { it > 100.0 }
        if (blocks.isEmpty()) return null
        val floor = blocks.average() / 10
        return db(sqrt(blocks.filter { it >= floor }.average()))
    }

    private fun db(rms: Double) = 20 * log10(max(rms, 1e-3) / 32_768)

    /** @param most gain: a sigh is not blown up to a shout. */
    fun even(s: ShortArray, rate: Int, target: Double, most: Double = 18.0): ShortArray {
        val now = of(s, rate) ?: return s
        val g = 10.0.pow(min(target - now, most) / 20)
        if (abs(g - 1) < 0.05) return s
        return ShortArray(s.size) { soft(s[it] * g) }
    }

    /** Rounds off what would be cut. */
    fun soft(v: Double): Short {
        val a = abs(v)
        if (a <= KNEE) return v.toInt().toShort()
        val x = KNEE + (CEILING - KNEE) * tanh((a - KNEE) / (CEILING - KNEE))
        return (if (v < 0) -x else x).toInt().toShort()
    }

    fun factor(db: Int): Double = 10.0.pow(db / 20.0)

    /** So much louder, or softer below zero. */
    fun louder(s: ShortArray, db: Int): ShortArray = if (db == 0) s else factor(db).let { f -> ShortArray(s.size) { soft(s[it] * f) } }

    /** Without the silence at both ends. @param keep milliseconds of it left on each side. */
    fun trim(s: ShortArray, rate: Int, keep: Int = 60): ShortArray {
        val n = rate / 100
        fun loud(b: Int): Boolean { var e = 0.0; for (i in b * n until min(s.size, (b + 1) * n)) e += s[i].toDouble() * s[i]; return e / n > 60.0 * 60 }
        val blocks = s.size / n
        val a = (0 until blocks).firstOrNull(::loud) ?: return ShortArray(0)
        val z = (blocks - 1 downTo 0).first(::loud)
        val k = keep / 10
        return s.copyOfRange(max(0, a - k) * n, min(s.size, (z + 1 + k) * n))
    }

    /** No click where a sound is cut. */
    fun fade(s: ShortArray, rate: Int, ms: Int = 15): ShortArray {
        val n = min(rate * ms / 1000, s.size / 2)
        val o = s.copyOf()
        for (i in 0 until n) { val g = i.toFloat() / n; o[i] = (o[i] * g).toInt().toShort(); o[o.size - 1 - i] = (o[o.size - 1 - i] * g).toInt().toShort() }
        return o
    }

    private const val KNEE = 24_000.0
    private const val CEILING = 32_000.0
}

/**
 * Brings a file of music down to the rate of a telephone line, piece by piece. What is above the new limit is
 * taken out first: left in, it would come back as a whistle. Pure code.
 */
internal class Resampler(private val from: Int, private val to: Int) {
    private val ratio = from.toDouble() / to
    /** A little under the limit of the lower of the two rates. */
    private val cut = 0.46 * min(1.0, to.toDouble() / from)
    private val half = (WINGS / (2 * cut)).toInt() + 1
    private val table = FloatArray(half * STEPS + 2) { i ->
        val x = i.toDouble() / STEPS
        val w = if (x >= half) 0.0 else 0.42 + 0.5 * cos(PI * x / half) + 0.08 * cos(2 * PI * x / half)
        ((if (x == 0.0) 2 * cut else sin(2 * PI * cut * x) / (PI * x)) * w).toFloat()
    }
    private var held = ShortArray(half)
    /** Place of held[0] in the whole sound. */
    private var base = -half.toLong()
    private var given = 0L

    fun push(s: ShortArray): ShortArray {
        if (from == to) return s
        held += s
        val end = base + held.size
        val room = ShortArray((s.size / ratio).toInt() + 4)
        var k = 0
        while (k < room.size) {
            val x = given * ratio
            val c = x.toLong()
            if (c + half + 1 >= end) break
            var sum = 0f
            for (j in (c - half + 1)..(c + half)) {
                val d = abs(j - x) * STEPS
                val i = d.toInt()
                if (i >= table.size - 1) continue
                sum += held[(j - base).toInt()] * (table[i] + (table[i + 1] - table[i]) * (d - i).toFloat())
            }
            room[k++] = sum.coerceIn(-32_768f, 32_767f).toInt().toShort()
            given++
        }
        val need = (given * ratio).toLong() - half
        val drop = (need - base).toInt().coerceIn(0, held.size)
        if (drop > 0) { held = held.copyOfRange(drop, held.size); base += drop }
        return room.copyOf(k)
    }

    fun end(): ShortArray = if (from == to) ShortArray(0) else push(ShortArray(half + 2))

    private companion object { const val WINGS = 12; const val STEPS = 128 }
}
