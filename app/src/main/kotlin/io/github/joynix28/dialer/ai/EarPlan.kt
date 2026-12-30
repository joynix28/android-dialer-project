// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ai

import io.github.joynix28.dialer.assistant.Piece
import io.github.joynix28.dialer.assistant.Recogniser

/**
 * Where somebody speaks in a recording, and who said what in the end. The engine listens to thirty seconds at a time
 * and makes things up when nobody speaks: it is only given speech, cut where it pauses. Pure code.
 */
internal object EarPlan {
    /** One step is 20 ms. */
    const val STEP_MS = 20
    private const val MOST = 28_000 / STEP_MS
    private const val PAUSE = 1_000 / STEP_MS
    private const val EDGE = 200 / STEP_MS
    private const val WORD = 100 / STEP_MS

    /** @param levels loudness of each step, 0 to 32768. @return pieces of speech in steps, none longer than the engine hears at once. */
    fun pieces(levels: FloatArray): List<IntRange> {
        if (levels.isEmpty()) return emptyList()
        val sorted = levels.sortedArray()
        val noise = sorted[sorted.size / 10]
        val loud = sorted[(sorted.size * 95 / 100).coerceAtMost(sorted.lastIndex)]
        // Above the noise of the line, yet not above somebody who never stops talking; and never the echo of the other side.
        val voice = maxOf(minOf(noise * 2.2f, loud * 0.35f), loud * 0.07f, 80f)
        val out = ArrayList<IntRange>()
        var from = -1; var last = -1; var count = 0
        fun end() {
            // A click is not a word.
            if (from >= 0 && count >= WORD) cut(levels, (from - EDGE).coerceAtLeast(out.lastOrNull()?.let { it.last + 1 } ?: 0)..(last + EDGE).coerceAtMost(levels.lastIndex), out)
            from = -1; count = 0
        }
        for (i in levels.indices) if (levels[i] > voice) {
            if (from >= 0 && i - last > PAUSE) end()
            if (from < 0) from = i
            last = i; count++
        }
        end()
        return out
    }

    /** At the quietest moment of the last third, as often as needed. */
    private fun cut(levels: FloatArray, r: IntRange, out: ArrayList<IntRange>) {
        var a = r.first
        while (r.last - a + 1 > MOST) {
            val at = (a + MOST * 2 / 3 until a + MOST).minBy { levels[it] }
            out += a..at
            a = at + 1
        }
        out += a..r.last
    }

    /** @param at in milliseconds since the beginning of the call. */
    class Said(val at: Long, val who: CallSummary.Who, val piece: Piece)

    /** In the order of the call, what one person says in one go in one paragraph. */
    fun turns(all: List<Said>): List<CallSummary.Turn> {
        val out = ArrayList<CallSummary.Turn>()
        var before = Long.MIN_VALUE / 2
        for (s in all.sortedBy { it.at }) {
            val text = Recogniser.clean(listOf(s.piece))
            if (text.none { it.isLetterOrDigit() } || text.startsWith('[') && text.endsWith(']') || text.startsWith('(') && text.endsWith(')')) continue
            val last = out.lastOrNull()
            // Nobody knows who speaks in a recording of one channel: a new paragraph after a pause, then.
            if (last != null && last.who == s.who && (s.who != CallSummary.Who.UNKNOWN || s.at - before < 4_000)) out[out.lastIndex] = last.copy(text = last.text + " " + text)
            else out += CallSummary.Turn(s.who, text)
            before = s.at
        }
        return out
    }
}
