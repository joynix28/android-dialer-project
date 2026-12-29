// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.ai.Ear
import io.github.joynix28.dialer.ai.Written
import io.github.joynix28.dialer.assistant.Tongue
import io.github.joynix28.dialer.assistant.Transcript
import io.github.joynix28.dialer.core.Languages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguagesTest {
    @Test fun `nothing ticked follows the app and the phone`() {
        assertEquals(listOf("fr", "en"), Languages.known(emptyList(), "", "fr", listOf("fr", "en")))
        assertEquals(listOf("he", "no"), Languages.known(emptyList(), "", "iw", listOf("nb")))
    }

    @Test fun `the first one is the user's choice, then the app's`() {
        assertEquals(listOf("en", "de", "fr"), Languages.known(listOf("de", "en", "fr"), "en", "fr", emptyList()))
        assertEquals(listOf("fr", "de", "en"), Languages.known(listOf("de", "en", "fr"), "", "fr", emptyList()))
        // The app speaks French, the calls do not.
        assertEquals(listOf("de", "en"), Languages.known(listOf("de", "en"), "fr", "fr", listOf("fr")))
    }

    @Test fun `strangers from abroad are greeted in their language, friends in ours`() {
        val l = listOf("fr", "en", "de")
        assertEquals("en", Languages.greet(l, "GB", false))
        assertEquals("fr", Languages.greet(l, "GB", true))
        assertEquals("fr", Languages.greet(l, null, false))
        assertEquals("fr", Languages.greet(l, "CH", false)) // French is spoken there too
        assertEquals("de", Languages.greet(l, "AT", false))
        assertEquals("fr", Languages.greet(l, "JP", false))
        assertEquals("fr", Languages.greet(listOf("fr"), "GB", false))
    }

    @Test fun `every language has a home and a name of two letters`() { Languages.all.forEach { l -> assertEquals(2, l.length); assertEquals(l, Languages.code(l)) }; assertTrue(Languages.all.containsAll(Languages.own)) }

    @Test fun `two clear seconds are enough for an expected language`() {
        val t = Tongue("fr", listOf("fr", "en"), true)
        assertTrue(t.free(2_500)); assertFalse(t.free(1_000))
        t.saw("english", 1_000, -0.1); assertEquals("fr", t.now)
        t.saw("english", 2_500, -0.8); assertEquals("fr", t.now)
        t.saw("english", 2_500, -0.2); assertEquals("en", t.now)
        t.saw("spanish", 9_000, -0.1); assertEquals("en", t.now)
        t.saw("french", 2_500, -0.2); assertEquals("fr", t.now)
    }

    @Test fun `one named language is never left`() {
        val t = Tongue("fr", listOf("fr"), true)
        assertFalse(t.free(20_000)); t.saw("english", 20_000, -0.1); assertEquals("fr", t.now)
    }

    @Test fun `without a list only a long clear sentence changes it, and the way back is short`() {
        val t = Tongue("fr", listOf("fr"))
        assertFalse(t.free(3_000)); t.saw("english", 3_000, -0.1); assertEquals("fr", t.now)
        t.saw("english", 7_000, -0.1); assertEquals("en", t.now)
        assertTrue(t.free(2_500)); t.saw("fr", 2_500, -0.1); assertEquals("fr", t.now)
    }

    @Test fun `an unexpected language is asked again`() {
        val e = Tongue("fr", listOf("fr", "en"), true).ear(3_000, "")
        assertTrue(e.free); assertEquals(listOf("fr", "en"), e.only)
        assertTrue(e.doubts(Written("Yo no comprendo", "spanish", -0.2)))
        assertFalse(e.doubts(Written("I do not understand", "english", -0.2)))
        assertTrue(e.doubts(Written("I do not", "english", -0.9)))
        assertFalse(e.doubts(Written("Je ne comprends pas", "french", -0.9)))
        assertFalse(Ear("fr").doubts(Written("?", "spanish", -2.0)))
    }

    @Test fun `typed and heard sentences keep their order`() {
        val s = Transcript(1_600)
        val a = s.typed("Bonjour.", 1_000)
        val b = s.opened(2_000)
        s.partly(b, "je vous"); val c = s.typed("Un instant.", 2_500)
        s.written(b, "Je vous écoute.", 900)
        assertEquals(listOf(a, b, c), s.entries().map { it.id })
        assertEquals("Je vous écoute.", s.entries()[1].text); assertTrue(s.entries()[1].settled)
        s.partly(b, "late"); assertEquals("Je vous écoute.", s.entries()[1].text)
        // Nothing understood: no empty line.
        val d = s.opened(9_000); s.written(d, "", 0); assertEquals(3, s.entries().size)
    }

    @Test fun `a long monologue is cut into lines`() {
        val s = Transcript(1_600)
        val a = s.spoken(1_000, 3_000); s.written(a, "Un.", 2_000)
        assertEquals(a, s.spoken(3_800, 5_000))
        assertTrue(s.spoken(8_000, 9_000) != a)
        val t = Transcript(); val x = t.spoken(1_000, 3_000); assertEquals(x, t.spoken(30_000, 31_000))
    }
}
