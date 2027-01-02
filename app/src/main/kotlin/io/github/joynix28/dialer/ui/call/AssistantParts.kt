// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.call

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.assistant.AssistantUi
import io.github.joynix28.dialer.assistant.Heard
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.UiCall
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.LightStatusBarIcons
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.springy
import io.github.joynix28.dialer.ui.theme.CallColors
import io.github.joynix28.dialer.ui.theme.glassSource
import io.github.joynix28.dialer.ui.theme.rememberGlassState
import io.github.joynix28.dialer.ui.theme.rememberTone
import kotlinx.coroutines.delay

/** The conversation as it is written, newest line at the bottom. */
@Composable
fun AssistantTalk(ui: AssistantUi, modifier: Modifier = Modifier) {
    val list = rememberLazyListState()
    LaunchedEffect(ui.lines.size, ui.lines.lastOrNull()?.text?.length) { if (ui.lines.isNotEmpty()) list.scrollToItem(ui.lines.lastIndex, Int.MAX_VALUE / 2) }
    Column(modifier.padding(vertical = 10.dp).callGlass(28.dp, Color.Black, 0.24f)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val pulse = rememberInfiniteTransition(label = "assistant")
            val beat = pulse.animateFloat(0.45f, 1f, infiniteRepeatable(tween(760), RepeatMode.Reverse), label = "alpha")
            AppIcon(R.drawable.ic_assistant, tint = Color.White, modifier = Modifier.size(22.dp).graphicsLayer { alpha = if (ui.phase == AssistantUi.Phase.FAILED) 1f else beat.value })
            Text(
                stringResource(
                    when (ui.phase) {
                        AssistantUi.Phase.IDLE, AssistantUi.Phase.PREPARING, AssistantUi.Phase.CONNECTING -> R.string.assistant_connecting
                        AssistantUi.Phase.SPEAKING -> R.string.assistant_speaking
                        AssistantUi.Phase.HEARING -> R.string.assistant_hearing
                        AssistantUi.Phase.THINKING -> R.string.assistant_thinking
                        AssistantUi.Phase.FAILED -> R.string.assistant_failed
                    },
                ),
                style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        val note = ui.problem?.let { stringResource(it.text) } ?: ui.urgent ?: if (ui.openMic) stringResource(R.string.assistant_open_mic) else null
        if (note != null) RedNote(note)
        if (ui.asking && ui.phase != AssistantUi.Phase.CONNECTING && ui.phase != AssistantUi.Phase.FAILED) HeardQuestion(R.string.assistant_heard_alone, Graph.assistant::heard)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(ui.lines) { _, l ->
                // Still a guess: paler, until it is written from the sound.
                Bubble(l.text, l.assistant, !l.sure)
            }
        }
    }
}

@Composable
fun RedNote(text: String, modifier: Modifier = Modifier) = Row(
    modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(CallColors.hangUp).padding(horizontal = 14.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Assertive },
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    AppIcon(R.drawable.ic_warning, tint = Color.White)
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

/** What was said on this side of the line, at the end of the row, or on the other. */
@Composable
fun Bubble(text: String, mine: Boolean, pale: Boolean, onClick: (() -> Unit)? = null, under: @Composable () -> Unit = {}) = Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
    Text(
        text, style = MaterialTheme.typography.bodyLarge, color = if (mine) Color.White else Color(0xFF14161B),
        modifier = Modifier.widthIn(max = 300.dp).alpha(if (pale) 0.62f else 1f).clip(RoundedCornerShape(20.dp, 20.dp, if (mine) 6.dp else 20.dp, if (mine) 20.dp else 6.dp))
            .background(if (mine) Color.White.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.94f)).then(if (onClick == null) Modifier else Modifier.clickableRow(onClick = onClick)).padding(horizontal = 14.dp, vertical = 9.dp),
    )
    under()
}

/** The first calls on a phone: only the person on the line can tell whether the voice arrives. */
@Composable
fun HeardQuestion(alone: Int, onAnswer: (Heard) -> Unit) = Column(
    Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.16f)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
) {
    Text(stringResource(R.string.assistant_heard), style = MaterialTheme.typography.titleSmall)
    Text(stringResource(R.string.assistant_heard_text), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f))
    Answer(alone, Heard.ASSISTANT, Modifier.fillMaxWidth(), onAnswer)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Answer(R.string.assistant_heard_both, Heard.BOTH, Modifier.weight(1f), onAnswer)
        Answer(R.string.assistant_heard_nothing, Heard.NOTHING, Modifier.weight(1f), onAnswer)
    }
}

@Composable
private fun Answer(label: Int, what: Heard, modifier: Modifier, onAnswer: (Heard) -> Unit) = Box(
    modifier.springy().clip(CircleShape).background(if (what == Heard.ASSISTANT) CallColors.answer else Color.White.copy(alpha = 0.22f)).clickableRow { onAnswer(what) }.heightIn(min = 46.dp).padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center,
) { Text(stringResource(label), style = MaterialTheme.typography.labelLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }

/** A made-up call, to see how it goes before setting anything up. Nothing is dialled, nothing is sent. */
@Composable
fun AssistantDemo(onClose: () -> Unit) {
    val name by Graph.settings.assistantName.flow.collectAsStateWithLifecycle()
    val hello = (if (name.isBlank()) stringResource(R.string.assistant_hello) else stringResource(R.string.assistant_hello_name, name)) + " " + stringResource(R.string.assistant_question)
    val script = listOf(true to hello, false to stringResource(R.string.demo_1), true to stringResource(R.string.demo_2), false to stringResource(R.string.demo_3), true to stringResource(R.string.demo_4))
    var ui by remember { mutableStateOf(AssistantUi(active = true, phase = AssistantUi.Phase.CONNECTING)) }
    LaunchedEffect(script) {
        delay(900)
        for ((assistant, text) in script) {
            val words = text.split(' ')
            val before = ui.lines
            for (i in words.indices step 2) {
                ui = ui.copy(phase = if (assistant) AssistantUi.Phase.SPEAKING else AssistantUi.Phase.HEARING, lines = before + AssistantUi.Line(assistant, words.take(i + 2).joinToString(" "), false))
                delay(190)
            }
            ui = ui.copy(phase = AssistantUi.Phase.THINKING, lines = before + AssistantUi.Line(assistant, text))
            delay(500)
        }
    }
    LightStatusBarIcons()
    val level by Graph.settings.glass.flow.collectAsStateWithLifecycle()
    val glass = rememberGlassState(level)
    val who = stringResource(R.string.demo_name)
    val tone = rememberTone(who)
    CompositionLocalProvider(LocalCallGlass provides glass, LocalContentColor provides Color.White) {
        Box(Modifier.fillMaxSize()) {
            CallBackdrop(tone, null, null, 0.dp, 0f, { 0f }, Modifier.glassSource(glass))
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(who, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 28.dp))
                Text(stringResource(R.string.assistant_demo_text), style = MaterialTheme.typography.bodyLarge)
                AssistantTalk(ui, Modifier.weight(1f).widthIn(max = 520.dp).fillMaxWidth())
                Row(Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(bottom = 26.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
                    RoundGlass(R.drawable.ic_call_end, stringResource(R.string.hang_up), Modifier.weight(1f), CallColors.hangUp, 0.82f, 64.dp, onClick = onClose)
                    RoundGlass(R.drawable.ic_call, stringResource(R.string.assistant_take), Modifier.weight(1f), CallColors.answer, 0.86f, 84.dp, onClick = onClose)
                    RoundGlass(if (ui.listening) R.drawable.ic_volume_up else R.drawable.ic_hearing, stringResource(R.string.assistant_listen), Modifier.weight(1f), veil = if (ui.listening) 0.92f else 0.13f, size = 64.dp, on = ui.listening) { ui = ui.copy(listening = !ui.listening) }
                }
            }
        }
    }
}

/** Words to be spoken on the line. */
@Composable
fun SpeakField(text: String, onText: (String) -> Unit, hint: Int, modifier: Modifier = Modifier, focus: FocusRequester = remember { FocusRequester() }, onSend: () -> Unit) = Row(
    modifier.fillMaxWidth().callGlass(26.dp).heightIn(min = 52.dp).padding(start = 18.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
        if (text.isEmpty()) Text(stringResource(hint), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
        BasicTextField(
            text, onText, textStyle = LocalTextStyle.current.merge(MaterialTheme.typography.bodyLarge).copy(color = Color.White), cursorBrush = SolidColor(Color.White), maxLines = 4,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { onSend() }), modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
    }
    IconAction(R.drawable.ic_send, R.string.send, enabled = text.isNotBlank(), onClick = onSend)
}

/** Take the call at any moment: the largest button, always in the same place. */
@Composable
fun AssistantControls(ui: AssistantUi, call: UiCall) {
    var text by remember { mutableStateOf("") }
    fun send() { if (text.isNotBlank()) { Graph.assistant.say(text.trim()); text = "" } }
    Column(Modifier.imePadding(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (ui.phase != AssistantUi.Phase.FAILED) SpeakField(text, { text = it }, R.string.assistant_say, onSend = ::send)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
            RoundGlass(R.drawable.ic_call_end, stringResource(R.string.hang_up), Modifier.weight(1f), CallColors.hangUp, 0.82f, 64.dp) { CallManager.hangUp(call.id) }
            RoundGlass(R.drawable.ic_call, stringResource(R.string.assistant_take), Modifier.weight(1f), CallColors.answer, 0.86f, 84.dp) { Graph.assistant.takeOver() }
            RoundGlass(
                if (ui.listening) R.drawable.ic_volume_up else R.drawable.ic_hearing, stringResource(if (ui.listening) R.string.assistant_listening else R.string.assistant_listen), Modifier.weight(1f),
                veil = if (ui.listening) 0.92f else 0.13f, size = 64.dp, on = ui.listening,
            ) { Graph.assistant.listen(!ui.listening) }
        }
    }
}
