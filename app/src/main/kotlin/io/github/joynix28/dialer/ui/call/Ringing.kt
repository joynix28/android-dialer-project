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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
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
import io.github.joynix28.dialer.core.AnswerStyle
import io.github.joynix28.dialer.system.Reminders
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.UiCall
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.screens.defaultReplies
import io.github.joynix28.dialer.ui.sendMessage
import io.github.joynix28.dialer.ui.theme.CallColors
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/** One clear pulse for yes, a different one for no. */
fun View.felt(yes: Boolean) {
    performHapticFeedback(
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) HapticFeedbackConstants.LONG_PRESS
        else if (yes) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.REJECT,
    )
}

/** Everything the thumb needs while the phone rings, at the bottom of the screen. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RingingControls(call: UiCall, other: UiCall?, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val style by Graph.settings.answerStyle.flow.collectAsStateWithLifecycle()
    // A slider is unusable with a screen reader: plain buttons then, whatever the setting.
    val explore = remember { ctx.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true }
    var replies by remember { mutableStateOf(false) }
    var remind by remember { mutableStateOf(false) }
    val view = LocalView.current
    fun answer() { view.felt(true); CallManager.answer(call.id) }
    fun decline() { view.felt(false); CallManager.decline(call.id) }

    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(22.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (other != null) GlassChip(R.drawable.ic_swap_calls, stringResource(R.string.end_and_answer)) {
                CallManager.hangUp(other.id)
                CallManager.answer(call.id)
            }
            if (!call.hidden) GlassChip(R.drawable.ic_message, stringResource(R.string.reply_by_text)) { replies = true }
            if (!call.hidden) Box {
                GlassChip(R.drawable.ic_schedule, stringResource(R.string.remind_me)) { remind = true }
                DropdownMenu(remind, { remind = false }) {
                    listOf(10 to R.string.in_10_min, 60 to R.string.in_1_h, 180 to R.string.in_3_h).forEach { (m, label) ->
                        DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = {
                            remind = false
                            Reminders.schedule(ctx, call.number, call.name, m)
                            CallManager.decline(call.id)
                        })
                    }
                }
            }
        }
        if (style == AnswerStyle.SLIDE && !explore) AnswerSlider(::answer, ::decline) else AnswerButtons(::answer, ::decline)
    }
    if (replies) ReplySheet({ replies = false }) { text ->
        replies = false
        if (call.canReplyByText) CallManager.decline(call.id, text)
        else { CallManager.decline(call.id); ctx.sendMessage(call.number, text) }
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

@Composable
fun GlassChip(icon: Int, text: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Row(
    modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).clickableRow(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 18.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    AppIcon(icon, tint = Color.White, modifier = Modifier.size(20.dp))
    Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Drag towards the end to answer, towards the start to decline. Letting go early changes nothing. */
@Composable
private fun AnswerSlider(onAnswer: () -> Unit, onDecline: () -> Unit) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val answer = stringResource(R.string.answer)
    val decline = stringResource(R.string.decline)
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.1f))) { BoxWithConstraints(
        Modifier.widthIn(max = 420.dp).fillMaxWidth().height(88.dp).clip(CircleShape).semantics {
            contentDescription = "$answer / $decline"
            customActions = listOf(CustomAccessibilityAction(answer) { onAnswer(); true }, CustomAccessibilityAction(decline) { onDecline(); true })
        },
    ) {
        val travel = with(LocalDensity.current) { (maxWidth - 88.dp).toPx() / 2 }
        val x = remember { Animatable(0f) }
        var armed by remember { mutableStateOf(0) }
        /** -1 decline … +1 answer, whatever the reading direction. */
        val part = (if (rtl) -x.value else x.value) / travel
        val tint = when {
            part > 0 -> lerp(Color.White.copy(alpha = 0.16f), CallColors.answer, part.coerceAtMost(1f))
            else -> lerp(Color.White.copy(alpha = 0.16f), CallColors.hangUp, (-part).coerceAtMost(1f))
        }
        val pulse = rememberInfiniteTransition(label = "pulse")
        val beat by pulse.animateFloat(1f, 1.07f, infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "beat")
        val drag = rememberDraggableState { d ->
            scope.launch {
                x.snapTo((x.value + d).coerceIn(-travel, travel))
                val p = x.value / travel
                val now = if (p > TRIGGER) 1 else if (p < -TRIGGER) -1 else 0
                if (now != armed) { armed = now; view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
            }
        }
        Box(Modifier.matchParentSize().background(tint))
        Row(
            Modifier.matchParentSize().padding(horizontal = 20.dp).graphicsLayer { alpha = (1f - part.absoluteValue * 1.6f).coerceIn(0f, 1f) },
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AppIcon(R.drawable.ic_call_end, tint = Color.White, modifier = Modifier.size(20.dp))
                Text(decline, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(answer, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                AppIcon(R.drawable.ic_call, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        Box(
            Modifier.align(Alignment.Center).offset { IntOffset(if (rtl) -x.value.roundToInt() else x.value.roundToInt(), 0) }
                .scale(if (x.value == 0f) beat else 1f).size(72.dp).clip(CircleShape).background(Color.White)
                .draggable(drag, Orientation.Horizontal, onDragStopped = {
                    val p = x.value / travel * if (rtl) -1 else 1
                    when {
                        p > TRIGGER -> onAnswer()
                        p < -TRIGGER -> onDecline()
                        else -> x.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
                    }
                    armed = 0
                }),
            contentAlignment = Alignment.Center,
        ) {
            val turn = if (part < 0) (-part * 135f).coerceAtMost(135f) else 0f
            AppIcon(
                R.drawable.ic_call, tint = lerp(CallColors.answer, CallColors.hangUp, (-part).coerceIn(0f, 1f)),
                modifier = Modifier.size(34.dp).graphicsLayer { rotationZ = turn },
            )
        }
    } }
}

private const val TRIGGER = 0.62f

@Composable
private fun AnswerButtons(onAnswer: () -> Unit, onDecline: () -> Unit) {
    Row(Modifier.widthIn(max = 360.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        BigButton(R.drawable.ic_call_end, stringResource(R.string.decline), CallColors.hangUp, onDecline)
        BigButton(R.drawable.ic_call, stringResource(R.string.answer), CallColors.answer, onAnswer)
    }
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
fun ReplySheet(onDismiss: () -> Unit, onSend: (String) -> Unit) {
    val own by Graph.settings.quickReplies.flow.collectAsStateWithLifecycle()
    val list = own.ifEmpty { defaultReplies() }
    var text by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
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
        }
    }
}
