// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density as UiDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.AvatarInk
import io.github.joynix28.dialer.core.AvatarShape
import io.github.joynix28.dialer.core.Backdrop
import io.github.joynix28.dialer.core.CardStyle
import io.github.joynix28.dialer.core.Corners
import io.github.joynix28.dialer.core.Density
import io.github.joynix28.dialer.core.IconInk
import io.github.joynix28.dialer.core.RowStyle
import io.github.joynix28.dialer.system.Avatars

/** The user's choices that more than one screen follows. */
@Immutable
data class Look(
    val accent: Int = 0, val density: Density = Density.NORMAL, val corners: Corners = Corners.SOFT, val avatar: AvatarShape = AvatarShape.CIRCLE, val ink: AvatarInk = AvatarInk.PERSON,
    val photos: Boolean = true, val calm: Boolean = false, val cards: CardStyle = CardStyle.FILLED, val icons: IconInk = IconInk.COLOUR, val rows: RowStyle = RowStyle.FULL,
) {
    /** Room above and under a row. */
    val room: Dp get() = density.room.dp
}

val LocalLook = staticCompositionLocalOf { Look() }

@Composable
fun rememberLook(): Look {
    val s = Graph.settings
    val accent by s.accent.flow.collectAsStateWithLifecycle()
    val own by s.accentOwn.flow.collectAsStateWithLifecycle()
    val density by s.density.flow.collectAsStateWithLifecycle()
    val corners by s.corners.flow.collectAsStateWithLifecycle()
    val shape by s.avatarShape.flow.collectAsStateWithLifecycle()
    val ink by s.avatarInk.flow.collectAsStateWithLifecycle()
    val photos by s.listPhotos.flow.collectAsStateWithLifecycle()
    val chosen by s.calm.flow.collectAsStateWithLifecycle()
    val cards by s.cards.flow.collectAsStateWithLifecycle()
    val icons by s.iconInk.flow.collectAsStateWithLifecycle()
    val rows by s.rowStyle.flow.collectAsStateWithLifecycle()
    // "Remove animations", in the accessibility settings of the phone.
    val calm = chosen || !android.animation.ValueAnimator.areAnimatorsEnabled()
    return remember(accent, own, density, corners, shape, ink, photos, calm, cards, icons, rows) { Look(if (own != 0) own else accent.argb.toInt(), density, corners, shape, ink, photos, calm, cards, icons, rows) }
}

/** The outline of a person's picture, the same in the app, in notifications and on the home screen. */
class PersonShape(private val kind: AvatarShape) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: UiDensity): Outline {
        val side = size.minDimension
        // The graphics chip cuts these two by itself. Any other outline is a path it has to be given, for each row of a list that goes by.
        val corner = when (kind) { AvatarShape.CIRCLE -> side / 2; AvatarShape.SQUARE -> side * 0.14f; else -> return path(kind, side) }
        return Outline.Rounded(RoundRect(0f, 0f, side, side, CornerRadius(corner)))
    }
    override fun equals(other: Any?) = other is PersonShape && other.kind == kind
    override fun hashCode() = kind.hashCode()

    private companion object {
        /** A list shows one size of them, a page two or three: each is drawn once. */
        private val drawn = android.util.LruCache<Long, Outline>(24)
        fun path(kind: AvatarShape, side: Float): Outline {
            val key = (kind.ordinal.toLong() shl 32) or side.toRawBits().toLong()
            return drawn.get(key) ?: Outline.Generic(Avatars.outline(kind, side).asComposePath()).also { drawn.put(key, it) }
        }
    }
}

@Composable
fun rememberPersonShape(): Shape { val k = LocalLook.current.avatar; return remember(k) { PersonShape(k) } }

/**
 * Light behind the lists. Drawn once per size, under cards that keep their own plain colour.
 * @param force how strong it is, 1 for the usual. @param second a colour for the lights that are not of the accent, 0 for its neighbours on the wheel.
 */
fun Modifier.homeBackdrop(kind: Backdrop, accent: Int, base: Color, dark: Boolean, shift: () -> Float = { 0f }, force: Float = 1f, second: Int = 0): Modifier = drawWithCache {
    val c = Color(accent)
    val k = (if (dark) 0.34f else 0.24f) * force
    fun near(degrees: Float) = if (second != 0) Color(second) else c.turned(degrees)
    val w = size.width
    val h = size.height
    fun light(colour: Color, x: Float, y: Float, r: Float, a: Float) = Brush.radialGradient(listOf(colour.copy(alpha = a), colour.copy(alpha = a * 0.4f), colour.copy(alpha = 0f)), Offset(w * x, h * y), maxOf(w, h * 0.5f) * r)
    val lights = when (kind) {
        Backdrop.PLAIN -> emptyList()
        Backdrop.GLOW -> listOfNotNull(light(c, 0.12f, -0.02f, 0.95f, k), if (second != 0) light(Color(second), 1f, 0.9f, 0.9f, k * 0.8f) else null)
        Backdrop.AURORA -> listOf(light(c, 0f, 0f, 0.95f, k), light(near(50f), 1f, 0.16f, 0.9f, k * 0.85f), light(c.turned(-45f), 0.4f, 1.02f, 1f, k * 0.8f))
        Backdrop.MESH -> listOf(light(c, 0.08f, 0.22f, 0.8f, k), light(near(120f), 0.95f, 0.02f, 0.8f, k * 0.7f), light(near(-120f), 0.98f, 0.62f, 0.85f, k * 0.7f), light(c.turned(35f), 0.05f, 0.95f, 0.9f, k))
    }
    onDrawBehind { drawRect(base); if (lights.isNotEmpty()) translate(shift()) { lights.forEach { drawRect(it) } } }
}

/** The user's background for the four main screens. */
@Composable
fun Modifier.homeBackdrop(shift: () -> Float = { 0f }): Modifier {
    val s = Graph.settings
    val kind by s.backdrop.flow.collectAsStateWithLifecycle()
    val force by s.backdropForce.flow.collectAsStateWithLifecycle()
    val second by s.backdropSecond.flow.collectAsStateWithLifecycle()
    return homeBackdrop(kind, LocalLook.current.accent, MaterialTheme.colorScheme.background, LocalDark.current, shift, force / 100f, second)
}

/** Larger than its place, cut at its edges. */
fun Modifier.graphicsScale(k: Float): Modifier = graphicsLayer { scaleX = k; scaleY = k }

/** The same colour, further along the wheel. */
fun Color.turned(degrees: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(toArgb(), hsv)
    hsv[0] = (hsv[0] + degrees + 360f) % 360f
    return Color(android.graphics.Color.HSVToColor(hsv))
}
