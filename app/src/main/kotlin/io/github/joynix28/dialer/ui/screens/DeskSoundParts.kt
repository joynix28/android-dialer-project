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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import io.github.joynix28.dialer.desk.DeskPlan
import io.github.joynix28.dialer.desk.DeskSlot
import io.github.joynix28.dialer.desk.DeskSound
import io.github.joynix28.dialer.desk.DeskTalk
import io.github.joynix28.dialer.desk.Levels
import io.github.joynix28.dialer.desk.MicTake
import io.github.joynix28.dialer.desk.Tunes
import io.github.joynix28.dialer.desk.playHere
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.components.WhileSeen
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.taps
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

    /** @param make null when nobody can say it, or nothing is to be heard. */
    fun toggle(key: String, onNothing: () -> Unit = {}, make: suspend () -> ShortArray?) {
        if (playing == key) { stop(); return }
        stop()
        playing = key
        job = scope.launch {
            try {
                val s = make()
                if (s == null || s.isEmpty()) onNothing()
                else { var i = 0; playHere { if (i >= s.size) null else s.copyOfRange(i, minOf(s.size, i + DeskTalk.FRAME)).also { i += it.size } } }
            } finally { if (playing == key) playing = null }
        }
    }

    fun stop() { job?.cancel(); job = null; playing = null }
}

@Composable
fun rememberDeskPlayer(): DeskPlayer {
    val scope = rememberCoroutineScope()
    val p = remember { DeskPlayer(scope) }
    DisposableEffect(p) { onDispose { p.stop() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { p.stop() }
    return p
}

private fun name(s: DeskSlot): Int = when (s) {
    DeskSlot.WELCOME -> R.string.desk_slot_welcome; DeskSlot.MUSIC -> R.string.desk_slot_music; DeskSlot.AWAY -> R.string.desk_slot_away; DeskSlot.BUSY -> R.string.desk_slot_busy
    DeskSlot.CLOSED -> R.string.desk_slot_closed; DeskSlot.BEEP -> R.string.desk_slot_beep; DeskSlot.AGAIN -> R.string.desk_slot_again; DeskSlot.BYE -> R.string.desk_slot_bye
}

private fun tune(id: String): Int = when (id) { "canon" -> R.string.desk_tune_canon; "glow" -> R.string.desk_tune_glow; "morning" -> R.string.desk_tune_morning; else -> R.string.desk_tune_prelude }

/** Nobody was greeted before this one is heard: the words are not the same. */
private fun direct(p: DeskPlan, s: DeskSlot) = s == DeskSlot.CLOSED || s == DeskSlot.AWAY && !p.rings

/** What will be heard, in a few words. */
@Composable
private fun source(p: DeskPlan, slot: DeskSlot, language: String): String {
    val ctx = LocalContext.current
    val main = remember { Tongues.known(ctx).first() }
    return when (val s = p.sound(slot, language, main)) {
        DeskSound.Own -> if (slot.words) stringResource(R.string.quoted, Graph.desk.sounds.words(p, slot, direct(p, slot), language).first) else stringResource(if (slot == DeskSlot.BEEP) R.string.desk_beep_own else tune(Tunes.all[0]))
        DeskSound.None -> stringResource(R.string.desk_nothing)
        is DeskSound.Words -> stringResource(R.string.quoted, s.text)
        is DeskSound.Clip -> s.name.ifBlank { stringResource(R.string.desk_my_voice) } + ", " + Labels.clock((s.ms / 1000).coerceAtLeast(1))
        is DeskSound.Tune -> stringResource(tune(s.id))
    }
}

/** One of the sounds of a reception: what it is, a button to hear it, a touch to change it. */
@Composable
internal fun SlotRow(p: DeskPlan, slot: DeskSlot, player: DeskPlayer, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val messages = LocalMessages.current
    val main = remember { Tongues.known(ctx).first() }
    val on = player.playing == slot.name
    Row(Modifier.fillMaxWidth().clickableRow(onClick = onClick).heightIn(min = 60.dp).padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        IconAction(if (on) R.drawable.ic_pause else R.drawable.ic_play_arrow, if (on) R.string.stop else R.string.play, enabled = p.sound(slot, main, main) != DeskSound.None) {
            player.toggle(slot.name, { messages.show(ctx.getString(R.string.desk_sounds_missing)) }) { Graph.desk.sounds.sound(p, slot, direct(p, slot), main, true) }
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(name(slot)), style = MaterialTheme.typography.bodyLarge)
            Text(source(p, slot, main), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        AppIcon(R.drawable.ic_chevron_right, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(20.dp))
    }
}

/** Where a sound comes from: the app, the user's own words, a file, or their own voice; by language when there are several. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SoundSheet(plan: DeskPlan, slot: DeskSlot, player: DeskPlayer, onDismiss: () -> Unit, onSave: (DeskPlan) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val p by rememberUpdatedState(plan)
    val known = remember { Tongues.known(ctx) }
    var language by rememberSaveable { mutableStateOf(known.first()) }
    var writing by rememberSaveable { mutableStateOf(false) }
    var recording by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val now = p.sound(slot, language, known.first())
    fun put(s: DeskSound) {
        player.stop()
        // A file of one's own usually has its music in it already.
        val q = p.with(slot, language, s)
        onSave(if (slot != DeskSlot.WELCOME) q else if (s is DeskSound.Clip) q.copy(under = false) else if (now is DeskSound.Clip) q.copy(under = true) else q)
    }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            busy = true
            scope.launch {
                val c = Graph.desk.sounds.bring(uri, withContext(Dispatchers.IO) { fileName(ctx, uri) }, slot == DeskSlot.MUSIC)
                busy = false
                if (c == null) messages.show(ctx.getString(R.string.desk_file_failed)) else put(c)
            }
        }
    }
    val mic = rememberPermissionRequest { recording = true }
    fun hear(key: String, s: DeskSound) = player.toggle(key, { messages.show(ctx.getString(R.string.desk_sounds_missing)) }) { Graph.desk.sounds.sound(p.with(slot, language, s), slot, direct(p, slot), language, true) }

    ModalBottomSheet(modifier = Modifier.taps(), onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 14.dp)) {
            Text(stringResource(name(slot)), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
            if (slot.words && known.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                known.forEach { l -> Chip(Tongues.name(ctx, l), l == language) { player.stop(); language = l } }
            }
            if (busy) Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.desk_file_working), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (slot == DeskSlot.MUSIC) Tunes.all.forEachIndexed { i, id ->
                val s = if (i == 0) DeskSound.Own else DeskSound.Tune(id)
                Source(stringResource(tune(id)), stringResource(R.string.desk_tune_text), now == s, player.playing == id, { hear(id, s) }) { put(s) }
            } else {
                val own = Graph.desk.sounds.words(p, slot, direct(p, slot), language).first
                Source(stringResource(if (slot == DeskSlot.BEEP) R.string.desk_beep_own else R.string.desk_text_own), if (slot == DeskSlot.BEEP) null else stringResource(R.string.quoted, own), now == DeskSound.Own, player.playing == "own", { hear("own", DeskSound.Own) }) { put(DeskSound.Own) }
            }
            if (slot.words) Source(
                stringResource(R.string.desk_text_mine), if (now is DeskSound.Words) stringResource(R.string.quoted, now.text) else stringResource(R.string.desk_text_mine_text), now is DeskSound.Words, player.playing == "words",
                if (now is DeskSound.Words) ({ hear("words", now) }) else null,
            ) { writing = true }
            val clip = now as? DeskSound.Clip
            Source(
                stringResource(R.string.desk_file), if (clip != null && clip.name.isNotBlank()) clip.name + ", " + Labels.clock((clip.ms / 1000).coerceAtLeast(1)) else stringResource(R.string.desk_file_text), clip != null && clip.name.isNotBlank(), player.playing == "clip",
                if (clip != null && clip.name.isNotBlank()) ({ hear("clip", clip) }) else null,
            ) { runCatching { file.launch(arrayOf("audio/*", "application/ogg", "video/mp4")) }.onFailure { messages.show(ctx.getString(R.string.desk_file_failed)) } }
            if (slot.words) Source(
                stringResource(R.string.desk_my_voice), if (clip != null && clip.name.isBlank()) Labels.clock((clip.ms / 1000).coerceAtLeast(1)) else stringResource(R.string.desk_my_voice_text), clip != null && clip.name.isBlank(), player.playing == "voice",
                if (clip != null && clip.name.isBlank()) ({ hear("voice", clip) }) else null,
            ) { player.stop(); if (Health.granted(ctx, Manifest.permission.RECORD_AUDIO)) recording = true else mic(listOf(Manifest.permission.RECORD_AUDIO)) }
            Source(stringResource(R.string.desk_nothing), null, now == DeskSound.None, false, null) { put(DeskSound.None) }
        }
    }
    if (writing) TextDialog(
        stringResource(R.string.desk_text_mine), (now as? DeskSound.Words)?.text ?: Graph.desk.sounds.words(p, slot, direct(p, slot), language).first, stringResource(R.string.message), { writing = false }, stringResource(R.string.desk_text_help, Tongues.name(ctx, language)),
        multiline = true, validate = { it.isNotBlank() },
    ) { t -> put(DeskSound.Words(t.trim().replace('\n', ' ').take(600))) }
    if (recording) RecordDialog({ recording = false }) { s -> recording = false; scope.launch { put(withContext(Dispatchers.IO) { Graph.desk.sounds.keep(s, "") }) } }
}

private fun fileName(ctx: Context, uri: Uri): String =
    runCatching { ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }.getOrNull()?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: ctx.getString(R.string.desk_file)

@Composable
private fun Source(title: String, text: String?, chosen: Boolean, playing: Boolean, onHear: (() -> Unit)?, onPick: () -> Unit) =
    Row(Modifier.fillMaxWidth().selectable(chosen, role = Role.RadioButton, onClick = onPick).heightIn(min = 60.dp).padding(start = 24.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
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
                    if (s != null) IconAction(if (player.playing != null) R.drawable.ic_pause else R.drawable.ic_play_arrow, if (player.playing != null) R.string.stop else R.string.play, Modifier.size(56.dp)) { player.toggle("mine") { s } }
                }
            }
        },
        confirmButton = { TextButton({ player.stop(); s?.let(onKeep) }, enabled = s != null && !on) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton({ take.stop(); onDismiss() }) { Text(stringResource(R.string.cancel)) } },
    )
}
