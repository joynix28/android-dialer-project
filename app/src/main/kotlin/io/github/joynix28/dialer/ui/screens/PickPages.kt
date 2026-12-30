// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.data.Contact
import io.github.joynix28.dialer.desk.DeskNumber
import io.github.joynix28.dialer.data.Db
import io.github.joynix28.dialer.telecom.Placer
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.LocalCaller
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Avatar
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.SearchField
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.taps
import kotlinx.coroutines.launch

const val PICK_STAR = "star"
const val PICK_RING = "ring"
private const val PICK_SPEED = "speed:"

/** Chooses a person. [arg]: [PICK_STAR], "speed:<slot>", or a number to add to that person. */
@Composable
fun PickContactPage(arg: String, nav: Navigator) {
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var choose by remember { mutableStateOf<Contact?>(null) }
    fun assign(c: Contact, number: String) {
        val slot = arg.removePrefix(PICK_SPEED).toIntOrNull() ?: return
        Graph.scope.launch { Graph.db.setSpeedDial(slot, number, c.name) }
        nav.back()
    }
    val messages = LocalMessages.current
    val ctx = LocalContext.current
    val tone = rememberContactTone { messages.show(ctx.getString(R.string.ring_saved)) }
    Page(
        stringResource(
            when { arg.startsWith(PICK_DESK) -> R.string.desk_add_contact; arg == PICK_STAR -> R.string.add_favourite; arg == PICK_RING -> R.string.ring_one; arg.startsWith(PICK_SPEED) -> R.string.speed_dial; else -> R.string.add_to_contact },
        ),
        onBack = nav::back, large = false,
    ) { p ->
        Column(Modifier.padding(top = p.calculateTopPadding())) {
            SearchField(query, { query = it }, stringResource(R.string.search_contacts), Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            ContactList(query, androidx.compose.foundation.layout.PaddingValues(bottom = p.calculateBottomPadding())) { c ->
                when {
                    arg == PICK_RING -> tone(c.id, null)
                    arg == PICK_STAR -> { scope.launch { Graph.contacts.star(c.id, true); nav.back() } }
                    arg.startsWith(PICK_DESK) -> { desk(arg.removePrefix(PICK_DESK), c); nav.back() }
                    arg.startsWith(PICK_SPEED) -> when (c.phones.size) {
                        0 -> Unit
                        1 -> assign(c, c.phones[0].number)
                        else -> choose = c
                    }
                    else -> nav.replace(Dest.EDIT_CONTACT, "${c.id}:$arg")
                }
            }
        }
    }
    choose?.let { c ->
        AlertDialog(
            modifier = Modifier.taps(), onDismissRequest = { choose = null }, title = { Text(c.name) }, confirmButton = {},
            text = { Column { c.phones.forEach { n -> NavRow(Labels.number(n.number), n.label, chevron = false) { choose = null; assign(c, n.number) } } } },
            dismissButton = { TextButton(onClick = { choose = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Every number of this person, for a reception of the switchboard. @param where "<reception>:only" or "<reception>:except" */
private fun desk(where: String, c: Contact) {
    val p = Graph.desk.plans().firstOrNull { it.id == where.substringBefore(':').toIntOrNull() } ?: return
    val more = c.phones.map { DeskNumber(DeskNumber.Kind.ONE, it.number, name = c.name) }
    fun List<DeskNumber>.with() = this + more.filter { m -> none { it.kind == m.kind && it.a == m.a } }
    Graph.desk.save(if (where.endsWith(":only")) p.copy(only = p.only.with()) else p.copy(except = p.except.with()))
}

/** Keys 2 to 9 hold a number each. [arg]: empty, a slot to fill, or "0:<number>:<name>" to place somebody. */
@Composable
fun SpeedDialPage(arg: String, nav: Navigator) {
    val ctx = LocalContext.current
    val caller = LocalCaller.current
    val messages = LocalMessages.current
    val slots by Graph.db.speedDial.collectAsStateWithLifecycle(emptyList())
    val placing = remember(arg) { arg.takeIf { it.startsWith("0:") }?.split(':', limit = 3)?.takeIf { it.size == 3 } }
    var placed by rememberSaveable { mutableStateOf(false) }
    var opened by rememberSaveable { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Db.SpeedDial?>(null) }
    LaunchedEffect(arg) {
        // Came from a long press on an empty key: go straight to the choice.
        val slot = arg.toIntOrNull()
        if (slot != null && slot in 2..9 && !opened) { opened = true; nav.open(Dest.PICK_CONTACT, PICK_SPEED + slot) }
    }
    Page(stringResource(R.string.speed_dial), onBack = nav::back) { p ->
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(p).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    if (placing != null && !placed) stringResource(R.string.speed_dial_place, placing[2]) else stringResource(R.string.speed_dial_help),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
                (1..9).chunked(3).forEach { line ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        line.forEach { n ->
                            val s = slots.firstOrNull { it.slot == n }
                            Slot(n, s, Modifier.weight(1f)) {
                                when {
                                    n == 1 -> if (Placer.voicemail(ctx) != Placer.Result.Done) messages.show(ctx.getString(R.string.voicemail_none))
                                    placing != null && !placed -> { placed = true; Graph.scope.launch { Graph.db.setSpeedDial(n, placing[1], placing[2]) } }
                                    s == null -> nav.open(Dest.PICK_CONTACT, PICK_SPEED + n)
                                    else -> edit = s
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    edit?.let { s ->
        AlertDialog(
            modifier = Modifier.taps(), onDismissRequest = { edit = null }, title = { Text(s.name.ifBlank { Labels.number(s.number) }) }, confirmButton = {},
            text = {
                Column {
                    NavRow(stringResource(R.string.call), Labels.number(s.number), R.drawable.ic_call, chevron = false) { edit = null; caller.call(s.number) }
                    NavRow(stringResource(R.string.change), null, R.drawable.ic_edit, chevron = false) { edit = null; nav.open(Dest.PICK_CONTACT, PICK_SPEED + s.slot) }
                    NavRow(stringResource(R.string.remove), null, R.drawable.ic_delete, danger = true, chevron = false) { edit = null; Graph.scope.launch { Graph.db.setSpeedDial(s.slot, null) } }
                }
            },
            dismissButton = { TextButton(onClick = { edit = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Slot(n: Int, s: Db.SpeedDial?, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier.clip(MaterialTheme.shapes.extraLarge).background(c.surfaceContainer).clickableRow(onClick = onClick).heightIn(min = 132.dp).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(n.toString(), style = MaterialTheme.typography.titleLarge, color = c.onSurfaceVariant)
        when {
            n == 1 -> AppIcon(R.drawable.ic_voicemail, modifier = Modifier.padding(10.dp))
            s != null -> Avatar(s.name, null, 44.dp)
            else -> AppIcon(R.drawable.ic_add, tint = c.primary, modifier = Modifier.padding(10.dp))
        }
        Text(
            when { n == 1 -> stringResource(R.string.voicemail); s != null -> s.name.ifBlank { Labels.number(s.number) }; else -> stringResource(R.string.choose) },
            style = MaterialTheme.typography.labelMedium, color = if (s == null && n != 1) c.primary else c.onSurface, maxLines = 2,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
    }
}
