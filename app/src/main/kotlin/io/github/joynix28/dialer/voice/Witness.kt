// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.voice

import kotlin.math.abs

/**
 * What our own recording catches of the user's side before anything else is put there: it tells whether the real microphone is on the line.
 *
 * Asked twice. With the line taken and the microphone left alone it has to give something: otherwise its silence would prove nothing. With
 * the driver's own switch turned it has to fall silent. Only then may a voice be put in the place of the real one: before, the other person
 * would hear both. Pure code, fed by the recording, asked by another thread.
 */
internal class Witness {
    enum class Says { /** Nothing certain yet. */ NOTHING, /** The microphone is off the line. */ OFF, /** It is still on it. */ ON }
    private class Frame(val at: Long, val top: Int)
    private val line = ArrayDeque<Frame>()
    private val spoken = ArrayDeque<Frame>()
    /** How loud the line was with the microphone on it, at its quietest. */
    private var usual = 0

    /** As it comes: 16-bit, little endian, one channel. @param now when it came, in milliseconds. */
    @Synchronized fun hear(x: ByteArray, n: Int, now: Long) {
        var i = 0
        while (i + 1 < n) {
            val end = minOf(i + BLOCK, n - 1)
            var top = 0
            while (i < end) { top = maxOf(top, abs((x[i + 1].toInt() shl 8) or (x[i].toInt() and 0xFF))); i += 2 }
            add(line, Frame(now, top))
        }
    }

    /** What the user says, as another ear hears it. */
    @Synchronized fun speaks(x: ShortArray, now: Long) { var top = 0; for (s in x) top = maxOf(top, abs(s.toInt())); add(spoken, Frame(now, top)) }

    private fun add(q: ArrayDeque<Frame>, f: Frame) { q.addLast(f); while (q.size > 500) q.removeFirst() }

    /** The recording does hear this side, since [t]. */
    @Synchronized fun alive(t: Long): Boolean {
        val l = line.filter { it.at >= t }
        if (l.size < 15 || l.count { it.top > NIL } * 2 < l.size) return false
        usual = l.map { it.top }.sorted()[l.size / 4]
        return true
    }

    /** With the switch turned at [t], and the time it takes to get here. */
    @Synchronized fun says(t: Long): Says {
        val l = line.filter { it.at >= t }
        if (l.size >= 12 && l.takeLast(12).all { it.top <= NIL }) return Says.OFF
        val loud = l.count { it.top > maxOf(300, usual * 4) }
        if (loud >= 10) return Says.ON
        // Some phones put a breath of their own in place of a microphone that is off: then it takes a few words.
        val words = spoken.filter { it.at >= t }.filter { it.top > 1_000 }
        if (words.size >= 10 && l.isNotEmpty() && l.last().at > words[9].at + 300) return if (loud == 0 && l.maxOf { it.top } * 20 < words.map { it.top }.average()) Says.OFF else Says.NOTHING
        return Says.NOTHING
    }

    /** For the journal: nothing that was said. */
    @Synchronized fun info(t: Long): String = line.filter { it.at >= t }.let { l -> "${l.size} blocks, loudest ${l.maxOfOrNull { it.top } ?: -1}, usual $usual" }

    private companion object { /** Twenty milliseconds. */ const val BLOCK = 640; /** Perfect silence, but for the last bit. */ const val NIL = 2 }
}
