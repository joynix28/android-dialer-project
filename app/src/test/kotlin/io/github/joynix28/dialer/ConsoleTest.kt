// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.core.Console
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsoleTest {
    @Test fun `numbers, mails and keys never stay`() {
        assertEquals("call from (number)", Console.clean("call from +33612345678"))
        assertEquals("call from (number)", Console.clean("call from 06 12 34 56 78"))
        assertEquals("(number) (mail)", Console.clean("tel:0612345678 a.b@mail.com"))
        assertEquals("k (key)", Console.clean("k gsk_abcdefghijk"))
    }

    @Test fun `versions, times and processes stay`() {
        val l = "12-29 13:44:17.123 version 13.6.0.r1086.2650830c, uid 2000, pid 26105, 30000 ms, API 36"
        assertEquals(l, Console.clean(l))
    }

    @Test fun `only what concerns the link is kept`() {
        val app = "io.github.joynix28.phone"
        assertTrue(Console.keep("W/ShizukuServiceStarter( 1234): \tat android.app.LoadedApk.makeApplicationInner(LoadedApk.java:1519)", app))
        assertTrue(Console.keep("I/ActivityManager( 1000): Process $app (pid 5) has died: fg TOP", app))
        assertTrue(Console.keep("D/GreezeManager( 1000): freeze uid 10216 $app", app))
        assertFalse(Console.keep("I/ActivityManager( 1000): Process com.other (pid 5) has died", app))
        assertFalse(Console.keep("I/Telecom ( 2380): $app call to 0612345678 denied", app))
        assertFalse(Console.keep("D/ImeTracker: $app onCancelled exception", app))
    }

    @Test fun `it keeps the last lines`() {
        Console.clear()
        repeat(1_600) { Console.add("app", "line $it") }
        assertEquals(1_500, Console.all().size); assertTrue(Console.all().last().endsWith("app: line 1599"))
        Console.add("app", "a\n\nb"); assertTrue(Console.all().last().endsWith("app: b"))
        Console.clear()
    }
}
