// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.core.FrenchNumbers
import io.github.joynix28.dialer.core.FrenchNumbers.Cost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrenchNumbersTest {
    @Test fun ordinaryNumbersHaveNoPrice() { listOf("0612345678", "0145678901", "0987654321", "").forEach { assertNull(it, FrenchNumbers.price(it)) } }

    @Test fun freeAndOrdinary080() {
        assertEquals(Cost.FREE, FrenchNumbers.price("0800123456")?.cost)
        assertEquals(Cost.FREE, FrenchNumbers.price("0805123456")?.cost)
        assertEquals(Cost.NORMAL, FrenchNumbers.price("0806123456")?.cost)
        assertEquals(Cost.NORMAL, FrenchNumbers.price("0809123456")?.cost)
    }

    @Test fun onlyDearNumbersNeedAQuestion() {
        assertTrue(FrenchNumbers.price("0899123456")!!.expensive)
        assertTrue(FrenchNumbers.price("118218")!!.expensive)
        assertFalse(FrenchNumbers.price("0825123456")!!.expensive)
        // A bank or an insurance company: often free, nobody should be frightened.
        assertFalse(FrenchNumbers.price("3639")!!.expensive)
    }

    @Test fun emergencyNumbersAreFree() {
        for (n in listOf("15", "17", "18", "112", "114", "115", "119", "3114", "3919", "116117")) { assertEquals(n, Cost.FREE, FrenchNumbers.price(n)?.cost); assertTrue(n, FrenchNumbers.service(n) != null) }
        assertNull(FrenchNumbers.service("0612345678"))
    }
}
