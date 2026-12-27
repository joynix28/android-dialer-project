// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.theme

import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Frosted glass for floating bars: the page is recorded once per frame and drawn
 * again, blurred, behind the bar. Android 12+ only; elsewhere, or when the user turns
 * it off, the bar is a plain opaque surface with the same contrast.
 */
@Stable
class GlassState(internal val layer: GraphicsLayer, val enabled: Boolean) {
    internal var origin by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberGlassState(enabled: Boolean): GlassState {
    val layer = rememberGraphicsLayer()
    val on = enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    return remember(layer, on) { GlassState(layer, on) }
}

/** Marks what can be seen through the glass. Must not contain the glass itself. */
fun Modifier.glassSource(state: GlassState): Modifier =
    if (!state.enabled) this else this
        .onGloballyPositioned { state.origin = it.positionInRoot() }
        .drawWithContent {
            state.layer.record { this@drawWithContent.drawContent() }
            drawLayer(state.layer)
        }

@Composable
fun Modifier.glass(state: GlassState, shape: Shape, tint: Color, line: Color, radius: Dp = 28.dp): Modifier {
    if (!state.enabled) return this.clip(shape).drawBehind { drawRect(tint) }.border(0.5.dp, line, shape)
    val blur = rememberGraphicsLayer()
    var position by remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { position = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            val r = radius.toPx()
            blur.renderEffect = BlurEffect(r, r, TileMode.Clamp)
            blur.record {
                translate(state.origin.x - position.x, state.origin.y - position.y) { drawLayer(state.layer) }
            }
            drawLayer(blur)
            // Opaque enough for text to stay readable over any content.
            drawRect(tint.copy(alpha = 0.82f))
        }
        .border(0.5.dp, line, shape)
}
