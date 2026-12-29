// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.assistant.Piece
import io.github.joynix28.dialer.assistant.Recogniser
import io.github.joynix28.dialer.assistant.Tongue
import io.github.joynix28.dialer.assistant.Transcript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptTest {
    private fun Transcript.shown() = entries().map { (if (it.assistant) "A:" else "C:") + it.text }

    @Test fun exactWordsReplaceTheGuess() {
        val t = Transcript()
        t.told("Bonjour.", true, 0)
        t.guessed("Yo no ", false, 3_200, true); t.guessed("comprendo", false, 3_600, true)
        assertEquals(listOf("A:Bonjour.", "C:Yo no comprendo"), t.shown())
        val id = t.spoken(3_000, 4_000)
        t.told("Je répète.", true, 4_800)
        t.written(id, "J'ai pas compris.", 1_000)
        assertEquals(listOf("A:Bonjour.", "C:J'ai pas compris.", "A:Je répète."), t.shown())
    }

    @Test fun lateGuessGoesWhereItBelongs() {
        val t = Transcript()
        t.told("Bonjour.", true, 0)
        val id = t.spoken(3_000, 4_000)
        t.told("Très bien.", false, 4_500)
        // The service writes the sentence down after having answered it.
        t.guessed("oui", false, 4_700, false)
        assertEquals(listOf("A:Bonjour.", "C:oui", "A:Très bien."), t.shown())
        t.written(id, "Oui, c'est ça.", 1_000); t.guessed(" oui", false, 4_900, false)
        assertEquals(listOf("A:Bonjour.", "C:Oui, c'est ça.", "A:Très bien."), t.shown())
        t.told(" Autre chose ?", true, 5_000)
        assertEquals("A:Très bien. Autre chose ?", t.shown().last())
    }

    @Test fun answerThatBeganMeanwhileComesAfter() {
        val t = Transcript()
        t.told("Bonjour.", true, 0); t.told("D'accord.", true, 3_900)
        t.written(t.spoken(3_000, 4_000), "C'est Paul.", 1_000)
        assertEquals(listOf("A:Bonjour.", "C:C'est Paul.", "A:D'accord."), t.shown())
    }

    /** A street behind the caller: no silence, only answers cut the sound. */
    @Test fun noiseThatNeverStops() {
        val t = Transcript()
        t.told("Bonjour.", true, 0); t.guessed("Yo no", false, 3_000, true)
        assertTrue(t.told("Pardon ?", true, 6_000)); t.written(t.spoken(500, 6_000), "J'ai pas compris.", 4_000)
        t.guessed("Gracias", false, 9_000, true)
        assertTrue(t.told("Oui ?", true, 12_000)); t.written(t.spoken(6_000, 12_000), "C'est grave ?", 4_000)
        assertEquals(listOf("A:Bonjour.", "C:J'ai pas compris.", "A:Pardon ?", "C:C'est grave ?", "A:Oui ?"), t.shown())
    }

    @Test fun twoSentencesOneTurnThenANewOne() {
        val t = Transcript()
        val a = t.spoken(1_000, 2_000); val b = t.spoken(2_800, 3_500)
        assertEquals(a, b)
        t.told("Oui ?", true, 4_500)
        val c = t.spoken(6_000, 7_000); assertTrue(c != a)
    }

    @Test fun noiseVanishesAndFailuresKeepTheGuess() {
        val t = Transcript()
        t.guessed("Gracias", false, 1_100, true); t.written(t.spoken(1_000, 1_500), "", 500); assertEquals(emptyList<String>(), t.shown())
        val u = Transcript()
        u.guessed("bonjour", false, 1_100, true); u.written(u.spoken(1_000, 1_500), null, 500); assertEquals(listOf("C:bonjour"), u.shown())
        val v = Transcript()
        v.guessed("un message long", false, 1_100, true); v.written(v.spoken(1_000, 4_500), "", 3_500); assertEquals(listOf("C:un message long"), v.shown())
    }

    @Test fun languageOnlyChangesOnALongClearSentence() {
        val t = Tongue("fr")
        assertFalse(t.free(1_200)); t.saw("Spanish", 1_200, -0.2); assertEquals("fr", t.now)
        assertTrue(t.free(7_000)); t.saw("Spanish", 7_000, -0.9); assertEquals("fr", t.now)
        t.saw("Spanish", 7_000, -0.2); assertEquals("es", t.now)
        assertEquals("fr", Tongue.code("French")); assertEquals("fr", Tongue.code("fr-FR")); assertEquals("de", Tongue.code("de")); assertNull(Tongue.code("")); assertNull(Tongue.code("klingonish"))
    }

    @Test fun recogniserDoubts() {
        assertEquals("Bonjour.", Recogniser.clean(listOf(Piece(" Bonjour.", -0.2, 0.05, 1.1), Piece(" Sous-titres réalisés par la communauté", -0.9, 0.8, 1.2), Piece(" oui oui oui oui", -0.3, 0.1, 3.4))))
        assertTrue(Recogniser.possible("J'ai pas compris.", 1_000, "")); assertFalse(Recogniser.possible("Sous-titres réalisés par la communauté d'Amara.org", 400, "")); assertFalse(Recogniser.possible(".", 900, ""))
        assertFalse(Recogniser.possible("Qui est à l'appareil ?", 2_000, "Bonjour. Qui est à l'appareil ?")); assertTrue(Recogniser.possible("Oui.", 600, "Oui ou non ?"))
    }
}
