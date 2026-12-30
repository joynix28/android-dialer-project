// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.core.Styles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class StylesTest {
    @Test fun comesBackAsItWas() {
        val s = Styles.Style("Été; 100 % = \"moi\" 🌿", mapOf("accent" to "GREEN", "accent_own" to "-123", "backdrop_force" to "70"))
        val r = Styles.read(Styles.write(s))!!
        assertEquals(s.name, r.name)
        assertEquals(s.values, r.values)
    }

    @Test fun foundInAMessage() = assertEquals("Mer", Styles.read("Tiens, mon style :\n" + Styles.write(Styles.Style("Mer", mapOf("accent" to "SKY"))) + "\nà ce soir")!!.name)

    /** A line from a stranger touches the look, and nothing else. */
    @Test fun nothingButTheLook() {
        assertEquals(mapOf("accent" to "RED"), Styles.read("telephone-style:x;accent=RED;spam_enabled=false;record_folder=content%3A%2F%2Fa;call_scene=PICTURE")!!.values)
        assertNull(Styles.read("telephone-style:x;spam_enabled=false"))
        assertNull(Styles.read("telephone-style:"))
        assertNull(Styles.read("bonjour"))
        assertNull(Styles.read("telephone-style:%ZZ;accent=RED"))
    }

    @Test fun everyKeyIsASetting() {
        val f = listOf("src/main/kotlin", "app/src/main/kotlin").map { File("$it/io/github/joynix28/dialer/core/Settings.kt") }.firstOrNull { it.exists() }
        assumeTrue(f != null)
        val known = Regex("""= (?:enum|bool|int|float|text|lines)\("(\w+)"""").findAll(f!!.readText()).map { it.groupValues[1] }.toSet()
        assertTrue((Styles.KEYS - known).toString(), known.containsAll(Styles.KEYS))
    }
}
