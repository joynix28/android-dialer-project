// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.joynix28.dialer.R

/** The two ends of a coloured surface: the same hue, lit from the top left. */
fun shine(color: Color): Brush = Brush.linearGradient(listOf(lerp(color, Color.White, 0.16f), color, lerp(color, Color.Black, 0.18f)), Offset.Zero, Offset.Infinite)

/**
 * Top of a function's page. Coloured when the function works, plain when it is off: the answer to
 * "is it on?" is read from across the room.
 */
@Composable
fun FeatureCard(
    @DrawableRes icon: Int, color: Color, title: String, text: String, checked: Boolean, onChange: ((Boolean) -> Unit)?, enabled: Boolean = true, busy: Boolean = false,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    val lit by animateFloatAsState(if (checked) 1f else 0f, tween(320), label = "lit")
    val ink = lerp(c.onSurface, Color.White, lit)
    val brush = shine(color)
    // A few lines between a picture and a switch make a narrow column: they get the whole width instead.
    val under = text.length > 80
    @Composable fun said(modifier: Modifier) = Text(text, style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.88f), modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite })
    Plate(shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.fillMaxWidth().drawBehind { drawRect(brush, alpha = lit) }) {
            Row(
                Modifier.fillMaxWidth().then(if (onChange == null) Modifier else Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = if (under) 14.dp else 20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(lerp(color, Color.White.copy(alpha = 0.22f), lit)), contentAlignment = Alignment.Center) {
                    if (busy) CircularProgressIndicator(Modifier.size(26.dp), color = Color.White, strokeWidth = 2.5.dp) else AppIcon(icon, tint = Color.White, modifier = Modifier.size(30.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = ink)
                    if (!under) said(Modifier.padding(top = 2.dp))
                }
                if (onChange != null) Switch(
                    checked, null, enabled = enabled,
                    colors = SwitchDefaults.colors(checkedTrackColor = Color.White.copy(alpha = 0.95f), checkedThumbColor = color, checkedBorderColor = Color.Transparent),
                )
            }
            if (under) said(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 20.dp))
            if (content != null) Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

/** Two to four short choices side by side: all of them visible, one of them raised. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, value: T, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surfaceContainerHighest).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (v, label) ->
            val on = v == value
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) c.primary else Color.Transparent).selectable(on, role = Role.RadioButton) { onPick(v) }.heightIn(min = 44.dp).padding(horizontal = 6.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) c.onPrimary else c.onSurface, textAlign = TextAlign.Center, maxLines = 2) }
        }
    }
}

/** What few people need, one touch away instead of in everybody's way. */
@Composable
fun Expandable(title: String, text: String? = null, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(220), label = "turn")
    Plate(Modifier.fillMaxWidth()) {
        Column {
            Row(Modifier.fillMaxWidth().clickableRow { open = !open }.heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.bodyLarge)
                    if (text != null) Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                AppIcon(R.drawable.ic_expand_more, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.rotate(turn))
            }
            AnimatedVisibility(open) { Column(Modifier.padding(bottom = 6.dp), content = content) }
        }
    }
}

enum class Check { YES, NO, WAIT, MAYBE }

/** One condition, met or not, with what to do about it. */
@Composable
fun CheckLine(state: Check, title: String, text: String?, action: String? = null, onAction: () -> Unit = {}) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(when (state) { Check.YES -> c.primary; Check.NO -> c.error; else -> c.surfaceContainerHighest }), contentAlignment = Alignment.Center,
        ) {
            when (state) {
                Check.WAIT -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Check.YES -> AppIcon(R.drawable.ic_check, tint = c.onPrimary, modifier = Modifier.size(18.dp))
                Check.NO -> AppIcon(R.drawable.ic_close, tint = c.onError, modifier = Modifier.size(18.dp))
                Check.MAYBE -> Text("?", style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (!text.isNullOrBlank()) Text(text, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
        if (action != null) androidx.compose.material3.FilledTonalButton(onClick = onAction) { Text(action) }
    }
}
