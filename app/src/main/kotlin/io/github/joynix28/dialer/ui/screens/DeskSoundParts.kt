// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.Manifest
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.assistant.Tongues
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.desk.Bed
import io.github.joynix28.dialer.desk.DeskPlan
import io.github.joynix28.dialer.desk.DeskPlay
import io.github.joynix28.dialer.desk.DeskSlot
import io.github.joynix28.dialer.desk.DeskSound
import io.github.joynix28.dialer.desk.DeskTalk
import io.github.joynix28.dialer.desk.Levels
import io.github.joynix28.dialer.desk.MicTake
import io.github.joynix28.dialer.desk.Mixer
import io.github.joynix28.dialer.desk.Say
import io.github.joynix28.dialer.desk.Tunes
import io.github.joynix28.dialer.desk.playHere
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.SpanRow
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.components.WhileSeen
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.taps
import java.text.NumberFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Plays one sound at a time in the settings; a second touch stops it. */
@Stable
class DeskPlayer(private val scope: CoroutineScope) {
    var playing by mutableStateOf<String?>(null)
        private set
    private var job: Job? = null

    /** @param make each piece of the sound, one after the other; null when nobody can say it, or nothing is to be heard. */
    fun toggle(key: String, onNothing: () -> Unit = {}, make: suspend () -> (() -> ShortArray?)?) {
        if (playing == key) { stop(); return }
        stop()
        playing = key
        job = scope.launch {
            try {
                val next = make()
                if (next == null) onNothing() else playHere(next)
            } finally { if (playing == key) playing = null }
        }
    }

    fun stop() { job?.cancel(); job = null; playing = null }
}

/** Piece by piece, for [DeskPlayer]. */
internal fun reading(s: Say): () -> ShortArray? = Mixer().apply { say(s, 0) }.let { m -> { if (m.talking) m.next() ?: ShortArray(DeskTalk.FRAME) else null } }
/** Without end. */
internal fun reading(b: Bed): () -> ShortArray? = Mixer().apply { music(b, 60) }.let { m -> { m.next() ?: ShortArray(DeskTalk.FRAME) } }

@Composable
fun rememberDeskPlayer(): DeskPlayer {
    val scope = rememberCoroutineScope()
    val p = remember { DeskPlayer(scope) }
    DisposableEffect(p) { onDispose { p.stop() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { p.stop() }
    return p
}

private fun name(p: DeskPlan, s: DeskSlot): Int = if (p.id == DeskPlan.HOLD && s == DeskSlot.WELCOME) R.string.hold_first else when (s) {
    DeskSlot.HOLD -> R.string.desk_hold; DeskSlot.LEAVE -> R.string.desk_slot_leave
    DeskSlot.WELCOME -> R.string.desk_slot_welcome; DeskSlot.MUSIC -> R.string.desk_slot_music; DeskSlot.AWAY -> R.string.desk_slot_away; DeskSlot.BUSY -> R.string.desk_slot_busy
    DeskSlot.CLOSED -> R.string.desk_slot_closed; DeskSlot.BEEP -> R.string.desk_slot_beep; DeskSlot.AGAIN -> R.string.desk_slot_again; DeskSlot.BYE -> R.string.desk_slot_bye
}

private fun tune(id: String): Int = when (id) { "canon" -> R.string.desk_tune_canon; "glow" -> R.string.desk_tune_glow; "morning" -> R.string.desk_tune_morning; else -> R.string.desk_tune_prelude }

/** Nobody was greeted before this one is heard: the words are not the same. */
private fun direct(p: DeskPlan, s: DeskSlot) = s == DeskSlot.CLOSED || s == DeskSlot.AWAY && !p.rings

private fun seconds(c: DeskSound.Clip) = Labels.clock((c.ms / 1000).coerceAtLeast(1))

/** One sound, in a few words. */
private fun about(ctx: Context, p: DeskPlan, slot: DeskSlot, s: DeskSound, language: String): String = when (s) {
    DeskSound.Own -> if (slot.words) ctx.getString(R.string.quoted, Graph.desk.sounds.words(p, slot, direct(p, slot), language).first) else ctx.getString(if (slot == DeskSlot.BEEP) R.string.desk_beep_own else tune(Tunes.all[0]))
    DeskSound.None -> ctx.getString(R.string.desk_nothing)
    is DeskSound.Words -> ctx.getString(R.string.quoted, s.text)
    is DeskSound.Clip -> s.name.ifBlank { ctx.getString(R.string.desk_my_voice) } + ", " + seconds(s)
    is DeskSound.Tune -> ctx.getString(tune(s.id))
}

/** What will be heard, in the user's own language. */
internal fun about(ctx: Context, p: DeskPlan, slot: DeskSlot): String {
    val main = Tongues.known(ctx).first()
    val l = p.list(slot, main, main)
    return if (slot == DeskSlot.MUSIC) l.joinToString(", ") { about(ctx, p, slot, it, main) } else about(ctx, p, slot, l[0], main)
}

/** "+2 ×3": what follows the first sound, and how often all of it is heard. */
private fun extras(p: DeskPlan, slot: DeskSlot, main: String): String = listOfNotNull(
    (p.list(slot, main, main).size - 1).takeIf { it > 0 && slot != DeskSlot.MUSIC }?.let { "+$it" }, p.play(slot).times.takeIf { it > 1 && slot != DeskSlot.MUSIC }?.let { "×$it" },
).joinToString(" ")

/** All of it, as the caller hears it. */
private fun DeskPlayer.whole(ctx: Context, p: DeskPlan, slot: DeskSlot, language: String, onNothing: () -> Unit) = toggle(slot.name, onNothing) {
    if (slot == DeskSlot.MUSIC) Graph.desk.sounds.bed(p)?.let(::reading) else Graph.desk.sounds.say(p, slot, direct(p, slot), language, true)?.let(::reading)
}

/** One of the sounds of a reception: what it is, a button to hear it, a touch to change it. */
@Composable
internal fun SlotRow(p: DeskPlan, slot: DeskSlot, player: DeskPlayer, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val messages = LocalMessages.current
    val main = remember { Tongues.known(ctx).first() }
    val on = player.playing == slot.name
    Row(Modifier.fillMaxWidth().clickableRow(onClick = onClick).heightIn(min = 60.dp).padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        IconAction(if (on) R.drawable.ic_pause else R.drawable.ic_play_arrow, if (on) R.string.stop else R.string.play, enabled = !p.silent(slot, main, main)) { player.whole(ctx, p, slot, main) { messages.show(ctx.getString(R.string.desk_sounds_missing)) } }
        Column(Modifier.weight(1f)) {
            Text(stringResource(name(p, slot)), style = MaterialTheme.typography.bodyLarge)
            Text(about(ctx, p, slot), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        extras(p, slot, main).takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
        AppIcon(R.drawable.ic_chevron_right, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(20.dp))
    }
}

/** One of the sounds of a reception: where it comes from, what follows it, and how it is played. @param arg "<reception>:<slot>" */
@Composable
fun DeskSoundPage(arg: String, nav: Navigator) {
    val hold = rememberHold()
    val p = (rememberPlans() + hold).firstOrNull { it.id == arg.substringBefore(':').toIntOrNull() }
    val slot = DeskSlot.entries.firstOrNull { it.name == arg.substringAfter(':') }
    if (p == null || slot == null) { LaunchedEffect(Unit) { nav.back() }; return }
    val ctx = LocalContext.current
    val known = remember { Tongues.known(ctx) }
    val player = rememberDeskPlayer()
    var language by rememberSaveable { mutableStateOf(known.first()) }
    Page(stringResource(name(p, slot)), onBack = nav::back) { pad ->
        GroupColumn(pad) {
            if (slot.words && known.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                known.forEach { l -> Chip(Tongues.name(ctx, l), l == language) { player.stop(); language = l } }
            }
            if (slot == DeskSlot.MUSIC) Pieces(p, player) else Parts(p, slot, language, known.first(), player)
            How(p, slot, language, player)
        }
    }
}

/** How often, how long between two, how loud. */
@Composable
private fun How(p: DeskPlan, slot: DeskSlot, language: String, player: DeskPlayer) {
    val ctx = LocalContext.current
    val messages = LocalMessages.current
    val play = p.play(slot)
    fun save(x: DeskPlan) { player.stop(); Graph.desk.save(x) }
    val on = player.playing == slot.name
    Group(stringResource(R.string.desk_how)) {
        NavRow(stringResource(if (on) R.string.stop else R.string.desk_play), null, if (on) R.drawable.ic_pause else R.drawable.ic_play_arrow, chevron = false, enabled = !p.silent(slot, language, Tongues.known(ctx).first())) {
            player.whole(ctx, p, slot, language) { messages.show(ctx.getString(R.string.desk_sounds_missing)) }
        }
        if (slot != DeskSlot.MUSIC) {
            ChoiceRow(stringResource(R.string.desk_times), play.times, ((1..6).toList() + listOf(8, 10, 15, DeskPlay.MOST) + play.times).distinct().sorted().map { it to number(ctx, it) }, null, R.drawable.ic_repeat) { save(p.with(slot, play.copy(times = it))) }
            if (play.times > 1) SpanRow(stringResource(R.string.desk_between), play.gapMs, listOf(0, 500, 1_000, 2_000, 3_000, 5_000, 10_000, 15_000, 20_000, 30_000), 0..60_000, null, R.drawable.ic_schedule) { save(p.with(slot, play.copy(gapMs = it))) }
        }
        ChoiceRow(stringResource(R.string.desk_volume), play.db, (listOf(-12, -9, -6, -3, 0, 3, 6) + play.db).distinct().sorted().map { it to percent(ctx, Levels.factor(it)) }, null, R.drawable.ic_volume_up) { save(p.with(slot, play.copy(db = it))) }
        if (slot == DeskSlot.MUSIC) ChoiceRow(
            stringResource(R.string.desk_behind), p.behind, listOf(10 to R.string.desk_level_1, 24 to R.string.desk_level_2, 40 to R.string.desk_level_3, 65 to R.string.desk_level_4).map { (v, t) -> v to stringResource(t) }.let { l -> if (l.any { it.first == p.behind }) l else l + (p.behind to percent(ctx, p.behind / 100.0)) },
            null, R.drawable.ic_layers,
        ) { save(p.copy(behind = it)) }
    }
}

private fun number(ctx: Context, n: Int) = NumberFormat.getIntegerInstance(ctx.resources.configuration.locales[0]).format(n)
private fun percent(ctx: Context, v: Double) = NumberFormat.getPercentInstance(ctx.resources.configuration.locales[0]).format(Math.round(v * 20) / 20.0)

/** The music: any number of pieces, played one after the other. */
@Composable
private fun Pieces(p: DeskPlan, player: DeskPlayer) {
    val ctx = LocalContext.current
    val all = p.list(DeskSlot.MUSIC, "", "").filter { it != DeskSound.None }
    fun save(l: List<DeskSound>) { player.stop(); Graph.desk.save(p.with(DeskSlot.MUSIC, "", "", l.ifEmpty { listOf(DeskSound.None) })) }
    fun hear(key: String, s: DeskSound) = player.toggle(key) { Graph.desk.sounds.bed(p, listOf(s))?.let(::reading) }
    val pick = rememberFiles(true) { l -> save(all + l) }
    Group(stringResource(R.string.desk_pieces)) {
        Text(stringResource(if (all.isEmpty()) R.string.desk_pieces_none else R.string.desk_pieces_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
        Tunes.all.forEachIndexed { i, id ->
            val s = if (i == 0) DeskSound.Own else DeskSound.Tune(id)
            val on = s in all || i == 0 && DeskSound.Tune(id) in all
            Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { v -> save(if (v) all + s else all.filter { it != s && it != DeskSound.Tune(id) }) }.heightIn(min = 56.dp).padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Checkbox(on, null)
                Text(stringResource(tune(id)), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                IconAction(if (player.playing == id) R.drawable.ic_pause else R.drawable.ic_play_arrow, if (player.playing == id) R.string.stop else R.string.play) { hear(id, s) }
            }
        }
        all.filterIsInstance<DeskSound.Clip>().forEach { c -> Follower(c.name.ifBlank { stringResource(R.string.desk_file) }, seconds(c), player.playing == c.file, { hear(c.file, c) }, null) { save(all - c) } }
        if (pick.busy) Working()
        if (all.size < DeskPlan.MOST_PARTS) NavRow(stringResource(R.string.desk_file_add), stringResource(R.string.desk_file_text), R.drawable.ic_add, chevron = false) { pick.open() }
        if (all.size > 1) SwitchRow(stringResource(R.string.desk_shuffle), p.shuffle, stringResource(R.string.desk_shuffle_text), R.drawable.ic_shuffle) { v -> player.stop(); Graph.desk.save(p.copy(shuffle = v)) }
    }
}

/** One of several sounds in a row: hear it, change it, take it away. */
@Composable
private fun Follower(title: String, text: String?, playing: Boolean, onHear: () -> Unit, onPick: (() -> Unit)?, onRemove: () -> Unit) =
    Row(Modifier.fillMaxWidth().then(if (onPick != null) Modifier.clickableRow(onClick = onPick) else Modifier).heightIn(min = 56.dp).padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        IconAction(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow, if (playing) R.string.stop else R.string.play, onClick = onHear)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!text.isNullOrBlank()) Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconAction(R.drawable.ic_close, R.string.remove, onClick = onRemove)
    }

@Composable
private fun Working() = Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(stringResource(R.string.desk_file_working), style = MaterialTheme.typography.bodyMedium)
    LinearProgressIndicator(Modifier.fillMaxWidth())
}

private class Files(val busy: Boolean, val open: () -> Unit)

/** Files of the user, brought to the rate and the loudness of the line. */
@Composable
private fun rememberFiles(music: Boolean, onDone: (List<DeskSound.Clip>) -> Unit): Files {
    val ctx = LocalContext.current
    val messages = LocalMessages.current
    val scope = rememberCoroutineScope()
    val done by rememberUpdatedState(onDone)
    var busy by remember { mutableStateOf(false) }
    fun bring(l: List<Uri>) {
        if (l.isEmpty()) return
        busy = true
        scope.launch {
            val all = l.take(DeskPlan.MOST_PARTS).mapNotNull { u -> Graph.desk.sounds.bring(u, withContext(Dispatchers.IO) { fileName(ctx, u) }, music) }
            busy = false
            if (all.size < l.size) messages.show(ctx.getString(R.string.desk_file_failed))
            if (all.isNotEmpty()) done(all)
        }
    }
    val several = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { bring(it) }
    val single = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { bring(listOfNotNull(it)) }
    val kinds = arrayOf("audio/*", "application/ogg", "video/mp4")
    return Files(busy) { runCatching { if (music) several.launch(kinds) else single.launch(kinds) }.onFailure { messages.show(ctx.getString(R.string.desk_file_failed)) } }
}

/** What is said: the app's words, the user's own, a file or their voice, and more of them after it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Parts(p: DeskPlan, slot: DeskSlot, language: String, main: String, player: DeskPlayer) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val all = p.list(slot, language, main)
    /** Which of them is being changed, as many as there are: a new one. The sheet is open for those that follow the first. */
    var at by rememberSaveable(language) { mutableIntStateOf(0) }
    var sheet by rememberSaveable(language) { mutableStateOf(false) }
    var writing by rememberSaveable { mutableStateOf(false) }
    var recording by rememberSaveable { mutableStateOf(false) }
    fun put(s: DeskSound) {
        player.stop()
        sheet = false
        val q = p.with(slot, language, main, all.toMutableList().apply { if (at < size) set(at, s) else add(s) })
        // A file of one's own usually has its music in it already.
        Graph.desk.save(if (slot != DeskSlot.WELCOME || at > 0) q else if (s is DeskSound.Clip) q.copy(under = false) else if (all[0] is DeskSound.Clip) q.copy(under = true) else q)
    }
    val files = rememberFiles(false) { put(it[0]) }
    val mic = rememberPermissionRequest { recording = true }
    fun hear(key: String, s: DeskSound) = player.toggle(key, { messages.show(ctx.getString(R.string.desk_sounds_missing)) }) { Graph.desk.sounds.one(p, slot, s, direct(p, slot), language)?.let(::reading) }
    val own = Graph.desk.sounds.words(p, slot, direct(p, slot), language).first
    /** Where one sound comes from. @param now null: a new one. */
    @Composable fun Sources(n: Int, now: DeskSound?) {
        val key = if (n == 0) "" else "new-"
        fun go(what: () -> Unit) { player.stop(); at = n; what() }
        Source(stringResource(if (slot == DeskSlot.BEEP) R.string.desk_beep_own else R.string.desk_text_own), if (slot == DeskSlot.BEEP) null else stringResource(R.string.quoted, own), now == DeskSound.Own, player.playing == key + "own", { hear(key + "own", DeskSound.Own) }) { go { put(DeskSound.Own) } }
        if (slot.words) Source(
            stringResource(R.string.desk_text_mine), if (now is DeskSound.Words) stringResource(R.string.quoted, now.text) else stringResource(R.string.desk_text_mine_text), now is DeskSound.Words, player.playing == key + "words",
            if (now is DeskSound.Words) ({ hear(key + "words", now) }) else null,
        ) { go { writing = true } }
        val clip = now as? DeskSound.Clip
        Source(
            stringResource(R.string.desk_file), if (clip != null && clip.name.isNotBlank()) clip.name + ", " + seconds(clip) else stringResource(R.string.desk_file_text), clip != null && clip.name.isNotBlank(), player.playing == key + "clip",
            if (clip != null && clip.name.isNotBlank()) ({ hear(key + "clip", clip) }) else null,
        ) { go { files.open() } }
        if (files.busy) Working()
        if (slot.words) Source(
            stringResource(R.string.desk_my_voice), if (clip != null && clip.name.isBlank()) seconds(clip) else stringResource(R.string.desk_my_voice_text), clip != null && clip.name.isBlank(), player.playing == key + "voice",
            if (clip != null && clip.name.isBlank()) ({ hear(key + "voice", clip) }) else null,
        ) { go { if (Health.granted(ctx, Manifest.permission.RECORD_AUDIO)) recording = true else mic(listOf(Manifest.permission.RECORD_AUDIO)) } }
    }
    Group(stringResource(R.string.desk_what)) {
        Sources(0, all[0])
        Source(stringResource(R.string.desk_nothing), null, all[0] == DeskSound.None, false, null) { player.stop(); Graph.desk.save(p.with(slot, language, main, listOf(DeskSound.None))) }
    }
    if (all[0] != DeskSound.None) Group(stringResource(R.string.desk_more)) {
        all.drop(1).forEachIndexed { i, s ->
            Follower(about(ctx, p, slot, s, language), null, player.playing == "more$i", { hear("more$i", s) }, { player.stop(); at = i + 1; sheet = true }) { player.stop(); Graph.desk.save(p.with(slot, language, main, all.filterIndexed { k, _ -> k != i + 1 })) }
        }
        if (all.size < DeskPlan.MOST_PARTS) NavRow(stringResource(R.string.desk_more_add), if (all.size == 1) stringResource(R.string.desk_more_text) else null, R.drawable.ic_add, chevron = false) { player.stop(); at = all.size; sheet = true }
    }
    if (sheet && at > 0) ModalBottomSheet(modifier = Modifier.taps(), onDismissRequest = { player.stop(); sheet = false }) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 14.dp)) {
            Text(stringResource(R.string.desk_more_add), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            Sources(at, all.getOrNull(at))
        }
    }
    if (writing) TextDialog(
        stringResource(R.string.desk_text_mine), (all.getOrNull(at) as? DeskSound.Words)?.text ?: if (at == 0) own else "", stringResource(R.string.message), { writing = false }, stringResource(R.string.desk_text_help, Tongues.name(ctx, language)),
        multiline = true, validate = { it.isNotBlank() },
    ) { t -> put(DeskSound.Words(t.trim().replace('\n', ' ').take(1_000))) }
    if (recording) RecordDialog({ recording = false }) { s -> recording = false; scope.launch { put(withContext(Dispatchers.IO) { Graph.desk.sounds.keep(s, "") }) } }
}

private fun fileName(ctx: Context, uri: Uri): String =
    runCatching { ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull()?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: ctx.getString(R.string.desk_file)

@Composable
private fun Source(title: String, text: String?, chosen: Boolean, playing: Boolean, onHear: (() -> Unit)?, onPick: () -> Unit) =
    Row(Modifier.fillMaxWidth().selectable(chosen, role = Role.RadioButton, onClick = onPick).heightIn(min = 60.dp).padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        RadioButton(chosen, null)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (!text.isNullOrBlank()) Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        if (onHear != null) IconAction(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow, if (playing) R.string.stop else R.string.play, onClick = onHear)
    }

/** The last moments of a sound, as bars. */
@Composable
fun Bars(level: Float, color: Color, modifier: Modifier = Modifier) {
    val past = remember { mutableStateListOf<Float>().apply { addAll(List(28) { 0f }) } }
    val now by rememberUpdatedState(level)
    WhileSeen { while (true) { past.removeAt(0); past.add(now); delay(70) } }
    Row(modifier.height(44.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        past.forEach { v -> Box(Modifier.width(4.dp).fillMaxHeight(0.1f + 0.9f * v.coerceIn(0f, 1f)).clip(CircleShape).background(color)) }
    }
}

/** One's own voice: said, heard again, kept. */
@Composable
private fun RecordDialog(onDismiss: () -> Unit, onKeep: (ShortArray) -> Unit) {
    val scope = rememberCoroutineScope()
    val player = rememberDeskPlayer()
    val take = remember { MicTake() }
    var on by remember { mutableStateOf(false) }
    var ms by remember { mutableIntStateOf(0) }
    var level by remember { mutableFloatStateOf(0f) }
    var done by remember { mutableStateOf<ShortArray?>(null) }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(take) { onDispose { take.stop() } }
    fun begin() { player.stop(); done = null; failed = !take.start(); on = !failed; ms = 0 }
    fun end() {
        on = false
        val raw = take.stop()
        scope.launch {
            // The touch that ended it is heard too: the last moment goes.
            val s = withContext(Dispatchers.Default) { Levels.trim(raw.copyOf((raw.size - DeskTalk.RATE / 8).coerceAtLeast(0)), DeskTalk.RATE, 100).let { Levels.fade(Levels.even(it, DeskTalk.RATE, Levels.VOICE), DeskTalk.RATE) } }
            if (s.size < DeskTalk.RATE / 3) failed = true else done = s
        }
    }
    LaunchedEffect(on) { while (on) { ms = take.ms; level = take.level; if (ms >= 175_000) end(); delay(60) } }
    // Nobody records what they cannot see.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (on) end() }
    val s = done
    AlertDialog(
        modifier = Modifier.taps(), onDismissRequest = { take.stop(); onDismiss() }, title = { Text(stringResource(R.string.desk_my_voice)) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(if (failed) R.string.desk_record_failed else if (on) R.string.desk_record_on else if (s != null) R.string.desk_record_done else R.string.desk_record_text), style = MaterialTheme.typography.bodyMedium)
                Bars(if (on) level else 0f, MaterialTheme.colorScheme.primary)
                Text(Labels.clock((if (s != null) s.size / DeskTalk.RATE else ms / 1000).toLong()), style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"))
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(onClick = { if (on) end() else begin() }, shape = CircleShape, color = if (on) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, modifier = Modifier.size(68.dp)) {
                        Box(contentAlignment = Alignment.Center) { AppIcon(if (on) R.drawable.ic_pause else R.drawable.ic_mic, stringResource(if (on) R.string.stop else R.string.record), Modifier.size(32.dp), if (on) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary) }
                    }
                    if (s != null) IconAction(if (player.playing != null) R.drawable.ic_pause else R.drawable.ic_play_arrow, if (player.playing != null) R.string.stop else R.string.play, Modifier.size(56.dp)) { player.toggle("mine") { reading(Say(s)) } }
                }
            }
        },
        confirmButton = { TextButton({ player.stop(); s?.let(onKeep) }, enabled = s != null && !on) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton({ take.stop(); onDismiss() }) { Text(stringResource(R.string.cancel)) } },
    )
}
