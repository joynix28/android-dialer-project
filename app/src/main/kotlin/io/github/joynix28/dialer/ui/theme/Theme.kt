// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Palette
import io.github.joynix28.dialer.core.ThemeMode

/** Colours with a fixed meaning: they must not change with the wallpaper. */
object CallColors {
    val answer = Color(0xFF16A34A)
    val hangUp = Color(0xFFDC2F33)
    val onCall = Color.White
}

val LocalDark = staticCompositionLocalOf { false }

private fun Palette.Scheme.toMaterial(dark: Boolean): ColorScheme {
    fun c(v: Int) = Color(v)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = c(primary), onPrimary = c(onPrimary), primaryContainer = c(primaryContainer), onPrimaryContainer = c(onPrimaryContainer),
        secondary = c(primary), onSecondary = c(onPrimary), secondaryContainer = c(primaryContainer), onSecondaryContainer = c(onPrimaryContainer),
        tertiary = c(primary), onTertiary = c(onPrimary), tertiaryContainer = c(primaryContainer), onTertiaryContainer = c(onPrimaryContainer),
        background = c(background), onBackground = c(onSurface), surface = c(background), onSurface = c(onSurface),
        surfaceVariant = c(surfaceHigh), onSurfaceVariant = c(onSurfaceVariant), surfaceTint = c(primary),
        surfaceContainerLowest = c(surface), surfaceContainerLow = c(surfaceLow), surfaceContainer = c(surface),
        surfaceContainerHigh = c(surfaceHigh), surfaceContainerHighest = c(surfaceHighest), surfaceBright = c(surface), surfaceDim = c(background),
        outline = c(outline), outlineVariant = c(outlineVariant),
        error = c(error), onError = c(onError), errorContainer = c(errorContainer), onErrorContainer = c(onErrorContainer),
    )
}

/** For bright sunlight and tired eyes: secondary text and lines come close to the main ink. */
private fun ColorScheme.stronger(dark: Boolean): ColorScheme {
    val ink = if (dark) Color.White else Color.Black
    return copy(
        onBackground = ink, onSurface = ink, onSurfaceVariant = lerp(onSurfaceVariant, ink, 0.6f),
        primary = lerp(primary, ink, 0.25f), outline = lerp(outline, ink, 0.6f), outlineVariant = lerp(outlineVariant, ink, 0.45f), error = lerp(error, ink, 0.2f),
    )
}

private fun shapes(k: Float) = Shapes(
    extraSmall = RoundedCornerShape(8.dp * k),
    small = RoundedCornerShape(12.dp * k),
    medium = RoundedCornerShape(16.dp * k),
    large = RoundedCornerShape(20.dp * k),
    extraLarge = RoundedCornerShape(28.dp * k),
)

/** Every weight of a typeface the phone carries; Android falls back to its own when it does not. */
@OptIn(ExperimentalTextApi::class)
private fun family(name: String?): FontFamily = if (name == null) FontFamily.Default else FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { Font(DeviceFontFamilyName(name), it) },
)

private fun Typography.with(f: FontFamily) = if (f == FontFamily.Default) this else copy(
    displayLarge = displayLarge.copy(fontFamily = f), displayMedium = displayMedium.copy(fontFamily = f), displaySmall = displaySmall.copy(fontFamily = f),
    headlineLarge = headlineLarge.copy(fontFamily = f), headlineMedium = headlineMedium.copy(fontFamily = f), headlineSmall = headlineSmall.copy(fontFamily = f),
    titleLarge = titleLarge.copy(fontFamily = f), titleMedium = titleMedium.copy(fontFamily = f), titleSmall = titleSmall.copy(fontFamily = f),
    bodyLarge = bodyLarge.copy(fontFamily = f), bodyMedium = bodyMedium.copy(fontFamily = f), bodySmall = bodySmall.copy(fontFamily = f),
    labelLarge = labelLarge.copy(fontFamily = f), labelMedium = labelMedium.copy(fontFamily = f), labelSmall = labelSmall.copy(fontFamily = f),
)

private val type = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.sp),
        bodyLarge = bodyLarge.copy(letterSpacing = 0.sp),
        bodyMedium = bodyMedium.copy(letterSpacing = 0.sp),
    )
}

@Composable
fun isAppDark(): Boolean {
    val mode by Graph.settings.theme.flow.collectAsStateWithLifecycle()
    return when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
}

@Composable
fun JoynixTheme(dark: Boolean = isAppDark(), content: @Composable () -> Unit) {
    val s = Graph.settings
    val dynamic by s.dynamicColor.flow.collectAsStateWithLifecycle()
    val look = rememberLook()
    val accent = look.accent
    val font by s.font.flow.collectAsStateWithLifecycle()
    val black by s.pureBlack.flow.collectAsStateWithLifecycle()
    val zoom by s.textScale.flow.collectAsStateWithLifecycle()
    val asked by s.strongContrast.flow.collectAsStateWithLifecycle()
    val strong = asked || rememberSystemContrast()
    val ctx = LocalContext.current
    val scheme = remember(dark, dynamic, accent, black, strong, ctx) {
        if (dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val d = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            if (dark && black) d.copy(background = Color.Black, surface = Color.Black) else d
        } else {
            (if (dark) Palette.dark(accent, black) else Palette.light(accent)).toMaterial(dark)
        }.let { if (strong) it.stronger(dark) else it }
    }
    val density = LocalDensity.current
    // The in-app zoom multiplies the system font size instead of replacing it.
    val scaled = remember(density, zoom) { Density(density.density, density.fontScale * zoom) }
    val round = remember(look.corners) { shapes(look.corners.scale) }
    val letters = remember(font) { type.with(family(font.family)) }
    // Coloured pictures and lights follow the wallpaper too when the rest does.
    val seen = remember(look, dynamic, scheme) { if (dynamic) look.copy(accent = scheme.primary.toArgb()) else look }
    CompositionLocalProvider(LocalDensity provides scaled, LocalDark provides dark, LocalLook provides seen) {
        // Switches, menus and sheets move on springs, like the rest of the app; without a bounce for those who asked for calm.
        MaterialTheme(colorScheme = scheme, motionScheme = if (look.calm) MotionScheme.standard() else MotionScheme.expressive(), shapes = round, typography = letters, content = content)
    }
}
