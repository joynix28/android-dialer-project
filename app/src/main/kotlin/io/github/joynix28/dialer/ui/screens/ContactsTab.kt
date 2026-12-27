// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.Manifest
import android.view.HapticFeedbackConstants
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.data.Contact
import io.github.joynix28.dialer.data.Sim
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.LocalCaller
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.SearchField
import io.github.joynix28.dialer.ui.components.TabHeader
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.tabListPadding
import io.github.joynix28.dialer.ui.copy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface Item {
    data class Letter(val text: String) : Item
    data class Person(val contact: Contact) : Item
}

@Composable
fun ContactsTab(nav: Navigator) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        TabHeader(stringResource(R.string.tab_contacts)) {
            IconAction(R.drawable.ic_person_add, R.string.new_contact) { nav.open(Dest.EDIT_CONTACT, "new:") }
        }
        SearchField(query, { query = it }, stringResource(R.string.search_contacts), Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp))
        ContactList(query, tabListPadding(), Modifier.weight(1f), showMe = true) { nav.show(Dest.CONTACT, it.id) }
    }
}

/** Alphabetical list with its letter index. Also used to pick a contact. */
@Composable
fun ContactList(query: String, padding: PaddingValues, modifier: Modifier = Modifier, showMe: Boolean = false, onPick: (Contact) -> Unit) {
    val all by Graph.contacts.all.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val caller = LocalCaller.current
    val ask = rememberPermissionRequest()
    val state = rememberLazyListState()
    val people = all
    val items = remember(people, query) {
        val out = ArrayList<Item>()
        var letter = ""
        for (c in people.orEmpty()) {
            if (query.isNotBlank() && !matches(c, query)) continue
            if (query.isBlank() && c.section != letter) { letter = c.section; out += Item.Letter(letter) }
            out += Item.Person(c)
        }
        out
    }
    val me by produceState(emptyList<Sim>(), showMe) {
        if (showMe) value = withContext(Dispatchers.IO) { Graph.sims.list().filter { it.number.isNotBlank() } }
    }
    val top = if (query.isBlank() && me.isNotEmpty()) 1 else 0
    val index = remember(items, top) { items.mapIndexedNotNull { i, it -> (it as? Item.Letter)?.let { l -> l.text to i + top } } }

    if (people == null) {
        Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    Box(modifier.fillMaxWidth()) {
        LazyColumn(Modifier.fillMaxSize(), state, contentPadding = padding) {
            if (top == 1) item(key = "me") { MyNumbers(me) }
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
                        i.text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 2.dp).semantics { heading() },
                    )
                    is Item.Person -> ContactRow(
                        i.contact, { onPick(i.contact) },
                        if (query.isNotBlank() && showMe) ({ i.contact.mainNumber?.let { caller.call(it) } }) else null, Modifier.animateItem(),
                    )
                }
            }
            if (query.isBlank() && people.isNotEmpty()) item(key = "count") {
                Text(
                    pluralStringResource(R.plurals.contacts_n, people.size, people.size), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp),
                )
            }
        }
        if (index.size in 4..40) {
            LetterIndex(index, Modifier.align(Alignment.CenterEnd).padding(bottom = padding.calculateBottomPadding())) { scope.launch { state.scrollToItem(it) } }
        }
    }
}

/** The user's own numbers, the one people never remember. */
@Composable
private fun MyNumbers(sims: List<Sim>) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column {
        sims.forEach { s ->
            val n = remember(s.number) { Labels.number(s.number) }
            PersonRow("", null, AnnotatedString(n), AnnotatedString(stringResource(R.string.my_number, s.label)), onClick = { ctx.copy(n) }, clickLabel = stringResource(R.string.copy_number)) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { AppIcon(R.drawable.ic_content_copy, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) }
            }
        }
    }
}

@Composable
fun ContactRow(c: Contact, onClick: () -> Unit, onCall: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    PersonRow(c.name, c.photoUri, AnnotatedString(c.name), null, onClick, modifier) {
        if (onCall != null && c.mainNumber != null) {
            val label = stringResource(R.string.call_someone, c.name)
            androidx.compose.material3.IconButton(onClick = onCall) { AppIcon(R.drawable.ic_call, label, tint = MaterialTheme.colorScheme.primary) }
        } else if (c.starred) {
            Box(Modifier.padding(end = 28.dp)) { AppIcon(R.drawable.ic_star_fill, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(16.dp)) }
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
                    if (i % every == 0) Text(
                        l, fontSize = 10.5.sp, lineHeight = 11.sp, fontWeight = FontWeight.Medium,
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
