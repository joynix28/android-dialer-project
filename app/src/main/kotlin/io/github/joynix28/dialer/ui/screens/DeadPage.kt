// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.spam.DeadPass
import io.github.joynix28.dialer.system.DeadMode
import io.github.joynix28.dialer.system.DeadTile
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.FeatureCard
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.Segments
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.widget.WidgetKind
import io.github.joynix28.dialer.widget.Widgets
import kotlinx.coroutines.delay

/** On or off, re-read when its time runs out while somebody looks. */
@Composable
fun rememberDead(): Boolean {
    val on by Graph.settings.deadMode.flow.collectAsStateWithLifecycle()
    val until by Graph.settings.deadUntil.flow.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    LaunchedEffect(on, until) {
        val end = until.toLongOrNull() ?: return@LaunchedEffect
        if (on) { delay((end - System.currentTimeMillis()).coerceAtLeast(0) + 200); DeadMode.refresh(ctx) }
    }
    return on
}

/** How long, for whom, and with which words. */
@Composable
fun DeadPage(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val messages = LocalMessages.current
    val on = rememberDead()
    val until by s.deadUntil.flow.collectAsStateWithLifecycle()
    val pass by s.deadPass.flow.collectAsStateWithLifecycle()
    val reply by s.deadReply.flow.collectAsStateWithLifecycle()
    val words by s.deadText.flow.collectAsStateWithLifecycle()
    var write by remember { mutableStateOf(false) }
    val end = until.toLongOrNull()
    Page(stringResource(R.string.dead_mode), onBack = nav::back) { p ->
        GroupColumn(p) {
            FeatureCard(
                R.drawable.ic_offline, Hue.dead, stringResource(if (on) R.string.dead_on_title else R.string.dead_mode),
                when { !on -> stringResource(R.string.dead_text); end != null -> stringResource(R.string.dead_on_until, Labels.time(ctx, end)); else -> stringResource(R.string.dead_on_text) },
                on, { DeadMode.set(ctx, it) },
            )
            Group(stringResource(R.string.dead_how_long)) {
                val left = if (end == null) 0 else ((end - System.currentTimeMillis()) / 60_000).toInt()
                // The choice made is found again from the time that is left.
                val chosen = when { !on -> -1; end == null -> 0; left < 60 -> 60; left < 180 -> 180; else -> 480 }
                Segments(
                    listOf(0 to stringResource(R.string.dead_always), 60 to Labels.delay(ctx, 60), 180 to Labels.delay(ctx, 180), 480 to Labels.delay(ctx, 480)), chosen, Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                ) { DeadMode.set(ctx, true, it) }
            }
            Group(stringResource(R.string.dead_who)) {
                Segments(
                    listOf(DeadPass.NOBODY to stringResource(R.string.dead_nobody), DeadPass.FAVOURITES to stringResource(R.string.tab_favourites), DeadPass.CONTACTS to stringResource(R.string.tab_contacts)), pass,
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                ) { s.deadPass.value = it }
                SwitchRow(stringResource(R.string.dead_repeat), s.deadRepeatedPass, stringResource(R.string.dead_repeat_text), R.drawable.ic_replay)
                InfoRow(stringResource(R.string.dead_emergency), stringResource(R.string.dead_emergency_text), R.drawable.ic_verified)
            }
            Group(stringResource(R.string.dead_message)) {
                SwitchRow(stringResource(R.string.dead_reply), s.deadReply, stringResource(R.string.dead_reply_text), R.drawable.ic_message)
                if (reply) {
                    NavRow(stringResource(R.string.dead_words), words.ifBlank { stringResource(R.string.dead_default_text) }, R.drawable.ic_edit, chevron = false) { write = true }
                    val own by s.quickReplies.flow.collectAsStateWithLifecycle()
                    own.ifEmpty { defaultReplies() }.take(4).filter { it != words }.forEach { r -> NavRow(r, null, null, chevron = false) { s.deadText.value = r } }
                }
            }
            Group(stringResource(R.string.dead_reach)) {
                NavRow(stringResource(R.string.w_add_widget), stringResource(R.string.w_dead_text), R.drawable.ic_widgets, chevron = false) { if (!Widgets.place(ctx, WidgetKind.DEAD)) messages.show(ctx.getString(R.string.w_by_hand)) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) NavRow(stringResource(R.string.dead_tile), stringResource(R.string.dead_tile_text), R.drawable.ic_layers, chevron = false) { addTile(ctx) }
                NavRow(stringResource(R.string.dead_refused), stringResource(R.string.dead_refused_text), R.drawable.ic_block) { nav.open(Dest.FILTERED) }
            }
        }
    }
    if (write) TextDialog(stringResource(R.string.dead_words), words.ifBlank { stringResource(R.string.dead_default_text) }, stringResource(R.string.message), { write = false }, multiline = true) { s.deadText.value = it.trim().take(300) }
}

@SuppressLint("NewApi")
private fun addTile(ctx: Context) {
    runCatching {
        ctx.getSystemService(StatusBarManager::class.java)?.requestAddTileService(ComponentName(ctx, DeadTile::class.java), ctx.getString(R.string.dead_mode), Icon.createWithResource(ctx, R.drawable.ic_offline), ctx.mainExecutor) {}
    }
}

/** At the top of the calls for as long as none can come in. */
@Composable
fun DeadBanner(onOpen: () -> Unit) {
    if (!rememberDead()) return
    val ctx = LocalContext.current
    val until by Graph.settings.deadUntil.flow.collectAsStateWithLifecycle()
    Surface(shape = MaterialTheme.shapes.extraLarge, color = Hue.dead, contentColor = Color.White, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().clickableRow(onClick = onOpen).padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(R.drawable.ic_offline, tint = Color.White)
            HSpace(14.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(stringResource(R.string.dead_on_title), style = MaterialTheme.typography.titleMedium)
                Text(until.toLongOrNull()?.let { stringResource(R.string.dead_on_until, Labels.time(ctx, it)) } ?: stringResource(R.string.dead_on_text), style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = { DeadMode.set(ctx, false) }) { Text(stringResource(R.string.turn_off), color = Color.White) }
        }
    }
}
