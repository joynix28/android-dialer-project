// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.call

import android.Manifest
import android.app.KeyguardManager
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import io.github.joynix28.dialer.ai.Summaries
import io.github.joynix28.dialer.core.CallAvatar
import io.github.joynix28.dialer.core.CallKeys
import io.github.joynix28.dialer.core.CallLayout
import io.github.joynix28.dialer.core.CallPanel
import io.github.joynix28.dialer.core.GlassLevel
import io.github.joynix28.dialer.core.HangUpShape
import io.github.joynix28.dialer.core.KeypadScript
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.RecordMode
import io.github.joynix28.dialer.data.SummaryRow
import io.github.joynix28.dialer.recording.RecorderUi
import io.github.joynix28.dialer.spam.SpamAction
import io.github.joynix28.dialer.spam.SpamVerdict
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
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.components.activity
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.components.springy
import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.copy
import io.github.joynix28.dialer.ui.screens.LegalDialog
import io.github.joynix28.dialer.ui.screens.MenuEntry
import io.github.joynix28.dialer.ui.screens.rememberAiReady
import io.github.joynix28.dialer.ui.screens.rememberOwnEar
import io.github.joynix28.dialer.ui.screens.report33700
import io.github.joynix28.dialer.ui.sendMessage
import io.github.joynix28.dialer.ui.theme.CallColors
import io.github.joynix28.dialer.ui.theme.LocalLook
import io.github.joynix28.dialer.ui.theme.PersonTone
import io.github.joynix28.dialer.ui.theme.Persons
import io.github.joynix28.dialer.ui.theme.glassSource
import io.github.joynix28.dialer.ui.theme.rememberGlassState
import io.github.joynix28.dialer.ui.toast
import kotlin.math.floor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The person fills the screen, in a photo or in their colours; the buttons float above it in glass. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CallRoot(small: Boolean, onMinimise: () -> Unit) {
    val ui by CallManager.ui.collectAsStateWithLifecycle()
    val level by Graph.settings.glass.flow.collectAsStateWithLifecycle()
    val shown = ui.primary ?: ui.ended
    // Keeps the last picture while the window closes.
    var last by remember { mutableStateOf<UiCall?>(null) }
    if (shown != null) last = shown
    val raw = last ?: return Box(Modifier.fillMaxSize().background(Color.Black))
    val call = rememberLockedView(raw)
    val alert = call.caller == null && (call.verdict?.action ?: SpamAction.ALLOW) != SpamAction.ALLOW
    if (small) {
        val deep = if (alert) Persons.alert.deep else rememberScene(call, false).deep
        CompositionLocalProvider(LocalContentColor provides Color.White) { Box(Modifier.fillMaxSize().background(deep)) { PipContent(call) } }
        return
    }
    Box(Modifier.fillMaxSize()) {
        Scene(ui, call, alert, level, true, onMinimise)
        if (call.phase == CallPhase.RINGING) {
            val covered = rememberCovered()
            var opened by remember(call.id) { mutableStateOf(false) }
            if (covered && !opened) PocketLock { opened = true }
        }
    }
}

@Composable
private fun rememberScene(call: UiCall, alert: Boolean): PersonTone {
    val scene by Graph.settings.callScene.flow.collectAsStateWithLifecycle()
    val look = LocalLook.current
    val who = if (call.conference) null else call.name
    return remember(who, alert, scene, look) { if (alert) Persons.alert else Persons.scene(scene, who, look) }
}

/** Everything a call shows, in the window of the call or in a small phone of the studio. @param moves the rings may turn. */
@Composable
private fun Scene(ui: CallsUi, call: UiCall, alert: Boolean, level: GlassLevel, moves: Boolean, onMinimise: () -> Unit) {
    val waves by Graph.settings.callWaves.flow.collectAsStateWithLifecycle()
    val look = LocalLook.current
    val target = rememberScene(call, alert)
    val deep by animateColorAsState(target.deep, tween(420), label = "deep")
    val base by animateColorAsState(target.base, tween(420), label = "base")
    val glass = rememberGlassState(level)
    val photo = rememberCallPhoto(call)
    val anchor = remember { RingsAnchor() }
    val picture = rememberCallPicture()
    val waiting = call.phase == CallPhase.RINGING || call.phase == CallPhase.DIALING
    // The rings only move while somebody waits: a long call must not keep the screen busy.
    val beat: () -> Float = if (waiting && waves && moves && !look.calm) {
        val wave = rememberInfiniteTransition(label = "wave")
        val v = wave.animateFloat(0f, 1f, infiniteRepeatable(tween(2100, easing = LinearEasing)), label = "phase")
        // Thirty steps a second: slow circles look the same, and the glass above them is drawn half as often.
        val step = remember(v) { derivedStateOf { floor(v.value * 63f) / 63f } };
        { step.value }
    } else ({ 0.55f })
    CompositionLocalProvider(LocalContentColor provides Color.White, LocalCallGlass provides glass) {
        Box(Modifier.fillMaxSize()) {
            CallBackdrop(target.copy(base = base, deep = deep), photo ?: picture.takeIf { !alert }, anchor, 52.dp, if (!waves) 0f else if (waiting) 0.24f else 0.15f, beat, Modifier.glassSource(glass))
            // Without the keyboard: every size below would change with it, and the whole screen would jump while somebody types. What it covers makes room by itself.
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout))) {
                val wide = maxWidth > maxHeight && maxHeight < 560.dp
                // Sizes follow the height so that the smallest phones keep every button on screen.
                val tall = maxHeight >= 700.dp
                Content(ui, call, photo != null, anchor, wide, tall, onMinimise)
            }
        }
    }
}

/** The real call screen with somebody invented, to be judged in the studio. Nothing on it can be touched. */
@Composable
fun CallSample(ringing: Boolean, moves: Boolean) {
    val ctx = LocalContext.current
    val level by Graph.settings.glass.flow.collectAsStateWithLifecycle()
    val call = remember(ringing, ctx) {
        UiCall(
            "picture", if (ringing) CallPhase.RINGING else CallPhase.ACTIVE, "0612345678", false, true, io.github.joynix28.dialer.data.Caller(-1, "Léa Martin", null, "Mobile", false), null, null, null,
            if (ringing) 0 else System.currentTimeMillis() - 83_000, canHold = true, hd = true,
        )
    }
    CompositionLocalProvider(LocalPicture provides true) { Scene(CallsUi(listOf(call)), call, false, level, moves) {} }
}

/** What a locked phone may show of the caller, by the user's choice. Unlocked, everything. */
@Composable
private fun rememberLockedView(c: UiCall): UiCall {
    val ctx = LocalContext.current
    val info by Graph.settings.lockInfo.flow.collectAsStateWithLifecycle()
    val resumed = rememberResumeCount()
    val locked = remember(resumed, c.phase) { ctx.getSystemService(android.app.KeyguardManager::class.java)?.isKeyguardLocked == true }
    return remember(c, info, locked) { if (locked) c.discreet(info, ctx.getString(R.string.private_caller)) else c }
}

@Composable
private fun Content(ui: CallsUi, call: UiCall, photo: Boolean, anchor: RingsAnchor, wide: Boolean, tall: Boolean, onMinimise: () -> Unit) {
    val stage = when {
        call.phase == CallPhase.PICK_SIM -> Stage.SIM
        call.phase == CallPhase.RINGING -> Stage.RINGING
        call.phase == CallPhase.DESK -> Stage.DESK
        ui.calls.isEmpty() -> Stage.ENDED
        else -> Stage.TALKING
    }
    val helper by Graph.assistant.ui.collectAsStateWithLifecycle()
    val helped = helper.active && helper.callId == call.id && stage == Stage.TALKING
    val typed by Graph.text.ui.collectAsStateWithLifecycle()
    val typing = typed.active && typed.callId == call.id && stage == Stage.TALKING
    val desk by Graph.desk.ui.collectAsStateWithLifecycle()
    val greeting = stage == Stage.DESK
    BackHandler(!LocalPicture.current) { if (stage == Stage.ENDED) CallManager.dismissEnded() else if (stage != Stage.RINGING) onMinimise() }
    val top: @Composable (Modifier) -> Unit = { m -> Identity(ui, call, stage, photo || helped || typing || greeting, anchor, tall && !typing, wide, m) }
    val bottom: @Composable (Modifier) -> Unit = { m ->
        AnimatedContent(stage, m, label = "stage", transitionSpec = { fadeIn(tween(240, 60)) togetherWith fadeOut(tween(120)) }, contentAlignment = Alignment.BottomCenter) { s ->
            when (s) {
                Stage.SIM -> SimChoice(call)
                Stage.RINGING -> RingingControls(call, ui.background, tall)
                Stage.TALKING -> if (helped) AssistantControls(helper, call) else if (typing) TextControls(typed, ui, call, if (tall && !wide) 26.dp else 12.dp) else TalkingControls(ui, call, tall)
                Stage.DESK -> DeskControls(desk, call)
                Stage.ENDED -> EndedControls(call)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (wide) Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (typing) TextTalk(typed, ui.audio.speaker, Modifier.weight(1f).fillMaxHeight().imePadding().padding(top = 44.dp, end = 12.dp)) else if (greeting) DeskStage(desk, Modifier.weight(1f).padding(end = 12.dp)) else top(Modifier.weight(1f).fillMaxHeight())
            if (typing) Box(Modifier.weight(1.15f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) { bottom(Modifier.padding(bottom = 12.dp)) } else Box(Modifier.weight(1.15f)) { bottom(Modifier) }
        } else Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            top(if (helped || typing || greeting) Modifier.fillMaxWidth() else Modifier.weight(1f).fillMaxWidth())
            if (greeting) DeskStage(desk, Modifier.weight(1f).widthIn(max = 520.dp).fillMaxWidth())
            if (helped) AssistantTalk(helper, Modifier.weight(1f).widthIn(max = 520.dp).fillMaxWidth())
            if (typing) TextTalk(typed, ui.audio.speaker, Modifier.weight(1f).widthIn(max = 520.dp).fillMaxWidth())
            bottom(Modifier.padding(bottom = if (tall) 26.dp else 12.dp).widthIn(max = 460.dp).fillMaxWidth())
        }
        if (stage == Stage.TALKING || greeting) TopBar(call, typing, onMinimise)
    }
    PostDialQuestion()
}

private enum class Stage { SIM, RINGING, DESK, TALKING, ENDED }

// --- Who

/** Who it is, in the arrangement the user chose. With a photo behind everything, or something else to read, the picture has no place of its own. */
@Composable
private fun Identity(ui: CallsUi, call: UiCall, stage: Stage, noAvatar: Boolean, anchor: RingsAnchor, tall: Boolean, wide: Boolean, modifier: Modifier) {
    val chosen by Graph.settings.callLayout.flow.collectAsStateWithLifecycle()
    val face by Graph.settings.callAvatar.flow.collectAsStateWithLifecycle()
    val ringing = stage == Stage.RINGING
    // Little room, or a conversation to read below: the name alone, as always.
    val layout = if (wide || stage == Stage.DESK) CallLayout.NAME else chosen
    val pictured = !noAvatar && face != CallAvatar.NONE

    @Composable
    fun picture(size: Dp) = Avatar(if (call.conference) "" else call.name.orEmpty(), call.caller?.photoUri, size, Modifier.anchor(anchor), inverse = true)

    @Composable
    fun below() {
        call.verdict?.takeIf { it.action != SpamAction.ALLOW && ringing }?.let { Suspicion(it) }
        if (ringing) GreetedNote(call, ui.background)
        if (stage == Stage.TALKING) RecordingChip()
    }

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = if (wide) Arrangement.Center else Arrangement.Top) {
        Spacer(Modifier.height(if (wide) 0.dp else if (stage == Stage.TALKING || stage == Stage.DESK) (if (tall) 52.dp else 44.dp) else if (tall) 44.dp else 20.dp))
        when (layout) {
            CallLayout.NAME -> {
                Names(call, stage, tall, TextAlign.Center)
                below()
                if (!noAvatar && face == CallAvatar.NONE && !wide) Spacer(Modifier.weight(1f))
                if (pictured) BoxWithConstraints(Modifier.weight(1f, fill = !wide).fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                    val room = minOf(maxWidth, maxHeight)
                    val size by animateDpAsState(minOf((if (ringing || stage == Stage.TALKING && tall) 148.dp else 104.dp) * face.scale, room), tween(320), label = "avatar")
                    if (size > 40.dp) picture(size)
                }
            }
            CallLayout.PORTRAIT -> {
                if (pictured) Box(Modifier.padding(top = if (tall) 34.dp else 6.dp, bottom = if (tall) 30.dp else 12.dp)) { picture((if (tall) 136.dp else 76.dp) * face.scale) }
                Names(call, stage, tall, TextAlign.Center)
                below()
                if (!noAvatar) Spacer(Modifier.weight(1f))
            }
            CallLayout.BAND -> {
                Row(Modifier.fillMaxWidth().padding(top = if (tall) 14.dp else 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (pictured) picture((if (tall) 84.dp else 62.dp) * face.scale)
                    Names(call, stage, tall, TextAlign.Start, Modifier.weight(1f))
                }
                below()
                if (!noAvatar) Spacer(Modifier.weight(1f))
            }
            CallLayout.CARD -> {
                Column(
                    Modifier.padding(top = if (tall) 26.dp else 4.dp).widthIn(max = 460.dp).fillMaxWidth().callGlass(34.dp, veil = 0.1f).padding(horizontal = 18.dp, vertical = if (tall) 26.dp else 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (pictured) Box(Modifier.padding(bottom = if (tall) 18.dp else 8.dp)) { picture((if (tall) 104.dp else 62.dp) * face.scale) }
                    Names(call, stage, tall, TextAlign.Center)
                }
                below()
                if (!noAvatar) Spacer(Modifier.weight(1f))
            }
        }
        if (stage == Stage.TALKING || ringing) NoteLine(call)
        if (stage == Stage.TALKING) ui.background?.let { OtherCall(it) }
        if (!wide) Spacer(Modifier.height(16.dp))
    }
}

/** Name first, large: the only thing to read when a phone rings. */
@Composable
private fun Names(call: UiCall, stage: Stage, tall: Boolean, align: TextAlign, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val ringing = stage == Stage.RINGING
    val name = Labels.callTitle(ctx, call)
    val sim = rememberSim(call.simId)
    val side = align == TextAlign.Start
    val large = name.length <= 18 && tall && !side
    Column(modifier, horizontalAlignment = if (side) Alignment.Start else Alignment.CenterHorizontally) {
        if (ringing) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.call_incoming), style = MaterialTheme.typography.titleSmall)
            sim?.let { SimTag(it) }
        }
        Text(
            name, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis,
            fontSize = if (large) 38.sp else 28.sp, lineHeight = if (large) 44.sp else 34.sp, modifier = Modifier.padding(top = if (ringing) 8.dp else 0.dp).semantics { heading() },
        )
        val number = call.number.takeIf { it.isNotBlank() && call.name != null }?.let { Labels.number(it) }
        val country = if (call.caller == null && call.number.isNotBlank()) remember(call.number) { Labels.country(ctx, call.number) } else null
        val line = listOfNotNull(call.caller?.label?.takeIf { it.isNotBlank() }, number, country).joinToString(", ")
        if (line.isNotBlank()) Text(line, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.92f), textAlign = align, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(6.dp))
        Status(call, stage)
    }
}

@Composable
private fun Suspicion(v: SpamVerdict) = Row(
    Modifier.padding(top = 14.dp).callGlass(18.dp, Color(0xFF7F1212), 0.62f).padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    AppIcon(R.drawable.ic_warning, tint = Color.White)
    Text(Labels.reason(LocalContext.current, v.reason, v.detail), style = MaterialTheme.typography.titleSmall)
}

/** Which line rings, in the colour of that SIM. */
@Composable
private fun SimTag(s: io.github.joynix28.dialer.data.Sim) = Row(
    Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.26f)).padding(start = 5.dp, end = 10.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
) {
    io.github.joynix28.dialer.ui.screens.SimBadge(s)
    Text(s.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
}

@Composable
private fun Status(call: UiCall, stage: Stage) {
    val ctx = LocalContext.current
    // The switchboard says by itself what it is doing, and for how long.
    if (stage == Stage.RINGING || stage == Stage.DESK) return
    val elapsed = rememberElapsed(call)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        when (call.phase) {
            CallPhase.ACTIVE -> Text(Labels.clock(elapsed), style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"))
            CallPhase.HOLDING -> Text((if (call.connected) stringResource(R.string.hold_hearing) else Labels.callStatus(ctx, call)) + ", " + Labels.clock(elapsed), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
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
private fun rememberSim(id: String?): io.github.joynix28.dialer.data.Sim? {
    val s by produceState<io.github.joynix28.dialer.data.Sim?>(null, id) { value = withContext(Dispatchers.IO) { Graph.sims.list().takeIf { it.size > 1 }?.firstOrNull { it.id == id } } }
    return s
}

@Composable
private fun NoteLine(call: UiCall) {
    if (call.number.isBlank()) return
    val key = remember(call.number) { PhoneNumbers.key(call.number, Graph.sims.countryIso) }
    val note by Graph.db.note(key).collectAsStateWithLifecycle("")
    if (note.isBlank()) return
    Row(
        Modifier.padding(top = 10.dp).widthIn(max = 420.dp).callGlass(18.dp).padding(horizontal = 14.dp, vertical = 10.dp),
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
        Modifier.padding(top = 12.dp).widthIn(max = 420.dp).fillMaxWidth().callGlass(22.dp).clip(RoundedCornerShape(22.dp))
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
                Modifier.padding(top = 14.dp).callGlass(22.dp, Color.Black, 0.3f).heightIn(min = 38.dp).padding(horizontal = 16.dp, vertical = 8.dp),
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

/** @param typing with the keyboard open, the red button at the bottom is out of sight: another one is up here, away from the keys. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopBar(call: UiCall, typing: Boolean, onMinimise: () -> Unit) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(false) }
    var people by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        IconAction(R.drawable.ic_expand_more, R.string.minimise, onClick = onMinimise)
        Spacer(Modifier.weight(1f))
        if (typing) UnderKeys { up ->
            Box(Modifier.size(48.dp).springy(0.14f).clip(CircleShape).clickableRow(enabled = up) { CallManager.hangUp(call.id) }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(width = 46.dp, height = 36.dp).clip(CircleShape).background(CallColors.hangUp), contentAlignment = Alignment.Center) { AppIcon(R.drawable.ic_call_end, stringResource(R.string.hang_up), Modifier.size(22.dp), Color.White) }
            }
        }
        Box {
            IconAction(R.drawable.ic_more_vert, R.string.more_options) { menu = true }
            DropdownMenu(menu, { menu = false }, Modifier.taps()) {
                if (call.conference) MenuEntry(R.drawable.ic_group, R.string.participants) { menu = false; people = true }
                if (call.number.isNotBlank()) {
                    MenuEntry(R.drawable.ic_note, R.string.note) { menu = false; note = true }
                    MenuEntry(R.drawable.ic_message, R.string.send_message) { menu = false; ctx.unlocked { ctx.sendMessage(call.number) } }
                }
                MenuEntry(R.drawable.ic_contacts, R.string.tab_contacts) { menu = false; ctx.unlocked { ctx.startActivity(MainActivity.intent(ctx, MainActivity.TARGET_CONTACTS).addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)) } }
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
    ModalBottomSheet(modifier = Modifier.taps(), onDismissRequest = onDismiss) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TalkingControls(ui: CallsUi, call: UiCall, tall: Boolean) {
    var keypad by rememberSaveable { mutableStateOf(false) }
    BackHandler(keypad) { keypad = false }
    val panel by Graph.settings.callPanel.flow.collectAsStateWithLifecycle()
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (tall) 14.dp else 10.dp)) {
        if (!keypad) SummaryChip(call)
        if (!keypad) io.github.joynix28.dialer.voice.SignedChip()
        if (!keypad) TextProblem()
        val typed by Graph.settings.textCall.flow.collectAsStateWithLifecycle()
        if (!keypad && !typed) io.github.joynix28.dialer.voice.Lab.Chip(call)
        if (!keypad && typed) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            io.github.joynix28.dialer.voice.Lab.Chip(call)
            TextChip(call)
        }
        Column(
            Modifier.fillMaxWidth().then(when (panel) { CallPanel.GLASS -> Modifier.callGlass(34.dp, veil = 0.1f); CallPanel.SMOKE -> Modifier.callGlass(34.dp, Color.Black, 0.42f); CallPanel.BARE -> Modifier }).padding(horizontal = 6.dp, vertical = if (tall) 20.dp else 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (tall) 22.dp else 12.dp),
        ) {
            AnimatedContent(keypad, label = "keypad", transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(110)) }, contentAlignment = Alignment.BottomCenter) { open ->
                if (open) DtmfPad(tall) else Grid(ui, call, tall) { keypad = true }
            }
            val form by Graph.settings.hangUpShape.flow.collectAsStateWithLifecycle()
            if (form == HangUpShape.WIDE && !keypad) HangUp(if (tall) 64.dp else 54.dp, Modifier.fillMaxWidth().padding(horizontal = 14.dp)) { CallManager.hangUp(call.id) }
            else Row(verticalAlignment = Alignment.CenterVertically) {
                // Same width on both sides keeps the red button in the middle of the screen.
                Spacer(Modifier.width(72.dp))
                val high = if (tall) 68.dp else 58.dp
                HangUp(high, Modifier.width(if (form == HangUpShape.ROUND) high else high * 2.05f)) { CallManager.hangUp(call.id) }
                Box(Modifier.width(72.dp), contentAlignment = Alignment.Center) {
                    if (keypad) IconAction(R.drawable.ic_keypad_hide, R.string.hide_keypad) { keypad = false }
                }
            }
        }
    }
}

/** Small on purpose: asks for a summary once the call is over. Recording starts with it. */
@Composable
private fun SummaryChip(call: UiCall) {
    val ctx = LocalContext.current
    if (!rememberAiReady() && !rememberOwnEar() || call.emergency || call.number.isBlank() && !call.hidden) return
    val mode by Graph.settings.recordMode.flow.collectAsStateWithLifecycle()
    if (mode == RecordMode.OFF) return
    val rec by Graph.recorder.ui.collectAsStateWithLifecycle()
    val wanted by CallManager.summaryWanted.collectAsStateWithLifecycle()
    var ask by remember { mutableStateOf(false) }
    val mic = rememberPermissionRequest { ok -> if (ok) CallManager.wantSummary(true) }
    fun go() {
        when {
            wanted -> CallManager.wantSummary(false)
            !Graph.settings.recordConsentSeen.value || !Graph.summaries.agreed() -> ask = true
            !Health.granted(ctx, Manifest.permission.RECORD_AUDIO) -> mic(listOf(Manifest.permission.RECORD_AUDIO))
            else -> CallManager.wantSummary(true)
        }
    }
    if (call.phase == CallPhase.ACTIVE || rec.busy) GlassChip(R.drawable.ic_ai, stringResource(if (wanted) R.string.summary_wanted else R.string.summary_button), on = wanted, onClick = ::go)
    // Written on the phone, only the law on recordings has something to say.
    if (ask) if (rememberOwnEar()) LegalDialog(first = true, onDismiss = { ask = false }) { ask = false; Graph.settings.recordConsentSeen.value = true; go() }
    else io.github.joynix28.dialer.ui.screens.AiConsent({ ask = false }) {
        ask = false
        Graph.settings.recordConsentSeen.value = true
        Graph.settings.aiConsentSeen.value = true
        go()
    }
}

@Composable
private fun HangUp(height: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val view = LocalView.current
    Surface(onClick = { view.felt(false); onClick() }, shape = CircleShape, color = CallColors.hangUp, contentColor = Color.White, modifier = modifier.height(height)) {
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
    val size = if (tall) 66.dp else 54.dp
    fun record() {
        when {
            !Graph.settings.recordConsentSeen.value -> legal = true
            !Health.granted(ctx, Manifest.permission.RECORD_AUDIO) -> mic(listOf(Manifest.permission.RECORD_AUDIO))
            else -> CallManager.toggleRecording()
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(if (tall) 18.dp else 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Control(R.drawable.ic_mic_off, stringResource(R.string.mute), size, ui.audio.muted, call.canMute) { CallManager.setMuted(!ui.audio.muted) }
            Control(R.drawable.ic_dialpad, stringResource(R.string.keypad), size, false, onClick = onKeypad)
            AudioControl(ui.audio, size)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            if (call.canMerge) Control(R.drawable.ic_call_merge, stringResource(R.string.merge), size, false) { CallManager.merge() }
            else Control(R.drawable.ic_person_add, stringResource(R.string.add_call), size, false, ui.canAdd) {
                ctx.unlocked { ctx.startActivity(MainActivity.intent(ctx, MainActivity.TARGET_KEYPAD).addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)) }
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
    val form by Graph.settings.callKeys.flow.collectAsStateWithLifecycle()
    val high = if (form == CallKeys.WIDE) size * 0.82f else size
    // The other shape when on, whichever was chosen.
    val soft = if (form == CallKeys.SQUARE) !on else on
    val corner by animateDpAsState(if (soft) size * 0.32f else high / 2, tween(200), label = "corner")
    // Ink and paper turn together: one of them alone leaves a white picture on white.
    val lit by animateFloatAsState(if (on) 1f else 0f, tween(160), label = "lit")
    val density = LocalDensity.current
    val alpha = if (enabled) 1f else 0.4f
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.3f))) {
        Column(Modifier.width(104.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(
                Modifier.size(if (form == CallKeys.WIDE) size * 1.4f else size, high).springy(0.08f, enabled).clip(RoundedCornerShape(corner)).background(Color.White.copy(alpha = 0.15f + 0.85f * lit)).toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = { onClick() }),
                contentAlignment = Alignment.Center,
            ) { AppIcon(icon, label, Modifier.size(28.dp), if (lit > 0.45f) Color(0xFF14161B) else Color.White.copy(alpha = alpha)) }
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
            size, audio.speaker || route?.kind in setOf(RouteKind.BLUETOOTH, RouteKind.CAR, RouteKind.HEARING),
        ) { if (many) menu = true else CallManager.toggleSpeaker() }
        DropdownMenu(menu, { menu = false }, Modifier.taps()) {
            audio.routes.forEach { r ->
                DropdownMenuItem(
                    text = { Text(routeName(r.kind, r.name)) }, leadingIcon = { AppIcon(routeIcon(r.kind)) },
                    trailingIcon = { if (r.key == route?.key) AppIcon(R.drawable.ic_check, stringResource(R.string.selected_item)) },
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
    RouteKind.CAR -> R.drawable.ic_car
    RouteKind.HEARING -> R.drawable.ic_hearing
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
                Modifier.fillMaxWidth().callGlass(24.dp).clip(RoundedCornerShape(24.dp)).clickableRow { CallManager.pickSim(call.id, s.handle, false) }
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

/**
 * After a call: what people do next, for a few seconds. With somebody unknown it stays longer, since
 * it is the only moment when saving or blocking them is easy.
 */
@Composable
private fun EndedControls(call: UiCall) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val card by Graph.settings.afterCallCard.flow.collectAsStateWithLifecycle()
    val useful = card && call.number.isNotBlank() && !call.conference && !call.emergency
    val unknown = call.caller == null
    var note by remember { mutableStateOf(false) }
    var remind by remember { mutableStateOf(false) }
    var starred by remember { mutableStateOf(call.caller?.starred == true) }
    if (!useful) { Spacer(Modifier.height(120.dp)); return }
    // The summary leaves a second after the call: the screen waits for its answer as long as somebody looks.
    val sent by Graph.summaries.latest.collectAsStateWithLifecycle()
    val states by Graph.summaries.states.collectAsStateWithLifecycle()
    val state = sent?.let { states[it] }
    val summary by produceState<SummaryRow?>(null, sent) { value = null; sent?.let { id -> Graph.db.summary(id).collect { value = it } } }
    LaunchedEffect(call.id, note, remind, sent, state, summary) {
        CallManager.keepEnded()
        if (note || remind) return@LaunchedEffect
        delay(when { state is Summaries.State.Working -> 95_000L; summary != null -> 40_000L; state != null || unknown -> 15_000L; else -> 5_000L })
        CallManager.dismissEnded()
    }
    fun leave(block: () -> Unit) = ctx.unlocked { block(); CallManager.dismissEnded() }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    if (sent != null && (state != null || summary != null)) SummaryStrip(state, summary) { leave { ctx.startActivity(MainActivity.summary(ctx, sent!!)) } }
    Column(Modifier.fillMaxWidth().callGlass(30.dp, veil = 0.1f).padding(horizontal = 6.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            val m = Modifier.weight(1f)
            FlatRound(R.drawable.ic_call, stringResource(R.string.call_back), m, CallColors.answer) { leave { ctx.startActivity(io.github.joynix28.dialer.ui.PlaceCallActivity.intent(ctx, call.number)) } }
            FlatRound(R.drawable.ic_message, stringResource(R.string.message), m) { leave { ctx.sendMessage(call.number) } }
            FlatRound(R.drawable.ic_note, stringResource(R.string.note), m) { note = true }
            FlatRound(R.drawable.ic_schedule, stringResource(R.string.remind_me), m) { remind = true }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            val m = Modifier.weight(1f)
            if (unknown) FlatRound(R.drawable.ic_person_add, stringResource(R.string.add), m) { leave { ctx.startActivity(MainActivity.newContact(ctx, call.number)) } }
            else FlatRound(if (starred) R.drawable.ic_star_fill else R.drawable.ic_star, stringResource(R.string.favourite), m) { starred = !starred; scope.launch { call.caller?.let { Graph.contacts.star(it.contactId, starred) } } }
            FlatRound(R.drawable.ic_content_copy, stringResource(R.string.copy), m) { ctx.copy(call.number) }
            if (unknown && call.incoming) {
                FlatRound(R.drawable.ic_block, stringResource(R.string.block), m, CallColors.hangUp) { Graph.scope.launch { Graph.spam.block(call.number) }; ctx.toast(R.string.blocked_done); CallManager.dismissEnded() }
                if (Graph.sims.countryIso == "FR") FlatRound(R.drawable.ic_report, "33700", m) { leave { ctx.report33700(call.number) } } else FlatRound(R.drawable.ic_close, stringResource(R.string.close), m) { CallManager.dismissEnded() }
            } else {
                FlatRound(R.drawable.ic_close, stringResource(R.string.close), m) { CallManager.dismissEnded() }
                Spacer(m)
            }
        }
    }
    }
    if (note) NoteDialog(call.number) { note = false }
    if (remind) io.github.joynix28.dialer.ui.components.RemindSheet({ remind = false }) { m ->
        remind = false
        io.github.joynix28.dialer.system.Reminders.schedule(ctx, call.number, call.name, m)
        ctx.toast(ctx.getString(R.string.remind_done, Labels.time(ctx, System.currentTimeMillis() + m * 60_000L)))
        CallManager.dismissEnded()
    }
}

/** The summary while it is written, then the summary itself. */
@Composable
private fun SummaryStrip(state: Summaries.State?, row: SummaryRow?, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxWidth().callGlass(26.dp, veil = 0.16f).clip(RoundedCornerShape(26.dp)).then(if (row != null) Modifier.clickableRow(onClick = onOpen) else Modifier).padding(18.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppIcon(if (state is Summaries.State.Failed) R.drawable.ic_warning else R.drawable.ic_ai, tint = Color.White, modifier = Modifier.size(24.dp))
            Text(
                if (row != null) row.title.ifBlank { stringResource(R.string.summary) } else stringResource(if (state is Summaries.State.Failed) R.string.notif_summary_failed else R.string.summary_working),
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
            )
            if (row != null) AppIcon(R.drawable.ic_chevron_right, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        when {
            row != null -> Text(row.text, style = MaterialTheme.typography.bodyMedium, maxLines = 7, overflow = TextOverflow.Ellipsis)
            state is Summaries.State.Failed -> Text(io.github.joynix28.dialer.ui.screens.why(ctx, state), style = MaterialTheme.typography.bodyMedium)
            else -> {
                Text(stringResource(R.string.summary_wait), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f))
                LinearProgressIndicator(Modifier.fillMaxWidth(), color = Color.White, trackColor = Color.White.copy(alpha = 0.25f))
            }
        }
    }
}

/** Round button inside a glass panel: glass cannot look through glass, so it is plain. */
@Composable
private fun FlatRound(icon: Int, label: String, modifier: Modifier, color: Color = Color.White.copy(alpha = 0.18f), onClick: () -> Unit) =
    Column(modifier.clip(RoundedCornerShape(18.dp)).clickableRow(onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) { AppIcon(icon, null, Modifier.size(24.dp), Color.White) }
        Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }

@Composable
private fun PostDialQuestion() {
    val q by CallManager.postDial.collectAsStateWithLifecycle()
    val digits = q?.second ?: return
    AlertDialog(
        modifier = Modifier.taps(), onDismissRequest = { CallManager.continuePostDial(false) },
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
internal fun android.content.Context.unlocked(block: () -> Unit) {
    val a = activity()
    val km = getSystemService(KeyguardManager::class.java)
    if (a == null || km?.isKeyguardLocked != true) { block(); return }
    km.requestDismissKeyguard(a, object : KeyguardManager.KeyguardDismissCallback() { override fun onDismissSucceeded() = block() })
}
