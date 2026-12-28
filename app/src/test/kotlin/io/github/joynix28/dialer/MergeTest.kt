// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.data.Contact
import io.github.joynix28.dialer.data.Merge
import io.github.joynix28.dialer.data.PhoneItem
import io.github.joynix28.dialer.data.Proposal
import io.github.joynix28.dialer.data.Proposal.Why
import io.github.joynix28.dialer.data.Twins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MergeTest {
    private fun c(id: Long, name: String, vararg n: String, photo: String? = null) = Contact(id, "k$id", name, photo, false, n.map { PhoneItem(it, "Mobile") })
    private fun find(vararg l: Contact, mails: Map<Long, List<String>> = emptyMap(), apart: Set<Pair<Long, Long>> = emptySet()) = Merge.find(l.toList(), mails, apart, "FR")
    private fun Proposal.ids() = people.map { it.id }.toSet()

    @Test fun namesThatMayBeOne() {
        assertTrue(Merge.fits("Jean Dupont", "Jean"))
        assertTrue(Merge.fits("J. Dupont", "Dupont Jean"))
        assertTrue(Merge.fits("Léa Martin", "0639981240"))
        assertFalse(Merge.fits("Jean Dupont", "Marie Dupont"))
        assertFalse(Merge.fits("Maison", "Papa"))
        assertFalse(Merge.fits("J.", "Jean"))
    }

    @Test fun oneLetter() {
        assertTrue(Merge.near("dupond jean", "dupont jean")); assertTrue(Merge.near("jaen", "jean")); assertTrue(Merge.near("dupont", "duponts"))
        assertFalse(Merge.near("taxi 1", "taxi 2")); assertFalse(Merge.near("jean", "jean")); assertFalse(Merge.near("jean paul", "jean luc"))
    }

    @Test fun sameNumberAndNamesThatFitAreSure() {
        val p = find(c(1, "Jean", "06 39 98 11 11"), c(2, "Jean Dupont", "+33639981111")).single()
        assertTrue(p.sure); assertEquals(Why.NUMBER, p.why); assertEquals(2L, Merge.best(p.people).id)
    }

    /** One landline for the family: asked, never done with the others. */
    @Test fun aSharedLandlineIsOnlyAQuestion() {
        val p = find(c(1, "Dupont", "0199004518"), c(2, "Jean Dupont", "0199004518"), c(3, "Marie Dupont", "0199004518")).single()
        assertFalse(p.sure); assertEquals(setOf(1L, 2L, 3L), p.ids())
    }

    @Test fun aSwitchboardIsNobody() = assertEquals(emptyList<Proposal>(), find(*Array(6) { c(it + 1L, "Collègue ${'A' + it}lpha", "0199004500") }))

    @Test fun mails() {
        val m = mapOf(1L to listOf("Lea@Example.org"), 2L to listOf("lea@example.org"))
        assertTrue(find(c(1, "Léa Martin", "0639980001"), c(2, "Léa M", "0639980002"), mails = m).single().sure)
        val p = find(c(1, "Léa Martin", "0639980001"), c(2, "Paul Martin", "0639980002"), mails = m).single()
        assertFalse(p.sure); assertEquals(Why.EMAIL, p.why)
    }

    @Test fun namesakesAndSlipsAreAsked() {
        assertEquals(Why.NAMESAKE, find(c(1, "Jean Dupont", "0639981111"), c(2, "Jean Dupont", "0639982222")).single().why)
        assertEquals(Why.SPELLING, find(c(1, "Jean Dupont", "0639981111"), c(2, "Jean Dupond", "0639982222")).single().why)
        assertEquals(0, find(c(1, "Jean", "0639981111"), c(2, "Jean", "0639982222")).size)
    }

    /** The name brings two together, the number brings the third: one card, not two. */
    @Test fun chains() {
        val p = find(c(1, "Léa Martin", "0639981240"), c(2, "LEA MARTIN"), c(3, "Léa", "+33639981240"), c(4, "Paul", "0639980000")).single()
        assertTrue(p.sure); assertEquals(setOf(1L, 2L, 3L), p.ids())
        assertEquals(1L, Merge.best(p.people).id)
    }

    /** The picture was put on the Google entry, the SIM entry has none: shown on both, but not on somebody else. */
    @Test fun picturesAreLent() {
        val l = Merge.lend(listOf(c(1, "Léa", "0639981240"), c(2, "Léa Martin", "+33639981240", photo = "p"), c(3, "Paul", "0639981240"), c(4, "Zoé", "0639980000")), "FR")
        assertEquals(listOf("p", "p", null, null), l.map { it.photoUri })
    }

    @Test fun toldApartForGood() {
        val a = c(1, "Jean Dupont", "0639981111"); val b = c(2, "Jean Dupont", "0639981111")
        assertEquals(1, find(a, b).size)
        assertEquals(0, find(a, b, apart = setOf(1L to 2L)).size)
        assertEquals(2, Twins.once(listOf(a, b), "FR", setOf(1L to 2L)).size)
    }

    @Test fun aBigAddressBookIsQuick() {
        val l = (0 until 5000L).map { c(it + 1, "Prénom${it % 700} Nom${it * 7 % 5000}", "06%08d".format(it * 7919 % 100_000_000)) }
        val t = System.nanoTime(); Merge.find(l, emptyMap(), emptySet(), "FR")
        assertTrue((System.nanoTime() - t) / 1_000_000 < 4000)
    }
}
