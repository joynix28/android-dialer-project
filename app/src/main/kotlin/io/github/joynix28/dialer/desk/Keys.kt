// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.desk

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The two notes behind each key of a telephone. Pure code. */
internal object Keys {
    val low = doubleArrayOf(697.0, 770.0, 852.0, 941.0)
    val high = doubleArrayOf(1209.0, 1336.0, 1477.0, 1633.0)
    private const val PAD = "123A456B789C*0#D"

    fun at(l: Int, h: Int): Char = PAD[l * 4 + h]

    fun tone(key: Char, rate: Int, ms: Int, level: Double = 0.22): ShortArray {
        val k = PAD.indexOf(key)
        if (k < 0) return ShortArray(0)
        val a = 2 * PI * low[k / 4] / rate
        val b = 2 * PI * high[k % 4] / rate
        val n = rate * ms / 1000
        val fade = rate / 200.0
        return ShortArray(n) { i -> ((sin(a * i) + sin(b * i)) * level * 32_767 * min(1.0, min(i, n - 1 - i) / fade)).toInt().toShort() }
    }
}

/**
 * Hears the keys pressed by the person on the line, in 20 ms frames. The two notes of a key hold nearly all of the
 * sound while they last, which no voice does for as long: that, and not their loudness, tells them apart. Pure code.
 */
internal class KeyEar(private val rate: Int) {
    private var before: ShortArray? = null
    private var last: Char? = null
    private var run = 0
    private var sure = 0
    private var told = false
    private var none = 0

    /** Frames since the note began, the present one included. */
    val lasting: Int get() = run + 1

    /** @return the key, once, as soon as it is certain. */
    fun add(frame: ShortArray): Char? {
        val b = before
        before = frame
        val found = if (b == null) null else look(b + frame)
        if (found == null) {
            // A hole of one frame is a hole in the line, not a second touch.
            if (++none >= 2) { last = null; run = 0; sure = 0; told = false }
            return null
        }
        none = 0
        val (key, share) = found
        if (key != last) { last = key; run = 0; sure = 0; told = false }
        run++
        if (share > 0.8) sure++
        if (told || run < 3 && sure < 2) return null
        told = true
        return key
    }

    private fun look(s: ShortArray): Pair<Char, Double>? {
        var all = 0.0
        for (v in s) all += v.toDouble() * v
        all /= s.size
        if (all < QUIET * QUIET) return null
        val l = strongest(s, Keys.low) ?: return null
        val h = strongest(s, Keys.high) ?: return null
        val twist = h.second / l.second
        if (twist > 10 || twist < 0.06) return null
        val share = (l.second + h.second) / all
        return if (share < 0.6) null else Keys.at(l.first, h.first) to share
    }

    /** One of the four stands out clearly, or none counts. */
    private fun strongest(s: ShortArray, of: DoubleArray): Pair<Int, Double>? {
        var best = -1; var top = 0.0; var second = 0.0
        for (i in of.indices) {
            val p = power(s, of[i])
            if (p > top) { second = top; top = p; best = i } else if (p > second) second = p
        }
        return if (best < 0 || top < second * 5) null else best to top
    }

    /** Goertzel: how much of this one note there is, in the unit of the mean square. */
    private fun power(s: ShortArray, hz: Double): Double {
        val c = 2 * cos(2 * PI * hz / rate)
        var a = 0.0; var b = 0.0
        for (v in s) { val x = v + c * a - b; b = a; a = x }
        return 2 * (a * a + b * b - c * a * b) / (s.size.toDouble() * s.size)
    }

    private companion object { const val QUIET = 120.0 }
}
