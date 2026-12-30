// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.data.Sim
import kotlinx.coroutines.delay

/** The caller closes the dialog in both callbacks. */
@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, danger: Boolean = false, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        modifier = Modifier.taps(), onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun TextDialog(
    title: String, initial: String, label: String, onDismiss: () -> Unit, text: String? = null, multiline: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text, validate: (String) -> Boolean = { true }, confirm: String = stringResource(R.string.save), onSave: (String) -> Unit,
) {
    // Ready to be written on: the cursor stands at the end of what is there already.
    var v by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val focus = remember { FocusRequester() }
    // A dialog is a window of its own: a keyboard asked for before it stands is not shown.
    LaunchedEffect(Unit) { delay(150); runCatching { focus.requestFocus() } }
    AlertDialog(
        modifier = Modifier.taps(), onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (text != null) Text(text)
                OutlinedTextField(
                    value = v, onValueChange = { v = it }, label = { Text(label) }, singleLine = !multiline, minLines = if (multiline) 3 else 1,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboard), modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        confirmButton = { TextButton(enabled = validate(v.text), onClick = { onDismiss(); onSave(v.text) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Any duration, by hand. @param range in milliseconds, like [ms]. */
@Composable
fun SpanDialog(title: String, ms: Int, range: IntRange, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    val ctx = LocalContext.current
    val sign = remember { java.text.DecimalFormatSymbols.getInstance(ctx.resources.configuration.locales[0]).decimalSeparator }
    var min by rememberSaveable { mutableStateOf(if (ms >= 60_000) (ms / 60_000).toString() else "") }
    var sec by rememberSaveable { mutableStateOf((ms % 60_000).let { if (it == 0 && ms > 0) "" else if (it % 1_000 == 0) (it / 1_000).toString() else (it / 1_000.0).toString().replace('.', sign) }) }
    // Any keyboard, any figures, a point or a comma.
    fun number(t: String): Double? = t.trim().map { c -> if (c.isDigit()) Character.getNumericValue(c).toString() else if (c == ',' || c == '٫') "." else c.toString() }.joinToString("").let { if (it.isEmpty()) 0.0 else it.toDoubleOrNull() }
    val v = number(min)?.let { m -> number(sec)?.let { s -> (m * 60_000 + s * 1_000).coerceIn(-1.0, 1e9).toInt() / 20 * 20 } }?.takeIf { (min.isNotBlank() || sec.isNotBlank()) && it in range }
    AlertDialog(
        modifier = Modifier.taps(), onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (range.last >= 60_000) OutlinedTextField(min, { min = it.take(3) }, Modifier.weight(1f), label = { Text(stringResource(R.string.span_minutes)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(sec, { sec = it.take(6) }, Modifier.weight(1f), label = { Text(stringResource(R.string.span_seconds)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                Text(stringResource(R.string.desk_from_to, Labels.span(ctx, range.first), Labels.span(ctx, range.last)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(enabled = v != null, onClick = { onDismiss(); v?.let(onSave) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(title: String, minute: Int, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    val is24 = android.text.format.DateFormat.is24HourFormat(LocalContext.current)
    val st = rememberTimePickerState(initialHour = minute / 60, initialMinute = minute % 60, is24Hour = is24)
    AlertDialog(
        modifier = Modifier.taps(), onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { TimePicker(st) } },
        confirmButton = { TextButton(onClick = { onDismiss(); onSave(st.hour * 60 + st.minute) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** "Which SIM?", with an option to remember it for this number. */
@Composable
fun SimDialog(sims: List<Sim>, onDismiss: () -> Unit, onPick: (Sim, Boolean) -> Unit) {
    var remember by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        modifier = Modifier.taps(), onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.choose_sim)) },
        text = {
            Column {
                sims.forEach { s ->
                    NavRow("${s.position}. ${s.label}", listOf(s.carrier, s.number).filter { it.isNotBlank() && it != s.label }.joinToString(" · "), R.drawable.ic_sim_card, chevron = false) {
                        onPick(s, remember)
                    }
                }
                androidx.compose.foundation.layout.Row(
                    Modifier.fillMaxWidth().toggleable(remember, role = Role.Checkbox) { remember = it }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = remember, onCheckedChange = null)
                    HSpace(12.dp)
                    Text(stringResource(R.string.remember_sim))
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
