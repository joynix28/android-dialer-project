// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.core.PhoneNumbers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumbersTest {
    @Test fun messagesOnlyLeaveForNumbersThatReceiveThem() {
        for (n in listOf("0612345678", "+33712345678", "0033612345678", "+447911123456")) assertTrue(n, PhoneNumbers.mayGetTexts(n, "FR"))
        for (n in listOf("0142001122", "0899112233", "0912345678", "3646", "17", "", null)) assertFalse("$n", PhoneNumbers.mayGetTexts(n, "FR"))
        assertTrue(PhoneNumbers.mayGetTexts("2025550123", "US"))
    }

    @Test fun allFrenchSpellingsShareOneKey() {
        val forms = listOf("06 12 34 56 78", "+33 6 12 34 56 78", "0033612345678", "+33 (0)6 12 34 56 78", "06.12.34.56.78")
        assertEquals(setOf("33612345678"), forms.map { PhoneNumbers.key(it, "FR") }.toSet())
        assertEquals(setOf("0612345678"), forms.map { PhoneNumbers.national(it, "FR") }.toSet())
    }

    @Test fun overseasFrenchNumbersReadAsNational() {
        assertEquals("0262123456", PhoneNumbers.national("+262262123456", "FR"))
        assertEquals("0947512345", PhoneNumbers.national("+590947512345", "GP"))
        assertFalse(PhoneNumbers.isForeign("+262262123456", "FR"))
        assertTrue(PhoneNumbers.same("0262123456", "+262262123456", "FR"))
    }

    @Test fun otherCountries() {
        assertEquals("32470123456", PhoneNumbers.key("0470 12 34 56", "BE"))
        assertEquals("447911123456", PhoneNumbers.key("07911 123456", "GB"))
        assertEquals("12025550123", PhoneNumbers.key("(202) 555-0123", "US"))
        assertEquals("12025550123", PhoneNumbers.key("1 202 555 0123", "US"))
        assertEquals("33612345678", PhoneNumbers.key("011 33 6 12 34 56 78", "US"))
        assertEquals("34612345678", PhoneNumbers.key("612 34 56 78", "ES"))
    }

    @Test fun shortAndServiceNumbersStayAsDialled() {
        assertEquals("17", PhoneNumbers.key("17", "FR"))
        assertEquals("3646", PhoneNumbers.key("36 46", "FR"))
        assertEquals("*#06#", PhoneNumbers.key("*#06#", "FR"))
        assertNull(PhoneNumbers.international("*21*0612345678#", "FR"))
        assertFalse(PhoneNumbers.isForeign("112", "FR"))
    }

    @Test fun foreignDetection() {
        assertTrue(PhoneNumbers.isForeign("+44 7911 123456", "FR"))
        assertTrue(PhoneNumbers.isForeign("00 225 07 01 02 03 04", "FR"))
        assertFalse(PhoneNumbers.isForeign("+33162000000", "FR"))
        assertEquals("00447911123456", PhoneNumbers.national("+44 7911 123456", "FR"))
    }

    @Test fun differentPeopleNeverMatch() {
        assertFalse(PhoneNumbers.same("0612345678", "0612345679", "FR"))
        assertFalse(PhoneNumbers.same("0612345678", "+44612345678901", "FR"))
        assertFalse(PhoneNumbers.same("", "0612345678", "FR"))
        assertFalse(PhoneNumbers.same("15", "0612345615", "FR"))
    }

    @Test fun easternDigitsAreRead() {
        assertEquals("0612345678", PhoneNumbers.dialable("٠٦١٢٣٤٥٦٧٨"))
        assertEquals("+33612", PhoneNumbers.dialable("+33 6-12"))
        assertEquals("0142,123#", PhoneNumbers.dialable("01 42,123#"))
    }

    @Test fun unknownRegionStillGroups() {
        assertEquals("0612345678", PhoneNumbers.key("06 12 34 56 78", ""))
        assertTrue(PhoneNumbers.same("0612345678", "+33612345678", ""))
    }
}
