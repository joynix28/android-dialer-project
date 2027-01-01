// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** An app that is lent the link holds the whole service in its hands: each of its functions has to ask who calls. */
class LinkTest {
    @Test fun everyFunctionOfTheServiceChecksItsCaller() {
        val s = File("../userservice/src/main/kotlin/dev/lyo/callrec/userservice/RecorderService.kt").readText()
        val parts = s.split(Regex("(?=\\n    override fun )")).drop(1)
        assertTrue(parts.size > 30)
        val open = parts.filter { p -> "verifyCaller()" !in p.trim().lines().let { l -> l.take((l.drop(1).indexOfFirst { it == "    }" || it.isBlank() }.takeIf { it >= 0 } ?: l.size) + 2) }.joinToString("\n") }
            .map { Regex("fun (\\w+)").find(it)!!.groupValues[1] }
        // A number of version, and whether the shell was well prepared: nothing of the calls, nothing of the phone.
        assertEquals(listOf("getVersion", "getBypassHealth"), open)
    }
}
