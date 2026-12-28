// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.core.Versions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionsTest {
    @Test fun order() {
        assertTrue(Versions.newer("v1.7.0", "1.6.1")); assertTrue(Versions.newer("1.10.0", "1.9.9")); assertTrue(Versions.newer("1.7.0", "1.7.0-beta2")); assertTrue(Versions.newer("1.7.0-beta10", "1.7.0-beta9"))
        assertFalse(Versions.newer("1.7.0", "1.7.0")); assertFalse(Versions.newer("1.7.0-beta2", "1.7.0")); assertFalse(Versions.newer("joynix-phone-latest", "1.0.0")); assertFalse(Versions.newer("1.6", "1.6.0"))
    }

    @Test fun eachAppFollowsItsOwn() {
        val all = listOf("v1.8.0-beta1", "v1.7.0", "joynix-phone-latest", "v1.7.0-beta2", "v1.6.1")
        assertEquals("v1.7.0", Versions.best(all, "1.6.1", false) { it }); assertEquals("v1.8.0-beta1", Versions.best(all, "1.7.0-beta2", true) { it })
        assertNull(Versions.best(all, "1.7.0", false) { it }); assertNull(Versions.best(all, "1.8.0-beta1", true) { it })
    }

    @Test fun notesInOneLanguage() {
        val page = "Intro\n\n**Français**\n\n- **Icône** : à vous.\n- Voir [la page](https://x.y).\n\n### Quel Android\n\n| a | b |\n\n**English**\n\n- **Icon**: yours.\n"
        assertEquals("• Icône : à vous.\n• Voir la page.", Versions.notes(page, true)); assertEquals("• Icon: yours.", Versions.notes(page, false)); assertEquals("Plain", Versions.notes("Plain", true))
    }
}
