// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.FilterStyle
import io.github.joynix28.dialer.core.FrenchNumbers
import io.github.joynix28.dialer.core.GlassLevel
import io.github.joynix28.dialer.core.KeypadSearch
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.Palette
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.RowStyle
import io.github.joynix28.dialer.core.TextSearch
import io.github.joynix28.dialer.data.CallKind
import io.github.joynix28.dialer.data.CallRow
import io.github.joynix28.dialer.data.Contact
import io.github.joynix28.dialer.data.Recording
import io.github.joynix28.dialer.data.Sim
import io.github.joynix28.dialer.desk.DeskMessages
import io.github.joynix28.dialer.spam.SpamPacks
import io.github.joynix28.dialer.system.Notices
import io.github.joynix28.dialer.telecom.Placer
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
import io.github.joynix28.dialer.ui.components.KeypadState
import io.github.joynix28.dialer.ui.components.ListToCome
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.LocalPageShift
import io.github.joynix28.dialer.ui.components.LocalShell
import io.github.joynix28.dialer.ui.components.LocalTabShown
import io.github.joynix28.dialer.ui.components.RemindSheet
import io.github.joynix28.dialer.ui.components.RoundAction
import io.github.joynix28.dialer.ui.components.SearchField
import io.github.joynix28.dialer.ui.components.SwipeRow
import io.github.joynix28.dialer.ui.components.TabHeader
import io.github.joynix28.dialer.ui.components.Tag
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.components.springy
import io.github.joynix28.dialer.ui.components.tabListPadding
import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.copy
import io.github.joynix28.dialer.ui.sendMessage
import io.github.joynix28.dialer.ui.theme.LocalLook
import io.github.joynix28.dialer.ui.theme.glassSource
import io.github.joynix28.dialer.ui.theme.homeBackdrop
import io.github.joynix28.dialer.ui.theme.rememberGlassState
import io.github.joynix28.dialer.ui.theme.rememberPersonShape
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class CallFilter(@StringRes val label: Int, @StringRes val empty: Int) {
    ALL(R.string.filter_all, R.string.calls_empty_title),
    MISSED(R.string.filter_missed, R.string.missed_empty),
    INCOMING(R.string.filter_incoming, R.string.filter_empty),
    OUTGOING(R.string.filter_outgoing, R.string.filter_empty),
    UNKNOWN(R.string.filter_unknown, R.string.filter_empty);

    fun keeps(r: CallRow): Boolean = when (this) {
        ALL -> true
        MISSED -> r.entry.kind == CallKind.MISSED
        INCOMING -> r.entry.kind == CallKind.INCOMING || r.entry.kind == CallKind.ANSWERED_ELSEWHERE
        OUTGOING -> r.entry.kind == CallKind.OUTGOING
        UNKNOWN -> r.name == null
    }
}

private sealed interface Line {
    data class Day(val epoch: Long, val millis: Long) : Line
    data class Call(val row: CallRow) : Line
}

/** Recent calls with the keypad docked under them. Typing filters people and past calls. */
@Composable
fun CallsTab(nav: Navigator, keypad: KeypadState, missedOnly: Boolean, onMissedOnly: (Boolean) -> Unit, onCall: () -> Unit) {
    val ctx = LocalContext.current
    val caller = LocalCaller.current
    val messages = LocalMessages.current
    val shell = LocalShell.current
    val scope = rememberCoroutineScope()
    val rows by Graph.recents.rows.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(CallFilter.ALL) }
    var simFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable { mutableStateOf(-1L) }
    var saving by rememberSaveable { mutableStateOf<String?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var panelHeight by remember { mutableIntStateOf(0) }
    var area by remember { mutableIntStateOf(0) }
    val hits = rememberHits(keypad.text, rows.orEmpty())
    var askDelete by remember { mutableStateOf(false) }
    var askClear by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val short by rememberUpdatedState(shell.short)
    val showKeypad = keypad.open && !searching && selected.isEmpty()
    val level by Graph.settings.glass.flow.collectAsStateWithLifecycle()
    val sheet = rememberGlassState(if (shell.short) GlassLevel.OFF else level)

    val resumed = rememberResumeCount()
    val shown = LocalTabShown.current
    LaunchedEffect(resumed, shown) { if (shown) { Graph.callLogs.markSeen(); Notices.cancelMissed(ctx) } }
    LaunchedEffect(missedOnly) { if (missedOnly) { filter = CallFilter.MISSED; keypad.open = false; onMissedOnly(false) } }
    LaunchedEffect(list) {
        // Scrolling means reading: get the keypad out of the way. The typed number stays as a filter.
        list.interactionSource.interactions.collect { if (it is DragInteraction.Start && !short) keypad.open = false }
    }
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.run { (visibleItemsInfo.lastOrNull()?.index ?: 0) > totalItemsCount - 30 } }
            .collect { if (it) Graph.callLogs.loadMore() }
    }
    LaunchedEffect(keypad.text) {
        if (Placer.actsAlone(keypad.text)) { val code = keypad.text; keypad.clear(); caller.call(code) }
    }
    BackHandler(enabled = shown && (selected.isNotEmpty() || searching || !keypad.empty)) {
        when {
            selected.isNotEmpty() -> selected = emptyList()
            searching -> { searching = false; query = "" }
            else -> keypad.clear()
        }
    }
    BackHandler(enabled = shown && showKeypad && keypad.full) { scope.launch { keypad.raise(false) } }
    LaunchedEffect(showKeypad) {
        if (!showKeypad) keypad.rise.set(0f) else if (Graph.settings.keypadFull.value && !shell.short) keypad.raise(true)
    }

    fun longKey(c: Char): Boolean = when {
        c == '0' -> { keypad.type('+'); true }
        c == '1' && keypad.empty -> {
            when (Placer.voicemail(ctx, keypad.line?.handle)) {
                Placer.Result.Done -> Unit
                else -> messages.show(ctx.getString(R.string.voicemail_none))
            }
            true
        }
        c == '*' && !keypad.empty -> { keypad.type(','); true }
        c == '#' && !keypad.empty -> { keypad.type(';'); true }
        c in '2'..'9' && keypad.empty -> {
            scope.launch {
                val d = withContext(Dispatchers.IO) { Graph.db.speedDialNow() }.firstOrNull { it.slot == c - '0' }
                if (d != null) caller.call(d.number) else nav.open(Dest.SPEED_DIAL, c - '0')
            }
            true
        }
        else -> false
    }

    fun openRow(r: CallRow) = when {
        r.contactId != null -> nav.show(Dest.CONTACT, r.contactId)
        !r.entry.hidden -> nav.show(Dest.NUMBER, r.entry.number)
        else -> messages.show(ctx.getString(R.string.hidden_explain))
    }

    val panel: @Composable (Modifier) -> Unit = { m ->
        KeypadPanel(
            keypad, side = shell.short, ownCallButton = shell.rail || shell.short, area = with(LocalDensity.current) { area.toDp() }, glass = sheet, hit = hits.firstOrNull(),
            onCall = onCall, onLong = ::longKey, onHide = { keypad.open = false }, onAddContact = { saving = keypad.text }, modifier = m,
        )
    }

    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxHeight().onSizeChanged { area = it.height }) {
            Column(Modifier.fillMaxSize().glassSource(sheet).homeBackdrop(LocalPageShift.current)) {
                AnimatedContent(
                    when { selected.isNotEmpty() -> 1; searching -> 2; else -> 0 }, label = "header",
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
                ) { mode ->
                    when (mode) {
                        1 -> SelectionHeader(
                            count = selected.size,
                            onClose = { selected = emptyList() },
                            onAll = { selected = rows.orEmpty().filter { filter.keeps(it) }.map { it.key } },
                            onCopy = rows.orEmpty().singleOrNull { listOf(it.key) == selected }?.takeIf { !it.entry.hidden }?.let { r ->
                                { ctx.copy(r.entry.number); selected = emptyList() }
                            },
                            onDelete = { askDelete = true },
                        )
                        2 -> TabHeader("") {
                            SearchField(
                                query, { query = it }, stringResource(R.string.search_hint), autoFocus = true,
                                modifier = Modifier.padding(end = 4.dp).widthIn(max = 560.dp).weight(1f, fill = false),
                            )
                            IconAction(R.drawable.ic_close, R.string.close) { searching = false; query = "" }
                        }
                        else -> TabHeader(stringResource(R.string.tab_calls)) {
                            val one by Graph.settings.filterStyle.flow.collectAsStateWithLifecycle()
                            if (one == FilterStyle.BUTTON) FilterButton(filter) { filter = it; scope.launch { list.scrollToItem(0) } }
                            IconAction(R.drawable.ic_search, R.string.search) { searching = true }
                            CallsMenu(nav, canClear = !rows.isNullOrEmpty()) { askClear = true }
                        }
                    }
                }
                when {
                    searching -> SearchResults(query, rows.orEmpty(), nav, ::openRow)
                    !keypad.empty -> DialResults(keypad, showKeypad, panelHeight, hits, nav, list) { saving = it }
                    else -> {
                        val sims = rememberManySims()
                        Filters(filter, sims.values.toList(), simFilter, { simFilter = it }) { filter = it; scope.launch { list.scrollToItem(0) } }
                        RecentList(
                            rows, filter, simFilter, sims, selected, expanded, list, bottom = if (showKeypad && !shell.short) panelHeight else 0, onDead = { nav.open(Dest.DEAD) },
                            onOpen = { r ->
                                when {
                                    selected.isNotEmpty() -> selected = selected.toggled(r.key)
                                    Graph.settings.tapToCall.value && !r.entry.hidden -> caller.call(r.entry.number)
                                    // Side by side, the page opens next to the list: nothing to unfold.
                                    shell.panes || r.entry.hidden -> openRow(r)
                                    else -> expanded = if (expanded == r.key) -1 else r.key
                                }
                            },
                            onLong = { selected = selected.toggled(it.key) },
                            onCall = { caller.call(it.entry.number) },
                            onMessage = { nav.open(Dest.MESSAGES, PLAY_NOW + it) },
                            actions = { r -> CallActions(r, nav, { openRow(r) }) { saving = r.entry.number } },
                        )
                    }
                }
            }
            if (!shell.short) {
                // Fully qualified: the RowScope version would be picked otherwise.
                androidx.compose.animation.AnimatedVisibility(
                    showKeypad, Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically(tween(260)) { it }, exit = slideOutVertically(tween(220)) { it },
                ) { panel(Modifier.fillMaxWidth().onSizeChanged { if (keypad.rise.value == 0f) panelHeight = it.height }) }
            }
        }
        if (shell.short && showKeypad) panel(Modifier.width(330.dp).fillMaxHeight())
    }

    saving?.let { n -> QuickSaveSheet(n, { saving = null }, { nav.open(Dest.EDIT_CONTACT, "new:$n") }) { id -> keypad.clear(); nav.show(Dest.CONTACT, id) } }
    if (askDelete) {
        val ids = remember(selected) { rows.orEmpty().filter { it.key in selected }.flatMap { r -> r.group.entries.map { it.id } } }
        ConfirmDialog(
            pluralStringResource(R.plurals.delete_calls, ids.size, ids.size), stringResource(R.string.delete_calls_text),
            stringResource(R.string.delete), danger = true, onDismiss = { askDelete = false },
        ) {
            askDelete = false
            selected = emptyList()
            scope.launch { Graph.callLogs.delete(ids) }
        }
    }
    if (askClear) {
        ConfirmDialog(
            stringResource(R.string.clear_log), stringResource(R.string.clear_log_text), stringResource(R.string.delete), danger = true,
            onDismiss = { askClear = false },
        ) { askClear = false; scope.launch { Graph.callLogs.clear() } }
    }
}

private fun List<Long>.toggled(k: Long): List<Long> = if (k in this) this - k else this + k

@Composable
private fun SelectionHeader(count: Int, onClose: () -> Unit, onAll: () -> Unit, onCopy: (() -> Unit)?, onDelete: () -> Unit) {
    TabHeader(pluralStringResource(R.plurals.selected_n, count, count)) {
        if (onCopy != null) IconAction(R.drawable.ic_content_copy, R.string.copy_number, onClick = onCopy)
        IconAction(R.drawable.ic_check, R.string.select_all, onClick = onAll)
        IconAction(R.drawable.ic_delete, R.string.delete, onClick = onDelete)
        IconAction(R.drawable.ic_close, R.string.close, onClick = onClose)
    }
}

@Composable
private fun CallsMenu(nav: Navigator, canClear: Boolean, onClear: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(R.drawable.ic_more_vert, R.string.more_options) { open = true }
        DropdownMenu(open, { open = false }, Modifier.taps()) {
            @Composable fun entry(icon: Int, label: Int, action: () -> Unit) = DropdownMenuItem(
                text = { Text(stringResource(label)) }, leadingIcon = { AppIcon(icon) }, onClick = { open = false; action() },
            )
            entry(R.drawable.ic_block, R.string.my_rules) { nav.open(Dest.RULES) }
            entry(R.drawable.ic_shield, R.string.filtered_calls) { nav.open(Dest.FILTERED) }
            entry(R.drawable.ic_record, R.string.recordings) { nav.open(Dest.RECORDINGS) }
            entry(R.drawable.ic_speed_dial, R.string.speed_dial) { nav.open(Dest.SPEED_DIAL) }
            if (canClear) entry(R.drawable.ic_delete, R.string.clear_log, onClear)
            entry(R.drawable.ic_settings, R.string.settings) { nav.open(Dest.SET_CALLS) }
        }
    }
}

/** The same choice behind one button, for a lighter screen. */
@Composable
private fun FilterButton(value: CallFilter, onPick: (CallFilter) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(R.drawable.ic_tune, R.string.filter_calls, tint = if (value == CallFilter.ALL) Color.Unspecified else MaterialTheme.colorScheme.primary) { open = true }
        DropdownMenu(open, { open = false }, Modifier.taps()) {
            CallFilter.entries.forEach { f -> DropdownMenuItem(text = { Text(stringResource(f.label)) }, onClick = { open = false; onPick(f) }, trailingIcon = { if (f == value) AppIcon(R.drawable.ic_check, stringResource(R.string.selected_item)) }) }
        }
    }
}

@Composable
private fun Filters(value: CallFilter, sims: List<Sim>, sim: String?, onSim: (String?) -> Unit, onPick: (CallFilter) -> Unit) {
    val style by Graph.settings.filterStyle.flow.collectAsStateWithLifecycle()
    val one = style == FilterStyle.BUTTON
    // Behind the button, only what is sorted out now is worth a line, and a touch ends it.
    if (one && value == CallFilter.ALL && sims.isEmpty()) return
    LazyRow(
        Modifier.fillMaxWidth().padding(bottom = 2.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(if (one) listOf(value) - CallFilter.ALL else CallFilter.entries, key = { it.name }) { f -> Chip(stringResource(f.label), f == value) { onPick(if (one) CallFilter.ALL else f) } }
        items(sims, key = { "sim" + it.id }) { l -> Chip(l.label, l.id == sim, { SimBadge(l) }) { onSim(if (l.id == sim) null else l.id) } }
    }
}

/** 36 dp to the eye, 48 dp to the finger. */
@Composable
fun Chip(text: String, selected: Boolean, icon: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.heightIn(min = 48.dp).springy(0.07f).clip(CircleShape).selectable(selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.clip(CircleShape).background(if (selected) c.primary else c.surfaceContainer).padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            icon?.invoke()
            Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) c.onPrimary else c.onSurface, maxLines = 1)
        }
    }
}

@Composable
fun DayTitle(text: String) = Text(
    text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 28.dp, end = 20.dp, top = 18.dp, bottom = 8.dp).semantics { heading() },
)

@Composable
private fun RecentList(
    rows: List<CallRow>?, filter: CallFilter, sim: String?, sims: Map<String, Sim>, selected: List<Long>, expanded: Long, state: androidx.compose.foundation.lazy.LazyListState, bottom: Int,
    onOpen: (CallRow) -> Unit, onLong: (CallRow) -> Unit, onCall: (CallRow) -> Unit, onDead: () -> Unit, onMessage: (String) -> Unit, actions: @Composable (CallRow) -> Unit,
) {
    val ctx = LocalContext.current
    val ask = rememberPermissionRequest()
    // What was left with the switchboard is shown with its call.
    val left by remember { Graph.desk.messages.all }.collectAsStateWithLifecycle(emptyList())
    val fresh by Graph.settings.deskNew.flow.collectAsStateWithLifecycle()
    val iso = remember { Graph.sims.countryIso }
    val messages = remember(left) { DeskMessages.byCaller(left, iso) }
    val padding = tabListPadding(with(LocalDensity.current) { bottom.toDp() })
    // Tells Android when the app is of use, and not only on screen: it learns what to have ready next time.
    ReportDrawnWhen { rows != null }
    if (rows == null) { ListToCome(); return }
    val lines = remember(rows, filter, sim) {
        val zone = ZoneId.systemDefault()
        val out = ArrayList<Line>(rows.size + 30)
        var day = Long.MIN_VALUE
        for (r in rows) {
            if (!filter.keeps(r) || (sim != null && r.entry.accountId != sim)) continue
            val d = Instant.ofEpochMilli(r.entry.dateMillis).atZone(zone).toLocalDate().toEpochDay()
            if (d != day) { day = d; out += Line.Day(d, r.entry.dateMillis) }
            out += Line.Call(r)
        }
        out
    }
    Column(Modifier.fillMaxSize()) {
    // Above the list, not in it: it stays in sight.
    DeadBanner(onDead)
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state, contentPadding = padding) {
        // Never quite empty: a list whose first item has no height starts at the second, and stays there when it grows.
        item(key = "setup", contentType = "setup") { Column(Modifier.heightIn(min = 1.dp)) { SetupBanner() } }
        if (lines.isEmpty()) item(key = "empty", contentType = "empty") {
            when {
                !Graph.callLogs.canRead -> EmptyState(
                    R.drawable.ic_history, stringResource(R.string.calls_locked_title), stringResource(R.string.calls_locked_text),
                    actionLabel = stringResource(R.string.allow),
                    onAction = { ask(listOf(android.Manifest.permission.READ_CALL_LOG, android.Manifest.permission.WRITE_CALL_LOG)) },
                )
                else -> EmptyState(R.drawable.ic_history, stringResource(filter.empty), stringResource(R.string.calls_empty_text))
            }
        }
        itemsIndexed(
            lines, key = { _, it -> if (it is Line.Call) it.row.key else "d" + (it as Line.Day).epoch }, contentType = { _, it -> it is Line.Call },
        ) { i, l ->
            when (l) {
                is Line.Day -> DayTitle(Labels.day(ctx, l.millis))
                is Line.Call -> CardItem(lines.getOrNull(i - 1) !is Line.Call, lines.getOrNull(i + 1) !is Line.Call, Modifier.animateItem()) {
                    val said = if (messages.isEmpty()) null else remember(l.row, messages) { DeskMessages.leftIn(l.row.group, messages, iso) }
                    CallItem(l.row, l.row.key in selected, selected.isNotEmpty(), sims, { onOpen(l.row) }, { onLong(l.row) }, { onCall(l.row) }, said = said, new = said?.callId in fresh)
                    androidx.compose.animation.AnimatedVisibility(expanded == l.row.key && selected.isEmpty()) {
                        Column { if (said != null) ActionLine(R.drawable.ic_play_arrow, stringResource(R.string.desk_play_message)) { onMessage(said.callId) }; actions(l.row) }
                    }
                }
            }
        }
    }
    }
}

/** Lines of the phone by account id; empty when there is only one, since naming it would say nothing. */
@Composable
fun rememberManySims(): Map<String, Sim> {
    val resumed = rememberResumeCount()
    val m by produceState(emptyMap<String, Sim>(), resumed) {
        value = withContext(Dispatchers.IO) { Graph.sims.list() }.let { l -> if (l.size > 1) l.associateBy { it.id } else emptyMap() }
    }
    return m
}

/** @param said the message left during this call, @param new nobody listened to it yet. */
@Composable
fun CallItem(
    r: CallRow, selected: Boolean, selecting: Boolean, sims: Map<String, Sim>,
    onOpen: () -> Unit, onLong: () -> Unit, onCall: () -> Unit, modifier: Modifier = Modifier, said: Recording? = null, new: Boolean = false,
) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val look = LocalLook.current
    val e = r.entry
    val missed = e.kind == CallKind.MISSED
    // A name, a direction, an hour: the button to call back is then in what the row opens.
    val light = look.rows == RowStyle.LIGHT
    val title = r.name ?: if (e.hidden) stringResource(R.string.hidden_number) else remember(e.number) { Labels.number(e.number) }
    SwipeRow(!e.hidden && !selecting, onCall, { ctx.sendMessage(e.number) }, modifier) {
        Row(
            Modifier.fillMaxWidth().background(if (selected) c.primaryContainer else Color.Transparent)
                .clickableRow(onLongClick = onLong, onLongClickLabel = stringResource(R.string.select), onClick = onOpen)
                .heightIn(min = 68.dp + look.room * 2).padding(start = if (look.photos) 14.dp else 18.dp, end = 6.dp, top = 8.dp + look.room / 2, bottom = 8.dp + look.room / 2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (look.photos || selected) Box {
                val side = 46.dp + look.room
                if (look.photos) Avatar(r.name.orEmpty(), r.photoUri, side)
                if (selected) {
                    Box(Modifier.size(side).clip(rememberPersonShape()).background(c.primary), contentAlignment = Alignment.Center) {
                        AppIcon(R.drawable.ic_check, stringResource(R.string.selected_item), tint = c.onPrimary)
                    }
                }
            }
            if (look.photos || selected) HSpace(14.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (missed) c.error else c.onSurface, modifier = Modifier.weight(1f, fill = false),
                    )
                    if (r.group.count > 1) Text("  ${r.group.count}", style = MaterialTheme.typography.labelLarge, color = c.onSurfaceVariant)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    AppIcon(kindIcon(e.kind), stringResource(Labels.kind(e.kind)), Modifier.size(16.dp), if (missed) c.error else c.onSurfaceVariant)
                    HSpace(5.dp)
                    val country = if (r.name == null && !e.hidden) remember(e.number) { Labels.country(ctx, e.number) } else null
                    val line = listOf(r.label.ifBlank { country ?: e.location.orEmpty() }, if (light) "" else Labels.time(ctx, e.dateMillis)).filter { it.isNotBlank() }.joinToString(", ")
                    Text(line, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    sims[e.accountId]?.let { HSpace(6.dp); SimBadge(it) }
                    said?.let { m ->
                        HSpace(6.dp)
                        val ink = if (new) c.onPrimary else c.onSecondaryContainer
                        Row(Modifier.clip(CircleShape).background(if (new) c.primary else c.secondaryContainer).padding(horizontal = 7.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(R.drawable.ic_voicemail, stringResource(R.string.desk_message), Modifier.size(14.dp), ink)
                            HSpace(4.dp)
                            Text(Labels.clock((m.durationMs / 1000).coerceAtLeast(1)), style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1)
                        }
                    }
                    r.packId?.takeIf { it != SpamPacks.FR_GENERAL_INTEREST }?.let {
                        HSpace(6.dp)
                        Tag(stringResource(Labels.packTag(it)), color = c.errorContainer, onColor = c.onErrorContainer)
                    }
                }
            }
            if (light) Text(Labels.time(ctx, e.dateMillis), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(start = 10.dp, end = 10.dp))
            else if (!e.hidden && !selecting) {
                val label = stringResource(R.string.call_someone, title)
                androidx.compose.material3.IconButton(onClick = onCall) { AppIcon(R.drawable.ic_call, label, tint = c.primary) }
            }
        }
    }
}

/** What people do after looking at a call, without leaving the list. */
@Composable
private fun CallActions(r: CallRow, nav: Navigator, onDetails: () -> Unit, onSave: () -> Unit) {
    val ctx = LocalContext.current
    val number = r.entry.number
    val known = r.contactId != null
    val caller = LocalCaller.current
    var remind by remember { mutableStateOf(false) }
    val (blocked, setBlocked) = rememberBlocked(number)
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        val m = Modifier.weight(1f)
        if (LocalLook.current.rows == RowStyle.LIGHT) RoundAction(R.drawable.ic_call, stringResource(R.string.call), m) { caller.call(number) }
        RoundAction(R.drawable.ic_message, stringResource(R.string.message), m) { ctx.sendMessage(number) }
        if (known) RoundAction(R.drawable.ic_person, stringResource(R.string.contact_card), m, onClick = onDetails)
        else RoundAction(R.drawable.ic_person_add, stringResource(R.string.add), m, onClick = onSave)
        RoundAction(R.drawable.ic_history, stringResource(R.string.history), m) { nav.open(Dest.HISTORY, if (known) "c:${r.contactId}" else "n:$number") }
        RoundAction(R.drawable.ic_schedule, stringResource(R.string.remind_me), m) { remind = true }
        if (!known) RoundAction(
            if (blocked) R.drawable.ic_check else R.drawable.ic_block, stringResource(if (blocked) R.string.unblock else R.string.block), m, tint = MaterialTheme.colorScheme.error,
        ) { setBlocked(!blocked) }
    }
    if (remind) RemindSheet(number, r.name, { remind = false })
}

/** Number of the SIM in the colour chosen for it in Android. */
@Composable
fun SimBadge(s: Sim) {
    val fill = remember(s.color) { Color(Palette.readable(s.color or (0xFF shl 24), 0xFFFFFFFF.toInt(), 0xFF000000.toInt())) }
    Box(Modifier.size(width = 16.dp, height = 18.dp).clip(RoundedCornerShape(4.dp)).background(fill), contentAlignment = Alignment.Center) {
        Text(s.position.toString(), style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}

fun kindIcon(k: CallKind): Int = when (k) {
    CallKind.OUTGOING -> R.drawable.ic_call_made
    CallKind.MISSED, CallKind.REJECTED -> R.drawable.ic_call_missed
    CallKind.BLOCKED -> R.drawable.ic_block
    CallKind.VOICEMAIL -> R.drawable.ic_voicemail
    CallKind.INCOMING, CallKind.ANSWERED_ELSEWHERE -> R.drawable.ic_call_received
}

// --- While dialling

@Composable
private fun rememberHits(text: String, rows: List<CallRow>): List<KeypadSearch.Hit> {
    val contacts by Graph.contacts.all.collectAsStateWithLifecycle()
    val hits by produceState(emptyList<KeypadSearch.Hit>(), text, contacts, rows) {
        value = if (text.isEmpty()) emptyList() else withContext(Dispatchers.Default) {
            val unknown = rows.asSequence().filter { it.name == null && !it.entry.hidden }.map { it.entry.number }.distinct().toList()
            KeypadSearch.run(text, contacts.orEmpty(), unknown, Graph.sims.countryIso)
        }
    }
    return hits
}

@Composable
private fun DialResults(
    keypad: KeypadState, keypadShown: Boolean, panelHeight: Int, hits: List<KeypadSearch.Hit>, nav: Navigator, state: androidx.compose.foundation.lazy.LazyListState,
    onSave: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val caller = LocalCaller.current
    val shell = LocalShell.current
    val iso = remember { Graph.sims.countryIso }
    val text = keypad.text
    LaunchedEffect(text) { state.scrollToItem(0) }
    val known = hits.any { it.contactId != null && PhoneNumbers.same(it.number, text, iso) }
    val about = remember(text) { if (text.length < 2) null else Labels.special(ctx, text) ?: Labels.country(ctx, text) }
    val bottom = if (keypadShown && !shell.short) with(LocalDensity.current) { panelHeight.toDp() } else 0.dp
    if (!keypadShown) {
        // The number still filters the list although the keypad is hidden: say so, and let it go.
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip(PhoneNumbers.typed(text, iso), true) { keypad.open = true }
            IconAction(R.drawable.ic_close, R.string.clear) { keypad.clear() }
        }
    }
    LazyColumn(Modifier.fillMaxSize(), state, contentPadding = tabListPadding(bottom)) {
        if (about != null) item(key = "about") {
            val costly = remember(text) { FrenchNumbers.price(PhoneNumbers.national(text, iso))?.expensive == true && iso == "FR" }
            val c = MaterialTheme.colorScheme
            Row(
                Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp).fillMaxWidth().clip(MaterialTheme.shapes.large).background(if (costly) c.errorContainer else c.primaryContainer)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val ink = if (costly) c.onErrorContainer else c.onPrimaryContainer
                AppIcon(if (costly) R.drawable.ic_euro else R.drawable.ic_info, tint = ink)
                Text(about, style = MaterialTheme.typography.bodyMedium, color = ink)
            }
        }
        itemsIndexed(hits, key = { _, h -> "${h.contactId}|${h.number}" }) { i, h ->
            val shown = remember(h.number) { Labels.number(h.number) }
            val number = highlighted(shown, listOfNotNull(KeypadSearch.digitRange(shown, text).takeIf { h.nameRanges.isEmpty() && h.company.isEmpty() }))
            CardItem(i == 0, i == hits.lastIndex, Modifier.animateItem()) {
                PersonRow(
                    name = h.name.orEmpty(), photoUri = h.photoUri,
                    title = if (h.name != null) highlighted(h.name, h.nameRanges) else number,
                    text = if (h.name != null) buildAnnotatedString { (h.company.ifBlank { h.label }).takeIf { it.isNotBlank() }?.let { append("$it, ") }; append(number) } else null,
                    onClick = { caller.call(h.number, keypad.line) }, clickLabel = stringResource(R.string.call),
                ) {
                    IconAction(R.drawable.ic_info, R.string.details) {
                        if (h.contactId != null) nav.show(Dest.CONTACT, h.contactId) else nav.show(Dest.NUMBER, h.number)
                    }
                }
            }
        }
        if (!known && !PhoneNumbers.isServiceCode(text) && text.length >= 3) {
            item(key = "actions") {
                Column(Modifier.padding(top = 4.dp)) {
                    ActionLine(R.drawable.ic_person_add, stringResource(R.string.new_contact)) { onSave(text) }
                    ActionLine(R.drawable.ic_person, stringResource(R.string.add_to_contact)) { nav.open(Dest.PICK_CONTACT, text) }
                    ActionLine(R.drawable.ic_message, stringResource(R.string.send_message)) { ctx.sendMessage(text) }
                }
            }
        }
    }
}

@Composable
fun ActionLine(icon: Int, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickableRow(onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 26.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) { AppIcon(icon, tint = MaterialTheme.colorScheme.primary) }
        HSpace(14.dp)
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
fun highlighted(text: String, ranges: List<IntRange>): AnnotatedString {
    val color = MaterialTheme.colorScheme.primary
    return remember(text, ranges, color) {
        buildAnnotatedString {
            append(text)
            for (r in ranges) if (r.first >= 0 && r.last < text.length) addStyle(SpanStyle(color = color, fontWeight = FontWeight.Bold), r.first, r.last + 1)
        }
    }
}

/** Person or number in a flat list. */
@Composable
fun PersonRow(
    name: String, photoUri: String?, title: AnnotatedString, text: AnnotatedString?, onClick: () -> Unit, modifier: Modifier = Modifier,
    clickLabel: String? = null, onLong: (() -> Unit)? = null, selected: Boolean = false, trailing: @Composable () -> Unit = {},
) {
    val look = LocalLook.current
    Row(
        modifier.fillMaxWidth().background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
            .clickableRow(onClickLabel = clickLabel, onLongClick = onLong, onLongClickLabel = if (onLong != null) stringResource(R.string.select) else null, onClick = onClick)
            .heightIn(min = 66.dp + look.room * 2).padding(start = if (look.photos) 14.dp else 18.dp, end = 6.dp, top = 7.dp + look.room / 2, bottom = 7.dp + look.room / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (look.photos || selected) {
            val side = 46.dp + look.room
            if (selected) Box(Modifier.size(side).clip(rememberPersonShape()).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) { AppIcon(R.drawable.ic_check, stringResource(R.string.selected_item), tint = MaterialTheme.colorScheme.onPrimary) }
            else Avatar(name, photoUri, side)
            HSpace(14.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (text != null) {
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing()
    }
}

// --- Search by text

@Composable
private fun SearchResults(query: String, rows: List<CallRow>, nav: Navigator, onRow: (CallRow) -> Unit) {
    val caller = LocalCaller.current
    val contacts by Graph.contacts.all.collectAsStateWithLifecycle()
    val sims = rememberManySims()
    val found by produceState(emptyList<Contact>() to emptyList<CallRow>(), query, contacts, rows) {
        value = withContext(Dispatchers.Default) {
            if (query.isBlank()) return@withContext emptyList<Contact>() to emptyList()
            val people = contacts.orEmpty().filter { matches(it, query) }.take(100)
            val digits = PhoneNumbers.digits(query)
            val calls = rows.asSequence().filter { r ->
                (r.name != null && TextSearch.matches(r.name, query)) ||
                    (digits.length >= 2 && !r.entry.hidden && digits in PhoneNumbers.national(r.entry.number, Graph.sims.countryIso))
            }.distinctBy { it.contactId ?: it.entry.number }.take(100).toList()
            people to calls
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = tabListPadding()) {
        if (query.isNotBlank() && found.first.isEmpty() && found.second.isEmpty()) {
            item { EmptyState(R.drawable.ic_search, stringResource(R.string.nothing_found), stringResource(R.string.nothing_found_text)) }
        }
        if (found.first.isNotEmpty()) {
            item { DayTitle(stringResource(R.string.tab_contacts)) }
            itemsIndexed(found.first, key = { _, it -> it.id }) { i, c ->
                CardItem(i == 0, i == found.first.lastIndex) { ContactRow(c, { nav.show(Dest.CONTACT, c.id) }, { c.mainNumber?.let { caller.call(it) } }) }
            }
        }
        if (found.second.isNotEmpty()) {
            item { DayTitle(stringResource(R.string.tab_calls)) }
            itemsIndexed(found.second, key = { _, it -> "c" + it.key }) { i, r ->
                CardItem(i == 0, i == found.second.lastIndex) { CallItem(r, false, false, sims, { onRow(r) }, {}, { caller.call(r.entry.number) }) }
            }
        }
    }
}

fun matches(c: Contact, query: String): Boolean {
    if (TextSearch.matches(if (c.company.isBlank()) c.name else c.name + " " + c.company, query)) return true
    val d = PhoneNumbers.digits(query)
    return d.length >= 2 && c.phones.any { d in PhoneNumbers.digits(it.number) || d in PhoneNumbers.national(it.number, Graph.sims.countryIso) }
}
