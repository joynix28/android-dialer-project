// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.Manifest
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.AppCallMode
import io.github.joynix28.dialer.recording.AppCalls
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.FeatureCard
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.RadioRow
import io.github.joynix28.dialer.ui.components.ShizukuGap
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.rememberShizuku
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Which calls of other apps are recorded, and whether this phone lets them be. */
@Composable
fun AppCallsPage(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val mode by s.appCalls.flow.collectAsStateWithLifecycle()
    val agreed by s.recordConsentSeen.flow.collectAsStateWithLifecycle()
    val skip by s.appCallsSkip.flow.collectAsStateWithLifecycle()
    val state by AppCalls.now.collectAsStateWithLifecycle()
    val shizuku = rememberShizuku()
    val apps by produceState(emptyList<String>()) { value = withContext(Dispatchers.IO) { AppCalls.installed(ctx) } }
    var legal by remember { mutableStateOf<AppCallMode?>(null) }
    val on = mode != AppCallMode.OFF && agreed
    // The question and the state both live in notifications.
    val ask = rememberPermissionRequest { AppCalls.follow(ctx) }
    fun apply(m: AppCallMode) {
        s.appCalls.value = m
        if (m != AppCallMode.OFF && android.os.Build.VERSION.SDK_INT >= 33) ask(listOf(Manifest.permission.POST_NOTIFICATIONS)) else AppCalls.follow(ctx)
    }
    fun choose(m: AppCallMode) { if (m != AppCallMode.OFF && !agreed) legal = m else apply(m) }
    LaunchedEffect(on) { if (on && state == AppCalls.State.OFF) AppCalls.follow(ctx) }

    Page(stringResource(R.string.app_calls), onBack = nav::back) { p ->
        GroupColumn(p) {
            FeatureCard(
                R.drawable.ic_bubble, Hue.recordings, stringResource(R.string.app_calls_on),
                stringResource(
                    when {
                        !AppCalls.possible -> R.string.needs_android12
                        !on -> R.string.app_calls_text
                        state == AppCalls.State.READY -> R.string.app_calls_ready
                        state == AppCalls.State.REFUSED -> R.string.app_calls_refused
                        state == AppCalls.State.ASLEEP -> R.string.app_calls_asleep
                        else -> R.string.app_calls_starting
                    },
                ),
                on, { choose(if (it) AppCallMode.ASK else AppCallMode.OFF) }, enabled = AppCalls.possible,
            )
            ShizukuGap(shizuku, R.string.gap_app_calls) { nav.open(Dest.SHIZUKU) }
            if (on) Group(stringResource(R.string.record_when)) {
                RadioRow(stringResource(R.string.app_calls_ask), mode == AppCallMode.ASK, stringResource(R.string.app_calls_ask_text)) { choose(AppCallMode.ASK) }
                RadioRow(stringResource(R.string.app_calls_all), mode == AppCallMode.ALL, stringResource(R.string.app_calls_all_text)) { choose(AppCallMode.ALL) }
            }
            if (apps.isNotEmpty()) Group(stringResource(R.string.app_calls_which)) {
                apps.forEach { a ->
                    val yes = a !in skip
                    Row(
                        Modifier.fillMaxWidth().toggleable(yes, enabled = on, role = Role.Switch) { v -> s.appCallsSkip.value = if (v) skip - a else skip + a }.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppFace(a, 38.dp)
                        HSpace(16.dp)
                        Text(remember(a) { AppCalls.label(ctx, a) }.orEmpty(), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Switch(yes, null, enabled = on)
                    }
                }
            }
            Group {
                InfoRow(stringResource(R.string.app_calls_know), stringResource(R.string.app_calls_know_text), R.drawable.ic_info)
                NavRow(stringResource(R.string.recordings), null, R.drawable.ic_notes) { nav.open(Dest.RECORDINGS) }
            }
        }
    }
    legal?.let { m -> LegalDialog(first = true, onDismiss = { legal = null }) { legal = null; s.recordConsentSeen.value = true; apply(m) } }
}

/** The icon of another app, or a plain one once it is gone. */
@Composable
fun AppFace(app: String, size: Dp) {
    val ctx = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val icon by produceState<ImageBitmap?>(null, app, px) { value = withContext(Dispatchers.IO) { runCatching { ctx.packageManager.getApplicationIcon(app).toBitmap(px, px).asImageBitmap() }.getOrNull() } }
    icon?.let { Image(it, null, Modifier.size(size)) } ?: AppIcon(R.drawable.ic_bubble, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(size))
}
