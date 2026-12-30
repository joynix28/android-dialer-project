// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.ui.open
import kotlinx.coroutines.delay

/** Its state as it is now, null for the first instant. It changes in another app: looked at again while somebody is here. */
@Composable
fun rememberShizuku(): ShizukuWatch.State? {
    val ctx = LocalContext.current
    var state by remember { mutableStateOf<ShizukuWatch.State?>(null) }
    WhileSeen { state = ShizukuWatch.state(ctx, 800); while (true) { delay(2_000); state = ShizukuWatch.state(ctx) } }
    return state
}

/** What it adds, and what is left without it. [quiet]: there, but not worth a line at first launch. [since]: the first Android where it can work. */
enum class Perk(@DrawableRes val icon: Int, @StringRes val title: Int, @StringRes val without: Int, val quiet: Boolean = false, val since: Int = 28) {
    VOICES(R.drawable.ic_record, R.string.perk_voices, R.string.perk_voices_without, since = 31),
    ASSISTANT(R.drawable.ic_assistant, R.string.perk_assistant, R.string.perk_assistant_without, since = 33),
    SETUP(R.drawable.ic_verified, R.string.perk_setup, R.string.perk_setup_without),
    WIFI(R.drawable.ic_wifi_call, R.string.perk_wifi, R.string.perk_wifi_without),
    LOUDER(R.drawable.ic_volume_up, R.string.louder, R.string.perk_louder_without, true, 31),
    VOICE(R.drawable.ic_voice, R.string.lab_title, R.string.perk_assistant_without, true, 33),
}

/** One line for each: ticked when it is there, grey with what is missed when it is not. */
@Composable
fun Perks(ready: Boolean, quiet: Boolean = false) = Perk.entries.filter { (quiet || !it.quiet) && android.os.Build.VERSION.SDK_INT >= it.since }.forEach { p ->
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        AppIcon(p.icon, tint = if (ready) c.primary else c.onSurfaceVariant, modifier = Modifier.alpha(if (ready) 1f else 0.6f))
        Column(Modifier.weight(1f)) {
            Text(stringResource(p.title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.alpha(if (ready) 1f else 0.75f))
            // Never faded: this is the part to read.
            if (!ready) Text(stringResource(p.without), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
        if (ready) AppIcon(R.drawable.ic_check, stringResource(R.string.ready), tint = c.primary)
    }
}

/** Above options that need it, only while it does not run: what is missed here, and the way to it. */
@Composable
fun ShizukuGap(state: ShizukuWatch.State?, @StringRes missed: Int, onOpen: () -> Unit) {
    if (state == null || state == ShizukuWatch.State.READY || !Graph.recorder.privilegedSupported) return
    val c = MaterialTheme.colorScheme
    Surface(onClick = onOpen, shape = MaterialTheme.shapes.extraLarge, color = c.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            AppIcon(R.drawable.ic_bolt, tint = c.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (state == ShizukuWatch.State.NOT_INSTALLED) R.string.gap_missing else if (state == ShizukuWatch.State.STOPPED) R.string.gap_stopped else if (state == ShizukuWatch.State.NO_LINK) R.string.shizuku_state_nolink else if (state == ShizukuWatch.State.OWN_OFF) R.string.own_state_off else R.string.gap_refused), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(missed), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            }
            AppIcon(R.drawable.ic_chevron_right, tint = c.outline, modifier = Modifier.size(20.dp))
        }
    }
}

/** The next thing to do to have it. */
@StringRes
fun shizukuAction(s: ShizukuWatch.State): Int = when (s) { ShizukuWatch.State.NOT_INSTALLED -> R.string.w_install; ShizukuWatch.State.NOT_ALLOWED -> R.string.allow; ShizukuWatch.State.OWN_OFF -> R.string.start; else -> R.string.shizuku_open }

suspend fun shizukuGo(ctx: Context, s: ShizukuWatch.State) {
    if (s == ShizukuWatch.State.NOT_ALLOWED || s == ShizukuWatch.State.OWN_OFF) runCatching { Graph.recorder.shizuku.testAndRepair() }
    else ctx.open(ShizukuWatch.openIntent(ctx) ?: ShizukuWatch.installIntent())
    if (ShizukuWatch.state(ctx) == ShizukuWatch.State.READY) Graph.settings.shizukuUsed.value = true
}
