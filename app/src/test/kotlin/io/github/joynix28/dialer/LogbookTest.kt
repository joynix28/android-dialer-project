// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.core.Logbook
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogbookTest {
    @Test fun `nothing personal is written down`() {
        assertEquals("called (number) twice", Logbook.clean("called 06 12 34 56 78 twice"))
        assertEquals("to (number)", Logbook.clean("to +33612345678"))
        assertEquals("(number) refused", Logbook.clean("tel:0612345678 refused"))
        assertEquals("(mail)", Logbook.clean("lea.martin@example.com"))
        assertFalse("AIza" in Logbook.clean("key AIzaSyA-1234567890abcdefghij"))
        assertFalse("gsk_" in Logbook.clean("key gsk_abcdefghijklmnop"))
        assertFalse("ghp" in Logbook.clean("ghp0123456789ABCDEFGHIJKLMNOPQRSTUV"))
    }

    @Test fun `what a fault is explained with stays`() {
        for (s in listOf("way 110, in@16000=18 out@16000=18 lost=0", "on the line 312 ms after the touch", "Android 17 (API 37)", "version 1.9.2, 10902", "volume 64 %", "1920x1080", "status 0, importance 100, 212 MB")) assertEquals(s, Logbook.clean(s))
    }

    @Test fun `a line says what it is about and whether it went wrong`() {
        Logbook.add("sound", "wanted on SPEAKER")
        Logbook.bad("voice", "no sound", IllegalStateException("closed"))
        val (a, b) = Logbook.all().takeLast(2)
        assertEquals("sound", Logbook.subject(a)); assertFalse(Logbook.wrong(a))
        assertEquals("voice", Logbook.subject(b)); assertTrue(Logbook.wrong(b))
        assertTrue(b.endsWith("no sound: IllegalStateException closed"))
    }

    @Test fun `it is still there the next time, and goes when told`() {
        val dir = Files.createTempDirectory("log").toFile()
        Logbook.open(dir)
        Logbook.add("app", "first day")
        Logbook.save()
        assertTrue("first day" in Logbook.whole())
        assertTrue("app: first day" in dir.resolve("log/now.txt").readText())
        Logbook.clear()
        assertEquals("", Logbook.whole())
        Logbook.on = false
        Logbook.add("app", "nobody wants this")
        Logbook.on = true
        assertFalse(Logbook.all().any { "nobody wants" in it })
    }
}
