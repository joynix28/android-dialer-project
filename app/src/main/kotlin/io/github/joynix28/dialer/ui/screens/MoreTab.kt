// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.TabHeader
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.components.tabListPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val WEEK_MS = 7L * 24 * 3600 * 1000

@Composable
fun MoreTab(nav: Navigator) {
    val filtered by Graph.db.filtered.collectAsStateWithLifecycle(emptyList())
    val recordings by Graph.db.recordings.collectAsStateWithLifecycle(emptyList())
    val spam by Graph.settings.spamEnabled.flow.collectAsStateWithLifecycle()
    val week = remember(filtered) { filtered.count { it.dateMillis > System.currentTimeMillis() - WEEK_MS } }
    val missing = rememberMissing()
    Column(Modifier.fillMaxSize()) {
        TabHeader(stringResource(R.string.tab_more))
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(tabListPadding()).padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (missing.isNotEmpty()) SetupCard(missing.size) { nav.open(Dest.HEALTH) }
                Group {
                    NavRow(
                        stringResource(R.string.protection),
                        if (!spam) stringResource(R.string.off) else if (week == 0) stringResource(R.string.on) else pluralStringResource(R.plurals.filtered_week, week, week),
                        R.drawable.ic_shield,
                    ) { nav.open(Dest.PROTECTION) }
                    NavRow(
                        stringResource(R.string.recordings),
                        if (recordings.isEmpty()) stringResource(R.string.recordings_none) else pluralStringResource(R.plurals.recordings_n, recordings.size, recordings.size),
                        R.drawable.ic_record,
                    ) { nav.open(Dest.RECORDINGS) }
                    NavRow(stringResource(R.string.speed_dial), stringResource(R.string.speed_dial_text), R.drawable.ic_speed_dial) { nav.open(Dest.SPEED_DIAL) }
                    NavRow(stringResource(R.string.network), stringResource(R.string.network_text), R.drawable.ic_signal) { nav.open(Dest.NETWORK) }
                }
                Group(stringResource(R.string.settings)) {
                    NavRow(stringResource(R.string.set_look), stringResource(R.string.set_look_text), R.drawable.ic_palette) { nav.open(Dest.SET_LOOK) }
                    NavRow(stringResource(R.string.keypad), stringResource(R.string.set_keypad_text), R.drawable.ic_dialpad) { nav.open(Dest.SET_KEYPAD) }
                    NavRow(stringResource(R.string.set_calls), stringResource(R.string.set_calls_text), R.drawable.ic_call) { nav.open(Dest.SET_CALLS) }
                    NavRow(stringResource(R.string.set_recording), stringResource(R.string.set_recording_text), R.drawable.ic_mic) { nav.open(Dest.SET_RECORDING) }
                    NavRow(stringResource(R.string.set_backup), stringResource(R.string.set_backup_text), R.drawable.ic_upload) { nav.open(Dest.SET_BACKUP) }
                }
                Group {
                    NavRow(stringResource(R.string.health), stringResource(R.string.health_text), R.drawable.ic_verified) { nav.open(Dest.HEALTH) }
                    NavRow(stringResource(R.string.about), null, R.drawable.ic_info) { nav.open(Dest.ABOUT) }
                }
            }
        }
    }
}

/** What still prevents the app from handling every call. Re-read when coming back from system pages. */
@Composable
fun rememberMissing(): List<Health.Item> {
    val ctx = LocalContext.current
    val resumed = rememberResumeCount()
    val m by produceState(emptyList<Health.Item>(), resumed) {
        value = withContext(Dispatchers.IO) { Health.check(ctx) }.filter { it.status == Health.Status.MISSING }.map { it.item }
    }
    return m
}

@Composable
private fun SetupCard(count: Int, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = c.primaryContainer, contentColor = c.onPrimaryContainer) {
        Row(Modifier.fillMaxWidth().clickableRow(onClick = onClick).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(R.drawable.ic_verified, modifier = Modifier.size(28.dp))
            HSpace(16.dp)
            Column(Modifier.weight(1f)) {
                Text(pluralStringResource(R.plurals.setup_left, count, count), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.setup_left_text), style = MaterialTheme.typography.bodyMedium)
            }
            AppIcon(R.drawable.ic_chevron_right)
        }
    }
}

/** Top of the call list until Joynix Phone is the default phone app. */
@Composable
fun SetupBanner() {
    val request = rememberDefaultAppRequest()
    val missing = rememberMissing()
    if (Health.Item.DEFAULT_APP !in missing) return
    val c = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.large, color = c.primaryContainer, contentColor = c.onPrimaryContainer, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.default_banner_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.default_banner_text), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = request, modifier = Modifier.padding(top = 4.dp)) { Text(stringResource(R.string.default_banner_action)) }
        }
    }
}
