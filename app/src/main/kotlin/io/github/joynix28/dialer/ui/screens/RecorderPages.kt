// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.RecordMode
import io.github.joynix28.dialer.recording.Recorder
import io.github.joynix28.dialer.recording.RecordingFiles
import io.github.joynix28.dialer.recording.Slip
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.system.MicAccessService
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.RadioRow
import io.github.joynix28.dialer.ui.components.ShizukuGap
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.components.rememberShizuku
import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.open
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RecorderPage(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val mode by s.recordMode.flow.collectAsStateWithLifecycle()
    val seen by s.recordConsentSeen.flow.collectAsStateWithLifecycle()
    val resumed = rememberResumeCount()
    var version by remember { mutableIntStateOf(0) }
    val ready by produceState<Recorder.Readiness?>(null, resumed, version) { value = withContext(Dispatchers.IO) { Graph.recorder.readiness() } }
    var wanted by rememberSaveable { mutableStateOf<RecordMode?>(null) }
    val mic = rememberPermissionRequest { version++ }

    fun apply(m: RecordMode) {
        s.recordMode.value = m
        if (m != RecordMode.OFF && !Health.granted(ctx, Manifest.permission.RECORD_AUDIO)) mic(listOf(Manifest.permission.RECORD_AUDIO))
    }
    fun choose(m: RecordMode) { if (m != RecordMode.OFF && !seen) wanted = m else apply(m) }

    val shizuku = rememberShizuku()
    Page(stringResource(R.string.set_recording), onBack = nav::back) { p ->
        GroupColumn(p) {
            ReadyCard(ready)
            if (mode != RecordMode.OFF && ready != Recorder.Readiness.BOTH_SIDES) ShizukuGap(shizuku, R.string.gap_recording) { nav.open(Dest.SHIZUKU) }
            Group(stringResource(R.string.record_when)) {
                RecordMode.entries.forEach { m -> RadioRow(stringResource(modeTitle(m)), mode == m, stringResource(modeText(m))) { choose(m) } }
                if (mode != RecordMode.OFF && mode != RecordMode.MANUAL) ChoiceRow(
                    stringResource(R.string.slip), s.recordSlip,
                    Slip.choices.map { it to if (it == 0) stringResource(R.string.slip_never) else stringResource(R.string.slip_seconds, it) },
                    stringResource(R.string.slip_text),
                )
            }
            Group(stringResource(R.string.record_how)) {
                ShizukuTest { version++ }
                NavRow(stringResource(R.string.adb_title), stringResource(R.string.adb_text), R.drawable.ic_wifi_call, enabled = Graph.recorder.privilegedSupported) { nav.open(Dest.SET_ADB) }
                val access by produceState(false, resumed) { value = withContext(Dispatchers.IO) { MicAccessService.isEnabled(ctx) } }
                NavRow(stringResource(R.string.mic_access), stringResource(if (access) R.string.mic_access_on else R.string.mic_access_text), R.drawable.ic_accessibility) {
                    ctx.open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }
            Group(stringResource(R.string.record_file)) {
                FolderRow()
                ChoiceRow(stringResource(R.string.format), s.recordWav, listOf(false to stringResource(R.string.format_aac), true to stringResource(R.string.format_wav)))
                ChoiceRow(
                    stringResource(R.string.keep_for), s.recordKeepDays,
                    listOf(0 to stringResource(R.string.keep_forever)) + listOf(7, 30, 90, 365).map { it to ctx.resources.getQuantityString(R.plurals.days_n, it, it) },
                    stringResource(R.string.keep_text),
                )
                SwitchRow(stringResource(R.string.record_notify), s.recordNotify)
                SwitchRow(stringResource(R.string.record_reminder), s.recordReminder, stringResource(R.string.record_reminder_text))
            }
            Group(stringResource(R.string.record_fallbacks)) {
                InfoRow(stringResource(R.string.record_fallbacks_text))
                SwitchRow(stringResource(R.string.fallback_submix), s.recordRemoteSubmix)
                SwitchRow(stringResource(R.string.fallback_voip), s.recordVoiceComm)
                SwitchRow(stringResource(R.string.fallback_raw), s.recordRawMic)
                NavRow(stringResource(R.string.record_forget), stringResource(R.string.record_forget_text), chevron = false) { Graph.recorder.capabilities.clear() }
            }
            Group { NavRow(stringResource(R.string.legal_title), stringResource(R.string.legal_short), R.drawable.ic_info) { wanted = mode } }
        }
    }
    wanted?.let { m -> LegalDialog(first = !seen, onDismiss = { wanted = null }) { wanted = null; s.recordConsentSeen.value = true; apply(m) } }
}

fun modeTitle(m: RecordMode) = when (m) {
    RecordMode.OFF -> R.string.mode_off
    RecordMode.MANUAL -> R.string.mode_manual
    RecordMode.ALL -> R.string.mode_all
    RecordMode.UNKNOWN -> R.string.mode_unknown
    RecordMode.CONTACTS -> R.string.mode_contacts
    RecordMode.CHOSEN -> R.string.mode_chosen
}

private fun modeText(m: RecordMode) = when (m) {
    RecordMode.OFF -> R.string.mode_off_text
    RecordMode.MANUAL -> R.string.mode_manual_text
    RecordMode.ALL -> R.string.mode_all_text
    RecordMode.UNKNOWN -> R.string.mode_unknown_text
    RecordMode.CONTACTS -> R.string.mode_contacts_text
    RecordMode.CHOSEN -> R.string.mode_chosen_text
}

/** Says in one glance what a recording made now would contain. */
@Composable
private fun ReadyCard(r: Recorder.Readiness?) {
    val c = MaterialTheme.colorScheme
    val (icon, title, text) = when (r) {
        Recorder.Readiness.BOTH_SIDES -> Triple(R.drawable.ic_verified, R.string.ready_both, R.string.ready_both_text)
        Recorder.Readiness.MIC_ONLY -> Triple(R.drawable.ic_mic, R.string.ready_mic, R.string.ready_mic_text)
        Recorder.Readiness.NOTHING -> Triple(R.drawable.ic_warning, R.string.ready_none, R.string.ready_none_text)
        null -> return
    }
    val bad = r == Recorder.Readiness.NOTHING
    Surface(shape = MaterialTheme.shapes.large, color = if (bad) c.errorContainer else c.primaryContainer, contentColor = if (bad) c.onErrorContainer else c.onPrimaryContainer) {
        Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            AppIcon(icon, modifier = Modifier.size(26.dp))
            Column {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Where finished recordings go: inside the app, or any folder of the phone or the memory card. */
@Composable
private fun FolderRow() {
    val ctx = LocalContext.current
    val s = Graph.settings
    val tree by s.recordFolder.flow.collectAsStateWithLifecycle()
    val name by produceState<String?>(null, tree) { value = if (tree.isEmpty()) null else withContext(Dispatchers.IO) { RecordingFiles.folderName(ctx, tree) } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            s.recordFolder.value = u.toString()
        }
    }
    NavRow(
        stringResource(R.string.rec_folder), if (tree.isEmpty()) stringResource(R.string.rec_folder_app) else name ?: stringResource(R.string.rec_folder_lost), R.drawable.ic_folder, danger = tree.isNotEmpty() && name == null,
    ) { runCatching { pick.launch(null) } }
    if (tree.isNotEmpty()) NavRow(stringResource(R.string.rec_folder_back), stringResource(R.string.rec_folder_back_text), R.drawable.ic_restart, chevron = false) { s.recordFolder.value = "" }
}

/** Shown before the first recording ever, here or during a call. */
@Composable
fun LegalDialog(first: Boolean, onDismiss: () -> Unit, onAccept: () -> Unit) = AlertDialog(
    modifier = Modifier.taps(), onDismissRequest = onDismiss,
    icon = { AppIcon(R.drawable.ic_info) },
    title = { Text(stringResource(R.string.legal_title)) },
    text = { Text(stringResource(R.string.legal_text)) },
    confirmButton = { TextButton(onClick = if (first) onAccept else onDismiss) { Text(stringResource(if (first) R.string.understood else R.string.close)) } },
    dismissButton = { if (first) TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
)

/** Pairs the app with the phone's own wireless debugging: call recording without Shizuku or a computer. */
@Composable
fun AdbPage(nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val adb = Graph.recorder.adb
    val link = Graph.recorder.link
    val status by adb.status.collectAsStateWithLifecycle()
    val pairPort by link.adbPairPort.collectAsStateWithLifecycle(0)
    var code by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { adb.refresh() }
    LaunchedEffect(pairPort) { if (pairPort > 0 && port.isBlank()) port = pairPort.toString() }

    fun work(block: suspend () -> Result<String>) {
        if (busy) return
        busy = true
        scope.launch { message = runCatching { block() }.getOrElse { Result.failure(it) }.fold({ it }, { it.message.orEmpty() }); busy = false }
    }
    Page(stringResource(R.string.adb_title), onBack = nav::back) { p ->
        GroupColumn(p) {
            Group {
                InfoRow(
                    stringResource(if (status.daemonAlive) R.string.adb_state_ready else if (status.paired) R.string.adb_state_paired else R.string.adb_state_none),
                    message.ifBlank { status.message }.ifBlank { null }, if (status.daemonAlive) R.drawable.ic_verified else R.drawable.ic_info,
                ) { if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp) }
            }
            Step(1, R.string.adb_step1, R.string.adb_step1_text) {
                FilledTonalButton(onClick = { ctx.open(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }) { Text(stringResource(R.string.open_dev_options)) }
            }
            Step(2, R.string.adb_step2, R.string.adb_step2_text) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        code, { code = it.filter(Char::isDigit).take(6) }, label = { Text(stringResource(R.string.pair_code)) }, singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        port, { port = it.filter(Char::isDigit).take(5) }, label = { Text(stringResource(R.string.port)) }, singleLine = true, modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(enabled = !busy, onClick = { work { adb.discoverPorts() } }) { Text(stringResource(R.string.find_port)) }
                    Button(enabled = !busy && code.length == 6 && port.length >= 4, onClick = { work { adb.pair("127.0.0.1", port.toInt(), code).also { if (it.isSuccess) code = "" } } }) {
                        Text(stringResource(R.string.pair))
                    }
                }
            }
            Step(3, R.string.adb_step3, R.string.adb_step3_text) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(enabled = !busy && status.paired, onClick = { work { adb.discoverPorts(); adb.ensureDaemon() } }) { Text(stringResource(R.string.start)) }
                    FilledTonalButton(enabled = !busy && status.daemonAlive, onClick = { adb.unbind(remove = true) }) { Text(stringResource(R.string.stop)) }
                }
            }
            Text(
                stringResource(R.string.adb_reboot_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

@Composable
private fun Step(n: Int, title: Int, text: Int, content: @Composable () -> Unit) = Group {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("$n. " + stringResource(title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}
