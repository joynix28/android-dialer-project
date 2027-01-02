// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.data.Contact
import io.github.joynix28.dialer.data.Contacts
import io.github.joynix28.dialer.data.Merge
import io.github.joynix28.dialer.data.Proposal
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.Avatar
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.Waiting
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** People entered several times: the sure ones in one press, the others one by one, and always a way back. */
@Composable
fun TwinsPage(nav: Navigator) {
    val ctx = LocalContext.current
    val messages = LocalMessages.current
    val all by Graph.contacts.all.collectAsStateWithLifecycle()
    var version by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val found by produceState<List<Proposal>?>(null, all, version) { value = Graph.contacts.proposals() }

    // Leaving the page must not stop half-way: the work belongs to the app, not to the page.
    fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        Graph.scope.launch { try { block(); /* Android puts them together in its own time. */ delay(700) } finally { busy = false; version++ } }
    }
    fun join(l: List<Pair<List<Contact>, Contact>>) = work {
        val undo = ArrayList<Contacts.Undo>()
        l.forEach { (people, keep) -> Graph.contacts.link(people.flatMap { it.ids }, keep.id)?.let { undo += it } }
        if (undo.isEmpty()) messages.show(ctx.getString(R.string.save_failed))
        else messages.show(ctx.resources.getQuantityString(R.plurals.joined_n, undo.size, undo.size), ctx.getString(R.string.undo)) { work { undo.forEach { Graph.contacts.undo(it) } } }
    }

    Page(stringResource(R.string.twins), onBack = nav::back) { p ->
        val l = found
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = p, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (l == null) { item { Waiting(Modifier.padding(40.dp)) }; return@LazyColumn }
            if (l.isEmpty()) { item { EmptyState(R.drawable.ic_check, stringResource(R.string.twins_none), stringResource(R.string.twins_none_text)) }; return@LazyColumn }
            val sure = l.filter { it.sure }
            val doubt = l.filterNot { it.sure }
            if (sure.isNotEmpty()) {
                item(key = "sure") {
                    Column(Modifier.widthIn(max = 720.dp).padding(horizontal = 16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.twins_text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp))
                        if (sure.size > 1) Button(enabled = !busy, onClick = { join(sure.map { it.people to Merge.best(it.people) }) }, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp) else Text(pluralStringResource(R.plurals.join_all, sure.size, sure.size), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                items(sure, key = { it.key }) { x -> ProposalCard(x, busy, Modifier.animateItem(), { a, k -> join(listOf(a to k)) }) { work { apart(x) } } }
            }
            if (doubt.isNotEmpty()) {
                item(key = "doubt") {
                    Column(Modifier.widthIn(max = 720.dp).padding(start = 24.dp, end = 24.dp, top = if (sure.isEmpty()) 0.dp else 16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.twins_check), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                        Text(stringResource(R.string.twins_check_text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(doubt, key = { "?" + it.key }) { x -> ProposalCard(x, busy, Modifier.animateItem(), { a, k -> join(listOf(a to k)) }) { work { apart(x) } } }
            }
        }
    }
}

private suspend fun apart(p: Proposal) { Graph.contacts.separate(p.people.flatMap { it.ids }) }

/** Touch a line to keep its name and picture; untick one that has nothing to do here. */
@Composable
private fun ProposalCard(p: Proposal, busy: Boolean, modifier: Modifier, onJoin: (List<Contact>, Contact) -> Unit, onApart: () -> Unit) {
    var out by remember(p.key) { mutableStateOf(emptySet<Long>()) }
    var chosen by remember(p.key) { mutableStateOf(Merge.best(p.people).id) }
    val taken = p.people.filter { it.id !in out }
    val keep = taken.firstOrNull { it.id == chosen } ?: Merge.best(taken)
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.widthIn(max = 720.dp).padding(horizontal = 16.dp).fillMaxWidth()) {
        Column(Modifier.padding(vertical = 10.dp)) {
            Text(
                stringResource(
                    when (p.why) {
                        Proposal.Why.NAME -> R.string.why_name
                        Proposal.Why.NUMBER -> if (p.sure) R.string.why_number else R.string.why_number_names
                        Proposal.Why.EMAIL -> R.string.why_email
                        Proposal.Why.NAMESAKE -> R.string.why_namesake
                        Proposal.Why.SPELLING -> R.string.why_spelling
                    },
                ),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            p.people.forEach { c ->
                val on = c.id !in out
                val kept = c.id == keep.id
                Row(
                    Modifier.fillMaxWidth().selectable(kept, enabled = on, role = Role.RadioButton) { chosen = c.id }.padding(start = 16.dp, end = if (p.people.size > 2) 4.dp else 16.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Avatar(c.name, c.photoUri, 44.dp, Modifier.alpha(if (on) 1f else 0.4f))
                    Column(Modifier.weight(1f).alpha(if (on) 1f else 0.5f)) {
                        Text(c.name, style = MaterialTheme.typography.titleMedium, fontWeight = if (kept) FontWeight.Bold else null)
                        val from = c.origins.sorted().map { originName(it) }.joinToString(", ")
                        Text(listOfNotNull(c.phones.joinToString(", ") { Labels.number(it.number) }.ifBlank { null }, from.ifBlank { null }).joinToString("\n"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (kept) Text(stringResource(R.string.name_kept), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    if (p.people.size > 2) Checkbox(on, { v -> if (v) out = out - c.id else if (taken.size > 2) out = out + c.id }, Modifier.semantics { contentDescription = c.name })
                }
            }
            FilledTonalButton(enabled = !busy, onClick = { onJoin(taken, keep) }, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp).fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.join)) }
            TextButton(enabled = !busy, onClick = onApart, modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.not_same)) }
        }
    }
}
