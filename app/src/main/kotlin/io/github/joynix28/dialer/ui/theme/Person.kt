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
import io.github.joynix28.dialer.core.AvatarInk
import io.github.joynix28.dialer.core.CallScene
import io.github.joynix28.dialer.core.Palette
import io.github.joynix28.dialer.system.Avatars
import kotlin.math.pow

/**
 * The colour of a person, the same everywhere: list, tiles, page header, call screen.
 * [deep] always carries white text at 7:1 or better.
 */
@Immutable
data class PersonTone(
    val base: Color, val deep: Color,
    /** The two other lights of the call screen; by default the neighbours of [base] on the colour wheel. */
    val left: Color = base.turned(38f), val low: Color = base.turned(-32f),
) {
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

    fun tone(name: String?, look: Look): PersonTone = when (look.ink) {
        AvatarInk.PERSON -> tone(Avatars.colorOf(name.orEmpty()))
        // Light accents would not carry white initials.
        AvatarInk.ACCENT -> tone(Palette.readable(look.accent, WHITE, BLACK, 4.6).toLong())
        AvatarInk.GREY -> tone(Avatars.UNKNOWN)
    }

    /** What the user chose to see behind every call. */
    fun scene(s: CallScene, name: String?, look: Look): PersonTone {
        fun of(base: Long, deep: Long, left: Long, low: Long) = PersonTone(Color(Palette.readable(base.toInt(), WHITE, BLACK, 4.6)), Color(deep.toInt()), Color(left.toInt()), Color(low.toInt()))
        return when (s) {
            CallScene.PERSON, CallScene.PICTURE -> tone(name, look)
            CallScene.ACCENT -> tone(name, look.copy(ink = AvatarInk.ACCENT))
            CallScene.NIGHT -> of(0xFF262A33, 0xFF08090C, 0xFF1B1E26, 0xFF14161B)
            CallScene.SUNSET -> of(0xFFD1451B, 0xFF3B1030, 0xFFB02A6B, 0xFF6D28A8)
            CallScene.OCEAN -> of(0xFF0B76B8, 0xFF06203F, 0xFF0B8A84, 0xFF2743A6)
            CallScene.FOREST -> of(0xFF2C7A3F, 0xFF0A2417, 0xFF0F766E, 0xFF5B7018)
            CallScene.CANDY -> of(0xFFC2307E, 0xFF3A0F3F, 0xFF7A3FC4, 0xFFD1497A)
            CallScene.EMBER -> of(0xFFB3261E, 0xFF1C0707, 0xFF7A1620, 0xFFC25412)
            CallScene.LAGOON -> of(0xFF0E7F6E, 0xFF04262B, 0xFF1C6FB5, 0xFF3A8F2F)
            CallScene.LAVENDER -> of(0xFF6A54C9, 0xFF1D1640, 0xFF3F6BC9, 0xFFA04FB0)
        }
    }

    /** Suspicious callers all look the same, whatever they claim to be called. */
    val alert: PersonTone = tone(0xFFB91C1C)
}

@Composable
fun rememberTone(name: String?, alert: Boolean = false): PersonTone = LocalLook.current.let { l -> remember(name, alert, l) { if (alert) Persons.alert else Persons.tone(name, l) } }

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
