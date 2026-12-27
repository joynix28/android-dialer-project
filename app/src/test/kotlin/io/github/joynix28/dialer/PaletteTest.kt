// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.core.Palette
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG AA for every accent, in light, dark and pure black. */
class PaletteTest {
    private val accents = listOf(0xFF3A66F0, 0xFF1E9E63, 0xFFE2711D, 0xFFD63E7C, 0xFF7A52E0, 0xFF59616E).map { it.toInt() }

    private fun check(name: String, fg: Int, bg: Int, min: Double) {
        val c = Palette.contrast(fg, bg)
        assertTrue("$name ${"%.2f".format(c)} < $min", c >= min)
    }

    @Test fun everySchemeIsReadable() {
        for (a in accents) for (s in listOf(Palette.light(a), Palette.dark(a, false), Palette.dark(a, true))) {
            check("onPrimary", s.onPrimary, s.primary, 4.5)
            check("onPrimaryContainer", s.onPrimaryContainer, s.primaryContainer, 4.5)
            for (bg in listOf(s.background, s.surface, s.surfaceLow, s.surfaceHigh)) {
                check("text", s.onSurface, bg, 7.0)
                check("secondary text", s.onSurfaceVariant, bg, 4.5)
                check("error text", s.error, bg, 4.5)
            }
            check("accent text on card", s.primary, s.surface, 4.5)
            check("accent text on page", s.primary, s.background, 4.5)
            check("outline", s.outline, s.surface, 3.0)
            check("onError", s.onError, s.error, 4.5)
            check("onErrorContainer", s.onErrorContainer, s.errorContainer, 4.5)
        }
    }
}
