// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.call

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.CallScene
import io.github.joynix28.dialer.system.Avatars
import io.github.joynix28.dialer.system.CallPicture
import io.github.joynix28.dialer.telecom.UiCall
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.pushed
import io.github.joynix28.dialer.ui.components.rememberPress
import io.github.joynix28.dialer.ui.components.springy
import io.github.joynix28.dialer.ui.components.watch
import io.github.joynix28.dialer.ui.theme.GlassState
import io.github.joynix28.dialer.ui.theme.PersonTone
import io.github.joynix28.dialer.ui.theme.glass
import kotlin.math.pow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The glass every floating part of the call screen is made of. */
val LocalCallGlass = staticCompositionLocalOf<GlassState> { error("CallRoot missing") }

/** Where the rings start: the avatar tells, the backdrop draws, so that the glass bends them. */
@Stable
class RingsAnchor {
    var centre by mutableStateOf(Offset.Unspecified)
    var radius by mutableFloatStateOf(0f)
    /** Where the backdrop itself begins: it fills the window in a call, not in the studio. */
    var origin by mutableStateOf(Offset.Zero)
}

/** The screen is only a picture in the studio: it takes neither the back gesture nor anything of a real call. */
val LocalPicture = staticCompositionLocalOf { false }

fun Modifier.anchor(a: RingsAnchor): Modifier = onGloballyPositioned {
    a.centre = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f)
    a.radius = it.size.width / 2f
}

/** The user's own picture for every call, when they chose one. */
@Composable
fun rememberCallPicture(): ImageBitmap? {
    val ctx = LocalContext.current
    val scene by Graph.settings.callScene.flow.collectAsStateWithLifecycle()
    val version by Graph.settings.callPicture.flow.collectAsStateWithLifecycle()
    val b by produceState<ImageBitmap?>(null, scene, version) { value = if (scene != CallScene.PICTURE || version == 0) null else withContext(Dispatchers.IO) { CallPicture.read(ctx)?.asImageBitmap() } }
    return b
}

/** The person's picture over the whole screen, when it is good enough for that. */
@Composable
fun rememberCallPhoto(call: UiCall): ImageBitmap? {
    val ctx = LocalContext.current
    val id = call.caller?.contactId?.takeIf { !call.conference && Graph.settings.callPhoto.value }
    val b by produceState<ImageBitmap?>(null, id) { value = if (id == null) null else withContext(Dispatchers.IO) { Avatars.display(ctx, id)?.asImageBitmap() } }
    return b
}

/**
 * Photo, or three soft lights in the person's colours. The top stays deep for the name, the bottom
 * for the buttons.
 */
@Composable
fun CallBackdrop(tone: PersonTone, photo: ImageBitmap?, rings: RingsAnchor?, step: Dp, strength: Float, beat: () -> Float, modifier: Modifier = Modifier) {
    val left = tone.left
    val low = tone.low
    // Painted once at an eighth of the size, then stretched: three gradients over the whole screen at
    // each frame would cost more than everything else.
    val lights = remember(tone) { LightsCache() }
    Box(modifier.fillMaxSize().background(tone.deep)) {
        Canvas(Modifier.fillMaxSize().then(if (rings == null) Modifier else Modifier.onGloballyPositioned { rings.origin = it.positionInRoot() })) {
            val sky = lights.get(size, layoutDirection) {
                drawRect(tone.deep)
                val w = size.width
                val h = size.height
                val r = maxOf(w, h * 0.55f)
                fun light(c: Color, x: Float, y: Float, k: Float, a: Float) =
                    drawRect(Brush.radialGradient(listOf(c.copy(alpha = a), c.copy(alpha = a * 0.45f), c.copy(alpha = 0f)), Offset(w * x, h * y), r * k))
                light(tone.base, 0.86f, 0.38f, 0.82f, 0.95f)
                light(left, 0f, 0.56f, 0.7f, 0.6f)
                light(low, 0.72f, 1.02f, 0.8f, 0.6f)
            }
            drawImage(sky, dstSize = IntSize(size.width.toInt() + 1, size.height.toInt() + 1), filterQuality = FilterQuality.Medium)
            if (rings != null && photo == null && rings.radius > 0f && rings.centre != Offset.Unspecified) {
                val p = beat()
                for (i in RINGS downTo 0) {
                    val x = i + p
                    val a = strength * (1f - x / (RINGS + 1f)).coerceAtLeast(0f).pow(1.5f)
                    if (a > 0.003f) drawCircle(Color.White, rings.radius + step.toPx() * x, rings.centre - rings.origin, a)
                }
            }
        }
        Crossfade(photo, animationSpec = tween(360), label = "photo") { p ->
            if (p != null) Box(Modifier.fillMaxSize()) {
                Image(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                // White text keeps its contrast over any picture.
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.62f), 0.26f to Color.Black.copy(alpha = 0.34f), 0.42f to Color.Black.copy(alpha = 0.06f),
                            0.6f to tone.deep.copy(alpha = 0.3f), 0.8f to tone.deep.copy(alpha = 0.78f), 1f to tone.deep.copy(alpha = 0.95f),
                        ),
                    ),
                )
            }
        }
    }
}

private const val RINGS = 4

private class LightsCache {
    private var made: ImageBitmap? = null

    fun get(size: Size, direction: LayoutDirection, paint: DrawScope.() -> Unit): ImageBitmap {
        val w = (size.width / 8).toInt().coerceAtLeast(1)
        val h = (size.height / 8).toInt().coerceAtLeast(1)
        made?.takeIf { it.width == w && it.height == h }?.let { return it }
        return ImageBitmap(w, h).also { b ->
            CanvasDrawScope().draw(Density(1f), direction, androidx.compose.ui.graphics.Canvas(b), Size(w.toFloat(), h.toFloat()), paint)
            made = b
        }
    }
}

/** Clear glass over the backdrop; plain translucent white when glass is off. */
@Composable
fun Modifier.callGlass(corner: Dp, tint: Color = Color.White, veil: Float = 0.13f, press: () -> Float = { 0f }): Modifier =
    glass(LocalCallGlass.current, corner, tint, Color.White.copy(alpha = 0.34f), solid = tint.copy(alpha = if (tint == Color.White && veil < 0.8f) 0.17f else 0.92f), veil = veil, press = press)

/** Small round button with its name under it. The lens swells under the finger, like a drop. @param letter in place of the icon */
@Composable
fun RoundGlass(icon: Int, label: String, modifier: Modifier = Modifier, tint: Color = Color.White, veil: Float = 0.13f, size: Dp = 60.dp, on: Boolean? = null, letter: String? = null, onClick: () -> Unit) {
    val p = rememberPress()
    // The name belongs to the button: it can be touched, and is read with it.
    Column(
        modifier.widthIn(min = 72.dp, max = 104.dp).watch(p).then(if (on == null) Modifier.clickable(null, indication = null, role = Role.Button, onClick = onClick) else Modifier.toggleable(on, null, null, role = Role.Switch) { onClick() })
            .padding(vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(size).pushed(p, -0.1f).callGlass(size / 2, tint, veil) { p.amount.coerceIn(0f, 1f) }, contentAlignment = Alignment.Center) {
            if (letter != null) Text(letter, style = MaterialTheme.typography.headlineMedium, color = Color.White)
            else AppIcon(icon, null, Modifier.size(size * 0.45f), if (on == true) Color(0xFF14161B) else Color.White)
        }
        Text(
            label, style = MaterialTheme.typography.labelMedium, color = Color.White, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 7.dp),
        )
    }
}

@Composable
fun GlassChip(icon: Int?, text: String, modifier: Modifier = Modifier, on: Boolean = false, onClick: () -> Unit) = Row(
    modifier.springy(-0.05f).callGlass(24.dp, veil = if (on) 0.92f else 0.13f).clip(CircleShape).clickableRow(onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 16.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
) {
    val ink = if (on) Color(0xFF14161B) else Color.White
    if (icon != null) AppIcon(icon, tint = ink, modifier = Modifier.size(20.dp))
    Text(text, color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
