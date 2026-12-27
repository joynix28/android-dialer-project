// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.core.TextSearch
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.IconTile
import io.github.joynix28.dialer.ui.components.SearchField
import io.github.joynix28.dialer.ui.components.TabHeader
import io.github.joynix28.dialer.ui.components.TileRow
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.components.tabListPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val WEEK_MS = 7L * 24 * 3600 * 1000

/** One colour per subject, the same everywhere the subject appears. */
object Hue {
    val protection = Color(0xFFE0443E)
    val recordings = Color(0xFF8B45D6)
    val ai = Color(0xFF5B5BE6)
    val assistant = Color(0xFF0C8F9E)
    val contacts = Color(0xFF1D7FE0)
    val look = Color(0xFFD8408C)
    val keypad = Color(0xFF16A34A)
    val calls = Color(0xFF0E9F6E)
    val ring = Color(0xFFE07A12)
    val network = Color(0xFF0D8FB3)
    val health = Color(0xFF3F7D20)
    val tests = Color(0xFF6D6A75)
    val backup = Color(0xFF4F6D8F)
    val about = Color(0xFF7A7F87)
}

private class Section(val dest: Dest, val title: Int, val text: Int, @DrawableRes val icon: Int, val color: Color)

private val settings = listOf(
    Section(Dest.SET_CALLS, R.string.set_calls, R.string.set_calls_text, R.drawable.ic_call, Hue.calls),
    Section(Dest.SET_RING, R.string.set_ring, R.string.set_ring_text, R.drawable.ic_music, Hue.ring),
    Section(Dest.SET_REPLIES, R.string.set_replies, R.string.set_replies_text, R.drawable.ic_message, Color(0xFF2CA24F)),
    Section(Dest.SET_KEYPAD, R.string.keypad, R.string.set_keypad_text, R.drawable.ic_dialpad, Hue.keypad),
    Section(Dest.SET_LOOK, R.string.set_look, R.string.set_look_text, R.drawable.ic_palette, Hue.look),
    Section(Dest.SET_RECORDING, R.string.set_recording, R.string.set_recording_text, R.drawable.ic_mic, Hue.recordings),
    Section(Dest.SET_AI, R.string.set_ai, R.string.set_ai_text, R.drawable.ic_ai, Hue.ai),
    Section(Dest.NETWORK, R.string.network, R.string.network_text, R.drawable.ic_sim_card, Hue.network),
)

private val system = listOf(
    Section(Dest.HEALTH, R.string.health, R.string.health_text, R.drawable.ic_verified, Hue.health),
    Section(Dest.TESTS, R.string.tests, R.string.tests_text, R.drawable.ic_checklist, Hue.tests),
    Section(Dest.SET_BACKUP, R.string.set_backup, R.string.set_backup_text, R.drawable.ic_upload, Hue.backup),
    Section(Dest.ABOUT, R.string.about, R.string.about_text, R.drawable.ic_info, Hue.about),
)

@Composable
fun MoreTab(nav: Navigator) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        TabHeader(stringResource(R.string.tab_more))
        SearchField(query, { query = it }, stringResource(R.string.search_settings), Modifier.padding(horizontal = 16.dp).padding(bottom = 6.dp))
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(tabListPadding()).padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) { if (query.isBlank()) Menu(nav) else Found(query, nav) }
        }
    }
}

@Composable
private fun Menu(nav: Navigator) {
    val filtered by Graph.db.filtered.collectAsStateWithLifecycle(emptyList())
    val recordings by Graph.db.recordings.collectAsStateWithLifecycle(emptyList())
    val spam by Graph.settings.spamEnabled.flow.collectAsStateWithLifecycle()
    val assistant by Graph.settings.assistant.flow.collectAsStateWithLifecycle()
    val week = remember(filtered) { filtered.count { it.dateMillis > System.currentTimeMillis() - WEEK_MS } }
    val missing = rememberMissing()
    if (missing.isNotEmpty()) SetupCard(missing.size) { nav.open(Dest.HEALTH) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Big(
            R.string.protection, if (!spam) stringResource(R.string.off_f) else if (week == 0) stringResource(R.string.on_f) else pluralStringResource(R.plurals.filtered_week, week, week),
            R.drawable.ic_shield, Hue.protection, Modifier.weight(1f),
        ) { nav.open(Dest.PROTECTION) }
        Big(
            R.string.recordings, if (recordings.isEmpty()) stringResource(R.string.recordings_none) else pluralStringResource(R.plurals.recordings_n, recordings.size, recordings.size),
            R.drawable.ic_record, Hue.recordings, Modifier.weight(1f),
        ) { nav.open(Dest.RECORDINGS) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Big(R.string.assistant, stringResource(if (assistant) R.string.assistant_ready else R.string.assistant_short), R.drawable.ic_assistant, Hue.ai, Modifier.weight(1f)) { nav.open(Dest.SET_ASSISTANT) }
        Big(R.string.contacts_io, stringResource(R.string.contacts_io_short), R.drawable.ic_contacts, Hue.contacts, Modifier.weight(1f)) { nav.open(Dest.TRANSFER) }
    }
    Group(stringResource(R.string.settings)) { settings.forEach { s -> SectionRow(s, nav) } }
    Group(stringResource(R.string.application)) { system.forEach { s -> SectionRow(s, nav) } }
}

@Composable
private fun SectionRow(s: Section, nav: Navigator) = TileRow(stringResource(s.title), stringResource(s.text), s.icon, s.color) { nav.open(s.dest) }

@Composable
private fun Big(title: Int, text: String, icon: Int, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier) {
        Column(Modifier.clickableRow(onClick = onClick).heightIn(min = 118.dp).padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
            IconTile(icon, color, 42.dp)
            Column(Modifier.padding(top = 14.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, minLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// --- Search

/** Every setting by its name, and the page that holds it. */
private val index: List<Pair<Int, Dest>> = listOf(
    Dest.SET_LOOK to listOf(
        R.string.theme, R.string.dynamic_colour, R.string.accent_title, R.string.pure_black, R.string.glass, R.string.strong_contrast, R.string.text_size, R.string.language, R.string.open_on,
        R.string.number_style, R.string.call_photo,
    ),
    Dest.SET_KEYPAD to listOf(R.string.key_size, R.string.second_alphabet, R.string.key_tones, R.string.key_haptics, R.string.keypad_at_start, R.string.keypad_full, R.string.speed_dial),
    Dest.SET_CALLS to listOf(
        R.string.while_using, R.string.answer_with, R.string.lock_info, R.string.flip_silence, R.string.pocket_mode, R.string.floating, R.string.proximity, R.string.vibrate_answer, R.string.vibrate_end,
        R.string.after_call, R.string.caller_id, R.string.confirm_calls, R.string.warn_premium, R.string.tap_calls, R.string.swipe_actions, R.string.group_calls, R.string.power_button,
    ),
    Dest.SET_RING to listOf(R.string.ring_contacts, R.string.ring_favourites, R.string.ring_unknown, R.string.ring_suspicious, R.string.ring_rise, R.string.ring_vibration, R.string.flash_ring, R.string.speak_caller),
    Dest.SET_REPLIES to listOf(R.string.quick_replies, R.string.reply_at_once, R.string.remind_delays, R.string.remind_tell),
    Dest.SET_RECORDING to listOf(R.string.record_when, R.string.rec_folder, R.string.keep_for, R.string.shizuku, R.string.adb_title),
    Dest.SET_AI to listOf(R.string.ai_auto, R.string.ai_your_key, R.string.ai_other),
    Dest.SET_ASSISTANT to listOf(R.string.assistant, R.string.assistant_auto),
    Dest.PROTECTION to listOf(R.string.protection, R.string.quiet_hours, R.string.busy_mode),
    Dest.LISTS to listOf(R.string.sources),
    Dest.RULES to listOf(R.string.my_rules),
    Dest.NETWORK to listOf(R.string.wifi_calling, R.string.voicemail, R.string.call_forwarding, R.string.call_waiting, R.string.codes),
    Dest.TRANSFER to listOf(R.string.contacts_io, R.string.google_all, R.string.vcf_all, R.string.import_vcf),
    Dest.HEALTH to listOf(R.string.health, R.string.h_battery, R.string.h_autostart, R.string.h_accessibility),
    Dest.TESTS to listOf(R.string.test_mic, R.string.test_proximity, R.string.test_ring),
    Dest.SET_BACKUP to listOf(R.string.backup, R.string.restore),
    Dest.ABOUT to listOf(R.string.about, R.string.licence, R.string.report_bug),
).flatMap { (d, l) -> l.map { it to d } }

@Composable
private fun Found(query: String, nav: Navigator) {
    val ctx = LocalContext.current
    val res = ctx.resources
    val hits = remember(query, res) { index.map { res.getString(it.first) to it.second }.filter { TextSearch.matches(it.first, query) }.distinct().take(14) }
    if (hits.isEmpty()) { EmptyState(R.drawable.ic_search, stringResource(R.string.nothing_found), stringResource(R.string.nothing_found_text)); return }
    val all = remember { (settings + system).associateBy { it.dest } }
    Group {
        hits.forEach { (title, dest) ->
            val s = all[dest]
            val (icon, color) = when {
                s != null -> s.icon to s.color
                dest == Dest.SET_ASSISTANT -> R.drawable.ic_assistant to Hue.ai
                dest == Dest.TRANSFER -> R.drawable.ic_contacts to Hue.contacts
                else -> R.drawable.ic_shield to Hue.protection
            }
            TileRow(title, s?.let { stringResource(it.title) }?.takeIf { it != title }, icon, color) { nav.open(dest) }
        }
    }
}

/** What still prevents the app from handling every call. Re-read when coming back from system pages. */
@Composable
fun rememberMissing(): List<Health.Item> {
    val ctx = LocalContext.current
    val resumed = rememberResumeCount()
    val m by produceState(emptyList<Health.Item>(), resumed) {
        value = withContext(Dispatchers.IO) { Health.check(ctx) }.filter { it.status == Health.Status.MISSING }.map { it.item }
    }
    return m
}

/** A service is chosen and its key is there. */
@Composable
fun rememberAiReady(): Boolean {
    val p by Graph.settings.aiProvider.flow.collectAsStateWithLifecycle()
    val known by Graph.keys.known.collectAsStateWithLifecycle()
    return AiClient.ready(p, known)
}

@Composable
private fun SetupCard(count: Int, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = c.primaryContainer, contentColor = c.onPrimaryContainer) {
        Row(Modifier.fillMaxWidth().clickableRow(onClick = onClick).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(R.drawable.ic_verified, modifier = Modifier.size(28.dp))
            HSpace(16.dp)
            Column(Modifier.weight(1f)) {
                Text(pluralStringResource(R.plurals.setup_left, count, count), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.setup_left_text), style = MaterialTheme.typography.bodyMedium)
            }
            AppIcon(R.drawable.ic_chevron_right)
        }
    }
}

/** Top of the call list until this app is the default phone app. */
@Composable
fun SetupBanner() {
    val request = rememberDefaultAppRequest()
    val missing = rememberMissing()
    if (Health.Item.DEFAULT_APP !in missing) return
    val c = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = c.primaryContainer, contentColor = c.onPrimaryContainer, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.default_banner_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.default_banner_text), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = request, modifier = Modifier.padding(top = 4.dp)) { Text(stringResource(R.string.default_banner_action)) }
        }
    }
}
