// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ai.Keys
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.Setting
import io.github.joynix28.dialer.data.FilteredCall
import io.github.joynix28.dialer.spam.ListUpdateJob
import io.github.joynix28.dialer.spam.RuleType
import io.github.joynix28.dialer.spam.Sources
import io.github.joynix28.dialer.spam.SpamAction
import io.github.joynix28.dialer.spam.SpamPacks
import io.github.joynix28.dialer.spam.SpamRule
import io.github.joynix28.dialer.system.Net
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.CardItem
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.OfflineCard
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.RowDivider
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.components.TimeDialog
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.open
import io.github.joynix28.dialer.ui.theme.CallColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProtectionPage(nav: Navigator) {
    val s = Graph.settings
    val filtered by Graph.db.filtered.collectAsStateWithLifecycle(emptyList())
    val rules by Graph.db.rules.collectAsStateWithLifecycle(emptyList())
    val lists by Graph.db.lists.collectAsStateWithLifecycle(emptyList())
    val on by s.spamEnabled.flow.collectAsStateWithLifecycle()
    val packs = remember { SpamPacks.forCountry(Graph.sims.countryIso) }
    Page(stringResource(R.string.protection), onBack = nav::back) { p ->
        GroupColumn(p) {
            Group {
                Week(filtered) { nav.open(Dest.FILTERED) }
                RowDivider()
                SwitchRow(stringResource(R.string.filter_calls), s.spamEnabled, stringResource(R.string.filter_calls_text), R.drawable.ic_shield)
            }
            Group(stringResource(R.string.filter_what)) {
                packs.forEach { ActionRow(stringResource(Labels.packTitle(it.id)), s.pack(it.id), on, SpamPacks.prefixes(it).let { l -> l.take(4).joinToString(", ") + if (l.size > 4) "…" else "" }, R.drawable.ic_call_missed) }
                ActionRow(stringResource(R.string.filter_verification), s.spamVerification, on, stringResource(R.string.filter_verification_text), R.drawable.ic_verified)
                ActionRow(stringResource(R.string.filter_hidden), s.spamHidden, on, null, R.drawable.ic_visibility_off)
                ActionRow(stringResource(R.string.filter_foreign), s.spamForeign, on, null, R.drawable.ic_globe)
                ActionRow(stringResource(R.string.filter_neighbour), s.spamNeighbour, on, stringResource(R.string.filter_neighbour_text), R.drawable.ic_content_copy)
                ActionRow(stringResource(R.string.filter_not_contact), s.spamUnknown, on, stringResource(R.string.filter_not_contact_text), R.drawable.ic_person)
            }
            Group(stringResource(R.string.my_filters)) {
                NavRow(
                    stringResource(R.string.my_rules), if (rules.isEmpty()) stringResource(R.string.my_rules_text) else pluralStringResource(R.plurals.rules_n, rules.size, rules.size),
                    R.drawable.ic_block,
                ) { nav.open(Dest.RULES) }
                val total = lists.filter { it.enabled }.sumOf { it.count }
                NavRow(
                    stringResource(R.string.sources), if (total == 0) stringResource(R.string.sources_text) else pluralStringResource(R.plurals.numbers_n, total, total), R.drawable.ic_sync,
                ) { nav.open(Dest.LISTS) }
                if (lists.isNotEmpty()) ActionRow(stringResource(R.string.listed_numbers), s.spamListed, on, null, R.drawable.ic_notes)
            }
            Group(stringResource(R.string.calm)) {
                SwitchRow(stringResource(R.string.busy_mode), s.busyMode, stringResource(R.string.busy_mode_text), R.drawable.ic_busy)
                QuietRow()
                SwitchRow(stringResource(R.string.repeat_rings), s.spamRepeatRings, stringResource(R.string.repeat_rings_text), R.drawable.ic_replay)
                SwitchRow(stringResource(R.string.notify_filtered), s.spamNotify, null, R.drawable.ic_notifications)
            }
        }
    }
}

@Composable
private fun ActionRow(title: String, setting: Setting<SpamAction>, enabled: Boolean, text: String?, icon: Int) =
    ChoiceRow(title, setting, SpamAction.entries.map { it to stringResource(Labels.action(it)) }, text, icon, enabled)

/** Filtered calls of the last seven days, today on the right. */
@Composable
private fun Week(all: List<FilteredCall>, onClick: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now()
    val days = remember(all, today) {
        val byDay = all.groupingBy { Instant.ofEpochMilli(it.dateMillis).atZone(zone).toLocalDate() }.eachCount()
        (6 downTo 0).map { today.minusDays(it.toLong()) }.map { it to (byDay[it] ?: 0) }
    }
    val total = days.sumOf { it.second }
    val top = days.maxOf { it.second }.coerceAtLeast(1)
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickableRow(onClick = onClick).padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text(total.toString(), fontSize = 44.sp, lineHeight = 46.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp)
            Text(
                pluralStringResource(R.plurals.filtered_days, total), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp).width(130.dp),
            )
        }
        val spoken = days.filter { it.second > 0 }.joinToString(", ") { "${it.first.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${it.second}" }
        Row(Modifier.clearAndSetSemantics { contentDescription = spoken }, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            days.forEach { (d, n) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier.width(18.dp).height(if (n == 0) 4.dp else (6 + 46 * n / top).dp).clip(RoundedCornerShape(6.dp))
                            .background(if (n == 0) c.surfaceContainerHighest else CallColors.answer),
                    )
                    Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, androidx.compose.ui.platform.LocalConfiguration.current.locales[0]), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun QuietRow() {
    val ctx = LocalContext.current
    val s = Graph.settings
    val on by s.quietEnabled.flow.collectAsStateWithLifecycle()
    val start by s.quietStart.flow.collectAsStateWithLifecycle()
    val end by s.quietEnd.flow.collectAsStateWithLifecycle()
    var pick by rememberSaveable { mutableIntStateOf(0) }
    SwitchRow(stringResource(R.string.quiet_hours), s.quietEnabled, stringResource(R.string.quiet_hours_text), R.drawable.ic_bedtime)
    if (on) {
        NavRow(stringResource(R.string.from), Labels.minuteOfDay(ctx, start), chevron = false) { pick = 1 }
        NavRow(stringResource(R.string.until), Labels.minuteOfDay(ctx, end), chevron = false) { pick = 2 }
    }
    if (pick == 1) TimeDialog(stringResource(R.string.from), start, { pick = 0 }) { s.quietStart.value = it }
    if (pick == 2) TimeDialog(stringResource(R.string.until), end, { pick = 0 }) { s.quietEnd.value = it }
}

// --- Rules

@Composable
fun RulesPage(nav: Navigator) {
    val scope = rememberCoroutineScope()
    val rules by Graph.db.rules.collectAsStateWithLifecycle(emptyList())
    var version by remember { mutableIntStateOf(0) }
    val system by produceState(emptyList<String>(), rules, version) { value = Graph.spam.systemBlocked() }
    var edit by remember { mutableStateOf<SpamRule?>(null) }
    Page(
        stringResource(R.string.my_rules), onBack = nav::back,
        floating = {
            // With "icon" and "text" apart, somebody who listens to the screen would hear a button without a name.
            ExtendedFloatingActionButton(onClick = { edit = SpamRule(pattern = "", type = RuleType.PREFIX, action = SpamAction.BLOCK) }) { AppIcon(R.drawable.ic_add); HSpace(12.dp); Text(stringResource(R.string.add_rule)) }
        },
    ) { p ->
        GroupColumn(p) {
            if (rules.isEmpty() && system.isEmpty()) EmptyState(R.drawable.ic_block, stringResource(R.string.rules_empty_title), stringResource(R.string.rules_empty_text))
            if (rules.isNotEmpty()) Group {
                rules.forEach { r ->
                    Row(Modifier.fillMaxWidth().clickableRow { edit = r }.padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.label.ifBlank { shownPattern(r) }, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                listOfNotNull(stringResource(typeLabel(r.type)), shownPattern(r).takeIf { r.label.isNotBlank() }, stringResource(Labels.action(r.action))).joinToString(", "),
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(r.enabled, { v -> scope.launch { Graph.db.saveRule(r.copy(enabled = v)) } })
                    }
                }
            }
            if (system.isNotEmpty()) Group(stringResource(R.string.blocked_by_android)) {
                system.forEach { n ->
                    NavRow(Labels.number(n), stringResource(R.string.unblock), chevron = false) { scope.launch { Graph.spam.forget(n); version++ } }
                }
            }
        }
    }
    edit?.let { r -> RuleDialog(r, { edit = null }, onDelete = { edit = null; scope.launch { Graph.db.deleteRule(r.id) } }) { edit = null; scope.launch { Graph.db.saveRule(it) } } }
}

private fun shownPattern(r: SpamRule) = if (r.type == RuleType.EXACT) Labels.number(r.pattern) else r.pattern

private fun typeLabel(t: RuleType) = when (t) {
    RuleType.EXACT -> R.string.rule_exact
    RuleType.PREFIX -> R.string.rule_prefix
    RuleType.WILDCARD -> R.string.rule_wildcard
    RuleType.REGEX -> R.string.rule_regex
}

@Composable
private fun RuleDialog(rule: SpamRule, onDismiss: () -> Unit, onDelete: () -> Unit, onSave: (SpamRule) -> Unit) {
    var r by remember(rule) { mutableStateOf(rule) }
    val ok = when (r.type) {
        RuleType.EXACT -> r.pattern.count { it.isDigit() } >= 3
        RuleType.PREFIX -> r.pattern.count { it.isDigit() } >= 2
        RuleType.WILDCARD -> r.pattern.count { it.isDigit() } >= 2
        RuleType.REGEX -> r.pattern.length >= 2 && runCatching { Regex(r.pattern) }.isSuccess
    }
    AlertDialog(
        modifier = Modifier.taps(), onDismissRequest = onDismiss,
        title = { Text(stringResource(if (rule.id == 0L) R.string.add_rule else R.string.edit_rule)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceRow(stringResource(R.string.rule_type), r.type, RuleType.entries.map { it to stringResource(typeLabel(it)) }) { r = r.copy(type = it) }
                OutlinedTextField(
                    r.pattern, { r = r.copy(pattern = it.trim()) }, label = { Text(stringResource(R.string.number)) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    supportingText = {
                        Text(
                            stringResource(
                                when (r.type) {
                                    RuleType.EXACT -> R.string.rule_exact_help
                                    RuleType.PREFIX -> R.string.rule_prefix_help
                                    RuleType.WILDCARD -> R.string.rule_wildcard_help
                                    RuleType.REGEX -> R.string.rule_regex_help
                                },
                            ),
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = if (r.type == RuleType.REGEX) KeyboardType.Ascii else KeyboardType.Phone),
                )
                OutlinedTextField(r.label, { r = r.copy(label = it) }, label = { Text(stringResource(R.string.rule_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ChoiceRow(stringResource(R.string.rule_action), r.action, SpamAction.entries.map { it to stringResource(Labels.action(it)) }) { r = r.copy(action = it) }
            }
        },
        confirmButton = { TextButton(enabled = ok, onClick = { onSave(r) }) { Text(stringResource(R.string.save)) } },
        dismissButton = {
            if (rule.id != 0L) TextButton(onClick = onDelete) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

// --- Lists

@Composable
fun ListsPage(nav: Navigator) {
    val ctx = LocalContext.current
    val messages = LocalMessages.current
    val scope = rememberCoroutineScope()
    val lists by Graph.db.lists.collectAsStateWithLifecycle(emptyList())
    var busy by remember { mutableStateOf(false) }
    var askUrl by rememberSaveable { mutableStateOf(false) }
    var delete by remember { mutableStateOf<Long?>(null) }

    /** @param net false for a file already on the phone. */
    fun work(net: Boolean = true, block: suspend () -> Int) {
        if (busy || net && Net.missing()) return
        busy = true
        scope.launch {
            val n = runCatching { block() }.getOrNull()
            busy = false
            messages.show(if (n == null) ctx.getString(R.string.list_failed) else ctx.resources.getQuantityString(R.plurals.numbers_imported, n, n))
        }
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) work(net = false) {
            val name = withContext(Dispatchers.IO) {
                ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            } ?: "liste"
            val text = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } } ?: error("empty")
            Graph.spam.importText(name.substringBeforeLast('.'), "", text)
        }
    }
    val arcep by Graph.settings.arcepUpdatedAt.flow.collectAsStateWithLifecycle()
    val known by Graph.keys.known.collectAsStateWithLifecycle()
    var askKey by rememberSaveable { mutableStateOf(false) }
    val iso = remember { Graph.sims.countryIso }
    val french = remember { SpamPacks.forCountry(iso).isNotEmpty() }
    val resumed = rememberResumeCount()
    val saracroche = remember(resumed) { Sources.saracrocheInstalled(ctx) }
    fun date(ms: Long?) = if (ms == null || ms == 0L) null else ctx.getString(R.string.updated_on, Labels.full(ctx, ms))
    fun count(url: String) = lists.firstOrNull { it.url == url }?.let { ctx.resources.getQuantityString(R.plurals.numbers_n, it.count, it.count) + ", " + date(it.updatedAt) }

    Page(
        stringResource(R.string.sources), onBack = nav::back,
        actions = { if (busy) CircularProgressIndicator(Modifier.padding(end = 18.dp).size(22.dp), strokeWidth = 2.5.dp) else IconAction(R.drawable.ic_sync, R.string.refresh) {
            if (Net.missing()) return@IconAction
            busy = true
            scope.launch { val ok = Sources.refresh(); busy = false; messages.show(ctx.getString(if (ok) R.string.sources_done else R.string.list_failed)) }
        } },
    ) { p ->
        GroupColumn(p) {
            OfflineCard()
            Text(stringResource(R.string.sources_help), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            Group(stringResource(R.string.sources_ready)) {
                if (french) {
                    val on by Graph.settings.arcepUpdates.flow.collectAsStateWithLifecycle()
                    SwitchRow(stringResource(R.string.source_arcep), on, date(arcep.toLongOrNull()) ?: stringResource(R.string.source_arcep_text), R.drawable.ic_verified) { v ->
                        if (v && Net.missing()) return@SwitchRow
                        Graph.settings.arcepUpdates.value = v
                        if (v) work { Sources.arcep() } else { Graph.settings.arcepPrefixes.value = emptyList(); SpamPacks.fresh = emptyList() }
                    }
                }
                val block by Graph.settings.phoneBlock.flow.collectAsStateWithLifecycle()
                SwitchRow("PhoneBlock", block, count(Sources.PHONEBLOCK) ?: stringResource(R.string.source_phoneblock_text), R.drawable.ic_group) { v ->
                    if (v && Net.missing()) return@SwitchRow
                    if (v && Keys.Name.PHONEBLOCK !in known) askKey = true
                    else { Graph.settings.phoneBlock.value = v; scope.launch { Graph.db.enableList(Sources.PHONEBLOCK, v) }; if (v) work { Sources.phoneBlock() } }
                }
                val us by Graph.settings.usList.flow.collectAsStateWithLifecycle()
                SwitchRow(stringResource(R.string.source_us), us, count(Sources.US) ?: stringResource(R.string.source_us_text), R.drawable.ic_globe) { v ->
                    if (v && Net.missing()) return@SwitchRow
                    Graph.settings.usList.value = v
                    scope.launch { Graph.db.enableList(Sources.US, v) }
                    if (v) work { Sources.us() }
                }
            }
            if (french) Group("Saracroche") {
                InfoRow(stringResource(if (saracroche) R.string.saracroche_on else R.string.saracroche_off), stringResource(R.string.saracroche_text), R.drawable.ic_shield)
                NavRow(stringResource(if (saracroche) R.string.saracroche_open else R.string.saracroche_get), null, R.drawable.ic_link) { ctx.open(Sources.saracrocheIntent(ctx)) }
                if (saracroche) NavRow(stringResource(R.string.saracroche_allow), stringResource(R.string.saracroche_allow_text), R.drawable.ic_settings) { ctx.open(Sources.screeningIntent()) }
            }
            val own = lists.filter { it.url != Sources.US && it.url != Sources.PHONEBLOCK }
            Group(stringResource(R.string.lists)) {
                own.forEach { l ->
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(l.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                pluralStringResource(R.plurals.numbers_n, l.count, l.count) + ", " + Labels.full(ctx, l.updatedAt), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconAction(R.drawable.ic_delete, R.string.delete) { delete = l.id }
                        Switch(l.enabled, { v -> scope.launch { Graph.db.enableList(l.id, v) } }, modifier = Modifier.padding(end = 12.dp))
                    }
                }
                NavRow(stringResource(R.string.list_from_file), stringResource(R.string.list_from_file_text), R.drawable.ic_folder, chevron = false, enabled = !busy) {
                    file.launch(arrayOf("text/*", "application/json", "application/octet-stream"))
                }
                NavRow(stringResource(R.string.list_from_url), stringResource(R.string.list_from_url_text), R.drawable.ic_link, chevron = false, enabled = !busy) { if (!Net.missing()) askUrl = true }
            }
        }
    }
    if (askKey) TextDialog(
        "PhoneBlock", "", stringResource(R.string.ai_key), { askKey = false }, stringResource(R.string.source_phoneblock_key), validate = { it.trim().length > 8 },
    ) { v -> if (Graph.keys.set(Keys.Name.PHONEBLOCK, v)) { Graph.settings.phoneBlock.value = true; work { Sources.phoneBlock() } } }
    if (askUrl) TextDialog(
        stringResource(R.string.list_from_url), Graph.settings.listUrl.value, stringResource(R.string.web_address), { askUrl = false }, stringResource(R.string.list_url_help),
        keyboard = KeyboardType.Uri, validate = { it.trim().startsWith("https://") && it.trim().length > 12 },
    ) { v ->
        val url = v.trim()
        Graph.settings.listUrl.value = url
        work { Graph.spam.download(url).also { ListUpdateJob.schedule(ctx) } }
    }
    delete?.let { id ->
        ConfirmDialog(stringResource(R.string.delete_list), stringResource(R.string.delete_list_text), stringResource(R.string.delete), danger = true, onDismiss = { delete = null }) {
            delete = null
            scope.launch { Graph.db.deleteList(id) }
        }
    }
}

// --- Filtered calls

@Composable
fun FilteredPage(nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val calls by Graph.db.filtered.collectAsStateWithLifecycle(null)
    var askClear by remember { mutableStateOf(false) }
    Page(
        stringResource(R.string.filtered_calls), onBack = nav::back,
        actions = { if (!calls.isNullOrEmpty()) IconAction(R.drawable.ic_delete, R.string.clear_log) { askClear = true } },
    ) { p ->
        val list = calls ?: return@Page
        val days = remember(list) { list.groupBy { Labels.day(ctx, it.dateMillis) }.toList() }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = p) {
            if (list.isEmpty()) item { EmptyState(R.drawable.ic_shield, stringResource(R.string.filtered_empty_title), stringResource(R.string.filtered_empty_text)) }
            days.forEach { (day, l) ->
                item(key = day + l.first().id) { DayTitle(day) }
                itemsIndexed(l, key = { _, it -> it.id }) { i, f ->
                    val name = if (f.number.isBlank()) stringResource(R.string.hidden_number) else remember(f.number) { Labels.number(f.number) }
                    CardItem(i == 0, i == l.lastIndex, Modifier.animateItem()) { PersonRow(
                        "", null, AnnotatedString(name),
                        AnnotatedString(Labels.time(ctx, f.dateMillis) + ", " + stringResource(if (f.action == SpamAction.BLOCK) R.string.was_blocked else R.string.was_silenced) + ". " + Labels.reason(ctx, f.reason, f.detail)),
                        onClick = { if (f.number.isNotBlank()) nav.open(Dest.NUMBER, f.number) },
                    ) {
                        if (f.number.isNotBlank()) TextButton(onClick = { scope.launch { Graph.spam.allow(f.number); messages.show(ctx.getString(R.string.allowed_done)) } }) { Text(stringResource(R.string.allow)) }
                    } }
                }
            }
        }
    }
    if (askClear) ConfirmDialog(
        stringResource(R.string.clear_log), stringResource(R.string.clear_filtered_text), stringResource(R.string.delete), danger = true, onDismiss = { askClear = false },
    ) { askClear = false; scope.launch { Graph.db.clearFiltered() } }
}
