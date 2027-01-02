// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.voice

import kotlin.math.abs

/**
 * What our own recording catches of the user's side before anything else is put there: it tells whether the real microphone is on the line.
 *
 * Asked twice. With the line taken and the microphone left alone it has to give something: otherwise its silence would prove nothing. With
 * the driver's own switch turned it has to fall silent. Only then may a voice be put in the place of the real one: before, the other person
 * would hear both. Pure code, fed by the recording, asked by another thread.
 *
 * Many phones clean the voice of a call so well that the line is perfectly silent whenever the user is: there a silence proves nothing
 * either, and it takes a few words.
 */
internal class Witness {
    enum class Says { /** Nothing certain yet. */ NOTHING, /** The microphone is off the line. */ OFF, /** It is still on it. */ ON }
    private class Frame(val at: Long, val top: Int)
    private val line = ArrayDeque<Frame>()
    private val spoken = ArrayDeque<Frame>()
    /** How loud the line was with the microphone on it, at its quietest. */
    private var usual = 0
    /** It was perfectly silent for a moment although the microphone was on it. */
    private var gated = false
    /** It gave the room for half a second while nobody spoke: then, and only then, its silence means something. */
    private var room = false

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

    private fun add(q: ArrayDeque<Frame>, f: Frame) { q.addLast(f); while (q.size > 1_000) q.removeFirst() }

    /** With the microphone on the line: the recording does hear this side, since [t]. */
    @Synchronized fun alive(t: Long): Boolean {
        val l = line.filter { it.at >= t }
        val w = l.takeLast(WINDOW)
        if (w.size < WINDOW || w.count { it.top > NIL } * 2 < w.size) return false
        usual = l.map { it.top }.sorted()[l.size / 4]
        // From the first sound on: a capture that is only beginning is silent too.
        var run = 0; var soft = 0
        for (f in l.dropWhile { it.top <= NIL }) { run = if (f.top <= NIL) run + 1 else 0; soft = if (f.top in NIL + 1..250) soft + 1 else 0; if (run >= 5) gated = true; if (soft >= 25) room = true }
        return true
    }

    /** With the microphone on the line: the user spoke since [t], and the recording did not hear it. */
    @Synchronized fun deaf(t: Long): Boolean {
        val w = words(t)
        return w.size >= WORDS && covers(w, t) && line.none { it.at >= t && it.top > NIL }
    }

    /** With the switch turned at [t], and the time it takes to get here. */
    @Synchronized fun says(t: Long): Says {
        val l = line.filter { it.at >= t }
        if (room && !gated && l.size >= 12 && l.takeLast(12).all { it.top <= NIL }) return Says.OFF
        // Nothing else of ours is there yet: what is heard is the microphone.
        val loud = l.count { it.top > (usual * 4).coerceIn(300, 1_500) }
        if (loud >= WORDS) return Says.ON
        val w = words(t)
        if (loud == 0 && w.size >= WORDS && covers(w, t) && l.maxOf { it.top } * 20 < w.map { it.top }.average()) return Says.OFF
        return Says.NOTHING
    }

    /** For how long the user has spoken since [t], in milliseconds. */
    @Synchronized fun spoke(t: Long): Int = words(t).size * 20

    /** Well above the room: where the line is cleaned, a noise would pass for words that it did not carry. */
    private fun words(t: Long): List<Frame> {
        if (spoken.isEmpty()) return emptyList()
        val least = maxOf(1_000, spoken.map { it.top }.sorted()[spoken.size / 4] * 4)
        return spoken.filter { it.at >= t && it.top > least }
    }
    /** What was captured while they were said has had the time to get here. */
    private fun covers(w: List<Frame>, t: Long) = line.lastOrNull()?.let { it.at >= t && it.at > w[WORDS - 1].at + 300 } == true

    /** For the journal: nothing that was said. */
    @Synchronized fun info(t: Long): String = line.filter { it.at >= t }.let { l -> "${l.size} blocks, loudest ${l.maxOfOrNull { it.top } ?: -1}, usual $usual, ${words(t).size} of words${if (gated) ", silent between words" else if (room) ", the room in between" else ""}" }

    private companion object { /** Twenty milliseconds. */ const val BLOCK = 640; /** Perfect silence, but for the last bit. */ const val NIL = 2; const val WINDOW = 15; /** A fifth of a second of speech. */ const val WORDS = 10 }
}
