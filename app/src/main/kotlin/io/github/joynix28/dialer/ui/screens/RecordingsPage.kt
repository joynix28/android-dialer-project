// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lyo.callrec.recorder.Strategy
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ai.LocalEar
import io.github.joynix28.dialer.ai.Summaries
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.TextSearch
import io.github.joynix28.dialer.data.Recording
import io.github.joynix28.dialer.data.SummaryRow
import io.github.joynix28.dialer.desk.DeskMessages
import io.github.joynix28.dialer.recording.AppCalls
import io.github.joynix28.dialer.recording.Player
import io.github.joynix28.dialer.recording.PlayerUi
import io.github.joynix28.dialer.recording.RecordingFiles
import io.github.joynix28.dialer.system.Net
import io.github.joynix28.dialer.system.Notices
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.LocalCaller
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Avatar
import io.github.joynix28.dialer.ui.components.CardItem
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.SearchField
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.open
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Before the call id of a message that is to be heard, not only shown. */
const val PLAY_NOW = "play:"

/** @param messages only what callers left with the switchboard. @param first call id of the one to open, "" for none; @param at once it is played too. */
@Composable
fun RecordingsPage(nav: Navigator, messages: Boolean = false, first: String = "", at: Boolean = false) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val notes = LocalMessages.current
    val every by Graph.db.recordings.collectAsStateWithLifecycle(null)
    val all = remember(every, messages) { if (messages) every?.filter { it.method == DeskMessages.METHOD } else every }
    val fresh by Graph.settings.deskNew.flow.collectAsStateWithLifecycle()
    val player = remember { Player(ctx, scope) }
    val ui by player.ui.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var starred by rememberSaveable { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf(-1L) }
    var selected by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var delete by remember { mutableStateOf<List<Recording>>(emptyList()) }
    var exporting by remember { mutableStateOf<Recording?>(null) }
    DisposableEffect(player) { onDispose { player.release() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { player.pause() }
    BackHandler(selected.isNotEmpty()) { selected = emptyList() }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/*")) { uri ->
        val r = exporting
        exporting = null
        if (uri != null && r != null) scope.launch { notes.show(ctx.getString(if (RecordingFiles.export(ctx, r, uri)) R.string.exported else R.string.save_failed)) }
    }

    val summaries by Graph.db.summaries.collectAsStateWithLifecycle(emptyList())
    val states by Graph.summaries.states.collectAsStateWithLifecycle()
    var consent by remember { mutableStateOf<Recording?>(null) }
    fun summarise(r: Recording) {
        when {
            !LocalEar.on && Net.missing() -> Unit
            !Graph.summaries.ready() -> nav.open(Dest.SET_AI)
            !Graph.summaries.agreed() -> consent = r
            else -> Graph.summaries.request(r)
        }
    }
    consent?.let { r -> AiConsent({ consent = null }) { consent = null; Graph.settings.aiConsentSeen.value = true; Graph.summaries.request(r) } }
    // Opened from its notification: this one is unfolded, and counts as seen.
    var led by rememberSaveable { mutableStateOf(first.isEmpty()) }
    LaunchedEffect(all) { if (!led) all?.firstOrNull { it.callId == first }?.let { led = true; open = it.id; if (at) player.toggle(it) } }
    // Listened to from here on: nothing in the shade of the phone calls for it any more.
    LaunchedEffect(ui.id, ui.playing) { if (ui.playing) every?.firstOrNull { it.id == ui.id && it.method == DeskMessages.METHOD }?.let { Graph.desk.messages.heard(it.callId); Notices.hideMessage(ctx, it.callId) } }
    val list = all
    val shown = remember(list, query, starred) {
        list.orEmpty().filter { r -> (!starred || r.starred) && (query.isBlank() || TextSearch.matches((r.name ?: "") + " " + r.number + " " + Labels.number(r.number), query)) }
    }
    Page(
        if (selected.isEmpty()) stringResource(if (messages) R.string.desk_messages else R.string.recordings) else pluralStringResource(R.plurals.selected_n, selected.size, selected.size), onBack = nav::back,
        actions = {
            if (selected.isNotEmpty()) {
                val chosen = shown.filter { it.id in selected }
                IconAction(R.drawable.ic_share, R.string.share) { RecordingFiles.shareIntent(ctx, chosen)?.let { ctx.open(it) } }
                IconAction(R.drawable.ic_delete, R.string.delete) { delete = chosen }
            } else if (messages) IconAction(R.drawable.ic_settings, R.string.desk) { nav.open(Dest.DESK) } else IconAction(R.drawable.ic_settings, R.string.set_recording) { nav.open(Dest.SET_RECORDING) }
        },
    ) { p ->
        if (list == null) return@Page
        val days = remember(shown) { shown.groupBy { Labels.day(ctx, it.startedAt) }.toList() }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = p) {
            if (list.isEmpty()) item {
                if (messages) EmptyState(R.drawable.ic_voicemail, stringResource(R.string.desk_messages_none), stringResource(R.string.desk_messages_text), actionLabel = stringResource(R.string.desk), onAction = { nav.open(Dest.DESK) })
                else EmptyState(
                    R.drawable.ic_record, stringResource(R.string.recordings_empty_title), stringResource(R.string.recordings_empty_text),
                    actionLabel = stringResource(R.string.set_recording), onAction = { nav.open(Dest.SET_RECORDING) },
                )
            } else item {
                Column {
                    SearchField(query, { query = it }, stringResource(if (messages) R.string.desk_messages_search else R.string.search_recordings), Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                    Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Chip(stringResource(R.string.filter_all), !starred) { starred = false }
                        Chip(stringResource(R.string.filter_starred), starred) { starred = true }
                    }
                }
            }
            if (list.isNotEmpty() && shown.isEmpty()) item { EmptyState(R.drawable.ic_search, stringResource(R.string.nothing_found), stringResource(R.string.nothing_found_text)) }
            days.forEach { (day, l) ->
                item(key = day + l.first().id) { DayTitle(day) }
                itemsIndexed(l, key = { _, it -> it.id }) { i, r ->
                    CardItem(i == 0, i == l.lastIndex, Modifier.animateItem()) { RecordingItem(
                        r, r.callId in fresh, ui.takeIf { it.id == r.id }, expanded = open == r.id && selected.isEmpty(), selected = r.id in selected, player = player,
                        onClick = {
                            if (selected.isNotEmpty()) selected = if (r.id in selected) selected - r.id else selected + r.id
                            else open = if (open == r.id) -1 else r.id
                        },
                        onLong = { selected = if (r.id in selected) selected - r.id else selected + r.id },
                        onExport = {
                            exporting = r
                            export.launch(RecordingFiles.fileName(r))
                        },
                        onDelete = { delete = listOf(r) }, onPerson = { if (r.number.isNotBlank()) nav.open(Dest.NUMBER, r.number) },
                        summary = summaries.firstOrNull { it.callId == r.callId }, state = states[r.callId], onSummary = { if (summaries.any { it.callId == r.callId }) nav.open(Dest.SUMMARY, r.callId) else summarise(r) },
                    ) }
                }
            }
        }
    }
    if (delete.isNotEmpty()) ConfirmDialog(
        pluralStringResource(R.plurals.delete_recordings, delete.size, delete.size), stringResource(R.string.delete_recordings_text), stringResource(R.string.delete),
        danger = true, onDismiss = { delete = emptyList() },
    ) {
        val gone = delete
        delete = emptyList(); selected = emptyList()
        if (gone.any { it.id == ui.id }) player.release()
        gone.forEach { if (it.method == DeskMessages.METHOD) { Graph.desk.messages.heard(it.callId); Notices.hideMessage(ctx, it.callId) } }
        scope.launch { RecordingFiles.delete(ctx, gone) }
    }
}

@Composable
private fun RecordingItem(
    r: Recording, fresh: Boolean, playing: PlayerUi?, expanded: Boolean, selected: Boolean, player: Player,
    onClick: () -> Unit, onLong: () -> Unit, onExport: () -> Unit, onDelete: () -> Unit, onPerson: () -> Unit,
    summary: SummaryRow?, state: Summaries.State?, onSummary: () -> Unit,
) {
    val ctx = LocalContext.current
    val caller = LocalCaller.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    val title = r.name ?: Labels.number(r.number).ifBlank { stringResource(R.string.hidden_number) }
    Column(
        Modifier.fillMaxWidth().background(if (selected) c.primaryContainer else Color.Transparent).animateContentSize(),
    ) {
        Row(
            Modifier.fillMaxWidth().clickableRow(onLongClick = onLong, onLongClickLabel = stringResource(R.string.select), onClick = onClick)
                .padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val app = AppCalls.appOf(r.method)
            if (app != null) AppFace(app, 44.dp) else Avatar(r.name.orEmpty(), null, 44.dp)
            HSpace(14.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = if (fresh) FontWeight.Bold else null, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (fresh) { Box(Modifier.size(9.dp).clip(CircleShape).background(c.primary)); HSpace(6.dp) }
                    AppIcon(if (r.method == DeskMessages.METHOD) R.drawable.ic_voicemail else if (r.incoming) R.drawable.ic_call_received else R.drawable.ic_call_made, null, Modifier.size(16.dp), c.onSurfaceVariant)
                    HSpace(5.dp)
                    Text(Labels.time(ctx, r.startedAt) + ", " + Labels.clock(r.durationMs / 1000), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
                if (summary != null && summary.title.isNotBlank()) Text(summary.title, style = MaterialTheme.typography.bodyMedium, color = Hue.ai, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (r.starred) Box(Modifier.padding(horizontal = 6.dp)) { AppIcon(R.drawable.ic_star_fill, stringResource(R.string.filter_starred), Modifier.size(18.dp), c.primary) }
            FilledIconButton(onClick = { player.toggle(r) }, shape = CircleShape) {
                AppIcon(if (playing?.playing == true) R.drawable.ic_pause else R.drawable.ic_play_arrow, stringResource(if (playing?.playing == true) R.string.pause else R.string.play))
            }
        }
        if (expanded) {
            Column(Modifier.padding(start = 14.dp, end = 8.dp, bottom = 8.dp)) {
                Row(Modifier.fillMaxWidth().padding(end = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(enabled = state !is Summaries.State.Working, onClick = onSummary, modifier = Modifier.weight(1f)) {
                        if (state is Summaries.State.Working) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else AppIcon(R.drawable.ic_ai, modifier = Modifier.size(20.dp))
                        HSpace(8.dp)
                        Text(stringResource(if (state is Summaries.State.Working) R.string.summary_working else if (summary != null) R.string.summary_open else R.string.summary_button))
                    }
                }
                if (state is Summaries.State.Working) Text(state.part?.let { stringResource(R.string.ear_part, Labels.percent(ctx, it)) } ?: stringResource(R.string.summary_wait), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                if (state is Summaries.State.Failed) Text(why(ctx, state), style = MaterialTheme.typography.bodyMedium, color = c.error)
                val total = (playing?.durationMs?.takeIf { it > 0 } ?: r.durationMs.toInt()).coerceAtLeast(1)
                val at = playing?.positionMs ?: 0
                Slider(value = at.toFloat().coerceIn(0f, total.toFloat()), onValueChange = { player.seek(it.toInt()) }, valueRange = 0f..total.toFloat(), enabled = playing != null && !playing.error)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(Labels.clock(at / 1000L) + " / " + Labels.clock(total / 1000L), style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant, modifier = Modifier.weight(1f))
                    TextButton(onClick = { player.cycleSpeed() }) { Text(stringResource(R.string.speed_x, java.text.NumberFormat.getInstance().format(playing?.speed ?: 1f))) }
                }
                if (playing?.error == true) Text(stringResource(R.string.play_failed), style = MaterialTheme.typography.bodyMedium, color = c.error)
                val method = remember(r.method) { Strategy.entries.firstOrNull { it.name == r.method.substringBefore(':') }?.label }
                val size by produceState(0L, r.path) { value = withContext(Dispatchers.IO) { RecordingFiles.size(ctx, r.path) } }
                Text(
                    listOfNotNull(if (r.method == DeskMessages.METHOD) stringResource(R.string.desk_message_kind) else method?.let { stringResource(it) }, Labels.size(size, ctx)).joinToString(", "), style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    IconAction(if (r.starred) R.drawable.ic_star_fill else R.drawable.ic_star, if (r.starred) R.string.unstar else R.string.star) { scope.launch { Graph.db.starRecording(r.id, !r.starred) } }
                    IconAction(R.drawable.ic_share, R.string.share) { RecordingFiles.shareIntent(ctx, listOf(r))?.let { ctx.open(it) } }
                    IconAction(R.drawable.ic_download, R.string.export, onClick = onExport)
                    IconAction(R.drawable.ic_info, R.string.details, enabled = r.number.isNotBlank(), onClick = onPerson)
                    IconAction(R.drawable.ic_call, R.string.call_back, enabled = r.number.isNotBlank()) { caller.call(r.number) }
                    IconAction(R.drawable.ic_delete, R.string.delete, onClick = onDelete)
                }
            }
        }
    }
}
