// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.Manifest
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.data.Contact
import io.github.joynix28.dialer.data.Origin
import io.github.joynix28.dialer.data.Sim
import io.github.joynix28.dialer.system.Shortcuts
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.LocalCaller
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Avatar
import io.github.joynix28.dialer.ui.components.CardItem
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.LocalTabShown
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.OnToTop
import io.github.joynix28.dialer.ui.components.SearchField
import io.github.joynix28.dialer.ui.components.SwipeRow
import io.github.joynix28.dialer.ui.components.TabHeader
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.tabListPadding
import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.copy
import io.github.joynix28.dialer.ui.sendMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface Item {
    data class Letter(val text: String) : Item
    data class Person(val contact: Contact, val first: Boolean, val last: Boolean) : Item
}

@Composable
fun ContactsTab(nav: Navigator) {
    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf(-1L) }
    val groups by Graph.contacts.groups.collectAsStateWithLifecycle()
    val chosen = groups.firstOrNull { it.id == group }
    val all by Graph.contacts.all.collectAsStateWithLifecycle()
    var place by rememberSaveable { mutableStateOf("") }
    val places = remember(all) { all.orEmpty().flatMap { it.origins }.toSet().sorted().filter { it != Origin.Kind.APP } }
    var selected by rememberSaveable { mutableStateOf(emptyList<Long>()) }
    val people = remember(all, selected) { all.orEmpty().filter { it.id in selected } }
    BackHandler(selected.isNotEmpty() && LocalTabShown.current) { selected = emptyList() }
    val only = remember(all, chosen, place) {
        val kind = places.firstOrNull { it.name == place }
        if (chosen == null && kind == null) null
        else all.orEmpty().filter { c -> (chosen == null || c.ids.any { it in chosen.members }) && (kind == null || kind in c.origins) }.mapTo(HashSet()) { it.id }
    }
    Column(Modifier.fillMaxSize()) {
        if (people.isNotEmpty()) PeopleBar(people, nav, onAll = { selected = all.orEmpty().map { it.id } }) { selected = emptyList() }
        else TabHeader(stringResource(R.string.tab_contacts)) {
            IconAction(R.drawable.ic_person_add, R.string.new_contact) { nav.open(Dest.EDIT_CONTACT, "new:") }
            ContactsMenu(nav)
        }
        SearchField(query, { query = it }, stringResource(R.string.search_contacts), Modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp))
        if ((groups.isNotEmpty() || places.size > 1) && query.isBlank()) LazyRow(
            Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "all") { Chip(stringResource(R.string.filter_all), only == null) { group = -1; place = "" } }
            if (places.size > 1) items(places, key = { "p" + it.name }) { k -> Chip(originName(k), k.name == place, { AppIcon(originIcon(k), modifier = Modifier.size(16.dp)) }) { place = if (place == k.name) "" else k.name } }
            items(groups, key = { it.id }) { g -> Chip(g.title, g.id == group) { group = if (group == g.id) -1 else g.id } }
        }
        ContactList(query, tabListPadding(), Modifier.weight(1f), home = true, onSim = { nav.open(Dest.TRANSFER) }, only = only, selected = selected, onLong = { c -> selected = if (c.id in selected) selected - c.id else selected + c.id }) { nav.show(Dest.CONTACT, it.id) }
    }
}

/**
 * Alphabetical list with its letter index. Also used to pick a contact.
 *
 * @param home adds what only the tab needs: favourites on top, the user's own numbers, swipes.
 * @param only limits the list to these contacts.
 */
@Composable
fun ContactList(query: String, padding: PaddingValues, modifier: Modifier = Modifier, home: Boolean = false, onSim: () -> Unit = {}, only: Set<Long>? = null, selected: List<Long> = emptyList(), onLong: ((Contact) -> Unit)? = null, onPick: (Contact) -> Unit) {
    val all by Graph.contacts.all.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val caller = LocalCaller.current
    val ask = rememberPermissionRequest()
    val state = rememberLazyListState()
    if (home) OnToTop { state.animateScrollToItem(0) }
    val people = remember(all, only) { all?.let { l -> if (only == null) l else l.filter { it.id in only } } }
    val items = remember(people, query) {
        val kept = people.orEmpty().filter { query.isBlank() || matches(it, query) }
        val out = ArrayList<Item>(kept.size + 30)
        kept.forEachIndexed { i, c ->
            val first = if (query.isBlank()) kept.getOrNull(i - 1)?.section != c.section else i == 0
            val last = if (query.isBlank()) kept.getOrNull(i + 1)?.section != c.section else i == kept.lastIndex
            if (first && query.isBlank()) out += Item.Letter(c.section)
            out += Item.Person(c, first, last)
        }
        out
    }
    val me by produceState(emptyList<Sim>(), home) {
        if (home) value = withContext(Dispatchers.IO) { Graph.sims.list().filter { it.number.isNotBlank() } }
    }
    // People the SIM card keeps for itself: said once, on top, with the way to see them here.
    val card by produceState(0, home, all == null) { if (home && all != null) value = withContext(Dispatchers.IO) { Graph.transfer.onSim().size } }
    val stars = remember(all, home, only) { if (home && only == null) all.orEmpty().filter { it.starred } else emptyList() }
    val plain = query.isBlank()
    val top = (if (plain && me.isNotEmpty() && only == null) 1 else 0) + (if (plain && stars.isNotEmpty()) 1 else 0) + (if (plain && card > 0 && only == null) 1 else 0)
    val index = remember(items, top) { items.mapIndexedNotNull { i, it -> (it as? Item.Letter)?.let { l -> l.text to i + top } } }

    if (people == null) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    Box(modifier.fillMaxWidth()) {
        LazyColumn(Modifier.fillMaxSize(), state, contentPadding = padding) {
            if (plain && stars.isNotEmpty()) item(key = "stars") { Stars(stars, onPick) }
            if (plain && me.isNotEmpty() && only == null) item(key = "me") { MyNumbers(me, if (index.size in 4..40) 16.dp else 0.dp) }
            if (plain && card > 0 && only == null) item(key = "sim") {
                CardItem(true, true, Modifier.padding(top = 12.dp)) { NavRow(pluralStringResource(R.plurals.sim_people_n, card, card), stringResource(R.string.sim_people_show), R.drawable.ic_sim_card) { onSim() } }
            }
            if (items.isEmpty()) item(key = "empty") {
                when {
                    !Graph.contacts.canRead -> EmptyState(
                        R.drawable.ic_contacts, stringResource(R.string.contacts_locked_title), stringResource(R.string.contacts_locked_text),
                        actionLabel = stringResource(R.string.allow),
                        onAction = { ask(listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)) },
                    )
                    query.isNotBlank() -> EmptyState(R.drawable.ic_search, stringResource(R.string.nothing_found), stringResource(R.string.nothing_found_text))
                    else -> EmptyState(R.drawable.ic_contacts, stringResource(R.string.contacts_empty_title), stringResource(R.string.contacts_empty_text))
                }
            }
            items(items, key = { if (it is Item.Person) it.contact.id else "s" + (it as Item.Letter).text }, contentType = { it is Item.Person }) { i ->
                when (i) {
                    is Item.Letter -> Text(
                        i.text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 28.dp, top = 16.dp, bottom = 6.dp).semantics { heading() },
                    )
                    is Item.Person -> CardItem(i.first, i.last, Modifier.padding(end = if (index.size in 4..40) 16.dp else 0.dp).animateItem()) {
                        val n = i.contact.mainNumber
                        val on = i.contact.id in selected
                        val picking = selected.isNotEmpty() && onLong != null
                        SwipeRow(home && n != null && !picking, { n?.let { caller.call(it) } }, { n?.let { ctx.sendMessage(it) } }) {
                            ContactRow(i.contact, { if (picking) onLong?.invoke(i.contact) else onPick(i.contact) }, if (!plain && home && !picking) ({ n?.let { caller.call(it) } }) else null, onLong = onLong?.let { f -> { f(i.contact) } }, selected = on)
                        }
                    }
                }
            }
            if (plain && people.isNotEmpty()) item(key = "count") {
                Text(
                    pluralStringResource(R.plurals.contacts_n, people.size, people.size), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(20.dp),
                )
            }
        }
        if (index.size in 4..40) {
            LetterIndex(index, Modifier.align(Alignment.CenterEnd).padding(bottom = padding.calculateBottomPadding())) { scope.launch { state.scrollToItem(it) } }
        }
    }
}

/** What can be done with the people whose row was held: the usual bar of Android, with the usual order. */
@Composable
private fun PeopleBar(people: List<Contact>, nav: Navigator, onAll: () -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    var more by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var askJoin by remember { mutableStateOf(false) }
    val one = people.singleOrNull()
    TabHeader(pluralStringResource(R.plurals.selected_n, people.size, people.size)) {
        IconAction(R.drawable.ic_share, R.string.share) { ctx.shareContacts(people); onDone() }
        IconAction(R.drawable.ic_delete, R.string.delete) { askDelete = true }
        Box {
            IconAction(R.drawable.ic_more_vert, R.string.more_options) { more = true }
            DropdownMenu(more, { more = false }, Modifier.taps()) {
                if (one != null) MenuEntry(R.drawable.ic_edit, R.string.edit) { more = false; onDone(); nav.open(Dest.EDIT_CONTACT, one.id) }
                if (people.size > 1) MenuEntry(R.drawable.ic_call_merge, R.string.join) { more = false; askJoin = true }
                val star = people.any { !it.starred }
                MenuEntry(if (star) R.drawable.ic_star else R.drawable.ic_star_fill, if (star) R.string.add_favourite else R.string.remove_favourite) { more = false; scope.launch { people.forEach { Graph.contacts.star(it.id, star) }; onDone() } }
                one?.mainNumber?.let { n ->
                    MenuEntry(R.drawable.ic_content_copy, R.string.copy_number) { more = false; ctx.copy(Labels.plainNumber(n)); onDone() }
                    MenuEntry(R.drawable.ic_home, R.string.add_to_home) { more = false; Shortcuts.pin(ctx, one.name, n, one.photoUri); onDone() }
                }
                MenuEntry(R.drawable.ic_check, R.string.select_all) { more = false; onAll() }
            }
        }
        IconAction(R.drawable.ic_close, R.string.close, onClick = onDone)
    }
    if (askDelete) ConfirmDialog(
        if (one != null) stringResource(R.string.delete_contact, one.name) else pluralStringResource(R.plurals.delete_contacts, people.size, people.size), stringResource(R.string.delete_contact_text),
        stringResource(R.string.delete), danger = true, onDismiss = { askDelete = false },
    ) {
        askDelete = false
        scope.launch { val left = people.count { c -> Graph.contacts.detail(c.id)?.let { !Graph.contacts.delete(it) } ?: false }; if (left > 0) messages.show(ctx.getString(R.string.save_failed)); onDone() }
    }
    if (askJoin) ConfirmDialog(stringResource(R.string.join_ask, people.joinToString(", ") { it.name }), stringResource(R.string.join_text), stringResource(R.string.join), onDismiss = { askJoin = false }) {
        askJoin = false
        val ids = people.flatMap { it.ids }
        val keep = io.github.joynix28.dialer.data.Merge.best(people).id
        scope.launch { val u = Graph.contacts.link(ids, keep); if (u == null) messages.show(ctx.getString(R.string.save_failed)) else messages.show(ctx.getString(R.string.join_done), ctx.getString(R.string.undo)) { Graph.scope.launch { Graph.contacts.undo(u) } }; onDone() }
    }
}

@Composable
private fun ContactsMenu(nav: Navigator) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(R.drawable.ic_more_vert, R.string.more_options) { open = true }
        DropdownMenu(open, { open = false }, Modifier.taps()) {
            MenuEntry(R.drawable.ic_call_merge, R.string.twins) { open = false; nav.open(Dest.TWINS) }
            MenuEntry(R.drawable.ic_swap_calls, R.string.contacts_io) { open = false; nav.open(Dest.TRANSFER) }
            MenuEntry(R.drawable.ic_block, R.string.my_rules) { open = false; nav.open(Dest.RULES) }
        }
    }
}

/** Favourites in one line, a tap away from their page. */
@Composable
private fun Stars(stars: List<Contact>, onPick: (Contact) -> Unit) {
    LazyRow(Modifier.fillMaxWidth().padding(top = 8.dp), contentPadding = PaddingValues(horizontal = 14.dp)) {
        items(stars, key = { it.id }) { c ->
            Column(
                Modifier.width(78.dp).clip(MaterialTheme.shapes.large).clickableRow { onPick(c) }.padding(vertical = 8.dp, horizontal = 3.dp), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Avatar(c.name, c.photoUri, 58.dp)
                Text(
                    c.name.substringBefore(' '), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

/** The user's own numbers, the one people never remember. */
@Composable
private fun MyNumbers(sims: List<Sim>, end: Dp) {
    val ctx = LocalContext.current
    Column(Modifier.padding(top = 10.dp, end = end)) {
        sims.forEachIndexed { i, s ->
            val n = remember(s.number) { Labels.number(s.number) }
            CardItem(i == 0, i == sims.lastIndex) {
                PersonRow("", null, AnnotatedString(n), AnnotatedString(stringResource(R.string.my_number, s.label)), onClick = { ctx.copy(Labels.plainNumber(s.number)) }, clickLabel = stringResource(R.string.copy_number)) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { AppIcon(R.drawable.ic_content_copy, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) }
                }
            }
        }
    }
}

@Composable
fun ContactRow(c: Contact, onClick: () -> Unit, onCall: (() -> Unit)? = null, modifier: Modifier = Modifier, onLong: (() -> Unit)? = null, selected: Boolean = false) {
    PersonRow(c.name, c.photoUri, AnnotatedString(c.name), c.company.takeIf { it.isNotBlank() && it != c.name }?.let { AnnotatedString(it) }, onClick, modifier, onLong = onLong, selected = selected) {
        if (onCall != null && c.mainNumber != null) {
            val label = stringResource(R.string.call_someone, c.name)
            androidx.compose.material3.IconButton(onClick = onCall) { AppIcon(R.drawable.ic_call, label, tint = MaterialTheme.colorScheme.primary) }
        } else if (c.starred) {
            Box(Modifier.padding(end = 12.dp)) { AppIcon(R.drawable.ic_star_fill, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(16.dp)) }
        }
    }
}

/** Slide a finger along the letters to fly through the list. Hidden from screen readers, which have search. */
@Composable
private fun LetterIndex(index: List<Pair<String, Int>>, modifier: Modifier, onJump: (Int) -> Unit) {
    val view = LocalView.current
    val jump by rememberUpdatedState(onJump)
    var active by remember { mutableStateOf(-1) }
    val c = MaterialTheme.colorScheme
    BoxWithConstraints(modifier.fillMaxHeight().width(120.dp).clearAndSetSemantics { }) {
        val density = LocalDensity.current
        val row = (maxHeight / index.size).coerceAtMost(19.dp)
        // Not enough height for every letter: show one in two or three, the finger still reaches them all.
        val every = kotlin.math.ceil(12.dp / row).toInt().coerceAtLeast(1)
        val total = row * index.size
        Column(
            Modifier.align(Alignment.CenterEnd).width(28.dp).height(total).pointerInput(index) {
                awaitEachGesture {
                    fun at(y: Float) {
                        val i = (y / size.height * index.size).toInt().coerceIn(0, index.lastIndex)
                        if (i != active) { active = i; view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); jump(index[i].second) }
                    }
                    val down = awaitFirstDown()
                    down.consume()
                    at(down.position.y)
                    while (true) {
                        val e = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!e.pressed) break
                        e.consume()
                        at(e.position.y)
                    }
                    active = -1
                }
            },
        ) {
            index.forEachIndexed { i, (l, _) ->
                Box(Modifier.fillMaxWidth().height(row), contentAlignment = Alignment.Center) {
                    // The room is fixed, so the letters cannot follow a very large font setting.
                    val size = with(density) { minOf(10.5.sp.toPx(), row.toPx() * 0.72f).toSp() }
                    if (i % every == 0) Text(
                        l, fontSize = size, lineHeight = size, fontWeight = FontWeight.SemiBold,
                        color = if (i == active) c.primary else c.onSurfaceVariant,
                    )
                }
            }
        }
        if (active >= 0) {
            val y = (maxHeight - total) / 2 + row * active + row / 2 - 28.dp
            Box(
                Modifier.offset(x = 24.dp, y = y.coerceAtLeast(0.dp)).size(56.dp).clip(CircleShape).background(c.primary),
                contentAlignment = Alignment.Center,
            ) { Text(index[active].first, style = MaterialTheme.typography.headlineSmall, color = c.onPrimary) }
        }
    }
}
