// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.desk

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * The music and the signals of the switchboard, worked out note by note: no file, nobody's recording. Two pieces
 * are three centuries old, the others were written for this app. Few notes at a time, in the middle of the scale:
 * that is what a telephone line carries best. Pure code.
 */
internal object Tunes {
    val all = listOf("prelude", "canon", "glow", "morning")

    /** @param at and [long] in seconds. */
    private class Note(val at: Double, val long: Double, val midi: Int, val loud: Double, val soft: Boolean = false)

    /** A loop without a seam: what still rings at the end is heard at the beginning. */
    fun make(id: String, rate: Int): ShortArray {
        val (notes, long) = when (id) { "canon" -> canon(); "glow" -> glow(); "morning" -> morning(); else -> prelude() }
        val n = (long * rate).toInt()
        val x = FloatArray(n)
        for (k in notes) if (k.soft) pad(x, k, rate) else pluck(x, k, rate)
        val r = room(x, rate)
        val top = r.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-6f)
        return Levels.even(ShortArray(n) { (r[it] / top * 20_000).toInt().toShort() }, rate, Levels.MUSIC)
    }

    // --- Pieces

    /** J. S. Bach, first prelude of the Well-Tempered Clavier (1722), up to where it comes home. */
    private fun prelude(): Pair<List<Note>, Double> {
        val bars = listOf(
            listOf(60, 64, 67, 72, 76), listOf(60, 62, 69, 74, 77), listOf(59, 62, 67, 74, 77), listOf(60, 64, 67, 72, 76), listOf(60, 64, 69, 76, 81), listOf(60, 62, 66, 69, 74), listOf(59, 62, 67, 74, 79),
            listOf(59, 60, 64, 67, 72), listOf(57, 60, 64, 67, 72), listOf(50, 57, 62, 66, 72), listOf(55, 59, 62, 67, 71), listOf(55, 58, 64, 67, 73), listOf(53, 57, 62, 69, 74), listOf(53, 56, 62, 65, 71),
            listOf(52, 55, 60, 67, 72), listOf(52, 53, 57, 60, 65), listOf(50, 53, 57, 60, 65), listOf(43, 50, 55, 59, 65), listOf(48, 52, 55, 60, 64),
        )
        val s = 0.215
        val order = intArrayOf(0, 1, 2, 3, 4, 2, 3, 4)
        val l = ArrayList<Note>()
        bars.forEachIndexed { b, c -> repeat(2) { h -> order.forEachIndexed { i, k -> l += Note((b * 16 + h * 8 + i) * s, if (i == 0) s * 8 else if (i == 1) s * 7 else s * 1.6, c[k], if (i == 0) 0.9 else if (i == 1) 0.72 else if (k == 4) 0.7 else 0.58) } } }
        return l to bars.size * 16 * s
    }

    /** J. Pachelbel, Canon in D (about 1690): the ground bass, and four of the voices that come in over it. */
    private fun canon(): Pair<List<Note>, Double> {
        val ground = listOf(listOf(50, 57, 62, 66), listOf(45, 52, 57, 61), listOf(47, 54, 59, 62), listOf(42, 49, 54, 57), listOf(43, 50, 55, 59), listOf(50, 57, 62, 66), listOf(43, 50, 55, 59), listOf(45, 52, 57, 61))
        val first = listOf(78, 76, 74, 73, 71, 69, 71, 73)
        val second = listOf(74, 73, 71, 69, 67, 66, 67, 64)
        val third = listOf(74, 78, 81, 79, 78, 74, 78, 76, 74, 71, 74, 81, 79, 83, 81, 79)
        val fourth = listOf(78, 74, 76, 85, 86, 90, 93, 81, 83, 79, 81, 78, 74, 86, 86, 85)
        val s = 1.9
        val l = ArrayList<Note>()
        repeat(4) { t ->
            for (c in 0 until 8) {
                val at = (t * 8 + c) * s
                ground[c].forEachIndexed { i, m -> l += Note(at + i * s / 4, if (i == 0) s else s / 2, m, if (i == 0) 0.62 else 0.4) }
                when (t) {
                    0 -> l += Note(at, s, first[c], 0.8)
                    1 -> { l += Note(at, s, first[c], 0.72); l += Note(at, s, second[c], 0.6) }
                    2 -> for (i in 0..1) l += Note(at + i * s / 2, s / 2, third[c * 2 + i], 0.76)
                    else -> for (i in 0..1) l += Note(at + i * s / 2, s / 2, fourth[c * 2 + i], 0.66)
                }
            }
        }
        return l to 32 * s
    }

    /** Written for this app: slow chords, and a few bells far apart. */
    private fun glow(): Pair<List<Note>, Double> {
        val chords = listOf(listOf(48, 60, 64, 67, 71), listOf(45, 60, 64, 67, 71), listOf(41, 57, 60, 64, 67), listOf(43, 57, 59, 62, 67), listOf(40, 59, 62, 64, 67), listOf(45, 57, 60, 64, 67), listOf(38, 57, 60, 62, 65), listOf(43, 55, 60, 62, 65))
        // Beat within the bar, and the bell.
        val bells = listOf(
            listOf(0.0 to 76, 1.5 to 79, 3.0 to 74), listOf(0.5 to 72, 2.0 to 76), listOf(0.0 to 69, 1.5 to 72, 3.0 to 76), listOf(1.0 to 74, 2.5 to 71), listOf(0.0 to 71, 1.5 to 74, 3.0 to 79), listOf(0.5 to 76, 2.0 to 72), listOf(0.0 to 69, 1.5 to 74, 3.0 to 77), listOf(1.0 to 74, 3.0 to 79),
            listOf(0.0 to 84, 1.5 to 79, 3.0 to 76), listOf(0.5 to 76, 2.0 to 72, 3.0 to 71), listOf(0.0 to 72, 2.0 to 76), listOf(0.5 to 74, 1.5 to 79, 3.0 to 83), listOf(0.0 to 79, 2.0 to 74), listOf(0.5 to 76, 1.5 to 81, 3.0 to 79), listOf(0.0 to 77, 1.5 to 74, 3.0 to 69), listOf(1.0 to 71, 2.5 to 74),
        )
        val beat = 0.84
        val l = ArrayList<Note>()
        for (b in 0 until 16) {
            val at = b * 4 * beat
            chords[b % 8].forEachIndexed { i, m -> l += Note(at, 4 * beat, m, if (i == 0) 0.5 else 0.34, true) }
            bells[b].forEach { (x, m) -> l += Note(at + x * beat, 2 * beat, m, 0.8) }
        }
        return l to 16 * 4 * beat
    }

    /** Written for this app too: brighter, with a step in it. */
    private fun morning(): Pair<List<Note>, Double> {
        val chords = listOf(listOf(48, 55, 60, 64, 67), listOf(47, 55, 59, 62, 67), listOf(45, 57, 60, 64, 69), listOf(41, 57, 60, 65, 69), listOf(48, 55, 60, 64, 67), listOf(52, 55, 59, 64, 67), listOf(41, 57, 60, 65, 69), listOf(43, 55, 59, 62, 67))
        val step = listOf(1, 3, 2, 4, 3, 2, 4, 3)
        val tune = listOf(
            listOf(0 to 76, 3 to 79, 6 to 84), listOf(0 to 83, 3 to 79, 6 to 74), listOf(0 to 76, 3 to 72, 5 to 74, 6 to 76), listOf(0 to 77, 4 to 76, 6 to 72), listOf(0 to 79, 3 to 76, 6 to 72), listOf(0 to 71, 3 to 74, 6 to 79), listOf(0 to 81, 3 to 77, 5 to 76, 6 to 72), listOf(0 to 74, 4 to 79),
            listOf(0 to 84, 3 to 79, 6 to 76), listOf(0 to 74, 3 to 79, 6 to 83), listOf(0 to 81, 3 to 76, 6 to 72), listOf(0 to 72, 2 to 77, 4 to 81, 6 to 79), listOf(0 to 76, 3 to 79, 6 to 84), listOf(0 to 83, 3 to 79, 6 to 76), listOf(0 to 77, 3 to 72, 6 to 69), listOf(0 to 71, 3 to 74, 6 to 71),
        )
        val e = 0.3
        val l = ArrayList<Note>()
        for (b in 0 until 24) {
            val at = b * 8 * e
            val c = chords[b % 8]
            l += Note(at, e * 3, c[0], 0.66); l += Note(at + 4 * e, e * 3, c[0], 0.5)
            step.forEachIndexed { i, k -> l += Note(at + i * e, e * 1.2, c[k], if (i % 2 == 0) 0.4 else 0.32) }
            // The accompaniment stays alone for a while: somebody waiting needs a rest too.
            if (b in 0 until 16) tune[b].forEach { (i, m) -> l += Note(at + i * e, e * 2.5, m, 0.72) }
        }
        return l to 24 * 8 * e
    }

    // --- Instruments

    private fun hz(midi: Int) = 440.0 * 2.0.pow((midi - 69) / 12.0)

    /** A string or a small bell: it speaks at once and dies away. */
    private fun pluck(x: FloatArray, k: Note, rate: Int) {
        val f = hz(k.midi)
        val parts = doubleArrayOf(1.0, 0.42, 0.2, 0.1, 0.05, 0.03)
        val at = (k.at * rate).toInt()
        val held = (k.long * rate).toInt()
        val attack = rate * 5 / 1000
        for (p in parts.indices) {
            val w = f * (p + 1) * (1 + 0.0003 * (p + 1) * (p + 1))
            if (w > rate * 0.44) break
            // Low notes ring longer, and the shine goes first.
            val slow = exp(-1.0 / (rate * 0.85 * (262 / f).pow(0.45) / (1 + 0.75 * p)))
            val quick = exp(-1.0 / (rate * 0.11))
            val c = 2 * cos(2 * PI * w / rate)
            var a = 0.0
            var b = -sin(2 * PI * w / rate)
            var g = k.loud * parts[p]
            var i = 0
            while (g > 0.0006 && i < x.size) {
                val y = c * a - b; b = a; a = y
                val rise = if (i < attack) i.toDouble() / attack else 1.0
                x[(at + i) % x.size] += (y * g * rise).toFloat()
                g *= if (i < held) slow else quick
                i++
            }
        }
    }

    /** Something bowed or blown: it comes and goes slowly. */
    private fun pad(x: FloatArray, k: Note, rate: Int) {
        val f = hz(k.midi)
        val parts = doubleArrayOf(1.0, 0.3, 0.12, 0.05)
        val at = (k.at * rate).toInt()
        val rise = rate * 0.7
        val fall = rate * 0.9
        val n = (k.long * rate + fall).toInt()
        for (p in parts.indices) {
            val w = f * (p + 1)
            if (w > rate * 0.44) break
            val c = 2 * cos(2 * PI * w / rate)
            var a = 0.0
            var b = -sin(2 * PI * w / rate)
            for (i in 0 until n) {
                val y = c * a - b; b = a; a = y
                val g = min(1.0, min(i / rise, (n - i) / fall))
                x[(at + i) % x.size] += (y * g * g * (3 - 2 * g) * k.loud * parts[p] * 0.5).toFloat()
            }
        }
    }

    /** A little room around the notes. Gone through twice, so that the loop begins with the echo of its end. */
    private fun room(x: FloatArray, rate: Int): FloatArray {
        val combs = doubleArrayOf(0.0297, 0.0371, 0.0411, 0.0437).map { FloatArray((it * rate).toInt()) }
        val passes = doubleArrayOf(0.005, 0.0017).map { FloatArray((it * rate).toInt()) }
        val damp = FloatArray(combs.size)
        val out = FloatArray(x.size)
        repeat(2) { turn ->
            for (i in x.indices) {
                val t = turn * x.size + i
                var wet = 0f
                for (c in combs.indices) {
                    val b = combs[c]; val j = t % b.size
                    val y = b[j]
                    damp[c] = y * 0.7f + damp[c] * 0.3f
                    b[j] = x[i] + damp[c] * 0.76f
                    wet += y
                }
                wet *= 0.25f
                for (b in passes) { val j = t % b.size; val y = b[j]; val v = wet + y * 0.6f; b[j] = v; wet = y - v * 0.6f }
                if (turn == 1) out[i] = x[i] + wet * 0.24f
            }
        }
        return out
    }

    // --- Signals

    /** After it, one speaks. */
    fun beep(rate: Int): ShortArray = Levels.fade(ShortArray(rate * 45 / 100) { (sin(2 * PI * 1_000 * it / rate) * 7_500).toInt().toShort() }, rate, 12)

    /** What somebody hears while a telephone rings far away: every country has its own. One turn of it. */
    fun ringing(iso: String, rate: Int): ShortArray {
        // Notes, then sound and silence in turn, in milliseconds.
        val (notes, times) = when (iso.uppercase()) {
            "FR", "GP", "MQ", "GF", "RE", "YT", "BL", "MF" -> listOf(440.0) to listOf(1_500, 3_500)
            "US", "CA" -> listOf(440.0, 480.0) to listOf(2_000, 4_000)
            "GB", "IE", "AU", "NZ" -> listOf(400.0, 450.0) to listOf(400, 200, 400, 2_000)
            "ES" -> listOf(425.0) to listOf(1_500, 3_000)
            "PT", "SE" -> listOf(425.0) to listOf(1_000, 5_000)
            else -> listOf(425.0) to listOf(1_000, 4_000)
        }
        val o = ShortArray(rate / 1000 * times.sum())
        var at = 0
        times.forEachIndexed { i, ms ->
            val n = rate / 1000 * ms
            if (i % 2 == 0) for (k in 0 until n) o[at + k] = (notes.sumOf { sin(2 * PI * it * k / rate) } / notes.size * 3_600 * min(1.0, min(k, n - 1 - k) / (rate * 0.012))).toInt().toShort()
            at += n
        }
        return o
    }
}
