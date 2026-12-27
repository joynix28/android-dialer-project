// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import kotlin.math.pow

/**
 * Builds a readable colour scheme from one accent. Plain arithmetic on ARGB ints so
 * that contrast is checked by unit tests rather than by eye.
 */
object Palette {

    data class Scheme(
        val primary: Int, val onPrimary: Int, val primaryContainer: Int, val onPrimaryContainer: Int,
        val background: Int, val surface: Int, val surfaceLow: Int, val surfaceHigh: Int, val surfaceHighest: Int,
        val onSurface: Int, val onSurfaceVariant: Int, val outline: Int, val outlineVariant: Int,
        val error: Int, val onError: Int, val errorContainer: Int, val onErrorContainer: Int,
    )

    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()

    private fun ch(c: Int, shift: Int) = (c shr shift) and 0xFF

    fun mix(a: Int, b: Int, t: Float): Int {
        fun m(s: Int) = (ch(a, s) + (ch(b, s) - ch(a, s)) * t).toInt().coerceIn(0, 255) shl s
        return (0xFF shl 24) or m(16) or m(8) or m(0)
    }

    fun luminance(c: Int): Double {
        fun lin(s: Int): Double {
            val v = ch(c, s) / 255.0
            return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * lin(16) + 0.7152 * lin(8) + 0.0722 * lin(0)
    }

    fun contrast(a: Int, b: Int): Double {
        val x = luminance(a)
        val y = luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    /** Moves [c] towards [target] until it reads on [bg]. */
    fun readable(c: Int, bg: Int, target: Int, ratio: Double = 4.5): Int {
        var t = 0f
        while (t < 1f) {
            val m = mix(c, target, t)
            if (contrast(m, bg) >= ratio) return m
            t += 0.04f
        }
        return target
    }

    fun light(accent: Int): Scheme {
        val bg = 0xFFF2F3F6.toInt()
        // Checked against the darkest background it can sit on, not only against white.
        val primary = readable(accent, bg, BLACK)
        val container = mix(accent, WHITE, 0.84f)
        return Scheme(
            primary = primary, onPrimary = WHITE,
            primaryContainer = container, onPrimaryContainer = readable(primary, container, BLACK, 7.0),
            background = bg, surface = WHITE, surfaceLow = 0xFFF8F9FB.toInt(), surfaceHigh = 0xFFE9EBF0.toInt(), surfaceHighest = 0xFFDFE2E9.toInt(),
            onSurface = 0xFF14161B.toInt(), onSurfaceVariant = 0xFF595E69.toInt(), outline = 0xFF7D828D.toInt(), outlineVariant = 0xFFD9DCE3.toInt(),
            error = 0xFFBE2F2F.toInt(), onError = WHITE, errorContainer = 0xFFFBE1E0.toInt(), onErrorContainer = 0xFF6E1414.toInt(),
        )
    }

    fun dark(accent: Int, pureBlack: Boolean): Scheme {
        val bg = if (pureBlack) BLACK else 0xFF0E1013.toInt()
        val card = if (pureBlack) 0xFF121316.toInt() else 0xFF1A1D22.toInt()
        val highest = 0xFF33373F.toInt()
        val primary = readable(accent, highest, WHITE)
        val container = mix(accent, bg, 0.62f)
        return Scheme(
            primary = primary, onPrimary = readable(mix(accent, BLACK, 0.7f), primary, BLACK, 5.0),
            primaryContainer = container, onPrimaryContainer = readable(primary, container, WHITE, 7.0),
            background = bg, surface = card, surfaceLow = mix(bg, card, 0.6f), surfaceHigh = 0xFF25292F.toInt(), surfaceHighest = highest,
            onSurface = 0xFFECEEF2.toInt(), onSurfaceVariant = 0xFFB3B8C2.toInt(), outline = 0xFF8B909B.toInt(), outlineVariant = 0xFF363A42.toInt(),
            error = 0xFFFF8F87.toInt(), onError = 0xFF4A0808.toInt(), errorContainer = 0xFF5A1B1B.toInt(), onErrorContainer = 0xFFFFDAD7.toInt(),
        )
    }
}
