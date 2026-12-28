// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.data.Contact
import io.github.joynix28.dialer.data.Origin
import io.github.joynix28.dialer.data.PhoneItem
import io.github.joynix28.dialer.data.Twins
import org.junit.Assert.assertEquals
import org.junit.Test

class OriginsTest {
    private fun of(type: String?, name: String? = null) = Origin.of(type, name).kind
    private fun c(id: Long, name: String, vararg n: String, photo: String? = null, star: Boolean = false) =
        Contact(id, "k$id", name, photo, star, n.map { PhoneItem(it, "Mobile") }, origins = setOf(if (id % 2 == 0L) Origin.Kind.GOOGLE else Origin.Kind.PHONE))

    @Test fun kinds() {
        assertEquals(Origin(Origin.Kind.GOOGLE, "a@gmail.com"), Origin.of("com.google", "a@gmail.com"))
        assertEquals(Origin.Kind.PHONE, of(null))
        assertEquals(Origin.Kind.PHONE, of("vnd.sec.contact.phone", "vnd.sec.contact.phone"))
        for (t in listOf("vnd.sec.contact.sim", "com.android.sim", "com.android.contacts.sim", "USIM Account", "com.anddroid.contacts.sim")) assertEquals(t, Origin.Kind.SIM, of(t))
        assertEquals(Origin.Kind.PHONE, of("com.simple.phonebook"))
        assertEquals(Origin.Kind.MAKER, of("com.xiaomi", "1234567"))
        assertEquals(Origin.Kind.PHONE, of("com.xiaomi.unactivated"))
        assertEquals(Origin(Origin.Kind.APP, "WhatsApp Business"), Origin.of("com.whatsapp.w4b", "x"))
        assertEquals(Origin.Kind.SIM, Origin.of("odd", "SIM1", setOf("odd")).kind)
        assertEquals("SIM1", Origin.of("odd", "SIM1", setOf("odd")).name)
    }

    @Test fun onePersonOnce() {
        val all = listOf(c(1, "Léa Martin", "06 39 98 12 40"), c(2, "LEA MARTIN", "+33639981240", "01 99 00 45 18", photo = "p", star = true), c(3, "Paul", "0639980000"))
        val once = Twins.once(all, "FR")
        assertEquals(2, once.size)
        val lea = once.first { it.id != 3L }
        assertEquals(setOf(1L, 2L), lea.ids.toSet())
        assertEquals("p", lea.photoUri)
        assertEquals(2, lea.phones.size)
        assertEquals(setOf(Origin.Kind.GOOGLE, Origin.Kind.PHONE), lea.origins)
        assertEquals(true, lea.starred)
    }

    /** Two real people with one name: their numbers tell. */
    @Test fun namesakesStayTwo() {
        assertEquals(2, Twins.once(listOf(c(1, "Jean Dupont", "0639981111"), c(2, "Jean Dupont", "0639982222")), "FR").size)
        assertEquals(3, Twins.once(listOf(c(1, "Jean Dupont", "0639981111"), c(2, "Jean Dupont", "0639982222"), c(3, "Jean Dupont")), "FR").size)
        assertEquals(1, Twins.once(listOf(c(1, "Jean Dupont", "0639981111"), c(3, "Dupont Jean")), "FR").size)
    }

    @Test fun differentNamesAreNeverJoined() = assertEquals(2, Twins.once(listOf(c(1, "Maison", "0199004518"), c(2, "Papa", "0199004518")), "FR").size)
}
