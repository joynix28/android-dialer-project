// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.data.Copies
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.Check
import io.github.joynix28.dialer.ui.components.CheckLine
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.FeatureCard
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.SwitchRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A second home for the recordings and the settings: Google Drive, or any folder Android can show. */
@Composable
fun CopyPage(nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val s = Graph.settings
    val tree by s.copyFolder.flow.collectAsStateWithLifecycle()
    val state by Copies.state.collectAsStateWithLifecycle()
    val at by s.copyAt.flow.collectAsStateWithLifecycle()
    val on = tree.isNotEmpty()
    val name by produceState<String?>(null, tree) { value = if (tree.isEmpty()) null else withContext(Dispatchers.IO) { Copies.name(ctx, tree) } }
    // 1: read the settings back, 2: no more copies.
    var ask by remember { mutableIntStateOf(0) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null && runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }.isSuccess) Copies.choose(ctx, u.toString())
    }
    fun choose() { runCatching { pick.launch(null) }.onFailure { messages.show(ctx.getString(R.string.copy_no_picker)) } }

    Page(stringResource(R.string.copy_title), onBack = nav::back) { p ->
        GroupColumn(p) {
            FeatureCard(R.drawable.ic_upload, Hue.network, stringResource(R.string.copy_on), stringResource(if (on) R.string.copy_on_text else R.string.copy_text), on, { if (it) choose() else ask = 2 }) {
                if (!on) Button(::choose, Modifier.fillMaxWidth()) { Text(stringResource(R.string.copy_pick)) }
            }
            if (!on) Group { InfoRow(stringResource(R.string.copy_drive), stringResource(R.string.copy_drive_text), R.drawable.ic_info) }
            else {
                Group {
                    NavRow(name ?: stringResource(R.string.copy_lost), Copies.service(ctx, tree), R.drawable.ic_folder) { choose() }
                    val last = at.toLongOrNull()
                    CheckLine(
                        when { state.busy -> Check.WAIT; state.why != null -> Check.NO; last != null -> Check.YES; else -> Check.MAYBE },
                        when { state.busy -> stringResource(R.string.copy_busy, state.done + 1, state.total); last != null -> stringResource(R.string.copy_last, Labels.dayAndTime(ctx, last)); else -> stringResource(R.string.copy_never) },
                        state.why?.let { stringResource(when (it) { Copies.Trouble.FOLDER -> R.string.copy_err_folder; Copies.Trouble.OFFLINE -> R.string.net_stopped_text; Copies.Trouble.WRITE -> R.string.copy_err_write }) },
                        if (state.busy) null else stringResource(R.string.copy_now),
                    ) { Graph.scope.launch { Copies.run(ctx.applicationContext) } }
                }
                Group(stringResource(R.string.copy_what)) {
                    SwitchRow(stringResource(R.string.recordings), s.copyRecordings, null, R.drawable.ic_notes)
                    SwitchRow(stringResource(R.string.copy_settings), s.copySettings, stringResource(R.string.copy_settings_text), R.drawable.ic_settings)
                    if (Copies.faraway(tree)) SwitchRow(stringResource(R.string.copy_wifi), s.copyWifi, null, R.drawable.ic_wifi_call)
                }
                Group { NavRow(stringResource(R.string.copy_restore), stringResource(R.string.copy_restore_text), R.drawable.ic_download, chevron = false) { ask = 1 } }
            }
        }
    }
    when (ask) {
        1 -> ConfirmDialog(stringResource(R.string.copy_restore), stringResource(R.string.copy_restore_ask), stringResource(R.string.restore), onDismiss = { ask = 0 }) {
            ask = 0
            scope.launch { messages.show(ctx.getString(if (Copies.restore(ctx)) R.string.restore_done else R.string.restore_failed)) }
        }
        2 -> ConfirmDialog(stringResource(R.string.copy_stop), stringResource(R.string.copy_stop_text), stringResource(R.string.turn_off), onDismiss = { ask = 0 }) { ask = 0; Copies.choose(ctx, "") }
    }
}
