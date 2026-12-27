// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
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
import io.github.joynix28.dialer.core.KeypadSearch
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.TextSearch
import io.github.joynix28.dialer.data.CallKind
import io.github.joynix28.dialer.data.CallRow
import io.github.joynix28.dialer.data.Contact
import io.github.joynix28.dialer.spam.SpamPacks
import io.github.joynix28.dialer.system.Notices
import io.github.joynix28.dialer.telecom.Placer
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.LocalCaller
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Avatar
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.KeypadState
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.LocalShell
import io.github.joynix28.dialer.ui.components.SearchField
import io.github.joynix28.dialer.ui.components.TabHeader
import io.github.joynix28.dialer.ui.components.Tag
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.components.tabListPadding
import io.github.joynix28.dialer.ui.copy
import io.github.joynix28.dialer.ui.sendMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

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
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    var panelHeight by remember { mutableIntStateOf(0) }
    var askDelete by remember { mutableStateOf(false) }
    var askClear by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val short by rememberUpdatedState(shell.short)
    val showKeypad = keypad.open && !searching && selected.isEmpty()

    val resumed = rememberResumeCount()
    LaunchedEffect(resumed) { Graph.callLogs.markSeen(); Notices.cancelMissed(ctx) }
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
    BackHandler(enabled = selected.isNotEmpty() || searching || !keypad.empty) {
        when {
            selected.isNotEmpty() -> selected = emptyList()
            searching -> { searching = false; query = "" }
            else -> keypad.clear()
        }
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
            keypad, side = shell.short, ownCallButton = shell.rail || shell.short, onCall = onCall, onLong = ::longKey,
            onHide = { keypad.open = false }, onAddContact = { nav.open(Dest.EDIT_CONTACT, "new:" + keypad.text) }, modifier = m,
        )
    }

    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Column(Modifier.fillMaxSize()) {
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
                            IconAction(R.drawable.ic_search, R.string.search) { searching = true }
                            CallsMenu(nav, canClear = !rows.isNullOrEmpty()) { askClear = true }
                        }
                    }
                }
                when {
                    searching -> SearchResults(query, rows.orEmpty(), nav, ::openRow)
                    !keypad.empty -> DialResults(keypad, showKeypad, panelHeight, rows.orEmpty(), nav, list)
                    else -> {
                        Filters(filter) { filter = it; scope.launch { list.scrollToItem(0) } }
                        RecentList(
                            rows, filter, selected, list, bottom = if (showKeypad && !shell.short) panelHeight else 0,
                            onOpen = { r ->
                                when {
                                    selected.isNotEmpty() -> selected = selected.toggled(r.key)
                                    Graph.settings.tapToCall.value && !r.entry.hidden -> caller.call(r.entry.number)
                                    else -> openRow(r)
                                }
                            },
                            onLong = { selected = selected.toggled(it.key) },
                            onCall = { caller.call(it.entry.number) },
                        )
                    }
                }
            }
            if (!shell.short) {
                // Fully qualified: the RowScope version would be picked otherwise.
                androidx.compose.animation.AnimatedVisibility(
                    showKeypad, Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically(tween(260)) { it }, exit = slideOutVertically(tween(220)) { it },
                ) { panel(Modifier.fillMaxWidth().onSizeChanged { panelHeight = it.height }) }
            }
        }
        if (shell.short && showKeypad) panel(Modifier.width(330.dp).fillMaxHeight())
    }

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
        DropdownMenu(open, { open = false }) {
            @Composable fun entry(icon: Int, label: Int, action: () -> Unit) = DropdownMenuItem(
                text = { Text(stringResource(label)) }, leadingIcon = { AppIcon(icon) }, onClick = { open = false; action() },
            )
            entry(R.drawable.ic_shield, R.string.filtered_calls) { nav.open(Dest.FILTERED) }
            entry(R.drawable.ic_record, R.string.recordings) { nav.open(Dest.RECORDINGS) }
            entry(R.drawable.ic_speed_dial, R.string.speed_dial) { nav.open(Dest.SPEED_DIAL) }
            if (canClear) entry(R.drawable.ic_delete, R.string.clear_log, onClear)
        }
    }
}

@Composable
private fun Filters(value: CallFilter, onPick: (CallFilter) -> Unit) {
    LazyRow(
        Modifier.fillMaxWidth().padding(bottom = 2.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(CallFilter.entries, key = { it.name }) { f -> Chip(stringResource(f.label), f == value) { onPick(f) } }
    }
}

/** 36 dp to the eye, 48 dp to the finger. */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier.heightIn(min = 48.dp).clip(CircleShape).selectable(selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, style = MaterialTheme.typography.labelLarge, color = if (selected) c.background else c.onSurface, maxLines = 1,
            modifier = Modifier.clip(CircleShape).background(if (selected) c.onSurface else c.surfaceContainerHigh).padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
fun DayTitle(text: String) = Text(
    text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp).semantics { heading() },
)

@Composable
private fun RecentList(
    rows: List<CallRow>?, filter: CallFilter, selected: List<Long>, state: androidx.compose.foundation.lazy.LazyListState, bottom: Int,
    onOpen: (CallRow) -> Unit, onLong: (CallRow) -> Unit, onCall: (CallRow) -> Unit,
) {
    val ctx = LocalContext.current
    val ask = rememberPermissionRequest()
    val padding = tabListPadding(with(LocalDensity.current) { bottom.toDp() })
    if (rows == null) {
        Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val lines = remember(rows, filter) {
        val zone = ZoneId.systemDefault()
        val out = ArrayList<Line>(rows.size + 30)
        var day = Long.MIN_VALUE
        for (r in rows) {
            if (!filter.keeps(r)) continue
            val d = Instant.ofEpochMilli(r.entry.dateMillis).atZone(zone).toLocalDate().toEpochDay()
            if (d != day) { day = d; out += Line.Day(d, r.entry.dateMillis) }
            out += Line.Call(r)
        }
        out
    }
    val manySims = rememberManySims()
    LazyColumn(Modifier.fillMaxSize(), state, contentPadding = padding) {
        item(key = "setup", contentType = "setup") { SetupBanner() }
        if (lines.isEmpty()) item(key = "empty") {
            when {
                !Graph.callLogs.canRead -> EmptyState(
                    R.drawable.ic_history, stringResource(R.string.calls_locked_title), stringResource(R.string.calls_locked_text),
                    actionLabel = stringResource(R.string.allow),
                    onAction = { ask(listOf(android.Manifest.permission.READ_CALL_LOG, android.Manifest.permission.WRITE_CALL_LOG)) },
                )
                else -> EmptyState(R.drawable.ic_history, stringResource(filter.empty), stringResource(R.string.calls_empty_text))
            }
        }
        items(
            lines, key = { if (it is Line.Call) it.row.key else "d" + (it as Line.Day).epoch }, contentType = { it is Line.Call },
        ) { l ->
            when (l) {
                is Line.Day -> DayTitle(Labels.day(ctx, l.millis))
                is Line.Call -> CallItem(
                    l.row, l.row.key in selected, selected.isNotEmpty(), manySims,
                    { onOpen(l.row) }, { onLong(l.row) }, { onCall(l.row) }, Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
fun rememberManySims(): Map<String, Int> {
    val resumed = rememberResumeCount()
    val m by produceState(emptyMap<String, Int>(), resumed) {
        value = withContext(Dispatchers.IO) { Graph.sims.list() }.let { l -> if (l.size > 1) l.associate { it.id to it.position } else emptyMap() }
    }
    return m
}

@Composable
fun CallItem(
    r: CallRow, selected: Boolean, selecting: Boolean, sims: Map<String, Int>,
    onOpen: () -> Unit, onLong: () -> Unit, onCall: () -> Unit, modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val e = r.entry
    val missed = e.kind == CallKind.MISSED
    val title = r.name ?: if (e.hidden) stringResource(R.string.hidden_number) else remember(e.number) { Labels.number(e.number) }
    Row(
        modifier.fillMaxWidth().background(if (selected) c.primaryContainer else Color.Transparent)
            .clickableRow(onLongClick = onLong, onLongClickLabel = stringResource(R.string.select), onClick = onOpen)
            .heightIn(min = 64.dp).padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Avatar(r.name.orEmpty(), r.photoUri, 44.dp)
            if (selected) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(c.primary), contentAlignment = Alignment.Center) {
                    AppIcon(R.drawable.ic_check, stringResource(R.string.selected), tint = c.onPrimary)
                }
            }
        }
        HSpace(14.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (missed) c.error else c.onSurface, modifier = Modifier.weight(1f, fill = false),
                )
                if (r.group.count > 1) Text("  (${r.group.count})", style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(kindIcon(e.kind), stringResource(Labels.kind(e.kind)), Modifier.size(16.dp), if (missed) c.error else c.onSurfaceVariant)
                HSpace(5.dp)
                val line = listOf(r.label.ifBlank { e.location.orEmpty() }, Labels.time(ctx, e.dateMillis)).filter { it.isNotBlank() }.joinToString(", ")
                Text(line, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                sims[e.accountId]?.let { n ->
                    HSpace(6.dp)
                    SimBadge(n)
                }
                r.packId?.takeIf { it != SpamPacks.FR_GENERAL_INTEREST }?.let {
                    HSpace(6.dp)
                    Tag(stringResource(Labels.packTag(it)), color = c.errorContainer, onColor = c.onErrorContainer)
                }
            }
        }
        if (!e.hidden && !selecting) {
            val label = stringResource(R.string.call_someone, title)
            androidx.compose.material3.IconButton(onClick = onCall) { AppIcon(R.drawable.ic_call, label, tint = c.primary) }
        }
    }
}

@Composable
fun SimBadge(n: Int) {
    val c = MaterialTheme.colorScheme
    Text(
        n.toString(), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant,
        modifier = Modifier.border(1.dp, c.outline, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
    )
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
private fun DialResults(
    keypad: KeypadState, keypadShown: Boolean, panelHeight: Int, rows: List<CallRow>, nav: Navigator, state: androidx.compose.foundation.lazy.LazyListState,
) {
    val ctx = LocalContext.current
    val caller = LocalCaller.current
    val shell = LocalShell.current
    val contacts by Graph.contacts.all.collectAsStateWithLifecycle()
    val iso = remember { Graph.sims.countryIso }
    val text = keypad.text
    val hits by produceState(emptyList<KeypadSearch.Hit>(), text, contacts, rows) {
        value = withContext(Dispatchers.Default) {
            val unknown = rows.asSequence().filter { it.name == null && !it.entry.hidden }.map { it.entry.number }.distinct().toList()
            KeypadSearch.run(text, contacts.orEmpty(), unknown, iso)
        }
    }
    LaunchedEffect(text) { state.scrollToItem(0) }
    val known = hits.any { it.contactId != null && PhoneNumbers.same(it.number, text, iso) }
    val bottom = if (keypadShown && !shell.short) with(LocalDensity.current) { panelHeight.toDp() } else 0.dp
    if (!keypadShown) {
        // The number still filters the list although the keypad is hidden: say so, and let it go.
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip(PhoneNumbers.typed(text, iso), true) { keypad.open = true }
            IconAction(R.drawable.ic_close, R.string.clear) { keypad.clear() }
        }
    }
    LazyColumn(Modifier.fillMaxSize(), state, contentPadding = tabListPadding(bottom)) {
        items(hits, key = { "${it.contactId}|${it.number}" }) { h ->
            val shown = remember(h.number) { Labels.number(h.number) }
            val number = highlighted(shown, listOfNotNull(KeypadSearch.digitRange(shown, text).takeIf { h.nameRanges.isEmpty() }))
            PersonRow(
                name = h.name.orEmpty(), photoUri = h.photoUri,
                title = if (h.name != null) highlighted(h.name, h.nameRanges) else number,
                text = if (h.name != null) buildAnnotatedString { if (h.label.isNotBlank()) append(h.label + ", "); append(number) } else null,
                onClick = { caller.call(h.number, keypad.line) }, clickLabel = stringResource(R.string.call),
                modifier = Modifier.animateItem(),
            ) {
                IconAction(R.drawable.ic_info, R.string.details) {
                    if (h.contactId != null) nav.show(Dest.CONTACT, h.contactId) else nav.show(Dest.NUMBER, h.number)
                }
            }
        }
        if (!known && !PhoneNumbers.isServiceCode(text) && text.length >= 3) {
            item(key = "actions") {
                Column(Modifier.padding(top = 4.dp)) {
                    ActionLine(R.drawable.ic_person_add, stringResource(R.string.new_contact)) { nav.open(Dest.EDIT_CONTACT, "new:$text") }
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
        Modifier.fillMaxWidth().clickableRow(onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 20.dp),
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
    clickLabel: String? = null, onLongClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().clickableRow(onClickLabel = clickLabel, onLongClick = onLongClick, onClick = onClick)
            .heightIn(min = 64.dp).padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(name, photoUri, 44.dp)
        HSpace(14.dp)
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
            items(found.first, key = { it.id }) { c -> ContactRow(c, { nav.show(Dest.CONTACT, c.id) }, { c.mainNumber?.let { caller.call(it) } }) }
        }
        if (found.second.isNotEmpty()) {
            item { DayTitle(stringResource(R.string.tab_calls)) }
            items(found.second, key = { "c" + it.key }) { r -> CallItem(r, false, false, sims, { onRow(r) }, {}, { caller.call(r.entry.number) }) }
        }
    }
}

fun matches(c: Contact, query: String): Boolean {
    if (TextSearch.matches(c.name, query)) return true
    val d = PhoneNumbers.digits(query)
    return d.length >= 2 && c.phones.any { d in PhoneNumbers.digits(it.number) || d in PhoneNumbers.national(it.number, Graph.sims.countryIso) }
}
