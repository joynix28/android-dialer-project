// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.data.VCard
import io.github.joynix28.dialer.data.VCards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VCardsTest {
    private fun one(text: String) = VCards.parse(text.toByteArray()).single()

    @Test fun version3FromGoogle() {
        val c = one("BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Inès Marchand\r\nN:Marchand;Inès;;;\r\nTEL;TYPE=CELL:+33 6 12 34 56 78\r\nTEL;TYPE=WORK:01 45 67 89 01\r\nEMAIL;TYPE=INTERNET;TYPE=HOME:ines@example.org\r\nORG:Atelier Nord;Bois\r\nNOTE:Ligne 1\\nLigne 2\\, suite\r\nBDAY:19900512\r\nEND:VCARD\r\n")
        assertEquals("Inès Marchand", c.name)
        assertEquals("Inès", c.given)
        assertEquals(listOf("+33 6 12 34 56 78" to VCard.Kind.MOBILE, "01 45 67 89 01" to VCard.Kind.WORK), c.phones)
        assertEquals("Atelier Nord", c.company)
        assertEquals("Ligne 1\nLigne 2, suite", c.note)
        assertEquals("1990-05-12", c.birthday)
    }

    @Test fun version2QuotedPrintable() {
        val c = one("BEGIN:VCARD\nVERSION:2.1\nN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:=C3=89lodie;;;;\nFN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:=C3=89lodie =\nBernard\nTEL;CELL:0612345678\nEND:VCARD\n")
        assertEquals("Élodie Bernard", c.name)
        assertEquals("0612345678", c.phones.single().first)
    }

    @Test fun appleGroupsAndFoldedPhoto() {
        val data = java.util.Base64.getEncoder().encodeToString(ByteArray(300) { it.toByte() })
        val c = one("BEGIN:VCARD\r\nVERSION:3.0\r\nN:;;;;\r\nFN:Garage\r\nitem1.TEL;type=pref:0145678901\r\nitem1.X-ABLabel:principal\r\nPHOTO;ENCODING=b;TYPE=JPEG:${data.take(60)}\r\n ${data.drop(60)}\r\nEND:VCARD\r\n")
        assertEquals("0145678901", c.phones.single().first)
        assertEquals(300, c.photo?.size)
    }

    @Test fun version4AndSeveralCards() {
        val l = VCards.parse("BEGIN:VCARD\nVERSION:4.0\nFN:A\nTEL;VALUE=uri;TYPE=home:tel:+33145678901\nEND:VCARD\nBEGIN:VCARD\nVERSION:4.0\nORG:Mairie\nTEL:0100000000\nEND:VCARD\n".toByteArray())
        assertEquals(2, l.size)
        assertEquals("+33145678901" to VCard.Kind.HOME, l[0].phones.single())
        assertEquals("Mairie", l[1].name)
    }

    @Test fun rubbishIsNotFatal() {
        assertTrue(VCards.parse("hello\nBEGIN:VCARD\nTEL".toByteArray()).isEmpty())
        assertNotNull(VCards.parse(ByteArray(0)))
    }

    @Test fun whatIsWrittenIsReadBack() {
        val photo = ByteArray(5_000) { (it * 7).toByte() }
        val v = VCard(
            "Élodie Bérénice 🎻, l'aînée; fille", "Élodie", "Bérénice", listOf("+33 6 12 34 56 78" to VCard.Kind.MOBILE, "0145678901" to VCard.Kind.WORK, "0298765432" to VCard.Kind.HOME),
            listOf("elodie@example.org" to VCard.Kind.WORK), "Atelier; Nord", "Première ligne, longue de plus de soixante-quinze octets pour être coupée 🎻🎻🎻\nDeuxième \\ ligne", "12 rue des Lilas\n29200 Brest", "1990-05-12", photo,
        )
        val text = VCards.write(v)
        assertEquals(true, text.lines().all { it.toByteArray().size <= 75 })
        val c = one(text)
        assertEquals(v.name, c.name)
        assertEquals(v.given, c.given)
        assertEquals(v.family, c.family)
        assertEquals(v.phones, c.phones)
        assertEquals(v.emails, c.emails)
        assertEquals(v.company, c.company)
        assertEquals(v.note, c.note)
        assertEquals(v.address, c.address)
        assertEquals(v.birthday, c.birthday)
        assertEquals(photo.toList(), c.photo?.toList())
    }

    @Test fun someoneWithOnlyANumber() {
        val c = one(VCards.write(VCard("", null, null, listOf("112" to VCard.Kind.MOBILE), emptyList(), "", "", "", "", null)))
        assertEquals("112", c.phones.single().first)
    }
}
