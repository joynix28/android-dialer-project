// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.core.Journal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** The journal is copied into bug reports: nothing personal may survive in it. */
class JournalTest {
    @Test fun keysAreRemoved() {
        val google = "AIza" + "SyA1b2C3d4E5f6G7h8I9j0"
        val fresh = "AQ." + "Ab8RN6Lk_xY-12345678"
        val groq = "gsk_" + "1234567890abcdefXYZ"
        for (k in listOf(google, fresh, groq)) assertFalse(k in Journal.clean("401 key $k refused"))
        assertEquals("401 key (key) refused", Journal.clean("401 key $google refused"))
    }

    @Test fun numbersAndMailsAreRemoved() {
        assertEquals("call from (number) ended", Journal.clean("call from +33 6 12 34 56 78 ended"))
        assertEquals("(number)", Journal.clean("0612345678"))
        assertEquals("sent to (mail)", Journal.clean("sent to elodie.b@example.org"))
    }

    @Test fun measuresStay() {
        for (s in listOf("way=0 mode=2>5 in@16000=18 out@16000=18 quiet=true in=500/1200 out=300/8000 lost=0", "POST generativelanguage.googleapis.com …gemini-3.8-flash:generateContent 200, 5230 ms, sent 812 KB")) assertEquals(s, Journal.clean(s))
    }
}
