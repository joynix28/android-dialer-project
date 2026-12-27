// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.call

import android.Manifest
import android.app.KeyguardManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.KeypadScript
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.RecordMode
import io.github.joynix28.dialer.recording.RecorderUi
import io.github.joynix28.dialer.spam.SpamAction
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.telecom.AudioUi
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.CallsUi
import io.github.joynix28.dialer.telecom.RouteKind
import io.github.joynix28.dialer.telecom.UiCall
import io.github.joynix28.dialer.ui.MainActivity
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Avatar
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.KeypadGrid
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.components.activity
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.screens.LegalDialog
import io.github.joynix28.dialer.ui.screens.MenuEntry
import io.github.joynix28.dialer.ui.screens.report33700
import io.github.joynix28.dialer.ui.sendMessage
import io.github.joynix28.dialer.ui.theme.CallColors
import io.github.joynix28.dialer.ui.theme.rememberTone
import io.github.joynix28.dialer.ui.theme.rings
import io.github.joynix28.dialer.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The person's colour fills the screen; what changes with the call sits on top of it. */
@Composable
fun CallRoot(small: Boolean, onMinimise: () -> Unit) {
    val ui by CallManager.ui.collectAsStateWithLifecycle()
    val shown = ui.primary ?: ui.ended
    // Keeps the last picture while the window closes.
    var last by remember { mutableStateOf<UiCall?>(null) }
    if (shown != null) last = shown
    val call = last ?: return Box(Modifier.fillMaxSize().background(Color.Black))
    val alert = call.caller == null && (call.verdict?.action ?: SpamAction.ALLOW) != SpamAction.ALLOW
    val tone = rememberTone(if (call.conference) null else call.name, alert)
    val back by animateColorAsState(tone.deep, tween(420), label = "person")
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Box(Modifier.fillMaxSize().background(back)) {
            if (small) PipContent(call) else BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                val wide = maxWidth > maxHeight && maxHeight < 560.dp
                // Sizes follow the height so that the smallest phones keep every button on screen.
                val tall = maxHeight >= 700.dp
                Content(ui, call, wide, tall, onMinimise)
            }
            if (!small && call.phase == CallPhase.RINGING) {
                val covered = rememberCovered()
                var opened by remember(call.id) { mutableStateOf(false) }
                if (covered && !opened) PocketLock { opened = true }
            }
        }
    }
}

@Composable
private fun Content(ui: CallsUi, call: UiCall, wide: Boolean, tall: Boolean, onMinimise: () -> Unit) {
    val stage = when {
        call.phase == CallPhase.PICK_SIM -> Stage.SIM
        call.phase == CallPhase.RINGING -> Stage.RINGING
        ui.calls.isEmpty() -> Stage.ENDED
        else -> Stage.TALKING
    }
    BackHandler { if (stage == Stage.ENDED) CallManager.dismissEnded() else if (stage != Stage.RINGING) onMinimise() }
    val top: @Composable (Modifier) -> Unit = { m -> Identity(ui, call, stage, tall, wide, m) }
    val bottom: @Composable (Modifier) -> Unit = { m ->
        AnimatedContent(stage, m, label = "stage", transitionSpec = { fadeIn(tween(240, 60)) togetherWith fadeOut(tween(120)) }, contentAlignment = Alignment.BottomCenter) { s ->
            when (s) {
                Stage.SIM -> SimChoice(call)
                Stage.RINGING -> RingingControls(call, ui.background)
                Stage.TALKING -> TalkingControls(ui, call, tall)
                Stage.ENDED -> EndedControls(call)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (wide) Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            top(Modifier.weight(1f).fillMaxHeight())
            bottom(Modifier.weight(1.1f))
        } else Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            top(Modifier.weight(1f).fillMaxWidth())
            bottom(Modifier.padding(bottom = if (tall) 32.dp else 16.dp).widthIn(max = 460.dp).fillMaxWidth())
        }
        if (stage == Stage.TALKING) TopBar(call, onMinimise)
    }
    PostDialQuestion()
}

private enum class Stage { SIM, RINGING, TALKING, ENDED }

// --- Who

@Composable
private fun Identity(ui: CallsUi, call: UiCall, stage: Stage, tall: Boolean, wide: Boolean, modifier: Modifier) {
    val ctx = LocalContext.current
    val ringing = stage == Stage.RINGING
    val name = Labels.callTitle(ctx, call)
    val size by animateDpAsState(if (wide || !tall) 84.dp else if (ringing) 148.dp else 112.dp, tween(320), label = "avatar")
    val wave = rememberInfiniteTransition(label = "wave")
    val beat by wave.animateFloat(0f, 1f, infiniteRepeatable(tween(1900, easing = LinearEasing)), label = "phase")
    val sim = rememberSim(call.simId)

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        if (ringing && !wide) Text(
            if (sim != null) stringResource(R.string.incoming_on, sim) else stringResource(R.string.call_incoming),
            style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(bottom = if (tall) 84.dp else 24.dp),
        )
        Avatar(
            if (call.conference) "" else call.name.orEmpty(), call.caller?.photoUri, size,
            Modifier.rings(4, size * if (ringing) 0.42f else 0.5f, if (ringing) 0.2f else 0.13f) { if (ringing || call.phase == CallPhase.DIALING) beat else 0.55f }, inverse = true,
        )
        Spacer(Modifier.height(if (ringing && tall && !wide) 64.dp else 20.dp))
        Text(
            name, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            fontSize = if (name.length > 18 || !tall) 27.sp else 34.sp, lineHeight = if (name.length > 18 || !tall) 33.sp else 40.sp, modifier = Modifier.semantics { heading() },
        )
        val number = call.number.takeIf { it.isNotBlank() && call.name != null }?.let { Labels.number(it) }
        val line = listOfNotNull(call.caller?.label?.takeIf { it.isNotBlank() }, number).joinToString(", ")
        if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.9f), modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(if (tall) 10.dp else 6.dp))
        Status(call, stage)
        call.verdict?.takeIf { it.action != SpamAction.ALLOW && stage == Stage.RINGING }?.let { v ->
            Row(
                Modifier.padding(top = 14.dp).clip(RoundedCornerShape(18.dp)).background(Color.Black.copy(alpha = 0.28f)).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppIcon(R.drawable.ic_warning, tint = Color.White)
                Text(Labels.reason(ctx, v.reason, v.detail), style = MaterialTheme.typography.titleSmall)
            }
        }
        if (stage == Stage.TALKING || ringing) NoteLine(call)
        if (stage == Stage.TALKING) {
            RecordingChip()
            ui.background?.let { OtherCall(it) }
        }
    }
}

@Composable
private fun Status(call: UiCall, stage: Stage) {
    val ctx = LocalContext.current
    if (stage == Stage.RINGING) return
    val elapsed = rememberElapsed(call)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        when (call.phase) {
            CallPhase.ACTIVE -> Text(Labels.clock(elapsed), style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"))
            CallPhase.HOLDING -> Text(Labels.callStatus(ctx, call) + ", " + Labels.clock(elapsed), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
            CallPhase.ENDED -> Text(if (call.connectedAt > 0) stringResource(R.string.ended_after, Labels.clock(elapsed)) else Labels.callStatus(ctx, call), style = MaterialTheme.typography.titleMedium)
            else -> Text(Labels.callStatus(ctx, call), style = MaterialTheme.typography.titleMedium)
        }
        if (call.phase == CallPhase.ACTIVE) {
            if (call.hd) Badge("HD")
            if (call.wifi) Badge("Wi-Fi")
        }
    }
}

@Composable
private fun Badge(t: String) = Text(
    t, style = MaterialTheme.typography.labelMedium, modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.2f)).padding(horizontal = 7.dp, vertical = 2.dp),
)

/** Seconds since the call was answered; frozen when it ends. */
@Composable
private fun rememberElapsed(call: UiCall): Long {
    val over = call.phase == CallPhase.ENDED || call.phase == CallPhase.ENDING
    val v by produceState(0L, call.id, call.connectedAt, over) {
        fun now() = if (call.connectedAt > 0) (System.currentTimeMillis() - call.connectedAt) / 1000 else 0
        if (value == 0L || !over) value = now()
        while (!over && call.connectedAt > 0) { delay(1000 - (System.currentTimeMillis() - call.connectedAt) % 1000); value = now() }
    }
    return v
}

@Composable
private fun rememberSim(id: String?): String? {
    val s by produceState<String?>(null, id) { value = withContext(Dispatchers.IO) { Graph.sims.list().takeIf { it.size > 1 }?.firstOrNull { it.id == id }?.label } }
    return s
}

@Composable
private fun NoteLine(call: UiCall) {
    if (call.number.isBlank()) return
    val key = remember(call.number) { PhoneNumbers.key(call.number, Graph.sims.countryIso) }
    val note by Graph.db.note(key).collectAsStateWithLifecycle("")
    if (note.isBlank()) return
    Row(
        Modifier.padding(top = 12.dp).widthIn(max = 420.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AppIcon(R.drawable.ic_notes, stringResource(R.string.note), Modifier.size(20.dp), Color.White)
        Text(note, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun OtherCall(c: UiCall) {
    val ctx = LocalContext.current
    Row(
        Modifier.padding(top = 14.dp).widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.24f))
            .clickableRow(onClickLabel = stringResource(R.string.swap)) { CallManager.swap() }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(c.name.orEmpty(), c.caller?.photoUri, 40.dp)
        Column(Modifier.weight(1f)) {
            Text(Labels.callTitle(ctx, c), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(Labels.callStatus(ctx, c), style = MaterialTheme.typography.bodySmall)
        }
        AppIcon(R.drawable.ic_swap_calls, stringResource(R.string.swap), tint = Color.White)
    }
}

@Composable
private fun RecordingChip() {
    val rec by Graph.recorder.ui.collectAsStateWithLifecycle()
    val levels by Graph.recorder.levels.collectAsStateWithLifecycle()
    val reminder by Graph.settings.recordReminder.flow.collectAsStateWithLifecycle()
    val seconds by produceState(0L, rec.startedAt, rec.phase) {
        while (rec.phase == RecorderUi.Phase.RECORDING) { value = (android.os.SystemClock.elapsedRealtime() - rec.startedAt) / 1000; delay(500) }
    }
    AnimatedVisibility(rec.phase != RecorderUi.Phase.IDLE) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier.padding(top = 14.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.28f)).heightIn(min = 38.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                if (rec.phase == RecorderUi.Phase.FAILED) {
                    AppIcon(R.drawable.ic_warning, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text(rec.error.orEmpty(), style = MaterialTheme.typography.labelLarge)
                } else {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFFFF6B62)))
                    Text(
                        if (rec.phase == RecorderUi.Phase.STARTING) stringResource(R.string.rec_starting) else stringResource(R.string.recording) + " " + Labels.clock(seconds),
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    )
                    if (rec.phase == RecorderUi.Phase.RECORDING) Meter(maxOf(levels.uplinkRms, levels.downlinkRms))
                }
            }
            val hint = when {
                rec.phase != RecorderUi.Phase.RECORDING -> null
                rec.micOnly -> R.string.rec_mic_only
                reminder && seconds < 8 -> R.string.rec_tell_them
                else -> null
            }
            if (hint != null) Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp).widthIn(max = 320.dp))
        }
    }
}

/** Shows that sound is really coming in. */
@Composable
private fun Meter(level: Float) {
    val shape = remember { floatArrayOf(0.45f, 0.8f, 1f, 0.65f, 0.9f, 0.5f) }
    Row(Modifier.height(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        shape.forEach { k ->
            val h by animateDpAsState((3 + 15 * (level * 3.2f).coerceIn(0f, 1f) * k).dp, tween(90), label = "level")
            Box(Modifier.width(3.dp).height(h).clip(CircleShape).background(Color.White))
        }
    }
}

// --- During the call

@Composable
private fun TopBar(call: UiCall, onMinimise: () -> Unit) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(false) }
    var people by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        IconAction(R.drawable.ic_expand_more, R.string.minimise, onClick = onMinimise)
        Box {
            IconAction(R.drawable.ic_more_vert, R.string.more_options) { menu = true }
            DropdownMenu(menu, { menu = false }) {
                if (call.conference) MenuEntry(R.drawable.ic_group, R.string.participants) { menu = false; people = true }
                if (call.number.isNotBlank()) {
                    MenuEntry(R.drawable.ic_note, R.string.note) { menu = false; note = true }
                    MenuEntry(R.drawable.ic_message, R.string.send_message) { menu = false; ctx.unlocked { ctx.sendMessage(call.number) } }
                }
                MenuEntry(R.drawable.ic_contacts, R.string.tab_contacts) { menu = false; ctx.unlocked { ctx.startActivity(MainActivity.intent(ctx, MainActivity.TARGET_CONTACTS)) } }
            }
        }
    }
    if (note) NoteDialog(call.number) { note = false }
    if (people) ConferenceSheet(call) { people = false }
}

@Composable
private fun NoteDialog(number: String, onDismiss: () -> Unit) {
    val key = remember(number) { PhoneNumbers.key(number, Graph.sims.countryIso) }
    val old by produceState<String?>(null, key) { value = withContext(Dispatchers.IO) { Graph.db.noteNow(key) } }
    old?.let { o ->
        TextDialog(stringResource(R.string.note), o, stringResource(R.string.note), onDismiss, stringResource(R.string.note_help), multiline = true) { t ->
            Graph.scope.launch { Graph.db.setNote(key, t.trim()) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConferenceSheet(call: UiCall, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(stringResource(R.string.participants), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            call.children.forEach { c ->
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(c.name.orEmpty(), c.caller?.photoUri, 40.dp)
                    Text(Labels.callTitle(ctx, c), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (c.canSplit) IconAction(R.drawable.ic_call_split, R.string.split) { CallManager.split(c.id); onDismiss() }
                    IconAction(R.drawable.ic_call_end, R.string.hang_up) { CallManager.hangUp(c.id) }
                }
            }
        }
    }
}

@Composable
private fun TalkingControls(ui: CallsUi, call: UiCall, tall: Boolean) {
    var keypad by rememberSaveable { mutableStateOf(false) }
    BackHandler(keypad) { keypad = false }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (tall) 26.dp else 14.dp)) {
        AnimatedContent(keypad, label = "keypad", transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(110)) }, contentAlignment = Alignment.BottomCenter) { open ->
            if (open) DtmfPad(tall) else Grid(ui, call, tall) { keypad = true }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Same width on both sides keeps the red button in the middle of the screen.
            Spacer(Modifier.width(72.dp))
            HangUp(if (tall) 72.dp else 60.dp) { CallManager.hangUp(call.id) }
            Box(Modifier.width(72.dp), contentAlignment = Alignment.Center) {
                if (keypad) IconAction(R.drawable.ic_keypad_hide, R.string.hide_keypad) { keypad = false }
            }
        }
    }
}

@Composable
private fun HangUp(height: Dp, onClick: () -> Unit) {
    val view = LocalView.current
    Surface(onClick = { view.felt(false); onClick() }, shape = CircleShape, color = CallColors.hangUp, contentColor = Color.White, modifier = Modifier.size(width = height * 2.05f, height = height)) {
        Box(contentAlignment = Alignment.Center) { AppIcon(R.drawable.ic_call_end, stringResource(R.string.hang_up), Modifier.size(36.dp)) }
    }
}

/** Six buttons, the same place for the whole call: only their state changes. */
@Composable
private fun Grid(ui: CallsUi, call: UiCall, tall: Boolean, onKeypad: () -> Unit) {
    val ctx = LocalContext.current
    val rec by Graph.recorder.ui.collectAsStateWithLifecycle()
    val mode by Graph.settings.recordMode.flow.collectAsStateWithLifecycle()
    var legal by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(false) }
    val mic = rememberPermissionRequest { ok -> if (ok) CallManager.toggleRecording() }
    val size = if (tall) 72.dp else 58.dp
    fun record() {
        when {
            !Graph.settings.recordConsentSeen.value -> legal = true
            !Health.granted(ctx, Manifest.permission.RECORD_AUDIO) -> mic(listOf(Manifest.permission.RECORD_AUDIO))
            else -> CallManager.toggleRecording()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(if (tall) 20.dp else 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Control(R.drawable.ic_mic_off, stringResource(R.string.mute), size, ui.audio.muted, call.canMute) { CallManager.setMuted(!ui.audio.muted) }
            Control(R.drawable.ic_dialpad, stringResource(R.string.keypad), size, false, onClick = onKeypad)
            AudioControl(ui.audio, size)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            if (call.canMerge) Control(R.drawable.ic_call_merge, stringResource(R.string.merge), size, false) { CallManager.merge() }
            else Control(R.drawable.ic_person_add, stringResource(R.string.add_call), size, false, ui.canAdd) {
                ctx.unlocked { ctx.startActivity(MainActivity.intent(ctx, MainActivity.TARGET_KEYPAD)) }
            }
            if (mode == RecordMode.OFF || call.emergency) Control(R.drawable.ic_note, stringResource(R.string.note), size, false, call.number.isNotBlank()) { note = true }
            else Control(R.drawable.ic_record, stringResource(R.string.record), size, rec.busy, call.phase == CallPhase.ACTIVE || rec.busy) { record() }
            Control(R.drawable.ic_pause, stringResource(R.string.hold), size, call.phase == CallPhase.HOLDING, call.canHold) { CallManager.toggleHold(call.id) }
        }
    }
    if (legal) LegalDialog(first = true, onDismiss = { legal = false }) { legal = false; Graph.settings.recordConsentSeen.value = true; record() }
    if (note) NoteDialog(call.number) { note = false }
}

/** A circle when off, a rounded square filled with white when on: readable without colour. */
@Composable
private fun Control(icon: Int, label: String, size: Dp, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val corner by animateDpAsState(if (on) size * 0.32f else size / 2, tween(200), label = "corner")
    val fill by animateColorAsState(if (on) Color.White else Color.White.copy(alpha = 0.15f), tween(180), label = "fill")
    val density = LocalDensity.current
    val alpha = if (enabled) 1f else 0.4f
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f))) {
        Column(Modifier.width(104.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(
                Modifier.size(size).clip(RoundedCornerShape(corner)).background(fill).toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = { onClick() }),
                contentAlignment = Alignment.Center,
            ) { AppIcon(icon, label, Modifier.size(28.dp), if (on) Color(0xFF14161B) else Color.White.copy(alpha = alpha)) }
            Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** One tap for the speaker; with a headset connected, a list of where the sound can go. */
@Composable
private fun AudioControl(audio: AudioUi, size: Dp) {
    var menu by remember { mutableStateOf(false) }
    val many = audio.routes.size > 2
    val route = audio.route
    Box {
        Control(
            if (many || audio.speaker) routeIcon(route?.kind) else R.drawable.ic_volume_up,
            if (many) route?.let { routeName(it.kind, it.name) } ?: stringResource(R.string.audio) else stringResource(R.string.speaker),
            size, audio.speaker || route?.kind == RouteKind.BLUETOOTH,
        ) { if (many) menu = true else CallManager.toggleSpeaker() }
        DropdownMenu(menu, { menu = false }) {
            audio.routes.forEach { r ->
                DropdownMenuItem(
                    text = { Text(routeName(r.kind, r.name)) }, leadingIcon = { AppIcon(routeIcon(r.kind)) },
                    trailingIcon = { if (r.key == route?.key) AppIcon(R.drawable.ic_check, stringResource(R.string.selected)) },
                    onClick = { menu = false; CallManager.setRoute(r) },
                )
            }
        }
    }
}

private fun routeIcon(k: RouteKind?) = when (k) {
    RouteKind.EARPIECE -> R.drawable.ic_earpiece
    RouteKind.WIRED -> R.drawable.ic_headphones
    RouteKind.BLUETOOTH -> R.drawable.ic_bluetooth
    else -> R.drawable.ic_volume_up
}

@Composable
private fun routeName(k: RouteKind, name: String): String = when (k) {
    RouteKind.EARPIECE -> stringResource(R.string.earpiece)
    RouteKind.SPEAKER -> stringResource(R.string.speaker)
    RouteKind.WIRED -> stringResource(R.string.headset)
    else -> name.ifBlank { stringResource(if (k == RouteKind.BLUETOOTH) R.string.bluetooth else R.string.audio) }
}

@Composable
private fun DtmfPad(tall: Boolean) {
    val scope = rememberCoroutineScope()
    var typed by rememberSaveable { mutableStateOf("") }
    fun send(c: Char) {
        typed = (typed + c).takeLast(28)
        CallManager.playTone(c)
        // Long enough for every voice menu, short enough to type fast.
        scope.launch { delay(160); CallManager.stopTone() }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(typed, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.StartEllipsis, modifier = Modifier.heightIn(min = 40.dp).padding(horizontal = 24.dp))
        KeypadGrid(if (tall) 58.dp else 46.dp, KeypadScript.LATIN, Modifier.widthIn(max = 380.dp), contentColor = Color.White, onKey = ::send, onLong = { false })
    }
}

// --- Before and after

@Composable
private fun SimChoice(call: UiCall) {
    val sims by produceState(emptyList<io.github.joynix28.dialer.data.Sim>()) { value = withContext(Dispatchers.IO) { Graph.sims.list() } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        sims.filter { s -> call.simChoices.isEmpty() || s.handle in call.simChoices }.forEach { s ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.16f)).clickableRow { CallManager.pickSim(call.id, s.handle, false) }
                    .heightIn(min = 72.dp).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                AppIcon(R.drawable.ic_sim_card, tint = Color.White)
                Column {
                    Text("${s.position}. ${s.label}", style = MaterialTheme.typography.titleMedium)
                    if (s.number.isNotBlank()) Text(Labels.number(s.number), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        TextButton(onClick = { CallManager.hangUp(call.id) }) { Text(stringResource(R.string.cancel), color = Color.White) }
    }
}

/** After a call with somebody unknown: the only moment when saving or blocking them is easy. */
@Composable
private fun EndedControls(call: UiCall) {
    val ctx = LocalContext.current
    val card by Graph.settings.afterCallCard.flow.collectAsStateWithLifecycle()
    val unknown = card && call.caller == null && call.number.isNotBlank() && !call.conference && !call.emergency
    var note by remember { mutableStateOf(false) }
    if (!unknown) { Spacer(Modifier.height(120.dp)); return }
    LaunchedEffect(call.id, note) {
        CallManager.keepEnded()
        if (!note) { delay(15_000); CallManager.dismissEnded() }
    }
    fun leave(block: () -> Unit) = ctx.unlocked { block(); CallManager.dismissEnded() }
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer, contentColor = MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.after_call_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconAction(R.drawable.ic_close, R.string.close) { CallManager.dismissEnded() }
            }
            NavRow(stringResource(R.string.add_contact), null, R.drawable.ic_person_add, chevron = false) { leave { ctx.startActivity(MainActivity.newContact(ctx, call.number)) } }
            NavRow(stringResource(R.string.send_message), null, R.drawable.ic_message, chevron = false) { leave { ctx.sendMessage(call.number) } }
            NavRow(stringResource(R.string.add_note), null, R.drawable.ic_note, chevron = false) { note = true }
            if (call.incoming) {
                NavRow(stringResource(R.string.block_number), null, R.drawable.ic_block, danger = true, chevron = false) {
                    Graph.scope.launch { Graph.spam.block(call.number) }
                    ctx.toast(R.string.blocked_done)
                    CallManager.dismissEnded()
                }
                if (Graph.sims.countryIso == "FR") NavRow(stringResource(R.string.report_33700), null, R.drawable.ic_report, chevron = false) { leave { ctx.report33700(call.number) } }
            }
        }
    }
    if (note) NoteDialog(call.number) { note = false }
}

@Composable
private fun PostDialQuestion() {
    val q by CallManager.postDial.collectAsStateWithLifecycle()
    val digits = q?.second ?: return
    AlertDialog(
        onDismissRequest = { CallManager.continuePostDial(false) },
        title = { Text(stringResource(R.string.post_dial_title)) }, text = { Text(digits, style = MaterialTheme.typography.titleLarge) },
        confirmButton = { TextButton(onClick = { CallManager.continuePostDial(true) }) { Text(stringResource(R.string.send)) } },
        dismissButton = { TextButton(onClick = { CallManager.continuePostDial(false) }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Floating window: who, and for how long. Android adds the buttons. */
@Composable
private fun PipContent(call: UiCall) {
    val ctx = LocalContext.current
    val elapsed = rememberElapsed(call)
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        val px = LocalDensity.current
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(side * 0.04f)) {
            Avatar(call.name.orEmpty(), call.caller?.photoUri, side * 0.4f, inverse = true)
            Text(
                Labels.callTitle(ctx, call), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold,
                fontSize = with(px) { (side * 0.105f).toSp() }, lineHeight = with(px) { (side * 0.13f).toSp() }, modifier = Modifier.padding(horizontal = side * 0.06f),
            )
            Text(
                if (call.phase == CallPhase.ACTIVE) Labels.clock(elapsed) else Labels.callStatus(ctx, call), maxLines = 1,
                fontSize = with(px) { (side * 0.095f).toSp() }, lineHeight = with(px) { (side * 0.12f).toSp() },
            )
        }
    }
}

/** Runs [block] once the phone is unlocked; at once when it already is. */
private fun android.content.Context.unlocked(block: () -> Unit) {
    val a = activity()
    val km = getSystemService(KeyguardManager::class.java)
    if (a == null || km?.isKeyguardLocked != true) { block(); return }
    km.requestDismissKeyguard(a, object : KeyguardManager.KeyguardDismissCallback() { override fun onDismissSucceeded() = block() })
}
