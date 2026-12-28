// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import android.media.AudioManager
import android.media.ToneGenerator
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.KeyBuzz
import io.github.joynix28.dialer.core.KeyShape
import io.github.joynix28.dialer.core.KeySound
import io.github.joynix28.dialer.core.KeyWeight
import io.github.joynix28.dialer.core.KeypadScript
import io.github.joynix28.dialer.core.T9
import io.github.joynix28.dialer.telecom.Haptics

/** Short key tones on the DTMF stream, silent when the phone is. */
class KeyTones(ctx: android.content.Context) {
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private var gen: ToneGenerator? = runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 60) }.getOrNull()

    fun play(c: Char) {
        val kind = Graph.settings.keySound.value
        if (kind == KeySound.NONE || audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        if (kind == KeySound.CLICK) { audio.playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD, 0.7f); return }
        val tone = when (c) {
            in '0'..'9' -> ToneGenerator.TONE_DTMF_0 + (c - '0')
            '*' -> ToneGenerator.TONE_DTMF_S
            '#' -> ToneGenerator.TONE_DTMF_P
            else -> return
        }
        runCatching { gen?.startTone(tone, 110) }
    }

    fun release() { gen?.release(); gen = null }
}

@Composable
fun rememberKeyTones(): KeyTones {
    val ctx = LocalContext.current
    val t = remember(ctx) { KeyTones(ctx) }
    DisposableEffect(t) { onDispose { t.release() } }
    return t
}

/** Second alphabet under the Latin one, from the setting or the phone's language. */
private fun secondScript(choice: KeypadScript, lang: String): T9.Script? = when (choice) {
    KeypadScript.LATIN -> null
    KeypadScript.GREEK -> T9.Script.GREEK
    KeypadScript.CYRILLIC -> T9.Script.CYRILLIC
    KeypadScript.HEBREW -> T9.Script.HEBREW
    KeypadScript.ARABIC -> T9.Script.ARABIC
    KeypadScript.AUTO -> when (lang) {
        "el" -> T9.Script.GREEK
        "ru", "uk", "bg", "sr", "mk", "be" -> T9.Script.CYRILLIC
        "he", "iw" -> T9.Script.HEBREW
        "ar", "fa", "ur" -> T9.Script.ARABIC
        else -> null
    }
}

/**
 * Twelve keys. Always laid out left to right, as on every phone in the world, and with a
 * bounded font scale: digits are already far above the largest accessibility size.
 *
 * @param round 0: wide keys side by side. 1: circles as tall as [keyHeight], for the full-screen keypad.
 */
@Composable
fun KeypadGrid(
    keyHeight: Dp,
    script: KeypadScript,
    modifier: Modifier = Modifier,
    keyColor: Color = Color.Transparent,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    round: Float = 0f,
    gap: Dp = 4.dp,
    onKey: (Char) -> Unit,
    onLong: (Char) -> Boolean,
) {
    val s = Graph.settings
    val shape by s.keyShape.flow.collectAsStateWithLifecycle()
    val weight by s.keyWeight.flow.collectAsStateWithLifecycle()
    val letters by s.keyLetters.flow.collectAsStateWithLifecycle()
    val tinted by s.keyTint.flow.collectAsStateWithLifecycle()
    // The call screen brings its own ink: there the keys stay white.
    val own = contentColor == MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val fill = when {
        !own -> keyColor
        shape == KeyShape.NONE && round < 1f -> keyColor.copy(alpha = keyColor.alpha * round)
        tinted -> lerp(keyColor.copy(alpha = 1f), accent, 0.16f).copy(alpha = keyColor.alpha)
        else -> keyColor
    }
    val style = KeyStyle(
        if (shape == KeyShape.SQUARE) RoundedCornerShape(34) else CircleShape,
        when (weight) { KeyWeight.THIN -> FontWeight.Light; KeyWeight.NORMAL -> FontWeight.Normal; KeyWeight.BOLD -> FontWeight.SemiBold }, letters, if (own && tinted) accent else contentColor,
    )
    val circle = if (shape == KeyShape.ROUND || shape == KeyShape.SQUARE && round > 0f) maxOf(round, if (shape == KeyShape.ROUND) 1f else 0f) else round
    val lang = LocalConfiguration.current.locales[0].language
    val extra = remember(script, lang) { secondScript(script, lang) }
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Ltr,
        LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f)),
    ) {
        Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(gap)) {
            for (line in listOf("123", "456", "789", "*0#")) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (c in line) Key(c, extra, keyHeight, fill, style, Modifier.weight(1f).keyWidth(keyHeight, circle), onKey, onLong)
                }
            }
        }
    }
}

/** The width of its cell, or as wide as tall, or anything in between; always centred in the cell. */
private fun Modifier.keyWidth(height: Dp, round: Float): Modifier = layout { m, c ->
    val w = lerp(c.maxWidth, minOf(height.roundToPx(), c.maxWidth), round)
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, p.height) { p.place((c.maxWidth - w) / 2, 0) }
}

private class KeyStyle(val shape: Shape, val weight: FontWeight, val letters: Boolean, val ink: Color)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Key(
    c: Char, extra: T9.Script?, height: Dp, color: Color, style: KeyStyle, modifier: Modifier, onKey: (Char) -> Unit, onLong: (Char) -> Boolean,
) {
    val content = style.ink
    val view = LocalView.current
    val press = rememberPress()
    val rest = color.takeOrElse { content.copy(alpha = 0f) }
    val held = lerp(rest, content.copy(alpha = 1f), 0.2f)
    val latin = if (c in '2'..'9') T9.Script.LATIN.rows[c - '2'] else null
    val second = if (c in '2'..'9') extra?.rows?.get(c - '2') else null
    val voicemail = stringResource(R.string.voicemail)
    val spoken = when (c) {
        '*' -> stringResource(R.string.key_star)
        '#' -> stringResource(R.string.key_pound)
        '1' -> "1, $voicemail"
        '0' -> "0, +"
        else -> if (latin != null) "$c, " + latin.toList().joinToString(" ") else c.toString()
    }
    fun buzz(long: Boolean) {
        val force = Graph.settings.keyBuzz.value
        when {
            force == KeyBuzz.OFF -> Unit
            long -> view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            force == KeyBuzz.LIGHT -> view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            force == KeyBuzz.STRONG -> Haptics.heavy(view.context)
            else -> view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }
    Box(
        modifier
            .height(height)
            // Felt and seen when the finger lands, like a real key.
            .watch(press) { buzz(false) }
            .pushed(press, 0.08f)
            .clip(style.shape)
            .drawBehind { drawRect(lerp(rest, held, press.amount.coerceIn(0f, 1f))) }
            .combinedClickable(
                // Also what shows the key a keyboard or a mouse points at.
                interactionSource = null, indication = ripple(color = content), role = Role.Button,
                onLongClick = { if (onLong(c)) buzz(true) else onKey(c) },
                onClick = { onKey(c) },
            )
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        val compact = height < 52.dp
        val big = height > 66.dp
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                c.toString(), color = content, fontWeight = style.weight, style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum", letterSpacing = 0.sp),
                fontSize = if (compact) 24.sp else if (big) 34.sp else 28.sp, lineHeight = if (compact) 26.sp else if (big) 36.sp else 30.sp,
            )
            if (style.letters && (!compact || latin != null)) {
                val sub = when {
                    latin != null && second != null -> "$latin  $second"
                    latin != null -> latin
                    c == '0' -> "+"
                    else -> ""
                }
                if (c == '1') AppIcon(R.drawable.ic_voicemail, tint = content.copy(alpha = 0.62f), modifier = Modifier.height(12.dp))
                else Text(sub, color = content.copy(alpha = 0.62f), fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, letterSpacing = if (second == null) 1.2.sp else 0.2.sp)
            }
        }
    }
}
