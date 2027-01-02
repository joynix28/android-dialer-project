// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.call

import android.Manifest
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.assistant.Tongues
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.desk.DeskKeys
import io.github.joynix28.dialer.desk.DeskPlan
import io.github.joynix28.dialer.desk.DeskRules
import io.github.joynix28.dialer.desk.DeskTalk
import io.github.joynix28.dialer.desk.DeskUi
import io.github.joynix28.dialer.desk.Rehearsal
import io.github.joynix28.dialer.desk.Say
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.UiCall
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.LightStatusBarIcons
import io.github.joynix28.dialer.ui.components.WhileSeen
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.screens.Bars
import io.github.joynix28.dialer.ui.screens.reading
import io.github.joynix28.dialer.ui.screens.rememberDeskPlayer
import io.github.joynix28.dialer.ui.theme.CallColors
import io.github.joynix28.dialer.ui.theme.glassSource
import io.github.joynix28.dialer.ui.theme.rememberGlassState
import io.github.joynix28.dialer.ui.theme.rememberTone
import kotlinx.coroutines.delay

private class Step(val icon: Int, val label: Int, vararg val states: DeskUi.State)

private val whole = listOf(
    Step(R.drawable.ic_desk, R.string.desk_step_welcome, DeskUi.State.WELCOME), Step(R.drawable.ic_music, R.string.desk_step_wait, DeskUi.State.PAUSE), Step(R.drawable.ic_notifications, R.string.desk_step_ring, DeskUi.State.RINGING),
    Step(R.drawable.ic_voicemail, R.string.desk_step_message, DeskUi.State.AWAY, DeskUi.State.BUSY, DeskUi.State.BEEP, DeskUi.State.MESSAGE, DeskUi.State.AGAIN, DeskUi.State.HEAR, DeskUi.State.BYE),
)
private val brief = listOf(
    Step(R.drawable.ic_desk, R.string.desk_step_told, DeskUi.State.AWAY, DeskUi.State.CLOSED, DeskUi.State.BUSY), Step(R.drawable.ic_voicemail, R.string.desk_step_message, DeskUi.State.BEEP, DeskUi.State.MESSAGE, DeskUi.State.AGAIN, DeskUi.State.HEAR, DeskUi.State.BYE),
)

/** The way of a caller through the switchboard, and where they are on it. */
@Composable
private fun Steps(state: DeskUi.State?, direct: Boolean, modifier: Modifier = Modifier) {
    val steps = if (direct) brief else whole
    val at = steps.indexOfFirst { state in it.states }
    Row(modifier.fillMaxWidth().clearAndSetSemantics { }, verticalAlignment = Alignment.Top) {
        steps.forEachIndexed { i, s ->
            val ground by animateColorAsState(if (i == at) Color.White else Color.White.copy(alpha = if (i < at) 0.4f else 0.14f), tween(300), label = "step")
            val pulse = rememberInfiniteTransition(label = "step")
            val beat = pulse.animateFloat(1f, if (i == at) 0.7f else 1f, infiniteRepeatable(tween(820), RepeatMode.Reverse), label = "beat")
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    @Composable fun line(on: Boolean, seen: Boolean) = Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(if (!seen) Color.Transparent else Color.White.copy(alpha = if (on) 0.5f else 0.14f)))
                    line(i <= at, i > 0)
                    Box(Modifier.padding(horizontal = 5.dp).size(42.dp).graphicsLayer { alpha = beat.value }.clip(CircleShape).background(ground), contentAlignment = Alignment.Center) { AppIcon(s.icon, tint = if (i == at) Color(0xFF14161B) else Color.White, modifier = Modifier.size(21.dp)) }
                    line(i < at, i < steps.lastIndex)
                }
                Text(stringResource(s.label), style = MaterialTheme.typography.labelMedium, fontWeight = if (i == at) FontWeight.Bold else FontWeight.Medium, color = Color.White.copy(alpha = if (i <= at) 1f else 0.75f), textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}

/** What happens right now, in words, and since when. */
@Composable
private fun Now(ui: DeskUi, level: () -> Float, spokenMs: () -> Int) {
    val ctx = LocalContext.current
    var loud by remember { mutableFloatStateOf(0f) }
    val message = ui.state == DeskUi.State.MESSAGE
    fun long() = if (message) spokenMs() / 1000L else (SystemClock.elapsedRealtime() - ui.since) / 1000
    var s by remember(ui.since, ui.state) { mutableLongStateOf(long()) }
    WhileSeen(ui.since, ui.state) { while (true) { s = long(); delay(250) } }
    if (message) WhileSeen { while (true) { loud = level(); delay(60) } }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(Labels.desk(ctx, ui), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (message) Bars(loud, Color.White, Modifier.fillMaxWidth())
        Text(Labels.clock(s.coerceAtLeast(0)), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
    }
}

/** The way of the caller at its top, and what happens now in the middle of what is left. */
@Composable
private fun Panel(steps: @Composable () -> Unit, modifier: Modifier = Modifier, now: @Composable () -> Unit) = Column(modifier.callGlass(28.dp, Color.Black, 0.24f).padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.padding(top = 22.dp)) { steps() }
    Column(
        Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    ) { now() }
}

/** In place of the conversation, while the switchboard has the caller. */
@Composable
fun DeskStage(ui: DeskUi, modifier: Modifier = Modifier) = Panel({ Steps(ui.state, ui.plan?.rings == false || ui.state == DeskUi.State.CLOSED) }, modifier.padding(vertical = 10.dp)) {
    if (ui.mute) RedNote(stringResource(R.string.desk_mute))
    Now(ui, { Graph.desk.level }, { Graph.desk.spokenMs })
    Text(stringResource(R.string.desk_stage_text), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f), textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 10.dp))
}

/** Come in at any moment, listen, or end it. */
@Composable
fun DeskControls(ui: DeskUi, call: UiCall) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
    RoundGlass(R.drawable.ic_call_end, stringResource(R.string.hang_up), Modifier.weight(1f), CallColors.hangUp, 0.82f, 64.dp) { CallManager.hangUp(call.id) }
    RoundGlass(R.drawable.ic_call, stringResource(R.string.assistant_take), Modifier.weight(1f), CallColors.answer, 0.86f, 84.dp) { CallManager.answer(call.id) }
    RoundGlass(
        if (ui.listening) R.drawable.ic_volume_up else R.drawable.ic_hearing, stringResource(if (ui.listening) R.string.assistant_listening else R.string.assistant_listen), Modifier.weight(1f),
        veil = if (ui.listening) 0.92f else 0.13f, size = 64.dp, on = ui.listening,
    ) { Graph.desk.listen(!ui.listening) }
}

/** On the ringing screen: this one has been greeted already, and what "decline" means for them. Or somebody else is there. */
@Composable
fun GreetedNote(call: UiCall, other: UiCall?) {
    val ui by Graph.desk.ui.collectAsStateWithLifecycle()
    if (other?.phase == CallPhase.DESK) { Note(stringResource(R.string.desk_other)); return }
    if (!call.greeted || ui.callId != call.id) return
    fun long() = if (call.connectedAt > 0) (System.currentTimeMillis() - call.connectedAt) / 1000 else 0L
    // Right from the first picture: the caller has been there for a while.
    var s by remember(call.connectedAt) { mutableLongStateOf(long()) }
    WhileSeen(call.connectedAt) { while (true) { s = long(); delay(500) } }
    Note(if (ui.mute) stringResource(R.string.desk_mute) else stringResource(if (ui.plan?.message == false) R.string.desk_greeted_short else R.string.desk_greeted, Labels.clock(s)))
}

@Composable
private fun Note(text: String) = Row(Modifier.padding(top = 12.dp).callGlass(18.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    AppIcon(R.drawable.ic_desk, tint = Color.White, modifier = Modifier.size(20.dp))
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

/** The user plays the caller, on their own phone: everything is heard, nothing is dialled. */
@Composable
fun DeskTry(plan: DeskPlan, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = rememberDeskPlayer()
    val known = remember { Tongues.known(ctx) }
    var language by remember { mutableStateOf(known.first()) }
    var turn by remember { mutableStateOf(0) }
    var listens by remember { mutableStateOf(Health.granted(ctx, Manifest.permission.RECORD_AUDIO)) }
    val r = remember { Rehearsal(Graph.desk.sounds, scope) }
    val ui by r.ui.collectAsStateWithLifecycle()
    val mic = rememberPermissionRequest { listens = it; turn++ }
    // The message of a rehearsal is spoken into the microphone; without it everything else still works.
    LaunchedEffect(turn, language) { if (turn == 0 && !listens) mic(listOf(Manifest.permission.RECORD_AUDIO)) else { player.stop(); r.start(plan, if (plan.rings) DeskRules.Start.WELCOME else DeskRules.Start.AWAY, language, listens) } }
    DisposableEffect(r) { onDispose { r.stop() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (!ui.waiting) r.hangUp() }
    BackHandler(onBack = onClose)
    LightStatusBarIcons()
    val glass = rememberGlassState(Graph.settings.glass.flow.collectAsStateWithLifecycle().value)
    // The same in every language: a red one would swallow the button that hangs up.
    val tone = rememberTone("Standard")
    val keys = if (plan.keys) plan.press else DeskKeys(DeskKeys.NONE, DeskKeys.NONE)
    val shown = DeskUi("", ui.state?.let { x -> DeskUi.State.entries.firstOrNull { it.name == x.name } }, ui.since, plan)
    CompositionLocalProvider(LocalCallGlass provides glass, LocalContentColor provides Color.White) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // A telephone lying on its side: what happens on one half, the rest on the other.
            val low = maxHeight < 520.dp
            CallBackdrop(tone, null, null, 0.dp, 0f, { 0f }, Modifier.glassSource(glass))
            @Composable fun Head() {
                Text(stringResource(R.string.desk_try), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Text(stringResource(R.string.desk_try_role), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                if (known.size > 1) Row(Modifier.padding(top = 14.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { known.forEach { l -> GlassChip(null, Tongues.name(ctx, l), on = l == language) { language = l } } }
            }
            @Composable fun Talk(modifier: Modifier) = Panel({ if (!ui.over) Steps(shown.state, !plan.rings) }, modifier) {
                if (ui.waiting) Text(stringResource(R.string.desk_sounds_working), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                else if (!ui.over) Now(shown, { r.level }, { r.spokenMs })
                val hint = when (ui.state) {
                    DeskTalk.State.RINGING -> R.string.desk_try_ringing
                    DeskTalk.State.PAUSE -> R.string.desk_try_wait.takeIf { plan.pauseMs > 5_000 }
                    DeskTalk.State.MESSAGE -> if (ui.noMic || !listens) R.string.desk_try_nomic else if (keys.end != DeskKeys.NONE) R.string.desk_try_speak else R.string.desk_try_speak_only
                    DeskTalk.State.AGAIN, DeskTalk.State.HEAR -> R.string.desk_try_again
                    DeskTalk.State.TAKEN -> R.string.desk_try_taken
                    DeskTalk.State.OVER -> if (ui.left) R.string.desk_try_message else R.string.desk_try_over
                    else -> null
                }
                if (hint != null) Text(if (hint == R.string.desk_try_speak) stringResource(hint, keys.end.toString()) else stringResource(hint), style = if (ui.over) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp).semantics { liveRegion = LiveRegionMode.Polite })
                if (ui.state?.run { greets || this == DeskTalk.State.AWAY || this == DeskTalk.State.BUSY || this == DeskTalk.State.AGAIN || this == DeskTalk.State.HEAR || this == DeskTalk.State.BYE } == true) GlassChip(R.drawable.ic_skip, stringResource(R.string.desk_pass)) { r.pass() }
                ui.message?.takeIf { ui.over }?.let { m ->
                    val on = player.playing == "message"
                    GlassChip(if (on) R.drawable.ic_pause else R.drawable.ic_play_arrow, stringResource(if (on) R.string.stop else R.string.desk_play) + ", " + Labels.clock((m.size / DeskTalk.RATE).toLong().coerceAtLeast(1)), on = on) { player.toggle("message") { reading(Say(m)) } }
                }
            }
            @Composable fun Buttons(modifier: Modifier) = Row(modifier.widthIn(max = 460.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
                @Composable fun Key(k: Char, label: Int) { if (k != DeskKeys.NONE) RoundGlass(0, stringResource(label), Modifier.weight(1f), size = 64.dp, letter = k.toString()) { r.key(k) } }
                if (ui.over) {
                    RoundGlass(R.drawable.ic_close, stringResource(R.string.close), Modifier.weight(1f), size = 64.dp, onClick = onClose)
                    RoundGlass(R.drawable.ic_replay, stringResource(R.string.desk_try_replay), Modifier.weight(1f), CallColors.answer, 0.86f, 64.dp) { turn++ }
                } else {
                    RoundGlass(R.drawable.ic_call_end, stringResource(R.string.hang_up), Modifier.weight(1f), CallColors.hangUp, 0.82f, 64.dp) { r.hangUp() }
                    when (ui.state) {
                        DeskTalk.State.RINGING -> {
                            RoundGlass(R.drawable.ic_busy, stringResource(R.string.decline), Modifier.weight(1f), size = 64.dp) { r.refuse() }
                            RoundGlass(R.drawable.ic_call, stringResource(R.string.answer), Modifier.weight(1f), CallColors.answer, 0.86f, 64.dp) { r.answer() }
                        }
                        DeskTalk.State.WELCOME, DeskTalk.State.PAUSE -> Key(keys.skip.takeIf { plan.message } ?: DeskKeys.NONE, R.string.desk_step_message)
                        DeskTalk.State.MESSAGE -> Key(keys.end, R.string.desk_key_end)
                        DeskTalk.State.AGAIN, DeskTalk.State.HEAR -> { Key(keys.hear, R.string.desk_key_hear); Key(keys.again, R.string.desk_key_again) }
                        else -> Unit
                    }
                }
            }
            Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                if (low) Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Talk(Modifier.weight(1f).fillMaxHeight().padding(top = 44.dp, bottom = 12.dp))
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { Head(); Buttons(Modifier.padding(top = 22.dp)) }
                } else Column(Modifier.fillMaxSize().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(50.dp))
                    Head()
                    Talk(Modifier.weight(1f).widthIn(max = 520.dp).fillMaxWidth().padding(vertical = 16.dp))
                    Buttons(Modifier.padding(bottom = 26.dp))
                }
                Box(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) { IconAction(R.drawable.ic_close, R.string.close, onClick = onClose) }
            }
        }
    }
}
