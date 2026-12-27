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
import androidx.compose.ui.graphics.Color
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
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.KeypadScript
import io.github.joynix28.dialer.core.T9

/** Short key tones on the DTMF stream, silent when the phone is. */
class KeyTones(ctx: android.content.Context) {
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private var gen: ToneGenerator? = runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 60) }.getOrNull()

    fun play(c: Char) {
        if (!Graph.settings.keypadTones.value || audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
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
                    for (c in line) Key(c, extra, keyHeight, keyColor, contentColor, Modifier.weight(1f).keyWidth(keyHeight, round), onKey, onLong)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Key(
    c: Char, extra: T9.Script?, height: Dp, color: Color, content: Color, modifier: Modifier, onKey: (Char) -> Unit, onLong: (Char) -> Boolean,
) {
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, label = "key")
    val fill by animateColorAsState(if (pressed) lerp(color.takeOrElse { content.copy(alpha = 0f) }, content.copy(alpha = 1f), 0.16f) else color, label = "fill")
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
        if (Graph.settings.keypadHaptics.value) view.performHapticFeedback(if (long) HapticFeedbackConstants.LONG_PRESS else HapticFeedbackConstants.KEYBOARD_TAP)
    }
    Box(
        modifier
            .height(height)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(fill)
            .combinedClickable(
                interactionSource = source, indication = ripple(color = content), role = Role.Button,
                onLongClick = { if (onLong(c)) buzz(true) else { buzz(false); onKey(c) } },
                onClick = { buzz(false); onKey(c) },
            )
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        val compact = height < 52.dp
        val big = height > 66.dp
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                c.toString(), color = content, fontWeight = FontWeight.Normal, style = TextStyle(fontFeatureSettings = "tnum"),
                fontSize = if (compact) 24.sp else if (big) 34.sp else 28.sp, lineHeight = if (compact) 26.sp else if (big) 36.sp else 30.sp,
            )
            if (!compact || latin != null) {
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
