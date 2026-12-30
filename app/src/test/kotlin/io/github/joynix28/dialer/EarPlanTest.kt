// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.ai.CallSummary.Who
import io.github.joynix28.dialer.ai.EarPlan
import io.github.joynix28.dialer.assistant.Piece
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EarPlanTest {
    /** @param parts loudness and seconds. */
    private fun levels(vararg parts: Pair<Float, Double>) = parts.flatMap { (l, s) -> List((s * 1000 / EarPlan.STEP_MS).toInt()) { l } }.toFloatArray()

    @Test fun silenceIsNotSpeech() {
        assertEquals(emptyList<IntRange>(), EarPlan.pieces(FloatArray(0)))
        assertEquals(emptyList<IntRange>(), EarPlan.pieces(levels(0f to 30.0)))
        assertEquals(emptyList<IntRange>(), EarPlan.pieces(levels(20f to 30.0)))
    }

    @Test fun eachSentenceIsAPiece() {
        val p = EarPlan.pieces(levels(5f to 3.0, 2000f to 2.0, 5f to 4.0, 1500f to 3.0, 5f to 2.0))
        assertEquals(2, p.size)
        // With a little room around, and never one over the other.
        assertTrue(p[0].first in 130..150 && p[0].last in 250..262)
        assertTrue(p[1].first in 435..450 && p[1].first > p[0].last)
    }

    @Test fun aBreathDoesNotCut() = assertEquals(1, EarPlan.pieces(levels(5f to 1.0, 2000f to 2.0, 5f to 0.6, 2000f to 2.0, 5f to 1.0)).size)

    @Test fun aClickIsNotAWord() = assertEquals(0, EarPlan.pieces(levels(5f to 2.0, 9000f to 0.04, 5f to 2.0)).size)

    @Test fun whoeverNeverStopsIsCutWhereItIsQuiet() {
        val all = levels(2000f to 25.0, 900f to 0.1, 2000f to 60.0)
        val p = EarPlan.pieces(all)
        assertTrue(p.all { it.count() * EarPlan.STEP_MS <= 28_000 })
        assertEquals(all.size, p.sumOf { it.count() })
        assertTrue(p.first().last * EarPlan.STEP_MS in 24_900..25_200)
        p.zipWithNext { a, b -> assertEquals(a.last + 1, b.first) }
    }

    /** The other voice, heard faintly through the earpiece, is written on its own side already. */
    @Test fun anEchoIsLeftOut() = assertEquals(1, EarPlan.pieces(levels(5f to 2.0, 8000f to 4.0, 5f to 2.0, 300f to 4.0, 5f to 2.0)).size)

    private fun said(at: Long, who: Who, text: String, sure: Double = -0.2, nobody: Double = 0.1) = EarPlan.Said(at, who, Piece(text, sure, nobody, 1.0))

    @Test fun turnsFollowTheCall() {
        val t = EarPlan.turns(listOf(said(5_000, Who.OTHER, "Très bien."), said(0, Who.ME, "Bonjour,"), said(1_500, Who.ME, "ça va ?"), said(9_000, Who.ME, "[Musique]"), said(9_500, Who.OTHER, "Sous-titres", -1.2, 0.9)))
        assertEquals(listOf(Who.ME to "Bonjour, ça va ?", Who.OTHER to "Très bien."), t.map { it.who to it.text })
    }

    @Test fun withoutSidesAPauseIsAParagraph() {
        val t = EarPlan.turns(listOf(said(0, Who.UNKNOWN, "Un."), said(2_000, Who.UNKNOWN, "Deux."), said(9_000, Who.UNKNOWN, "Trois.")))
        assertEquals(listOf("Un. Deux.", "Trois."), t.map { it.text })
    }
}
