// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.theme

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.core.GlassLevel
import kotlin.math.ceil

/**
 * Liquid glass. What lies behind is recorded once per frame, blurred a little, then seen through a
 * lens whose rim is curved: the picture is squeezed and split into colours near the edge, stays
 * flat in the middle, and light runs along the side that faces it.
 *
 * Android 13 and later draw the lens. Android 12 keeps the blur and a bright edge. Before that, or
 * when the user turns glass off, surfaces are opaque with the same contrast.
 *
 * The optical model (signed distance to a rounded box, bevel, dispersion along the normal, two
 * lobes of light) follows QWEA0/Liquid-Glass-Android (MIT); the shader is written for this app.
 */
@Stable
class GlassState(internal val layer: GraphicsLayer, val level: GlassLevel) {
    val enabled: Boolean get() = level != GlassLevel.OFF
    internal var origin by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberGlassState(level: GlassLevel): GlassState {
    val layer = rememberGraphicsLayer()
    val real = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !rememberPowerSaving() && !strongContrast()) level else GlassLevel.OFF
    return remember(layer, real) { GlassState(layer, real) }
}

/** Whoever asks for contrast wants to read, not to see through. */
@Composable
private fun strongContrast(): Boolean { val asked by io.github.joynix28.dialer.Graph.settings.strongContrast.flow.collectAsStateWithLifecycle(); return asked || rememberSystemContrast() }

/** The contrast chosen for the whole phone, from Android 14 on. */
@Composable
fun rememberSystemContrast(): Boolean {
    val ctx = LocalContext.current
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
    return remember { (ctx.getSystemService(android.app.UiModeManager::class.java)?.contrast ?: 0f) >= 0.5f }
}

/** Battery saver is on. Android drops its own blurs then, and so does the app. */
@Composable
fun rememberPowerSaving(): Boolean {
    val ctx = LocalContext.current
    val pm = remember(ctx) { ctx.getSystemService(PowerManager::class.java) }
    var on by remember { mutableStateOf(pm?.isPowerSaveMode == true) }
    DisposableEffect(ctx) {
        val r = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { on = pm?.isPowerSaveMode == true } }
        ContextCompat.registerReceiver(ctx, r, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { ctx.unregisterReceiver(r) }
    }
    return on
}

/** Marks what can be seen through the glass. Must not contain the glass itself. */
fun Modifier.glassSource(state: GlassState): Modifier =
    if (!state.enabled) this else this
        .onGloballyPositioned { state.origin = it.positionInRoot() }
        .drawWithContent {
            state.layer.record { this@drawWithContent.drawContent() }
            drawLayer(state.layer)
        }

/**
 * @param corner anything larger than half the height gives a capsule.
 * @param tint colour of the glass. Without glass, [solid] is used instead: it must be readable on its own.
 * @param veil opacity of [tint] over the picture; the user's choice by default.
 * @param press 0 at rest, 1 under the finger: the lens swells.
 */
@Composable
fun Modifier.glass(
    state: GlassState, corner: Dp, tint: Color, line: Color, solid: Color = tint, veil: Float = state.level.veil, blur: Dp = state.level.blur.dp, press: () -> Float = { 0f },
): Modifier {
    val shape = RoundedCornerShape(corner)
    if (!state.enabled) return this.clip(shape).drawBehind { drawRect(solid) }.border(0.5.dp, line, shape)
    val layer = rememberGraphicsLayer()
    val dark = LocalDark.current
    var position by remember { mutableStateOf(Offset.Zero) }
    val placed = this.onGloballyPositioned { position = it.positionInRoot() }
    // Some phones ship a graphics stack that refuses the shader: they get the blur alone.
    val lens = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) remember { Lens.create() } else null
    if (lens != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        return placed.drawBehind {
            if (size.minDimension < 1f) return@drawBehind
            layer.renderEffect = lens.effect(size, corner.toPx(), blur.toPx(), tint.copy(alpha = veil), density, dark, press()).asComposeRenderEffect()
            layer.record { translate(state.origin.x - position.x, state.origin.y - position.y) { drawLayer(state.layer) } }
            drawLayer(layer)
        }
    }
    // Light from above: brighter at the top edge, almost gone at the bottom one.
    val edge = remember(line) { Brush.verticalGradient(listOf(line, line.copy(alpha = line.alpha * 0.3f))) }
    return placed.clip(shape).drawBehind {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) layer.renderEffect = RenderEffect.createBlurEffect(blur.toPx() * 1.6f, blur.toPx() * 1.6f, Shader.TileMode.CLAMP).asComposeRenderEffect()
        layer.record { translate(state.origin.x - position.x, state.origin.y - position.y) { drawLayer(state.layer) } }
        drawLayer(layer)
        drawRect(tint.copy(alpha = (veil + 0.2f).coerceAtMost(0.9f)))
    }.border(0.8.dp, edge, shape)
}

/**
 * A drop of glass that moves over this surface. Its place, its shape and its strength are read while
 * drawing: a drop that follows a finger costs no layout and no recomposition.
 *
 * @param box where it is, in the pixels of this surface; it may leave its bounds.
 * @param force 0 a flat mark, 1 a full lens.
 * @param picture what lies under it, drawn in the coordinates of this surface; only while it moves: at rest it is already there.
 * @param words what shows inside it, moving or not.
 */
@Composable
fun Modifier.glassDrop(state: GlassState, tint: Color, rest: Float, moving: Float, box: () -> Rect, force: () -> Float, picture: DrawScope.() -> Unit, words: DrawScope.() -> Unit): Modifier {
    val layer = rememberGraphicsLayer()
    val dark = LocalDark.current
    val path = remember { ComposePath() }
    val lens = if (state.enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) remember { Lens.create() } else null
    return drawBehind {
        val b = box()
        if (b.width < 2f || b.height < 2f) return@drawBehind
        val f = force().coerceIn(0f, 1f)
        if (lens != null && f > 0.01f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            layer.renderEffect = lens.effect(Size(b.width, b.height), b.height / 2, 0f, tint.copy(alpha = rest + (moving - rest) * f), density, dark, f * 0.6f, f, gentle = true).asComposeRenderEffect()
            layer.record(size = IntSize(ceil(b.width).toInt(), ceil(b.height).toInt())) {
                translate(-b.left, -b.top) { scale(1f + 0.07f * f, 1f + 0.07f * f, b.center) { picture(); words() } }
            }
            translate(b.left, b.top) { drawLayer(layer) }
        } else {
            path.rewind()
            path.addRoundRect(RoundRect(b, CornerRadius(b.height / 2)))
            clipPath(path) { drawRect(tint.copy(alpha = rest), b.topLeft, b.size); words() }
        }
    }
}

/** Soft shadow around a floating piece of glass. Nothing is drawn under it: glass would show it. */
fun Modifier.lift(corner: Dp): Modifier = composed {
    val dark = LocalDark.current
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val path = remember { Path() }
    drawBehind {
        val r = minOf(corner.toPx(), size.minDimension / 2)
        path.rewind()
        path.addRoundRect(0f, 0f, size.width, size.height, r, r, Path.Direction.CW)
        paint.setShadowLayer(18.dp.toPx(), 0f, 5.dp.toPx(), if (dark) 0x66000000 else 0x2A101828)
        val c = drawContext.canvas.nativeCanvas
        c.save()
        c.clipOutPath(path)
        // A little smaller than the hole, so that its own edge never shows.
        c.drawRoundRect(1.5f, 1.5f, size.width - 1.5f, size.height - 1.5f, r, r, paint)
        c.restore()
    }
}

/** One shader per surface; its effect is rebuilt only when something it depends on changes. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class Lens private constructor(private val shader: RuntimeShader) {
    private data class Look(val size: Size, val corner: Float, val blur: Float, val tint: Color, val density: Float, val dark: Boolean, val press: Float, val force: Float)

    private var look: Look? = null
    private var effect: RenderEffect? = null

    /**
     * @param force 0 a flat pane that only takes the tint, 1 a full lens.
     * @param gentle bends so little that no word under it is ever folded over itself.
     */
    fun effect(size: Size, corner: Float, blur: Float, tint: Color, density: Float, dark: Boolean, press: Float, force: Float = 1f, gentle: Boolean = false): RenderEffect {
        val now = Look(size, corner, blur, tint, density, dark, press, force)
        effect?.takeIf { now == look }?.let { return it }
        val half = size.minDimension / 2
        // A big panel gets a rim of 26 dp, a small button one that leaves its centre flat.
        val rim = if (gentle) half * 0.42f else minOf(26 * density, half * 0.62f)
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("corner", minOf(corner, half))
        shader.setFloatUniform("rim", rim)
        shader.setFloatUniform("bend", rim * (if (gentle) 0.5f else 1.25f) * force)
        shader.setFloatUniform("split", if (gentle) 0.05f else 0.10f)
        shader.setFloatUniform("tint", tint.red, tint.green, tint.blue, tint.alpha)
        shader.setFloatUniform("light", (if (dark) 0.62f else 0.9f) * (0.25f + 0.75f * force))
        shader.setFloatUniform("shade", (if (dark) 0.05f else 0.16f) * force)
        shader.setFloatUniform("px", density)
        shader.setFloatUniform("press", press)
        val bent = RenderEffect.createRuntimeShaderEffect(shader, "content")
        val e = if (blur < 0.5f) bent else RenderEffect.createChainEffect(bent, RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP))
        look = now
        effect = e
        return e
    }

    companion object {
        fun create(): Lens? = runCatching { Lens(RuntimeShader(LENS)) }.getOrNull()

        private const val LENS = """
            uniform shader content;
            uniform float2 size;
            uniform float corner;
            uniform float rim;     // width of the curved part
            uniform float bend;    // how far the edge looks inwards
            uniform float split;   // extra bend for blue, less for red
            uniform float4 tint;
            uniform float light;
            uniform float shade;
            uniform float px;      // one dp
            uniform float press;

            float box(float2 p) {
                float2 q = abs(p) - size * 0.5 + corner;
                return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - corner;
            }

            half4 main(float2 at) {
                float2 p = at - size * 0.5;
                float d = box(p);
                float cover = clamp(0.5 - d, 0.0, 1.0);
                if (cover <= 0.0) return half4(0.0);

                float2 n = float2(box(p + float2(1.0, 0.0)) - box(p - float2(1.0, 0.0)), box(p + float2(0.0, 1.0)) - box(p - float2(0.0, 1.0)));
                n = n / max(length(n), 0.001);

                // Section of the rim: a quarter circle, upright at the edge and level inside.
                float in1 = clamp(-d / rim, 0.0, 1.0);
                float slope = 1.0 - sqrt(max(1.0 - (1.0 - in1) * (1.0 - in1), 0.0));
                float2 go = -n * slope * bend * (1.0 + 0.7 * press);
                // Under the finger the middle swells too, like a drop.
                go -= p * 0.10 * press * in1;

                float2 lo = float2(1.0);
                float2 hi = size - 1.0;
                float3 c = float3(
                    content.eval(clamp(at + go * (1.0 - split), lo, hi)).r,
                    content.eval(clamp(at + go, lo, hi)).g,
                    content.eval(clamp(at + go * (1.0 + split), lo, hi)).b);

                // Clear and vivid on the curved rim, calmer in the middle where the words are.
                float grey = dot(c, float3(0.2126, 0.7152, 0.0722));
                c = clamp(mix(float3(grey), c, mix(1.5, mix(1.4, 1.1, tint.a), in1)), float3(0.0), float3(1.0));
                // Coloured buttons stay one plain colour: only light glass thins towards its edge.
                float thin = mix(0.45, 0.94, smoothstep(0.62, 0.8, tint.a));
                float veil = mix(tint.a * mix(thin, 1.0, in1), 1.0, smoothstep(0.88, 1.0, tint.a));
                c = mix(c, tint.rgb, veil);

                // Light comes from the top left; the far side catches a weaker reflection.
                float facing = dot(n, normalize(float2(-0.55, -0.83)));
                float hair = clamp(1.0 - abs(d + 0.9 * px) / (0.9 * px), 0.0, 1.0);
                float glow = (1.0 - in1) * (1.0 - in1);
                float lit = light * (1.0 - smoothstep(0.92, 1.0, tint.a));
                c *= 1.0 - shade * clamp(1.0 + d / (1.2 * px), 0.0, 1.0) * (1.0 - smoothstep(0.92, 1.0, tint.a));
                c += lit * (hair * (0.8 * pow(max(facing, 0.0), 1.6) + 0.45 * pow(max(-facing, 0.0), 2.4) + 0.10) + glow * 0.14 * max(facing, 0.0));
                c += float3(0.06 * press);

                return half4(half3(clamp(c, float3(0.0), float3(1.0)) * cover), half(cover));
            }
        """
    }
}
