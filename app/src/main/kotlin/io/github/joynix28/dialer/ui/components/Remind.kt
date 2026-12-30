// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.system.Reminders
import java.time.LocalTime

/** Delays chosen in the settings, shortest first. */
@Composable
fun rememberDelays(): List<Int> {
    val raw by Graph.settings.remindMinutes.flow.collectAsStateWithLifecycle()
    return remember(raw) { Reminders.delays(raw) }
}

/** When to be reminded: one tap on a usual delay, or any time of the day. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RemindSheet(onDismiss: () -> Unit, onPick: (minutes: Int) -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    var clock by remember { mutableStateOf(false) }
    ModalBottomSheet(modifier = Modifier.taps(), onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(stringResource(R.string.remind_me), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rememberDelays().forEach { m ->
                    Box(
                        Modifier.clip(CircleShape).background(c.primaryContainer).clickableRow { onPick(m) }.heightIn(min = 52.dp).padding(horizontal = 22.dp), contentAlignment = Alignment.Center,
                    ) { Text(Labels.delay(ctx, m), style = MaterialTheme.typography.titleMedium, color = c.onPrimaryContainer) }
                }
            }
            NavRow(stringResource(R.string.remind_at), stringResource(R.string.remind_at_text), R.drawable.ic_schedule) { clock = true }
            SwitchRow(stringResource(R.string.remind_tell), Graph.settings.remindTell, stringResource(R.string.remind_tell_text), R.drawable.ic_message)
        }
    }
    if (clock) {
        val now = LocalTime.now().let { it.hour * 60 + it.minute }
        TimeDialog(stringResource(R.string.remind_at), (now + 60) % 1440, { clock = false }) { at -> onPick(((at - now + 1440) % 1440).coerceAtLeast(1)) }
    }
}

/** Reminder asked from a list or a page, outside any call. */
@Composable
fun RemindSheet(number: String, name: String?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val messages = LocalMessages.current
    RemindSheet(onDismiss) { m ->
        onDismiss()
        Reminders.schedule(ctx, number, name, m)
        messages.show(ctx.getString(R.string.remind_done, Labels.time(ctx, System.currentTimeMillis() + m * 60_000L)))
    }
}

private val steps = listOf(2, 5, 10, 15, 20, 30, 45, 60, 90, 120, 180, 240, 300, 360, 480, 600, 720, 1440)

/** The delays offered by "Remind me": add any, remove any. */
@Composable
fun DelaysDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val delays = rememberDelays()
    var at by remember { mutableFloatStateOf(5f) }
    val chosen = steps[at.toInt().coerceIn(0, steps.lastIndex)]
    fun save(l: List<Int>) { Graph.settings.remindMinutes.value = l.distinct().sorted().map { it.toString() } }
    AlertDialog(
        modifier = Modifier.taps(), onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.remind_delays)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                delays.forEach { m ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(R.drawable.ic_schedule, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        HSpace(12.dp)
                        Text(Labels.delay(ctx, m), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        if (delays.size > 1) IconAction(R.drawable.ic_close, R.string.remove) { save(delays - m) }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(Labels.delay(ctx, chosen), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    FilledTonalButton(enabled = chosen !in delays && delays.size < 8, onClick = { save(delays + chosen) }) { Text(stringResource(R.string.add)) }
                }
                Slider(at, { at = it }, valueRange = 0f..steps.lastIndex.toFloat(), steps = steps.size - 2)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}
