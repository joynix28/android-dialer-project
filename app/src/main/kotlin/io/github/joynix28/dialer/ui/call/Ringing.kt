// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.call

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.assistant.AssistantUi
import io.github.joynix28.dialer.core.AnswerStyle
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.RingButton
import io.github.joynix28.dialer.system.Reminders
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.UiCall
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Glide
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.RemindSheet
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.screens.defaultReplies
import io.github.joynix28.dialer.ui.sendMessage
import io.github.joynix28.dialer.ui.theme.CallColors
import io.github.joynix28.dialer.ui.toast
import kotlin.math.absoluteValue
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** One clear pulse for yes, a different one for no. */
fun View.felt(yes: Boolean) {
    performHapticFeedback(
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) HapticFeedbackConstants.LONG_PRESS
        else if (yes) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.REJECT,
    )
}

/**
 * Everything the thumb needs while the phone rings. Answering takes a slide, which no pocket does
 * by accident; the other choices are small, apart, and named.
 */
@Composable
fun RingingControls(call: UiCall, other: UiCall?, tall: Boolean, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val style by Graph.settings.answerStyle.flow.collectAsStateWithLifecycle()
    val assistant by Graph.assistant.offered.collectAsStateWithLifecycle()
    val helper by Graph.assistant.ui.collectAsStateWithLifecycle()
    val preparing = helper.callId == call.id && helper.phase == AssistantUi.Phase.PREPARING
    val refused = helper.takeIf { it.callId == call.id && !it.active && it.phase == AssistantUi.Phase.FAILED }?.problem
    if (refused != null) LaunchedEffect(refused) { delay(7_000); Graph.assistant.dismiss() }
    // A slider is unusable with a screen reader: plain buttons then, whatever the setting.
    val explore = remember { ctx.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true }
    val slide = style == AnswerStyle.SLIDE && !explore
    var replies by remember { mutableStateOf(false) }
    var remind by remember { mutableStateOf(false) }
    val view = LocalView.current
    fun answer() { view.felt(true); CallManager.answer(call.id) }
    fun decline() { view.felt(false); CallManager.decline(call.id) }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (tall) 28.dp else 18.dp)) {
        // Whoever is with the switchboard is let go in any case, see [GreetedNote].
        if (other != null && other.phase != CallPhase.DESK) GlassChip(R.drawable.ic_swap_calls, stringResource(R.string.end_and_answer)) {
            CallManager.hangUp(other.id)
            CallManager.answer(call.id)
        }
        // The call still rings: the user answers, or lets it ring.
        if (refused != null) Row(
            Modifier.widthIn(max = 420.dp).callGlass(20.dp, Color(0xFF7F1212), 0.62f).padding(horizontal = 16.dp, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Assertive },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(R.drawable.ic_warning, tint = Color.White)
            Text(stringResource(R.string.x_is, stringResource(R.string.assistant_failed), stringResource(refused.text)), style = MaterialTheme.typography.bodyMedium)
        }
        val shown by Graph.settings.ringButtons.flow.collectAsStateWithLifecycle()
        fun has(b: RingButton) = b.name in shown
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            // Without the slider's own way to refuse, this one cannot be hidden.
            if (slide) RoundGlass(R.drawable.ic_call_end, stringResource(R.string.decline), Modifier.weight(1f), CallColors.hangUp, 0.82f, onClick = ::decline)
            if (has(RingButton.SILENCE)) RoundGlass(R.drawable.ic_volume_off, stringResource(R.string.silence), Modifier.weight(1f)) { view.felt(true); CallManager.silence() }
            if (!call.hidden && has(RingButton.MESSAGE)) RoundGlass(R.drawable.ic_message, stringResource(R.string.message), Modifier.weight(1f)) { replies = true }
            if (!call.hidden && has(RingButton.REMIND)) RoundGlass(R.drawable.ic_schedule, stringResource(R.string.remind_me), Modifier.weight(1f)) { remind = true }
            if (assistant && has(RingButton.ASSISTANT)) RoundGlass(R.drawable.ic_assistant, stringResource(if (preparing) R.string.assistant_preparing else R.string.assistant), Modifier.weight(1f), veil = if (preparing) 0.4f else 0.13f) { view.felt(true); Graph.assistant.take(call.id) }
            if (Graph.text.offered(call) && other == null && has(RingButton.TEXT)) TextAnswer(call, Modifier.weight(1f))
        }
        val left by Graph.settings.answerLeft.flow.collectAsStateWithLifecycle()
        val way = LocalLayoutDirection.current
        // For the other hand, everything about answering is seen in a mirror.
        CompositionLocalProvider(LocalLayoutDirection provides if (!left) way else if (way == LayoutDirection.Ltr) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            if (slide) SlideToAnswer(::answer, ::decline) else if (style == AnswerStyle.WIDE) WideButtons(::answer, ::decline) else AnswerButtons(::answer, ::decline)
        }
    }
    if (replies) ReplySheet({ replies = false }, onOpen = { replies = false; CallManager.decline(call.id); ctx.unlocked { ctx.sendMessage(call.number) } }) { text ->
        replies = false
        // The network sends the text itself, or the message app opens with it to be read again.
        if (call.canReplyByText && Graph.settings.replyAtOnce.value) CallManager.decline(call.id, text)
        else { CallManager.decline(call.id); ctx.unlocked { ctx.sendMessage(call.number, text) } }
    }
    if (remind) RemindSheet({ remind = false }) { m ->
        remind = false
        Reminders.schedule(ctx, call.number, call.name, m)
        val tell = if (Graph.settings.remindTell.value && call.canReplyByText) ctx.getString(R.string.remind_tell_message, Labels.delay(ctx, m)) else null
        CallManager.decline(call.id, tell)
        ctx.toast(ctx.getString(R.string.remind_done, Labels.time(ctx, System.currentTimeMillis() + m * 60_000L)))
    }
}

/**
 * True while something covers the top of the phone: a pocket, a bag, a book. The screen then
 * ignores touches, so that cloth can neither answer nor decline.
 */
@Composable
fun rememberCovered(): Boolean {
    val ctx = LocalContext.current
    val on by Graph.settings.pocketMode.flow.collectAsStateWithLifecycle()
    var covered by remember { mutableStateOf(false) }
    DisposableEffect(ctx, on) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val sensor = if (on) sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY) else null
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { covered = e.values[0] < minOf(e.sensor.maximumRange, 5f) }
            override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
        }
        if (sensor != null) sm?.registerListener(l, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { sm?.unregisterListener(l); covered = false }
    }
    return covered
}

/** Black screen over a ringing call in a pocket. A two-second press opens it, in case the sensor is wrong. */
@Composable
fun PocketLock(onOpen: () -> Unit) {
    val open by rememberUpdatedState(onOpen)
    Column(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown().consume()
                val released = withTimeoutOrNull(2_000) {
                    while (true) { val e = awaitPointerEvent(); e.changes.forEach { it.consume() }; if (e.changes.none { it.pressed }) break }
                    true
                }
                if (released == null) open()
            }
        }.padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        AppIcon(R.drawable.ic_touch_app, tint = Color.White, modifier = Modifier.size(44.dp))
        Text(stringResource(R.string.pocket_title), color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(stringResource(R.string.pocket_text), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}

/** The whole width has to be crossed. Letting go early changes nothing. */
@Composable
private fun SlideToAnswer(onAnswer: () -> Unit, onDecline: () -> Unit) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val answer = stringResource(R.string.answer)
    val decline = stringResource(R.string.decline)
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.2f))) { BoxWithConstraints(
        Modifier.widthIn(max = 400.dp).fillMaxWidth().height(TRACK).semantics(mergeDescendants = true) {
            contentDescription = answer
            customActions = listOf(CustomAccessibilityAction(answer) { onAnswer(); true }, CustomAccessibilityAction(decline) { onDecline(); true })
        },
    ) {
        val travel = with(LocalDensity.current) { (maxWidth - TRACK).toPx() }
        // Read while drawing or placing only: the slider is not rebuilt at each move of the finger.
        val x = remember { Glide() }
        val done by rememberUpdatedState(onAnswer)
        // Read by hand, not with `draggable`: on a busy phone a quick swipe can come down to its two
        // ends, and what lies between them must not be needed. Answering waits for no animation.
        val slide = Modifier.pointerInput(travel, rtl) {
            val way = if (rtl) -1 else 1
            val back = spring<Float>(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                val from = x.value
                val speed = VelocityTracker().apply { addPosition(down.uptimeMillis, down.position) }
                var moved = 0f
                var armed = false
                var lifted = false
                while (true) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    // A gesture taken away by the system comes back already consumed.
                    if (!c.pressed && c.isConsumed) break
                    speed.addPosition(c.uptimeMillis, c.position)
                    moved = (c.position.x - down.position.x) * way
                    x.set((from + moved).coerceIn(0f, travel))
                    val now = x.value / travel > TRIGGER
                    if (now != armed) { armed = now; view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                    c.consume()
                    if (!c.pressed) { lifted = true; break }
                }
                val far = x.value / travel
                when {
                    lifted && (far > TRIGGER || far > 0.4f && speed.calculateVelocity().x * way > 1800f) -> {
                        done()
                        // Still here after a while: the call was not taken, the slider is ready again.
                        scope.launch { x.to(travel, tween(110)); delay(4_000); x.to(0f, back) }
                    }
                    // A tap shows the way instead of answering.
                    lifted && moved.absoluteValue < viewConfiguration.touchSlop -> scope.launch { if (x.to(travel * 0.16f, tween(140))) x.to(0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)) }
                    else -> scope.launch { x.to(0f, back) }
                }
            }
        }
        val shine = rememberInfiniteTransition(label = "shine")
        val sweep = shine.animateFloat(-0.5f, 1.5f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "sweep")
        // Thirty steps a second are plenty for a glow, on a screen that may refresh 120 times.
        val gleam = remember(sweep) { Gleam(derivedStateOf { floor(sweep.value * 40f) / 40f }) }
        Box(Modifier.matchParentSize().callGlass(TRACK / 2))
        // The path behind the thumb turns green: what happens at the end is visible from the start.
        Box(
            Modifier.matchParentSize().padding(5.dp).drawBehind {
                val w = size.height + x.value
                drawRoundRect(
                    CallColors.answer, Offset(if (rtl) size.width - w else 0f, 0f), Size(w, size.height), CornerRadius(size.height / 2), alpha = (x.value / travel * 1.5f).coerceIn(0f, 1f),
                )
            },
        )
        Text(
            stringResource(R.string.slide_to_answer), style = MaterialTheme.typography.titleMedium.merge(TextStyle(brush = gleam)),
            textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(start = TRACK - 4.dp, end = 22.dp).graphicsLayer { alpha = (1f - x.value / travel * 2.2f).coerceIn(0f, 1f) },
        )
        Box(
            Modifier.align(Alignment.CenterStart).offset { IntOffset(x.value.roundToInt(), 0) }.padding(5.dp).size(TRACK - 10.dp).clip(CircleShape).background(Color.White),
            contentAlignment = Alignment.Center,
        ) { AppIcon(R.drawable.ic_call, tint = CallColors.answer, modifier = Modifier.size(34.dp)) }
        // Near the edge the system would take the finger for its "back" gesture.
        Box(Modifier.matchParentSize().systemGestureExclusion().then(slide))
    } }
}

/** Light running along the words. Read while drawing: nothing is laid out again. */
private class Gleam(private val at: State<Float>) : ShaderBrush() {
    override fun createShader(size: Size): androidx.compose.ui.graphics.Shader {
        val x = at.value * size.width
        val dim = Color.White.copy(alpha = 0.76f)
        return LinearGradientShader(Offset(x - size.width * 0.3f, 0f), Offset(x + size.width * 0.3f, 0f), listOf(dim, Color.White, dim))
    }
}

private val TRACK = 78.dp
private const val TRIGGER = 0.7f

@Composable
private fun AnswerButtons(onAnswer: () -> Unit, onDecline: () -> Unit) {
    Row(Modifier.widthIn(max = 360.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        BigButton(R.drawable.ic_call_end, stringResource(R.string.decline), CallColors.hangUp, onDecline)
        BigButton(R.drawable.ic_call, stringResource(R.string.answer), CallColors.answer, onAnswer)
    }
}

/** Half of the width each: nothing to aim at. */
@Composable
private fun WideButtons(onAnswer: () -> Unit, onDecline: () -> Unit) = Row(Modifier.widthIn(max = 440.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    @Composable
    fun wide(icon: Int, label: Int, color: Color, onClick: () -> Unit) = Surface(onClick = onClick, shape = CircleShape, color = color, contentColor = Color.White, modifier = Modifier.weight(1f).heightIn(min = 72.dp)) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            AppIcon(icon, tint = Color.White)
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    wide(R.drawable.ic_call_end, R.string.decline, CallColors.hangUp, onDecline)
    wide(R.drawable.ic_call, R.string.answer, CallColors.answer, onAnswer)
}

@Composable
private fun BigButton(icon: Int, label: String, color: Color, onClick: () -> Unit) = Column(
    Modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
) {
    Surface(onClick = onClick, shape = CircleShape, color = color, contentColor = Color.White, modifier = Modifier.size(80.dp)) {
        Box(contentAlignment = Alignment.Center) { AppIcon(icon, label, Modifier.size(36.dp)) }
    }
    Text(label, color = Color.White, style = MaterialTheme.typography.titleSmall)
}

/** Ready-made answers, or a sentence typed on the spot. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplySheet(onDismiss: () -> Unit, onOpen: (() -> Unit)? = null, onSend: (String) -> Unit) {
    val own by Graph.settings.quickReplies.flow.collectAsStateWithLifecycle()
    val list = own.ifEmpty { defaultReplies() }
    var text by remember { mutableStateOf("") }
    ModalBottomSheet(modifier = Modifier.taps(), onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(bottom = 12.dp)) {
            Text(
                stringResource(R.string.reply_by_text), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
            )
            list.forEach { r ->
                Text(
                    r, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().clickableRow { onSend(r) }.heightIn(min = 52.dp).padding(horizontal = 24.dp, vertical = 14.dp),
                )
            }
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    text, { text = it }, placeholder = { Text(stringResource(R.string.write_message)) }, modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.extraLarge,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (text.isNotBlank()) onSend(text.trim()) }), maxLines = 3,
                )
                IconAction(R.drawable.ic_send, R.string.send, enabled = text.isNotBlank()) { onSend(text.trim()) }
            }
            if (onOpen != null) Box(Modifier.padding(horizontal = 8.dp)) { NavRow(stringResource(R.string.open_messages), null, R.drawable.ic_message, chevron = false, onClick = onOpen) }
        }
    }
}
