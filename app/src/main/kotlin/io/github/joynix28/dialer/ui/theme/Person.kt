// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import io.github.joynix28.dialer.core.Palette
import io.github.joynix28.dialer.system.Avatars
import kotlin.math.pow

/**
 * The colour of a person, the same everywhere: list, tiles, page header, call screen.
 * [deep] always carries white text at 7:1 or better.
 */
@Immutable
data class PersonTone(val base: Color, val deep: Color) {
    /** Slightly lighter at the top, like something lit from above. */
    val fill: Brush get() = Brush.verticalGradient(listOf(lerp(base, Color.White, 0.16f), base))
}

object Persons {
    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()

    private fun tone(argb: Long): PersonTone {
        val c = argb.toInt()
        return PersonTone(Color(c), Color(Palette.readable(Palette.mix(c, BLACK, 0.24f), WHITE, BLACK, 7.2)))
    }

    fun tone(name: String?): PersonTone = tone(Avatars.color(name.orEmpty()))

    /** Suspicious callers all look the same, whatever they claim to be called. */
    val alert: PersonTone = tone(0xFFB91C1C)
}

@Composable
fun rememberTone(name: String?, alert: Boolean = false): PersonTone = remember(name, alert) { if (alert) Persons.alert else Persons.tone(name) }

/**
 * Sound rings around whatever this modifier is on. [phase] goes from 0 to 1 and loops without
 * a visible jump: each ring then takes the exact place and strength of the next one.
 */
fun Modifier.rings(count: Int, step: Dp, strength: Float = 0.16f, color: Color = Color.White, phase: () -> Float = { 0.6f }): Modifier = drawBehind {
    val inner = minOf(size.width, size.height) / 2
    val p = phase()
    for (i in count downTo 0) {
        val x = i + p
        val alpha = strength * (1f - x / (count + 1f)).coerceAtLeast(0f).pow(1.5f)
        if (alpha > 0.003f) drawCircle(color, inner + step.toPx() * x, center, alpha)
    }
}
