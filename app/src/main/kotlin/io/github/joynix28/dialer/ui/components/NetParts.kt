// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.system.Net

@Composable
fun rememberOffline(): Boolean { val v by Graph.settings.noInternet.flow.collectAsStateWithLifecycle(); return v }

/** The choice itself. Turning it on says first what is lost; turning it off gives everything back as it was. */
@Composable
fun NoInternetRow() {
    val off = rememberOffline()
    var ask by rememberSaveable { mutableStateOf(false) }
    SwitchRow(stringResource(R.string.net_off), off, stringResource(if (off) R.string.net_off_on else R.string.net_off_text), R.drawable.ic_no_internet) { if (it) ask = true else Net.reopen() }
    if (ask) AlertDialog(
        modifier = Modifier.taps(), onDismissRequest = { ask = false }, icon = { AppIcon(R.drawable.ic_no_internet) }, title = { Text(stringResource(R.string.net_ask)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.net_lost))
                listOf(R.string.net_lost_ai, R.string.net_lost_assistant, R.string.net_lost_updates, R.string.net_lost_lists, R.string.net_lost_voices).forEach { Text("•  " + stringResource(it)) }
                Text(stringResource(R.string.net_kept))
                Text(stringResource(R.string.net_android), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton({ ask = false; Net.close() }) { Text(stringResource(R.string.net_confirm)) } },
        dismissButton = { TextButton({ ask = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** On top of a page whose subject needs the internet, while the user does without. */
@Composable
fun OfflineCard() {
    if (!rememberOffline()) return
    val c = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = c.secondaryContainer, contentColor = c.onSecondaryContainer) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AppIcon(R.drawable.ic_no_internet, modifier = Modifier.size(26.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.net_stopped), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.net_stopped_text), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Button({ Net.reopen() }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.net_again)) }
        }
    }
}

/** Once per screen: the answer to a touch on something that cannot work without. */
@Composable
fun OfflineDialog() {
    val asked by Net.asked.collectAsStateWithLifecycle()
    if (asked) AlertDialog(
        modifier = Modifier.taps(), onDismissRequest = { Net.answered() }, icon = { AppIcon(R.drawable.ic_no_internet) }, title = { Text(stringResource(R.string.net_impossible)) }, text = { Text(stringResource(R.string.net_impossible_text)) },
        confirmButton = { TextButton({ Net.reopen(); Net.answered() }) { Text(stringResource(R.string.net_again)) } },
        dismissButton = { TextButton({ Net.answered() }) { Text(stringResource(R.string.net_stay)) } },
    )
}
