// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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

private val shapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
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
    val accent by s.accent.flow.collectAsStateWithLifecycle()
    val black by s.pureBlack.flow.collectAsStateWithLifecycle()
    val zoom by s.textScale.flow.collectAsStateWithLifecycle()
    val strong by s.strongContrast.flow.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val scheme = remember(dark, dynamic, accent, black, strong, ctx) {
        if (dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val d = if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
            if (dark && black) d.copy(background = Color.Black, surface = Color.Black) else d
        } else {
            val a = accent.argb.toInt()
            (if (dark) Palette.dark(a, black) else Palette.light(a)).toMaterial(dark)
        }.let { if (strong) it.stronger(dark) else it }
    }
    val density = LocalDensity.current
    // The in-app zoom multiplies the system font size instead of replacing it.
    val scaled = remember(density, zoom) { Density(density.density, density.fontScale * zoom) }
    CompositionLocalProvider(LocalDensity provides scaled, LocalDark provides dark) {
        MaterialTheme(colorScheme = scheme, shapes = shapes, typography = type, content = content)
    }
}
