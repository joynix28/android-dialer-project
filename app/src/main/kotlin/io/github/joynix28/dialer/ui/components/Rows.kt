// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.CardStyle
import io.github.joynix28.dialer.core.IconInk
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.Setting
import io.github.joynix28.dialer.ui.theme.LocalLook

fun Modifier.clickableRow(
    enabled: Boolean = true, onClickLabel: String? = null, onLongClick: (() -> Unit)? = null, onLongClickLabel: String? = null, onClick: () -> Unit,
): Modifier =
    if (onLongClick == null) clickable(enabled = enabled, onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
    else rightClick(enabled, onLongClick).combinedClickable(
        enabled = enabled, onClickLabel = onClickLabel, role = Role.Button, onLongClickLabel = onLongClickLabel, onLongClick = onLongClick, onClick = onClick,
    )

/** What a long press does under a finger, the other button does under a mouse. */
private fun Modifier.rightClick(enabled: Boolean, action: () -> Unit): Modifier = if (!enabled) this else pointerInput(action) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) { e.changes.forEach { it.consume() }; action() }
        }
    }
}

/** Lets nothing through to what stands under it. */
fun Modifier.noTouch(): Modifier = pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { if (it.pressed && !it.previousPressed) it.consume() } } }

/** What rows lie on, in the style the user chose. */
@Composable
fun plateColor(): Color = if (LocalLook.current.cards == CardStyle.FILLED) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent

@Composable
fun Plate(modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.large, /** Over something else than the background: never see-through. */ solid: Boolean = false, content: @Composable () -> Unit) = Surface(
    modifier, shape, if (solid) MaterialTheme.colorScheme.surfaceContainer else plateColor(), MaterialTheme.colorScheme.onSurface, border = if (LocalLook.current.cards == CardStyle.OUTLINED) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null, content = content,
)

/** Rounded card holding related rows, with an optional heading above. */
@Composable
fun Group(title: String? = null, modifier: Modifier = Modifier, solid: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier) {
        if (title != null) SectionTitle(title)
        Plate(Modifier.fillMaxWidth(), solid = solid) { Column(Modifier.padding(vertical = 4.dp), content = content) }
    }
}

@Composable
fun RowDivider(inset: Boolean = false) =
    HorizontalDivider(Modifier.padding(start = if (inset) 56.dp else 16.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun RowBody(title: String, text: String?, @DrawableRes icon: Int?, modifier: Modifier, titleColor: Color, value: String? = null, trailing: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp + LocalLook.current.room).padding(horizontal = 16.dp, vertical = 10.dp + LocalLook.current.room / 2), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            AppIcon(icon, tint = if (titleColor == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else titleColor, modifier = Modifier.size(24.dp))
            HSpace(16.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (titleColor == Color.Unspecified) MaterialTheme.colorScheme.onSurface else titleColor)
            if (!text.isNullOrBlank()) Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 2.dp))
        }
        HSpace(12.dp)
        trailing()
    }
}

@Composable
fun NavRow(title: String, text: String? = null, @DrawableRes icon: Int? = null, danger: Boolean = false, chevron: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    RowBody(
        title, text, icon, Modifier.clickableRow(enabled = enabled, onClick = onClick),
        if (danger) MaterialTheme.colorScheme.error else if (!enabled) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f) else Color.Unspecified,
    ) { if (chevron) AppIcon(R.drawable.ic_chevron_right, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(20.dp)) }
}

/** Row of a menu: the coloured tile is what the eye looks for. */
@Composable
fun TileRow(title: String, text: String?, @DrawableRes icon: Int, color: Color, badge: String? = null, faded: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickableRow(onClick = onClick).heightIn(min = 60.dp + LocalLook.current.room).padding(horizontal = 14.dp, vertical = 9.dp + LocalLook.current.room / 2), verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, if (faded) MaterialTheme.colorScheme.outline else color)
        HSpace(14.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (!text.isNullOrBlank()) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (badge != null) Text(badge, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 10.dp))
        HSpace(6.dp)
        AppIcon(R.drawable.ic_chevron_right, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(20.dp))
    }
}

/** @param color that of the subject, for those who like them all. */
@Composable
fun IconTile(@DrawableRes icon: Int, color: Color, size: androidx.compose.ui.unit.Dp = 38.dp) {
    val c = MaterialTheme.colorScheme
    val (back, ink) = when (LocalLook.current.icons) { IconInk.COLOUR -> color to Color.White; IconInk.ACCENT -> c.primaryContainer to c.onPrimaryContainer; IconInk.PLAIN -> Color.Transparent to c.onSurfaceVariant }
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(back), contentAlignment = Alignment.Center) { AppIcon(icon, tint = ink, modifier = Modifier.size(size * if (back == Color.Transparent) 0.68f else 0.58f)) }
}

/** Plain information. */
@Composable
fun InfoRow(title: String, text: String? = null, @DrawableRes icon: Int? = null, trailing: @Composable () -> Unit = {}) =
    RowBody(title, text, icon, Modifier, Color.Unspecified, trailing = trailing)

@Composable
fun SwitchRow(title: String, checked: Boolean, text: String? = null, @DrawableRes icon: Int? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    // The whole row is the switch: one target, one announcement.
    RowBody(title, text, icon, Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange), Color.Unspecified) {
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
fun SwitchRow(title: String, setting: Setting<Boolean>, text: String? = null, @DrawableRes icon: Int? = null, enabled: Boolean = true) {
    val v by setting.flow.collectAsStateWithLifecycle()
    SwitchRow(title, v, text, icon, enabled) { setting.value = it }
}

/** Current value on the right, or under the title when it is long; choices in a menu. */
@Composable
fun <T> ChoiceRow(title: String, value: T, choices: List<Pair<T, String>>, text: String? = null, @DrawableRes icon: Int? = null, enabled: Boolean = true, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val shown = choices.firstOrNull { it.first == value }?.second.orEmpty()
    // Side by side, two long texts would each get a narrow column.
    val under = shown.length > 15 && (title.length > 14 || !text.isNullOrBlank()) || LocalDensity.current.fontScale > 1.4f
    Box {
        RowBody(title, text, icon, Modifier.clickableRow(enabled = enabled) { open = true }, Color.Unspecified, shown.takeIf { under }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!under) Text(shown, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                AppIcon(R.drawable.ic_expand_more, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(20.dp))
            }
        }
        Box(Modifier.align(Alignment.BottomEnd)) {
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.taps()) {
                choices.forEach { (v, label) ->
                    DropdownMenuItem(
                        text = { Text(label) },
                        onClick = { open = false; onPick(v) },
                        trailingIcon = { if (v == value) AppIcon(R.drawable.ic_check, stringResource(R.string.selected_item)) },
                    )
                }
            }
        }
    }
}

@Composable
fun <T> ChoiceRow(title: String, setting: Setting<T>, choices: List<Pair<T, String>>, text: String? = null, @DrawableRes icon: Int? = null, enabled: Boolean = true) {
    val v by setting.flow.collectAsStateWithLifecycle()
    ChoiceRow(title, v, choices, text, icon, enabled) { setting.value = it }
}

/** A duration in milliseconds: the usual ones in a menu, any other one by hand. */
@Composable
fun SpanRow(title: String, ms: Int, choices: List<Int>, range: IntRange, text: String? = null, @DrawableRes icon: Int? = null, label: @Composable (Int) -> String = { Labels.span(LocalContext.current, it) }, onPick: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    ChoiceRow(title, ms, (choices + ms).distinct().sorted().map { it to label(it) } + (-1 to stringResource(R.string.span_other)), text, icon) { if (it < 0) open = true else onPick(it) }
    if (open) SpanDialog(title, ms, range, { open = false }, onPick)
}

@Composable
fun RadioRow(title: String, selected: Boolean, text: String? = null, onClick: () -> Unit) {
    RowBody(title, text, null, Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick), Color.Unspecified) {
        RadioButton(selected = selected, onClick = null)
    }
}

@Composable
fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, label: String, onDone: () -> Unit = {}, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onChange, onValueChangeFinished = onDone, valueRange = range, steps = steps)
    }
}
