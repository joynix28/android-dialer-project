// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.desk

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.log10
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
 * Many networks no longer carry the sound of a key but its name, and then nothing is heard: the phone receives it and
 * only writes it in its own log, each maker in its own words. Pure code.
 */
internal object KeyNames {
    private val about = Regex("dtmf", RegexOption.IGNORE_CASE)
    private val incoming = Regex("receiv|recv|incoming|_rx|rx_|\\brx\\b|unsol", RegexOption.IGNORE_CASE)
    private val outgoing = Regex("send(?!er)|\\btx\\b|_tx|tx_|playDtmf|startDtmf|stopDtmf|localTone", RegexOption.IGNORE_CASE)
    private val named = Regex("(?:digit|dtmf|tone|key|char|code)\\w*\\s*(?:is|=|:|->)?\\s*[\\[('\"]?\\s*([0-9*#])(?![0-9A-Za-z.:/-])", RegexOption.IGNORE_CASE)
    /** The number a key has on the way, RFC 4733: 10 is *, 11 is #. */
    private val event = Regex("event\\w*\\s*(?:is|=|:)?\\s*(1[01]|[0-9])(?![0-9A-Za-z.:/-])", RegexOption.IGNORE_CASE)

    fun find(line: String): Char? {
        if (!about.containsMatchIn(line) || !incoming.containsMatchIn(line) || outgoing.containsMatchIn(line)) return null
        named.findAll(line).lastOrNull()?.let { return it.groupValues[1][0] }
        return event.find(line)?.groupValues?.get(1)?.let { when (it) { "10" -> '*'; "11" -> '#'; else -> it[0] } }
    }

    /** For the logs of the app: how it is written, without what was pressed or by whom. */
    fun shape(line: String): String = line.replace(Regex("[0-9]"), "9").take(170)
}

/**
 * Hears the keys pressed by the person on the line. While a key lasts, its two notes hold most of the sound, each at
 * its exact height, and no voice does that: this tells them apart, never their loudness. The proof is weighed every
 * ten milliseconds. On a clean line forty milliseconds are enough, in the noise of a street it takes longer.
 *
 * Tried on more than nine hours of voices and noises: no # and no * where there was none. Pure code.
 */
internal class KeyEar(private val rate: Int) {
    private val hop = rate / 100
    private val size = hop * 16 / 5
    private val notes = Keys.low + Keys.high
    private val cosines = Array(notes.size) { n -> DoubleArray(size) { i -> cos(2 * PI * notes[n] * i / rate) } }
    private val sines = Array(notes.size) { n -> DoubleArray(size) { i -> sin(2 * PI * notes[n] * i / rate) } }
    private val past = DoubleArray(size)
    private val re = DoubleArray(notes.size)
    private val im = DoubleArray(notes.size)
    private val power = DoubleArray(notes.size)
    /** How far each note is from its height, in Hz, by the way its phase moved since the last look. */
    private val drift = DoubleArray(notes.size)

    private var key: Char? = null
    private var points = 0.0
    private var told = false
    private var looks = 0
    private var holes = 0
    private var best = 0.0
    private var loud = 0.0

    /** Pieces of 20 ms since the note began, the present one included. */
    val lasting: Int get() = looks / 2 + 1

    /** Something that sounded like a key is over. [sure]: it was taken for one. */
    class Heard(val key: Char, val ms: Int, val sure: Boolean, val share: Int, val db: Int)
    var over: ((Heard) -> Unit)? = null

    /** @return the key, once for each press, as soon as it is certain. */
    fun add(frame: ShortArray): Char? {
        var found: Char? = null
        var at = 0
        while (at + hop <= frame.size) {
            past.copyInto(past, 0, hop, size)
            for (i in 0 until hop) past[size - hop + i] = frame[at + i].toDouble()
            at += hop
            look()?.let { found = it }
        }
        return found
    }

    private fun look(): Char? {
        var mean = 0.0
        for (v in past) mean += v
        mean /= size
        var all = 0.0
        for (v in past) all += (v - mean) * (v - mean)
        all /= size
        if (all < QUIET * QUIET) return rest()
        for (n in notes.indices) {
            val c = cosines[n]; val s = sines[n]
            var x = 0.0; var y = 0.0
            for (i in 0 until size) { val v = past[i] - mean; x += v * c[i]; y -= v * s[i] }
            // How much it turned beyond what a note of exactly this height does.
            val a = atan2(y * re[n] - x * im[n], x * re[n] + y * im[n]) - 2 * PI * notes[n] * hop / rate
            drift[n] = (a - 2 * PI * Math.round(a / (2 * PI))) * 100 / (2 * PI)
            re[n] = x; im[n] = y
            power[n] = 2 * (x * x + y * y) / (size.toDouble() * size)
        }
        val l = strongest(0); val h = strongest(4)
        // The fourth column, A to D, is on no telephone.
        if (l < 0 || h < 0 || h == notes.lastIndex) return rest()
        val twist = power[h] / power[l]
        if (twist > 30 || twist < 1 / 30.0 || abs(drift[l]) > notes[l] * OFF || abs(drift[h]) > notes[h] * OFF) return rest()
        val share = (power[l] + power[h]) / all
        val k = Keys.at(l, h - 4)
        // A voice comes near one of the figures now and then, never near # or *: a figure has to prove more.
        val plain = k == '#' || k == '*'
        if (share < if (plain) 0.3 else 0.5) return rest()
        if (k != key) { end(); key = k }
        holes = 0
        looks++
        best = maxOf(best, share)
        loud = maxOf(loud, all)
        points += if (share >= 0.6) 3.0 else if (!plain) 2.0 else if (share >= 0.4) 1.5 else 1.0
        if (told || points < if (plain) 6 else 15) return null
        told = true
        return k
    }

    /** Nothing like a key at this moment. A hole in the line is not the end of one. */
    private fun rest(): Char? {
        if (key != null && ++holes >= 4) end()
        return null
    }

    private fun end() {
        key?.let { k -> if (told || points >= 3) over?.invoke(Heard(k, looks * 10 + 20, told, (best * 100).toInt().coerceAtMost(100), (10 * log10(loud / (32_768.0 * 32_768))).toInt())) }
        key = null; points = 0.0; told = false; looks = 0; holes = 0; best = 0.0; loud = 0.0
    }

    /** The note of its group that stands out clearly, -1 when none does. */
    private fun strongest(from: Int): Int {
        var top = from
        for (i in from + 1 until from + 4) if (power[i] > power[top]) top = i
        for (i in from until from + 4) if (i != top && power[top] < power[i] * 4) return -1
        return if (power[top] > 0) top else -1
    }

    private companion object {
        const val QUIET = 40.0
        /** Of the height of a note: what exchanges allow themselves, and a little more. */
        const val OFF = 0.025
    }
}
