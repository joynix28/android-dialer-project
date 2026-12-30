// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.RingtoneManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.RecordMode
import io.github.joynix28.dialer.data.AppAction
import io.github.joynix28.dialer.data.CallEntry
import io.github.joynix28.dialer.data.ContactDetail
import io.github.joynix28.dialer.data.DetailItem
import io.github.joynix28.dialer.data.Origin
import io.github.joynix28.dialer.data.Sim
import io.github.joynix28.dialer.spam.SpamPacks
import io.github.joynix28.dialer.system.Shortcuts
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.LocalCaller
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.PhotoSheet
import io.github.joynix28.dialer.ui.components.RoundAction
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.copy
import io.github.joynix28.dialer.ui.open
import io.github.joynix28.dialer.ui.sendMessage
import io.github.joynix28.dialer.ui.theme.rememberTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ContactPage(id: Long, nav: Navigator) {
    val ctx = LocalContext.current
    val caller = LocalCaller.current
    val messages = LocalMessages.current
    val scope = rememberCoroutineScope()
    val all by Graph.contacts.all.collectAsStateWithLifecycle()
    var loaded by remember { mutableStateOf(false) }
    val detail by produceState<ContactDetail?>(null, id, all) { value = Graph.contacts.detail(id); loaded = true }
    val d = detail
    LaunchedEffect(loaded, d) { if (loaded && d == null) nav.back() }
    if (d == null) return
    val numbers = remember(d) { d.phones.map { it.value } }
    val history = rememberHistory(numbers)
    val tone = rememberTone(d.name)
    val company = d.items.firstOrNull { it.kind == DetailItem.Kind.COMPANY }?.value
    var askDelete by remember { mutableStateOf(false) }
    var askSplit by remember { mutableStateOf(false) }

    var askPhoto by remember { mutableStateOf(false) }
    if (askPhoto) PhotoSheet(d.photoUri != null, { askPhoto = false }) { jpeg ->
        scope.launch { if (!Graph.contacts.setPhoto(d.id, jpeg)) messages.show(ctx.getString(R.string.save_failed)) }
    }

    PersonScaffold(
        d.name, company, d.name, d.photoUri, tone, nav::back, onPhoto = { askPhoto = true },
        actions = {
            IconAction(if (d.starred) R.drawable.ic_star_fill else R.drawable.ic_star, if (d.starred) R.string.remove_favourite else R.string.add_favourite) {
                scope.launch { Graph.contacts.star(d.id, !d.starred) }
            }
            IconAction(R.drawable.ic_edit, R.string.edit) { nav.open(Dest.EDIT_CONTACT, d.id) }
            var menu by remember { mutableStateOf(false) }
            Box {
                IconAction(R.drawable.ic_more_vert, R.string.more_options) { menu = true }
                DropdownMenu(menu, { menu = false }, Modifier.taps()) {
                    MenuEntry(R.drawable.ic_share, R.string.share) { menu = false; ctx.shareContact(d) }
                    numbers.firstOrNull()?.let { n -> MenuEntry(R.drawable.ic_home, R.string.add_to_home) { menu = false; Shortcuts.pin(ctx, d.name, n, d.photoUri) } }
                    if (d.parts > 1) MenuEntry(R.drawable.ic_call_split, R.string.separate) { menu = false; askSplit = true }
                    MenuEntry(R.drawable.ic_delete, R.string.delete, danger = true) { menu = false; askDelete = true }
                }
            }
        },
    ) {
        item(key = "actions") {
            ActionsCard {
                val main = (d.phones.firstOrNull())?.value
                val email = d.items.firstOrNull { it.kind == DetailItem.Kind.EMAIL }?.value
                val video = rememberVideoCalls()
                RoundAction(R.drawable.ic_call, stringResource(R.string.call), Modifier.weight(1f), enabled = main != null) { main?.let { caller.call(it) } }
                RoundAction(R.drawable.ic_message, stringResource(R.string.message), Modifier.weight(1f), enabled = main != null) { main?.let { ctx.sendMessage(it) } }
                if (video) RoundAction(R.drawable.ic_videocam, stringResource(R.string.video), Modifier.weight(1f), enabled = main != null) { main?.let { caller.call(it, video = true) } }
                if (email != null) RoundAction(R.drawable.ic_mail, stringResource(R.string.email), Modifier.weight(1f)) { ctx.open(Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", email, null))) }
            }
        }
        if (d.phones.isNotEmpty() || d.apps.isNotEmpty()) item(key = "numbers") {
            CardSlot {
                    Group {
                        d.phones.forEach { NumberRow(it, nav, d.name) }
                        d.apps.forEach { AppRow(it) }
                    }
                }
        }
        item(key = "history") { HistoryCard(history, tone.base) { nav.open(Dest.HISTORY, "c:" + d.id) } }
        if (numbers.isNotEmpty()) item(key = "calls") { CardSlot { CallOptions(numbers.first(), numbers, d) } }
        val infos = d.items.filter { it.kind != DetailItem.Kind.PHONE && it.kind != DetailItem.Kind.COMPANY }
        if (d.origins.isNotEmpty()) item(key = "origins") {
            CardSlot {
                Group(stringResource(R.string.origins)) {
                    d.origins.forEach { o ->
                        InfoRow(
                            when (o.kind) { Origin.Kind.GOOGLE -> stringResource(R.string.origin_google); Origin.Kind.APP -> o.name; else -> originName(o.kind) },
                            when (o.kind) { Origin.Kind.APP -> stringResource(R.string.origin_app_text); Origin.Kind.PHONE -> stringResource(R.string.origin_phone_text); else -> o.name.ifBlank { null } }, originIcon(o.kind),
                        )
                    }
                }
            }
        }
        if (infos.isNotEmpty()) item(key = "infos") { CardSlot { Group(stringResource(R.string.details)) { infos.forEach { DetailRow(it) } } } }
    }
    if (askSplit) ConfirmDialog(stringResource(R.string.separate_ask, d.name), stringResource(R.string.separate_text), stringResource(R.string.separate), onDismiss = { askSplit = false }) {
        askSplit = false
        scope.launch { val ok = Graph.contacts.separate(d.ids); messages.show(ctx.getString(if (ok) R.string.separated else R.string.save_failed)); if (ok) nav.back() }
    }
    if (askDelete) ConfirmDialog(
        stringResource(R.string.delete_contact, d.name), stringResource(R.string.delete_contact_text) + if (d.origins.count { it.kind != Origin.Kind.APP } > 1) "\n\n" + stringResource(R.string.delete_everywhere, d.origins.filter { it.kind != Origin.Kind.APP }.map { originName(it.kind) }.distinct().joinToString(", ")) else "", stringResource(R.string.delete), danger = true,
        onDismiss = { askDelete = false },
    ) {
        askDelete = false
        scope.launch { if (Graph.contacts.delete(d)) nav.back() else messages.show(ctx.getString(R.string.save_failed)) }
    }
}

/** A number that belongs to nobody yet. */
@Composable
fun NumberPage(number: String, nav: Navigator) {
    val ctx = LocalContext.current
    val caller = LocalCaller.current
    val messages = LocalMessages.current
    val scope = rememberCoroutineScope()
    val iso = remember { Graph.sims.countryIso }
    val history = rememberHistory(listOf(number))
    val contacts by Graph.contacts.all.collectAsStateWithLifecycle()
    val owner by produceState<Long?>(null, contacts, number) { value = Graph.contacts.caller(number)?.contactId }
    // Saved as a contact in the meantime: show that page instead.
    LaunchedEffect(owner) { owner?.let { nav.replace(Dest.CONTACT, it) } }
    val pack = remember(number) { SpamPacks.find(number, iso) }
    val (blocked, setBlocked) = rememberBlocked(number)
    val suspicious = blocked || pack?.id == SpamPacks.FR_AUTOMATED
    val tone = rememberTone(null, alert = suspicious)
    val place = history.firstNotNullOfOrNull { it.location }
    val subtitle = when {
        blocked -> stringResource(R.string.blocked_number)
        pack != null -> stringResource(Labels.packTitle(pack.id))
        else -> place
    }
    PersonScaffold(
        Labels.number(number), subtitle, "", null, tone, nav::back,
        actions = {
            var menu by remember { mutableStateOf(false) }
            Box {
                IconAction(R.drawable.ic_more_vert, R.string.more_options) { menu = true }
                DropdownMenu(menu, { menu = false }, Modifier.taps()) {
                    MenuEntry(R.drawable.ic_content_copy, R.string.copy_number) { menu = false; ctx.copy(number) }
                    MenuEntry(R.drawable.ic_search, R.string.search_web) {
                        menu = false
                        ctx.open(Intent(Intent.ACTION_WEB_SEARCH).putExtra(android.app.SearchManager.QUERY, Labels.plainNumber(number)))
                    }
                    MenuEntry(R.drawable.ic_home, R.string.add_to_home) { menu = false; Shortcuts.pin(ctx, Labels.number(number), number, null) }
                }
            }
        },
    ) {
        item(key = "actions") {
            ActionsCard {
                RoundAction(R.drawable.ic_call, stringResource(R.string.call), Modifier.weight(1f)) { caller.call(number) }
                RoundAction(R.drawable.ic_message, stringResource(R.string.message), Modifier.weight(1f)) { ctx.sendMessage(number) }
                RoundAction(R.drawable.ic_person_add, stringResource(R.string.add), Modifier.weight(1f)) { nav.open(Dest.EDIT_CONTACT, "new:$number") }
                RoundAction(
                    if (blocked) R.drawable.ic_check else R.drawable.ic_block, stringResource(if (blocked) R.string.unblock else R.string.block), Modifier.weight(1f),
                    tint = MaterialTheme.colorScheme.error,
                ) { setBlocked(!blocked) }
            }
        }
        if (pack != null) item(key = "pack") {
            CardSlot {
                    val c = MaterialTheme.colorScheme
                    Surface(shape = MaterialTheme.shapes.large, color = c.errorContainer, contentColor = c.onErrorContainer) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            AppIcon(R.drawable.ic_warning)
                            Text(stringResource(Labels.packText(pack.id)), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
        }
        item(key = "more") {
            CardSlot {
                    Group {
                        NavRow(stringResource(R.string.add_to_contact), null, R.drawable.ic_person) { nav.open(Dest.PICK_CONTACT, number) }
                        if (iso == "FR") NavRow(stringResource(R.string.report_33700), stringResource(R.string.report_33700_text), R.drawable.ic_report) { ctx.report33700(number) }
                        NavRow(stringResource(R.string.allow_always), stringResource(R.string.allow_always_text), R.drawable.ic_verified, chevron = false) {
                            scope.launch { Graph.spam.allow(number); setBlocked(false); messages.show(ctx.getString(R.string.allowed_done)) }
                        }
                    }
                }
        }
        item(key = "history") { HistoryCard(history, tone.base) { nav.open(Dest.HISTORY, "n:$number") } }
        item(key = "calls") { CardSlot { CallOptions(number, listOf(number), null) } }
    }
}

/** Every call with a person or a number. [arg] is "c:<contact id>" or "n:<number>". */
@Composable
fun HistoryPage(arg: String, nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val contact by produceState<ContactDetail?>(null, arg) { value = arg.removePrefix("c:").takeIf { arg.startsWith("c:") }?.toLongOrNull()?.let { Graph.contacts.detail(it) } }
    val numbers = if (arg.startsWith("n:")) listOf(arg.drop(2)) else contact?.phones.orEmpty().map { it.value }
    val entries = rememberHistory(numbers)
    val name = contact?.name
    val tone = rememberTone(name)
    var askDelete by remember { mutableStateOf(false) }
    io.github.joynix28.dialer.ui.components.Page(
        name ?: numbers.firstOrNull()?.let { Labels.number(it) }.orEmpty(), onBack = nav::back,
        actions = { if (entries.isNotEmpty()) IconAction(R.drawable.ic_delete, R.string.delete) { askDelete = true } },
    ) { p ->
        val days = remember(entries) { entries.groupBy { Labels.day(ctx, it.dateMillis) }.toList() }
        val longest = remember(entries) { entries.maxOfOrNull { it.durationSec }?.coerceAtLeast(1) ?: 1 }
        val stats = remember(entries) { io.github.joynix28.dialer.data.CallGrouping.stats(entries) }
        androidx.compose.foundation.lazy.LazyColumn(contentPadding = p, horizontalAlignment = Alignment.CenterHorizontally) {
            item {
                CardSlot {
                    Group {
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                            Stat(stats.incoming.toString(), stringResource(R.string.filter_incoming))
                            Stat(stats.outgoing.toString(), stringResource(R.string.filter_outgoing))
                            Stat(stats.missed.toString(), stringResource(R.string.filter_missed))
                            Stat(Labels.clock(stats.talkSec), stringResource(R.string.talk_time))
                        }
                    }
                }
            }
            days.forEach { (day, list) ->
                item(key = day + list.first().id) { CardSlot { Group(day) { list.forEach { HistoryRow(it, longest, tone.base, showDay = false) } } } }
            }
        }
    }
    if (askDelete) ConfirmDialog(
        stringResource(R.string.clear_history), stringResource(R.string.delete_calls_text), stringResource(R.string.delete), danger = true, onDismiss = { askDelete = false },
    ) { askDelete = false; scope.launch { Graph.callLogs.delete(entries.map { it.id }); nav.back() } }
}

@Composable
private fun Stat(value: String, label: String) = Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(6.dp)) {
    Text(value, style = MaterialTheme.typography.titleLarge)
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// --- Pieces

@Composable
fun MenuEntry(icon: Int, label: Int, danger: Boolean = false, onClick: () -> Unit) {
    val color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    DropdownMenuItem(text = { Text(stringResource(label), color = color) }, leadingIcon = { AppIcon(icon, tint = color) }, onClick = onClick)
}

@Composable
private fun rememberHistory(numbers: List<String>): List<CallEntry> {
    val rows by Graph.recents.rows.collectAsStateWithLifecycle()
    val h by produceState(emptyList<CallEntry>(), numbers, rows) { value = Graph.callLogs.history(numbers) }
    return h
}

@Composable
fun rememberVideoCalls(): Boolean {
    val v by produceState(false) { value = withContext(Dispatchers.IO) { Graph.sims.list().any { it.video } } }
    return v
}

@Composable
fun rememberBlocked(number: String): Pair<Boolean, (Boolean) -> Unit> {
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val blocked by produceState(false, number, version) { value = Graph.spam.isBlocked(number) }
    return blocked to { on ->
        scope.launch {
            if (on) Graph.spam.block(number) else Graph.spam.forget(number)
            version++
            if (on) messages.show(ctx.getString(R.string.blocked_done), ctx.getString(R.string.undo)) { scope.launch { Graph.spam.forget(number); version++ } }
        }
    }
}

@Composable
private fun NumberRow(p: DetailItem, nav: Navigator, name: String) {
    val ctx = LocalContext.current
    val caller = LocalCaller.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    val (blocked, setBlocked) = rememberBlocked(p.value)
    val shown = remember(p.value) { Labels.number(p.value) }
    Row(
        Modifier.fillMaxWidth().clickableRow(onClickLabel = stringResource(R.string.call), onLongClick = { menu = true }, onLongClickLabel = stringResource(R.string.more_options)) { caller.call(p.value) }
            .heightIn(min = 60.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(if (blocked) R.drawable.ic_block else R.drawable.ic_call, tint = if (blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        HSpace(16.dp)
        Column(Modifier.weight(1f)) {
            Text(shown, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (blocked) stringResource(R.string.blocked_number) else p.label, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconAction(R.drawable.ic_message, R.string.message) { ctx.sendMessage(p.value) }
        Box {
            IconAction(R.drawable.ic_more_vert, R.string.more_options) { menu = true }
            DropdownMenu(menu, { menu = false }, Modifier.taps()) {
                MenuEntry(R.drawable.ic_content_copy, R.string.copy_number) { menu = false; ctx.copy(Labels.plainNumber(p.value)) }
                MenuEntry(R.drawable.ic_speed_dial, R.string.speed_dial) { menu = false; nav.open(Dest.SPEED_DIAL, "0:${p.value}:$name") }
                MenuEntry(if (blocked) R.drawable.ic_check else R.drawable.ic_block, if (blocked) R.string.unblock else R.string.block, danger = !blocked) {
                    menu = false; scope.launch { setBlocked(!blocked) }
                }
            }
        }
    }
}

/** "Appel vocal WhatsApp", "Message Signal": rows other apps attach to the contact. */
@Composable
private fun AppRow(a: AppAction) {
    val ctx = LocalContext.current
    val intent = remember(a) { Intent(Intent.ACTION_VIEW).setDataAndType(ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, a.dataId), a.mimeType) }
    val icon by produceState<ImageBitmap?>(null, a) { value = withContext(Dispatchers.IO) { appIcon(ctx, intent) } }
    Row(
        Modifier.fillMaxWidth().clickableRow { ctx.open(intent) }.heightIn(min = 56.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val i = icon
        if (i != null) Image(i, null, Modifier.size(24.dp)) else AppIcon(R.drawable.ic_voice, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        HSpace(16.dp)
        Text(a.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    }
}

private fun appIcon(ctx: Context, intent: Intent): ImageBitmap? = runCatching {
    val pkg = intent.resolveActivity(ctx.packageManager)?.packageName?.takeIf { it != "android" } ?: return null
    val d = ctx.packageManager.getApplicationIcon(pkg)
    val px = (24 * ctx.resources.displayMetrics.density).toInt()
    Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { b -> d.setBounds(0, 0, px, px); d.draw(Canvas(b)) }.asImageBitmap()
}.getOrNull()

@Composable
private fun DetailRow(i: DetailItem) {
    val ctx = LocalContext.current
    val (icon, action) = when (i.kind) {
        DetailItem.Kind.EMAIL -> R.drawable.ic_mail to Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", i.value, null))
        DetailItem.Kind.ADDRESS -> R.drawable.ic_location_on to Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(i.value)))
        DetailItem.Kind.WEBSITE -> R.drawable.ic_link to Intent(Intent.ACTION_VIEW, Uri.parse(if ("://" in i.value) i.value else "https://" + i.value))
        DetailItem.Kind.EVENT -> R.drawable.ic_cake to null
        DetailItem.Kind.NOTE -> R.drawable.ic_notes to null
        DetailItem.Kind.NICKNAME -> R.drawable.ic_person to null
        DetailItem.Kind.OTHER -> R.drawable.ic_info to null
        else -> R.drawable.ic_group to null
    }
    val value = if (i.kind == DetailItem.Kind.EVENT) Labels.isoDate(ctx, i.value) else i.value
    if (action != null) NavRow(value, i.label.ifBlank { null }, icon, chevron = false) { ctx.open(action) }
    else InfoRow(value, i.label.ifBlank { null }, icon)
}

/** Note, SIM, recording and ringtone: what applies to the next calls with this person. */
@Composable
private fun CallOptions(main: String, numbers: List<String>, contact: ContactDetail?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val iso = remember { Graph.sims.countryIso }
    val key = remember(main) { PhoneNumbers.key(main, iso) }
    val note by Graph.db.note(key).collectAsStateWithLifecycle("")
    val chosen by Graph.settings.recordChosen.flow.collectAsStateWithLifecycle()
    val mode by Graph.settings.recordMode.flow.collectAsStateWithLifecycle()
    val sims by produceState(emptyList<Sim>()) { value = withContext(Dispatchers.IO) { Graph.sims.list() } }
    var simVersion by remember { mutableIntStateOf(0) }
    val sim by produceState<String?>(null, key, simVersion) { value = withContext(Dispatchers.IO) { Graph.db.simChoice(key) } }
    var editNote by remember { mutableStateOf(false) }

    Group(stringResource(R.string.for_calls)) {
        NavRow(stringResource(R.string.note), note.ifBlank { stringResource(R.string.note_empty) }, R.drawable.ic_notes, chevron = false) { editNote = true }
        if (sims.size > 1) ChoiceRow(
            stringResource(R.string.call_with), sim, listOf<Pair<String?, String>>(null to stringResource(R.string.sim_ask_auto)) + sims.map { it.id to "${it.position} ${it.label}" },
            icon = R.drawable.ic_sim_card,
        ) { pick -> scope.launch { numbers.forEach { Graph.db.setSimChoice(PhoneNumbers.key(it, iso), pick) }; simVersion++ } }
        if (mode != RecordMode.OFF) {
            val on = numbers.any { n -> chosen.any { PhoneNumbers.same(it, n, iso) } }
            SwitchRow(stringResource(R.string.always_record), on, stringResource(if (mode == RecordMode.ALL) R.string.always_record_all else R.string.always_record_text), R.drawable.ic_record) { v ->
                val rest = chosen.filterNot { c -> numbers.any { PhoneNumbers.same(c, it, iso) } }
                Graph.settings.recordChosen.value = if (v) rest + numbers else rest
            }
        }
        if (contact != null) RingtoneRow(contact)
    }
    if (editNote) TextDialog(
        stringResource(R.string.note), note, stringResource(R.string.note), onDismiss = { editNote = false }, text = stringResource(R.string.note_help), multiline = true,
    ) { t -> Graph.scope.launch { Graph.db.setNote(key, t.trim()) } }
}

@Composable
private fun RingtoneRow(d: ContactDetail) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val title by produceState("", d.ringtone) {
        value = withContext(Dispatchers.IO) { d.ringtone?.let { u -> runCatching { RingtoneManager.getRingtone(ctx, Uri.parse(u))?.getTitle(ctx) }.getOrNull() }.orEmpty() }
    }
    val pick = rememberContactTone()
    NavRow(stringResource(R.string.ringtone), title.ifBlank { stringResource(R.string.by_default) }, R.drawable.ic_music) { pick(d.id, d.ringtone) }
}

/** Android's own picker, for the sound of one person. */
@Composable
fun rememberContactTone(onSaved: () -> Unit = {}): (id: Long, current: String?) -> Unit {
    val scope = rememberCoroutineScope()
    var target by rememberSaveable { mutableStateOf(-1L) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK && target >= 0) {
            @Suppress("DEPRECATION")
            val uri = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            val default = uri == RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val id = target
            scope.launch { Graph.contacts.ringtone(id, if (default) null else uri?.toString()); onSaved() }
        }
    }
    return { id, current ->
        target = id
        runCatching {
            pick.launch(
                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current?.let { Uri.parse(it) }),
            )
        }
    }
}

/** The contact card as a .vcf produced by the contacts provider. */
private fun Context.shareContact(d: ContactDetail) {
    val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, d.lookupKey)
    open(
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).setType(ContactsContract.Contacts.CONTENT_VCARD_TYPE).putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, d.name).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null,
        ),
    )
}

/** Several people in one file, for one or many. */
fun Context.shareContacts(people: List<io.github.joynix28.dialer.data.Contact>) {
    val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_MULTI_VCARD_URI, Uri.encode(people.joinToString(":") { it.lookupKey }))
    open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(ContactsContract.Contacts.CONTENT_VCARD_TYPE).putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, people.singleOrNull()?.name).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
}

@Composable
fun originName(k: Origin.Kind): String = when (k) {
    Origin.Kind.PHONE -> stringResource(R.string.origin_phone)
    Origin.Kind.GOOGLE -> "Google"
    Origin.Kind.SIM -> stringResource(R.string.origin_sim)
    Origin.Kind.MAKER -> stringResource(R.string.origin_maker)
    Origin.Kind.WORK -> stringResource(R.string.origin_work)
    Origin.Kind.APP -> stringResource(R.string.origin_app)
    Origin.Kind.OTHER -> stringResource(R.string.origin_other)
}

fun originIcon(k: Origin.Kind): Int = when (k) {
    Origin.Kind.PHONE -> R.drawable.ic_phone_device
    Origin.Kind.GOOGLE, Origin.Kind.MAKER, Origin.Kind.OTHER -> R.drawable.ic_cloud
    Origin.Kind.SIM -> R.drawable.ic_sim_card
    Origin.Kind.WORK -> R.drawable.ic_work
    Origin.Kind.APP -> R.drawable.ic_link
}

/** French reporting service for unwanted calls. The user reviews the text and sends it. */
fun Context.report33700(number: String) =
    sendMessage("33700", "spam vocal " + PhoneNumbers.national(number, Graph.sims.countryIso))
