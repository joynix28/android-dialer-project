// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.core.T9
import io.github.joynix28.dialer.core.TextSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class T9Test {
    @Test fun wordStartsOnly() {
        assertEquals(listOf(0..2), T9.match("Joy Martin", "569")!!.ranges)
        assertEquals(listOf(4..6), T9.match("Joy Martin", "627")!!.ranges)
        assertNull(T9.match("Joy Martin", "278")) // "art" is inside a word
    }

    @Test fun accentsAndSpecialLetters() {
        assertNotNull(T9.match("Élodie", "356"))
        assertNotNull(T9.match("Zoë", "963"))
        assertNotNull(T9.match("Øyvind", "698"))
        assertNotNull(T9.match("Łukasz", "585"))
    }

    @Test fun runsOverWordBreaksAndInitials() {
        assertEquals(listOf(0..1, 3..4), T9.match("Jo Do", "5636")!!.ranges)
        val initials = T9.match("Jean Paul Dupont", "573")!!
        assertEquals(listOf(0..0, 5..5, 10..10), initials.ranges)
        assertTrue(initials.score > T9.match("Ksenia", "573")!!.score)
    }

    @Test fun otherAlphabets() {
        assertNotNull(T9.match("Анна", "2552"))
        assertNotNull(T9.match("Μαρία", "5274"))
        assertNotNull(T9.match("محمد", "8685"))
        assertNotNull(T9.match("דנה", "242"))
    }

    @Test fun junkQueries() {
        assertNull(T9.match("Joy", ""))
        assertNull(T9.match("Joy", "*21"))
        assertNull(T9.match("", "5"))
        assertNull(T9.match("Al", "2555555"))
    }

    @Test fun textSearch() {
        assertTrue(TextSearch.matches("Émile Durand", "durand emi"))
        assertEquals("E", TextSearch.section("Émile"))
        assertEquals("#", TextSearch.section("112 Urgences"))
        assertEquals("#", TextSearch.section(""))
    }
}
