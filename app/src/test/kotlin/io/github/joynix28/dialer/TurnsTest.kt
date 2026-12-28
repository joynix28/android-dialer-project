// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.assistant.Farewell
import io.github.joynix28.dialer.assistant.Heard
import io.github.joynix28.dialer.assistant.Path
import io.github.joynix28.dialer.assistant.Paths
import io.github.joynix28.dialer.assistant.Pcm
import io.github.joynix28.dialer.assistant.Tones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnsTest {
    @Test fun codesGoAndComeBack() {
        for (r in 0..3) for (d in listOf(true, false)) for (u in listOf(true, false)) Path(r, d, u).let { assertEquals(it, Path.of(it.code)) }
        assertEquals(Path(1, true, true), Path.of(111))
    }

    @Test fun firmestLockFirst() = assertEquals(Path(0, true, true), Paths.next(null, emptyMap()))

    /** The room was heard with both locks on: a lighter one on the same route would let it through too. */
    @Test fun anOpenMicrophoneChangesTheRoute() {
        val next = Paths.next(null, mapOf(Path(0, true, true) to Heard.BOTH))
        assertEquals(1, next!!.route)
    }

    /** Silence with both locks: one of them may be what silences the assistant. */
    @Test fun silenceTriesALighterLock() {
        val a = Path(0, true, true)
        val b = Paths.next(null, mapOf(a to Heard.NOTHING))!!
        assertEquals(0, b.route)
        assertTrue(a.covers(b))
        // Heard, but the microphone too: the other single lock is left on this route.
        assertEquals(Path(0, false, true), Paths.next(null, mapOf(a to Heard.NOTHING, b to Heard.BOTH)))
    }

    @Test fun aRefusedRouteIsLeft() = assertEquals(1, Paths.next(null, mapOf(Path(0, true, true) to null))!!.route)

    @Test fun theRememberedWayComesFirst() = assertEquals(Path.of(101), Paths.next(101, emptyMap()))

    @Test fun itEnds() {
        val said = LinkedHashMap<Path, Heard?>()
        var p = Paths.next(110, said)
        while (p != null) { assertFalse(p in said); said[p] = Heard.BOTH; p = Paths.next(110, said) }
        assertNotNull(Paths.fallback(said))
        assertNull(Paths.fallback(mapOf(Path(0, true, true) to Heard.NOTHING)))
    }

    /** "C'est un test" was answered with "merci, au revoir". */
    @Test fun oneAnswerDoesNotEndACall() {
        val f = Farewell()
        assertFalse(f.mayEnd(1, "Oui bonjour, c'est juste un test.", false))
        assertFalse("nothing new was said", f.mayEnd(1, "Oui bonjour, c'est juste un test.", false))
        assertTrue(f.mayEnd(2, "Non, ça va.", false))
    }

    @Test fun whoeverSaysGoodbyeMayGo() {
        for (t in listOf("Merci, au revoir", "Bonne journée !", "Non c’est tout merci", "ok bye", "Tschüss", "Ciao", "شكرا مع السلامة")) assertTrue(t, Farewell().mayEnd(1, t, false))
        for (t in listOf("Je rappelle demain", "Le journal", "C'est toute une histoire")) assertFalse(t, Farewell().mayEnd(1, t, false))
        assertTrue(Farewell().mayEnd(1, "Je vous appelle pour votre isolation", true))
    }

    @Test fun anEarlyGoodbyeIsCutOff() {
        assertEquals("C'est noté, je transmets.", Farewell.without("C'est noté, je transmets. Merci, au revoir !"))
        assertEquals("C'est noté.", Farewell.without("C'est noté. Merci, au revoir."))
        assertEquals(listOf("C'est bien noté.", "Quand peut-on vous rappeler ?"), Farewell.sentences("C'est bien noté. Quand peut-on vous rappeler ?"))
        assertEquals(listOf("Oui. Je vous écoute."), Farewell.sentences("Oui. Je vous écoute."))
    }

    @Test fun softSounds() {
        val t = Tones.thinking(16_000)
        assertTrue(t.size in 3_000..6_000)
        assertTrue("never loud", t.all { it in -7000..7000 } && Pcm.rms(t) > 800)
        assertTrue("no click", kotlin.math.abs(t.first().toInt()) < 200 && kotlin.math.abs(t.last().toInt()) < 700)
    }
}
