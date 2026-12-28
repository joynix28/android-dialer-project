// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.BuildConfig
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.UpdateMode
import io.github.joynix28.dialer.core.Versions
import io.github.joynix28.dialer.system.Net
import io.github.joynix28.dialer.system.Updates
import io.github.joynix28.dialer.system.Updates.State
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.OfflineCard
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.rememberOffline
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.open
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Which version this is, whether there is a newer one, and one button to have it. */
@Composable
fun UpdatePage(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val state by Updates.state.collectAsStateWithLifecycle()
    val mode by s.updateMode.flow.collectAsStateWithLifecycle()
    val resumed = rememberResumeCount()
    val allowed = remember(resumed) { Updates.allowed(ctx) }
    val store = remember { Updates.byStore(ctx) }
    val french = LocalConfiguration.current.locales[0].language == "fr"
    val offline = rememberOffline()
    LaunchedEffect(offline) { if (!store && !offline && (state is State.Unknown || state is State.Latest)) Updates.look() }

    Page(stringResource(R.string.updates), onBack = nav::back) { p ->
        GroupColumn(p) {
            OfflineCard()
            if (!offline) Group {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val r = when (val v = state) { is State.Found -> v.release; is State.Fetching -> v.release; is State.Installing -> v.release; is State.Failed -> v.release; else -> null }
                    val v = state
                    Text(
                        when { store -> stringResource(R.string.version_n, BuildConfig.VERSION_NAME); v is State.Looking || v is State.Unknown -> stringResource(R.string.update_looking); r != null -> stringResource(R.string.update_there, r.version); v is State.Failed -> stringResource(R.string.update_offline); else -> stringResource(R.string.update_latest) },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(if (store) stringResource(R.string.update_store) else stringResource(R.string.update_installed, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (r != null) {
                        when (v) {
                            is State.Fetching -> {
                                LinearProgressIndicator({ v.part }, Modifier.fillMaxWidth().padding(top = 6.dp))
                                Text(stringResource(R.string.update_fetching, (v.part * 100).roundToInt(), megabytes(r.size)), style = MaterialTheme.typography.bodyMedium)
                                TextButton({ Updates.cancel() }) { Text(stringResource(R.string.cancel)) }
                            }
                            is State.Installing -> { LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp)); Text(stringResource(R.string.update_installing), style = MaterialTheme.typography.bodyMedium) }
                            else -> {
                                if (v is State.Failed) Text(
                                    stringResource(when (v.why) { Updates.Problem.NETWORK -> R.string.update_offline; Updates.Problem.FILE -> R.string.update_bad_file; Updates.Problem.SIGNATURE -> R.string.update_bad_sign; Updates.Problem.INSTALL -> R.string.update_refused }),
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                                )
                                if (allowed) Button(
                                    { if (Updates.free(ctx)) Updates.start(ctx, r) else messages.show(ctx.getString(R.string.update_in_call)) }, Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                ) { Text(stringResource(R.string.update_now, megabytes(r.size))) }
                                else {
                                    Text(stringResource(R.string.update_allow_text), style = MaterialTheme.typography.bodyMedium)
                                    Button({ ctx.open(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.update_allow)) }
                                }
                                Text(stringResource(R.string.update_keeps), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    } else if (!store && v !is State.Looking) TextButton({ scope.launch { Updates.look() } }) { Text(stringResource(R.string.update_look)) }
                }
            }
            if (!store) Group {
                ChoiceRow(
                    stringResource(R.string.update_mode), if (offline) UpdateMode.OFF else mode, listOf(UpdateMode.TELL to stringResource(R.string.update_tell), UpdateMode.SELF to stringResource(R.string.update_self), UpdateMode.OFF to stringResource(R.string.update_never)), icon = R.drawable.ic_schedule,
                ) { if (it == UpdateMode.OFF || !Net.missing()) s.updateMode.value = it }
                Text(stringResource(R.string.update_mode_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 14.dp))
            }
            if (!offline) Updates.release?.page?.let { Versions.notes(it, french) }?.takeIf { it.isNotBlank() }?.let { n ->
                Group(stringResource(R.string.update_new)) { Text(n, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) }
            }
            Group { NavRow(stringResource(R.string.update_all), null, R.drawable.ic_history) { ctx.open(Intent(Intent.ACTION_VIEW, Uri.parse("$PROJECT_URL/releases"))) } }
        }
    }
}

private fun megabytes(bytes: Long): Int = (bytes / 1_000_000f).roundToInt()
