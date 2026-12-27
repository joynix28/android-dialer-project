// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.core.KeypadSearch
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.data.Contact
import io.github.joynix28.dialer.data.PhoneItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeypadSearchTest {
    private fun person(id: Long, name: String, vararg numbers: String, starred: Boolean = false) =
        Contact(id, "k$id", name, null, starred, numbers.map { PhoneItem(it, "Mobile") })

    private val people = listOf(
        person(1, "Inès Marchand", "+33 6 39 98 12 40"),
        person(2, "Garage du Port", "01 99 00 45 18"),
        person(3, "Inès Autre", "06 39 98 77 00", starred = true),
        person(4, "Sans numéro"),
    )

    @Test fun findsByNameAndPutsFavouritesFirst() {
        val hits = KeypadSearch.run("4637", people, emptyList(), "FR") // I-N-E-S
        assertEquals(listOf(3L, 1L), hits.map { it.contactId })
        assertEquals(listOf(0..3), hits[0].nameRanges)
    }

    @Test fun findsNationalDigitsInAnInternationalNumber() {
        assertEquals(listOf(1L), KeypadSearch.run("0639981", people, emptyList(), "FR").map { it.contactId })
    }

    @Test fun unknownNumbersComeLastAndOnlyOnce() {
        val hits = KeypadSearch.run("0199", people, listOf("+33199004518", "0199007777"), "FR")
        assertEquals(listOf("01 99 00 45 18", "0199007777"), hits.map { it.number })
        assertNull(hits[1].contactId)
    }

    @Test fun serviceCodesSearchNothing() = assertTrue(KeypadSearch.run("*#06#", people, emptyList(), "FR").isEmpty())

    @Test fun highlightsTypedDigits() {
        assertEquals(4..9, KeypadSearch.digitRange("+33 6 39 98 12 40", "06399"))
        assertEquals(0..4, KeypadSearch.digitRange("01 99 00", "0199"))
        assertNull(KeypadSearch.digitRange("01 99 00", "77"))
    }

    @Test fun groupsWhileTyping() {
        assertEquals("06 39 98 1", PhoneNumbers.typed("0639981", "FR"))
        assertEquals("+33 6 39 98 12 40", PhoneNumbers.typed("+33639981240", "FR"))
        assertEquals("3639", PhoneNumbers.typed("3639", "FR"))
        assertEquals("*#06#", PhoneNumbers.typed("*#06#", "FR"))
        assertEquals("0639981", PhoneNumbers.typed("0639981", "DE"))
    }
}
