// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.core.Accent
import io.github.joynix28.dialer.core.AnswerStyle
import io.github.joynix28.dialer.core.Backdrop
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.Level
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.core.RecordMode
import io.github.joynix28.dialer.core.TextSearch
import io.github.joynix28.dialer.system.DeadMode
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.system.Net
import io.github.joynix28.dialer.system.Updates
import io.github.joynix28.dialer.telecom.Placer
import io.github.joynix28.dialer.telecom.Ringer
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.IconTile
import io.github.joynix28.dialer.ui.components.NoInternetRow
import io.github.joynix28.dialer.ui.components.OnToTop
import io.github.joynix28.dialer.ui.components.Plate
import io.github.joynix28.dialer.ui.components.RowDivider
import io.github.joynix28.dialer.ui.components.SearchField
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.TabHeader
import io.github.joynix28.dialer.ui.components.TileRow
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberOffline
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.components.rememberShizuku
import io.github.joynix28.dialer.ui.components.shine
import io.github.joynix28.dialer.ui.components.tabListPadding
import io.github.joynix28.dialer.ui.theme.LocalDark
import io.github.joynix28.dialer.ui.theme.LocalLook
import io.github.joynix28.dialer.ui.theme.homeBackdrop
import io.github.joynix28.dialer.ui.theme.rememberPersonShape
import io.github.joynix28.dialer.ui.theme.show
import io.github.joynix28.dialer.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val WEEK_MS = 7L * 24 * 3600 * 1000

/** One colour per subject, the same everywhere the subject appears. */
object Hue {
    val dead = Color(0xFFC62828)
    val protection = Color(0xFF1C8A5B)
    val widgets = Color(0xFFB4570B)
    val recordings = Color(0xFF8B45D6)
    val ai = Color(0xFF5B5BE6)
    val assistant = Color(0xFF0C8F9E)
    val desk = Color(0xFF0B7A75)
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

/** @param value what is chosen now, when a word can say it: worth more than a list of what the page holds. */
private class Section(val dest: Dest, val title: Int, val text: Int, @DrawableRes val icon: Int, val color: Color)

private val calling = listOf(
    Section(Dest.SET_CALLS, R.string.set_calls, R.string.set_calls_text, R.drawable.ic_call, Hue.calls),
    Section(Dest.SET_RING, R.string.set_ring, R.string.set_ring_text, R.drawable.ic_music, Hue.ring),
    Section(Dest.SET_REPLIES, R.string.set_replies, R.string.set_replies_text, R.drawable.ic_message, Color(0xFF2CA24F)),
    Section(Dest.LANGUAGES, R.string.languages, R.string.languages_short, R.drawable.ic_languages, Color(0xFF3F6BD8)),
    Section(Dest.SET_KEYPAD, R.string.keypad, R.string.set_keypad_text, R.drawable.ic_dialpad, Hue.keypad),
    Section(Dest.NETWORK, R.string.network, R.string.network_text, R.drawable.ic_sim_card, Hue.network),
)

private val data = listOf(
    Section(Dest.TWINS, R.string.twins, R.string.twins_short, R.drawable.ic_call_merge, Color(0xFF0C8F9E)),
    Section(Dest.TRANSFER, R.string.contacts_io, R.string.contacts_io_short, R.drawable.ic_swap_calls, Hue.contacts),
    Section(Dest.SET_BACKUP, R.string.set_backup, R.string.set_backup_text, R.drawable.ic_backup, Hue.backup),
)

private val system = listOf(
    Section(Dest.SHIZUKU, R.string.link_title, R.string.link_short, R.drawable.ic_bolt, Hue.widgets),
    Section(Dest.HEALTH, R.string.health, R.string.health_text, R.drawable.ic_heartbeat, Hue.health),
    Section(Dest.TESTS, R.string.tests, R.string.tests_text, R.drawable.ic_checklist, Hue.tests),
    Section(Dest.ABOUT, R.string.about, R.string.about_text, R.drawable.ic_info, Hue.about),
)

private val updates = Section(Dest.UPDATES, R.string.updates, R.string.updates_text, R.drawable.ic_download, Hue.backup)
private val logs = Section(Dest.LOGS, R.string.log_row, R.string.log_row_text, R.drawable.ic_notes, Hue.tests)

private val settings = calling + data + listOf(
    updates, logs,
    Section(Dest.RULES, R.string.my_rules, R.string.my_rules_text, R.drawable.ic_block, Hue.dead),
    Section(Dest.EASE, R.string.ease, R.string.ease_text, R.drawable.ic_accessibility, Hue.contacts),
    Section(Dest.SET_LOOK, R.string.set_look, R.string.set_look_text, R.drawable.ic_brush, Hue.look),
    Section(Dest.WIDGETS, R.string.widgets, R.string.widgets_text, R.drawable.ic_widgets, Hue.widgets),
    Section(Dest.SET_RECORDING, R.string.set_recording, R.string.set_recording_text, R.drawable.ic_record, Hue.recordings),
    Section(Dest.SET_AI, R.string.set_ai, R.string.set_ai_text, R.drawable.ic_ai, Hue.ai),
    Section(Dest.DESK, R.string.desk, R.string.desk_short, R.drawable.ic_desk, Hue.desk),
    Section(Dest.MESSAGES, R.string.desk_messages, R.string.desk_messages_text, R.drawable.ic_voicemail, Hue.desk),
    Section(Dest.DEAD, R.string.dead_mode, R.string.dead_text, R.drawable.ic_offline, Hue.dead),
)

@Composable
fun MoreTab(nav: Navigator) {
    var query by rememberSaveable { mutableStateOf("") }
    val scroll = rememberScrollState()
    OnToTop { scroll.animateScrollTo(0) }
    Column(Modifier.fillMaxSize()) {
        TabHeader(stringResource(R.string.settings))
        SearchField(query, { query = it }, stringResource(R.string.search_settings), Modifier.padding(horizontal = 16.dp).padding(bottom = 6.dp))
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(scroll).padding(tabListPadding()).padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) { if (query.isBlank()) Menu(nav) else Found(query, nav) }
        }
    }
}

/** What the app does for its user, on or off at a glance and in one touch; then what is changed once and forgotten. */
@Composable
private fun Menu(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val filtered by Graph.db.filtered.collectAsStateWithLifecycle(emptyList())
    val recordings by Graph.db.recordings.collectAsStateWithLifecycle(emptyList())
    val spam by s.spamEnabled.flow.collectAsStateWithLifecycle()
    val assistant by s.assistant.flow.collectAsStateWithLifecycle()
    val auto by s.aiAutoSummary.flow.collectAsStateWithLifecycle()
    val mode by s.recordMode.flow.collectAsStateWithLifecycle()
    val consent by s.recordConsentSeen.flow.collectAsStateWithLifecycle()
    val until by s.deadUntil.flow.collectAsStateWithLifecycle()
    val dead = rememberDead()
    val own = rememberOwnEar()
    val ai = rememberAiReady() || own
    val offline = rememberOffline()
    val week = remember(filtered) { filtered.count { it.dateMillis > System.currentTimeMillis() - WEEK_MS } }
    val missing = rememberMissing()
    if (missing.isNotEmpty()) SetupCard(missing.size) { nav.open(Dest.HEALTH) }
    val update by Updates.state.collectAsStateWithLifecycle()
    (update as? Updates.State.Found)?.let { u -> Card(R.drawable.ic_download, stringResource(R.string.update_there, u.release.version), stringResource(R.string.update_touch)) { nav.open(Dest.UPDATES) } }
    val sent by s.glassHintSeen.flow.collectAsStateWithLifecycle()
    if (!sent) GlassCard { s.glassHintSeen.value = true }

    val recording = consent && mode != RecordMode.OFF && mode != RecordMode.MANUAL
    val short by s.menuShort.flow.collectAsStateWithLifecycle()
    val main = listOf(
        Feature(
            R.string.protection, if (!spam) stringResource(R.string.off_f) else if (week == 0) stringResource(R.string.on_f) else pluralStringResource(R.plurals.filtered_week, week, week), R.drawable.ic_shield, Hue.protection, spam,
            { s.spamEnabled.value = it },
        ) { nav.open(Dest.PROTECTION) },
        Feature(
            R.string.dead_mode, if (!dead) stringResource(R.string.dead_tile_off) else until.toLongOrNull()?.let { stringResource(R.string.dead_until_short, Labels.time(ctx, it)) } ?: stringResource(R.string.dead_on_text), R.drawable.ic_offline, Hue.dead, dead,
            { DeadMode.set(ctx, it) },
        ) { nav.open(Dest.DEAD) },
        Feature(
            R.string.w_record_long, if (recording) stringResource(R.string.record_tile_auto) else if (recordings.isEmpty()) stringResource(R.string.record_tile_manual) else pluralStringResource(R.plurals.recordings_n, recordings.size, recordings.size), R.drawable.ic_record, Hue.recordings, recording,
            // What the law asks is read on the page before anything records by itself.
            { if (!consent) nav.open(Dest.SET_RECORDING) else s.recordMode.value = if (it) RecordMode.ALL else RecordMode.MANUAL },
        ) { nav.open(Dest.SET_RECORDING) },
        Feature(
            R.string.ai_tile, stringResource(if (offline && !own) R.string.net_stopped else if (!ai) R.string.ai_tile_key else if (auto) R.string.ai_tile_on else R.string.off), R.drawable.ic_ai, Hue.ai, ai && auto,
            { if (own || !Net.missing()) { if (ai) s.aiAutoSummary.value = it else nav.open(Dest.SET_AI) } },
        ) { nav.open(Dest.SET_AI) },
    )
    if (short) Group { main.forEach { FeatureRow(it) } }
    else main.chunked(2).forEach { (a, b) -> Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) { Tile(a, Modifier.weight(1f).fillMaxHeight()); Tile(b, Modifier.weight(1f).fillMaxHeight()) } }
    Fold(short, R.string.set_group_tools, R.drawable.ic_widgets, Hue.protection, plain = true) {
        TileRow(stringResource(R.string.my_rules), stringResource(R.string.my_rules_text), R.drawable.ic_block, Hue.dead) { nav.open(Dest.RULES) }
        TileRow(stringResource(R.string.voicemail), stringResource(R.string.voicemail_call), R.drawable.ic_voicemail, Hue.network) { if (Placer.voicemail(ctx) != Placer.Result.Done) ctx.toast(R.string.voicemail_none) }
        TileRow(stringResource(R.string.recordings), if (recordings.isEmpty()) stringResource(R.string.recordings_none) else pluralStringResource(R.plurals.recordings_n, recordings.size, recordings.size), R.drawable.ic_notes, Hue.recordings) { nav.open(Dest.RECORDINGS) }
        val shizuku = rememberShizuku()
        val off = shizuku != null && shizuku != io.github.joynix28.dialer.system.ShizukuWatch.State.READY
        TileRow(stringResource(R.string.assistant), stringResource(if (off) R.string.needs_shizuku else if (assistant) R.string.assistant_ready else R.string.assistant_short), R.drawable.ic_assistant, Hue.assistant, faded = off) { nav.open(Dest.SET_ASSISTANT) }
        val desk by s.desk.flow.collectAsStateWithLifecycle()
        val away by s.deskAway.flow.collectAsStateWithLifecycle()
        val fresh by s.deskNew.flow.collectAsStateWithLifecycle()
        TileRow(
            stringResource(R.string.desk), stringResource(if (off) R.string.needs_shizuku else if (!desk) R.string.desk_short else if (away) R.string.desk_away_short else R.string.desk_on_short), R.drawable.ic_desk, Hue.desk,
            badge = fresh.size.takeIf { it > 0 }?.toString(), faded = off,
        ) { nav.open(Dest.DESK) }
        val typed by s.textCall.flow.collectAsStateWithLifecycle()
        TileRow(stringResource(R.string.text_call), stringResource(if (off) R.string.needs_shizuku else if (typed) R.string.text_on else R.string.text_short), R.drawable.ic_keyboard, Hue.assistant, faded = off) { nav.open(Dest.SET_TEXT) }
    }
    LookCard(nav)
    Fold(short, R.string.set_group_calls, R.drawable.ic_call, Hue.calls) { calling.forEach { x -> TileRow(stringResource(x.title), current(x.dest) ?: stringResource(x.text), x.icon, x.color) { nav.open(x.dest) } } }
    Fold(short, R.string.set_group_data, R.drawable.ic_contacts, Hue.contacts) { data.forEach { x -> SectionRow(x, nav) } }
    Fold(short, R.string.application, R.drawable.ic_info, Hue.about) { system.forEach { x -> SectionRow(x, nav) }; RowDivider(); NoInternetRow(); RowDivider(); SectionRow(updates, nav) }
    Fold(short, R.string.log_title, R.drawable.ic_notes, Hue.tests) {
        SectionRow(logs, nav)
        val keep by s.logs.flow.collectAsStateWithLifecycle()
        SwitchRow(stringResource(R.string.log_keep), keep, stringResource(R.string.log_keep_text), R.drawable.ic_history) { on ->
            if (!on) Logbook.add("app", "logs switched off")
            s.logs.value = on
            Logbook.on = on
            if (on) Logbook.add("app", "logs switched on")
        }
    }
}

/** A group of the menu. In the short one it is a line that opens. @param plain without a title when it is always open. */
@Composable
private fun Fold(short: Boolean, title: Int, icon: Int, color: Color, plain: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    if (!short) { Group(if (plain) null else stringResource(title), content = content); return }
    var open by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(220), label = "turn")
    Plate(Modifier.fillMaxWidth()) {
        Column {
            val said = stringResource(if (open) R.string.fold_open else R.string.fold_closed)
            Row(Modifier.fillMaxWidth().clickableRow { open = !open }.semantics { stateDescription = said }.heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(icon, color)
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(horizontal = 14.dp))
                AppIcon(R.drawable.ic_expand_more, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = turn })
            }
            androidx.compose.animation.AnimatedVisibility(open) { Column(Modifier.padding(bottom = 4.dp), content = content) }
        }
    }
}

/** What is chosen now, when a few words can say it. */
@Composable
private fun current(d: Dest): String? {
    val ctx = LocalContext.current
    val s = Graph.settings
    return when (d) {
        Dest.SET_CALLS -> {
            val how by s.answerStyle.flow.collectAsStateWithLifecycle()
            stringResource(when (how) { AnswerStyle.SLIDE -> R.string.answer_slide; AnswerStyle.WIDE -> R.string.answer_wide; AnswerStyle.BUTTONS -> R.string.answer_buttons })
                // German writes its nouns with a capital, everywhere.
                .let { w -> stringResource(R.string.x_is, stringResource(R.string.answer_with), if (ctx.resources.configuration.locales[0].language == "de") w else w.lowercase()) }
        }
        Dest.SET_RING -> {
            val own by s.ringContacts.flow.collectAsStateWithLifecycle()
            val name by produceState<String?>(null, own) { value = withContext(Dispatchers.IO) { Ringer.title(ctx, own) } }
            name
        }
        Dest.SET_REPLIES -> {
            val own by s.quickReplies.flow.collectAsStateWithLifecycle()
            own.firstOrNull()?.let { stringResource(R.string.quoted, it) }
        }
        Dest.LANGUAGES -> {
            val ticked by s.languages.flow.collectAsStateWithLifecycle()
            val first by s.languageFirst.flow.collectAsStateWithLifecycle()
            remember(ticked, first) { io.github.joynix28.dialer.assistant.Tongues.let { t -> t.known(ctx).joinToString(", ") { l -> t.name(ctx, l) } } }
        }
        else -> null
    }
}

@Composable
private fun SectionRow(s: Section, nav: Navigator) = TileRow(stringResource(s.title), stringResource(s.text), s.icon, s.color) { nav.open(s.dest) }

/** One of the four things the app does by itself. The switch switches, the rest opens its page. */
private class Feature(val title: Int, val text: String, val icon: Int, val color: Color, val on: Boolean, val onSwitch: (Boolean) -> Unit, val onOpen: () -> Unit) {
    /** Said as an action: the name alone already belongs to the tile. */
    val action: String @Composable get() = stringResource(R.string.x_is, stringResource(if (on) R.string.turn_off else R.string.turn_on), stringResource(title))
}

/** On one line, for the short menu. */
@Composable
private fun FeatureRow(f: Feature) = Row(
    Modifier.fillMaxWidth().clickableRow(onClick = f.onOpen).heightIn(min = 64.dp).padding(start = 14.dp, end = 14.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    IconTile(f.icon, f.color)
    Column(Modifier.weight(1f)) {
        Text(stringResource(f.title), style = MaterialTheme.typography.bodyLarge)
        Text(f.text, style = MaterialTheme.typography.bodySmall, color = if (f.on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    val name = f.action
    Switch(f.on, f.onSwitch, Modifier.semantics { contentDescription = name })
}

/** Coloured when it works. */
@Composable
private fun Tile(f: Feature, modifier: Modifier) = with(f) {
    val c = MaterialTheme.colorScheme
    val lit by animateFloatAsState(if (on) 1f else 0f, tween(280), label = "lit")
    val ink = lerp(c.onSurface, Color.White, lit)
    val brush = shine(color)
    Surface(shape = MaterialTheme.shapes.extraLarge, color = c.surfaceContainer, modifier = modifier) {
        Column(Modifier.drawBehind { drawRect(brush, alpha = lit) }.clickableRow(onClick = onOpen).heightIn(min = 124.dp).padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(lerp(color, Color.White.copy(alpha = 0.22f), lit)), contentAlignment = Alignment.Center) { AppIcon(icon, tint = Color.White, modifier = Modifier.size(24.dp)) }
                Box(Modifier.weight(1f))
                val name = action
                Switch(
                    on, onSwitch, Modifier.semantics { contentDescription = name },
                    colors = SwitchDefaults.colors(checkedTrackColor = Color.White.copy(alpha = 0.95f), checkedThumbColor = color, checkedBorderColor = Color.Transparent),
                )
            }
            Column(Modifier.padding(top = 12.dp)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(text, style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = if (on) 0.92f else 0.72f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Colours, shapes and home screen: the one place of the settings that is there for pleasure. */
@Composable
private fun LookCard(nav: Navigator) {
    val c = MaterialTheme.colorScheme
    val accent = LocalLook.current.accent
    Surface(shape = MaterialTheme.shapes.extraLarge, color = c.surfaceContainer) {
        Column {
            Column(Modifier.fillMaxWidth().homeBackdrop(Backdrop.MESH, accent, c.surfaceContainer, LocalDark.current).clickableRow { nav.open(Dest.SET_LOOK) }.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Accent.GREEN, Accent.SKY, Accent.VIOLET, Accent.PINK, Accent.ORANGE).forEach { a -> Box(Modifier.size(30.dp).clip(rememberPersonShape()).background(shine(Color(a.argb.toInt())))) }
                    Box(Modifier.size(30.dp).clip(rememberPersonShape()).background(c.surfaceContainerHighest), contentAlignment = Alignment.Center) { AppIcon(R.drawable.ic_add, tint = c.onSurfaceVariant, modifier = Modifier.size(16.dp)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.set_look), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.set_look_text), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                    }
                    AppIcon(R.drawable.ic_chevron_right, tint = c.outline, modifier = Modifier.size(20.dp))
                }
            }
            RowDivider()
            val level by Graph.settings.level.flow.collectAsStateWithLifecycle()
            SwitchRow(stringResource(R.string.lv_switch), level == Level.LIGHT, stringResource(R.string.lv_switch_text), R.drawable.ic_swatches) { Graph.settings.show(if (it) Level.LIGHT else Level.RICH) }
            TileRow(stringResource(R.string.widgets), stringResource(R.string.widgets_text), R.drawable.ic_widgets, Hue.widgets) { nav.open(Dest.WIDGETS) }
            TileRow(stringResource(R.string.ease), stringResource(R.string.ease_text), R.drawable.ic_accessibility, Hue.contacts) { nav.open(Dest.EASE) }
        }
    }
}

// --- Search

/** Every setting by its name, and the page that holds it. */
private val index: List<Pair<Int, Dest>> = listOf(
    Dest.SET_LOOK to listOf(
        R.string.theme, R.string.dynamic_colour, R.string.accent_title, R.string.pure_black, R.string.glass, R.string.strong_contrast, R.string.text_size, R.string.language, R.string.open_on,
        R.string.number_style, R.string.call_photo, R.string.st_font, R.string.st_background, R.string.st_bar_names, R.string.st_bar_size, R.string.st_order, R.string.st_calm, R.string.st_density, R.string.st_corners,
        R.string.lv_title, R.string.lv_light, R.string.st_mine, R.string.st_force, R.string.st_second, R.string.st_bar_shape, R.string.st_cards, R.string.st_rows, R.string.st_filters, R.string.st_icons, R.string.st_menu, R.string.st_panel,
        R.string.st_pictures, R.string.st_swipe, R.string.st_icon, R.string.st_styles, R.string.back_low, R.string.key_shape, R.string.key_weight, R.string.ring_buttons, R.string.answer_left, R.string.call_waves, R.string.call_face,
    ),
    Dest.SET_KEYPAD to listOf(R.string.key_size, R.string.second_alphabet, R.string.key_tones, R.string.key_haptics, R.string.keypad_at_start, R.string.keypad_full, R.string.speed_dial),
    Dest.SET_CALLS to listOf(
        R.string.while_using, R.string.answer_with, R.string.lock_info, R.string.flip_silence, R.string.pocket_mode, R.string.floating, R.string.proximity, R.string.vibrate_answer, R.string.vibrate_end,
        R.string.after_call, R.string.caller_id, R.string.confirm_calls, R.string.warn_premium, R.string.tap_calls, R.string.swipe_actions, R.string.group_calls, R.string.power_button, R.string.louder,
    ),
    Dest.SET_RING to listOf(R.string.ring_contacts, R.string.ring_favourites, R.string.ring_unknown, R.string.ring_suspicious, R.string.ring_rise, R.string.ring_vibration, R.string.flash_ring, R.string.speak_caller),
    Dest.SET_REPLIES to listOf(R.string.quick_replies, R.string.reply_at_once, R.string.remind_delays, R.string.remind_tell),
    Dest.SET_RECORDING to listOf(R.string.record_when, R.string.slip, R.string.rec_folder, R.string.keep_for, R.string.shizuku, R.string.link_own),
    Dest.SET_AI to listOf(R.string.ai_auto, R.string.ai_your_key, R.string.ai_services, R.string.ai_add),
    Dest.SET_EAR to listOf(R.string.ear_title, R.string.ear_language),
    Dest.SET_APPS to listOf(R.string.app_calls),
    Dest.SET_COPY to listOf(R.string.copy_title, R.string.copy_drive),
    Dest.SET_ASSISTANT to listOf(R.string.assistant, R.string.assistant_auto, R.string.assistant_pace, R.string.assistant_beep, R.string.assistant_count, R.string.assistant_moment, R.string.assistant_writer),
    Dest.SET_TEXT to listOf(R.string.text_call, R.string.text_speaker, R.string.text_writer, R.string.text_hello, R.string.text_phrases),
    Dest.DESK to listOf(R.string.desk, R.string.desk_on, R.string.desk_messages, R.string.desk_plans),
    Dest.DESK_VOICE to listOf(R.string.desk_voice_pick, R.string.desk_speed),
    Dest.SET_HOLD to listOf(R.string.hold_page, R.string.hold_on),
    Dest.LANGUAGES to listOf(R.string.languages, R.string.languages_first),
    Dest.DEAD to listOf(R.string.dead_mode, R.string.dead_reply, R.string.dead_tile),
    Dest.WIDGETS to listOf(R.string.widgets, R.string.w_opacity, R.string.w_panel, R.string.w_dialer, R.string.w_person),
    Dest.UPDATES to listOf(R.string.updates, R.string.update_self, R.string.update_new),
    Dest.ICON_STUDIO to listOf(R.string.icon_studio, R.string.icon_symbols, R.string.scene_picture),
    Dest.PROTECTION to listOf(R.string.protection, R.string.quiet_hours, R.string.busy_mode),
    Dest.LISTS to listOf(R.string.sources),
    Dest.RULES to listOf(R.string.my_rules, R.string.kw_block),
    Dest.EASE to listOf(R.string.ease, R.string.ease_simple, R.string.text_size, R.string.kw_ease),
    Dest.TWINS to listOf(R.string.twins, R.string.join),
    Dest.SHIZUKU to listOf(R.string.shizuku, R.string.link_title, R.string.link_own, R.string.shizuku_reminder, R.string.admin_title, R.string.keep_rights),
    Dest.CONSOLE to listOf(R.string.con_title, R.string.con_way),
    Dest.LOGS to listOf(R.string.log_title, R.string.log_row),
    Dest.NETWORK to listOf(R.string.wifi_calling, R.string.voicemail, R.string.call_forwarding, R.string.call_waiting, R.string.codes),
    Dest.TRANSFER to listOf(R.string.contacts_io, R.string.google_all, R.string.vcf_all, R.string.import_vcf, R.string.copy_phone, R.string.sim_people, R.string.name_sort, R.string.name_shown),
    Dest.HEALTH to listOf(R.string.health, R.string.h_battery, R.string.h_autostart, R.string.h_accessibility),
    Dest.TESTS to listOf(R.string.test_mic, R.string.test_proximity, R.string.test_ring),
    Dest.SET_BACKUP to listOf(R.string.backup, R.string.restore),
    Dest.ABOUT to listOf(R.string.about, R.string.net_off, R.string.privacy, R.string.licence, R.string.report_bug),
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
                dest == Dest.SET_ASSISTANT -> R.drawable.ic_assistant to Hue.assistant
                dest == Dest.SET_TEXT -> R.drawable.ic_keyboard to Hue.assistant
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

/** Calls are written down by the phone itself, see LocalEar. */
@Composable
fun rememberOwnEar(): Boolean {
    val on by Graph.settings.ear.flow.collectAsStateWithLifecycle()
    val model by Graph.settings.earModel.flow.collectAsStateWithLifecycle()
    val here by io.github.joynix28.dialer.ai.LocalEar.here.collectAsStateWithLifecycle()
    return on && model in here && io.github.joynix28.dialer.ai.LocalEar.possible
}

/** A service is chosen and its key is there. */
@Composable
fun rememberAiReady(): Boolean {
    val counts by Graph.keys.counts.collectAsStateWithLifecycle()
    return AiClient.keyed(counts) && !rememberOffline()
}

@Composable
private fun SetupCard(count: Int, onClick: () -> Unit) = Card(R.drawable.ic_verified, pluralStringResource(R.plurals.setup_left, count, count), stringResource(R.string.setup_left_text), onClick)

@Composable
private fun Card(@DrawableRes icon: Int, title: String, text: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = c.primaryContainer, contentColor = c.onPrimaryContainer) {
        Row(Modifier.fillMaxWidth().clickableRow(onClick = onClick).padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(icon, modifier = Modifier.size(28.dp))
            HSpace(16.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(text, style = MaterialTheme.typography.bodyMedium)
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
