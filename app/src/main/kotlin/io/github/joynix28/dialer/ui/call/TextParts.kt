// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.call

import android.Manifest
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.assistant.TextUi
import io.github.joynix28.dialer.assistant.Tongues
import io.github.joynix28.dialer.core.Writer
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.CallsUi
import io.github.joynix28.dialer.telecom.UiCall
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.springy
import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.screens.TextChoices
import io.github.joynix28.dialer.ui.theme.CallColors
import kotlinx.coroutines.delay

/** Typing instead of talking, from the call screen. Only there once switched on in the settings. */
@Composable
fun TextChip(call: UiCall) {
    val on by Graph.settings.textCall.flow.collectAsStateWithLifecycle()
    if (!on || !Graph.text.offered(call) || call.phase != CallPhase.ACTIVE && call.phase != CallPhase.DIALING) return
    val start = rememberTextStart { Graph.text.start(call.id) }
    GlassChip(R.drawable.ic_keyboard, stringResource(R.string.text_call), onClick = start)
}

/** The same while it rings: the call is answered without a word from the user. */
@Composable
fun TextAnswer(call: UiCall, modifier: Modifier) {
    val view = LocalView.current
    val start = rememberTextStart { Graph.text.answer(call.id) }
    RoundGlass(R.drawable.ic_keyboard, stringResource(R.string.text_answer), modifier) { view.felt(true); start() }
}

/** The phone only writes speech down for apps that may use the microphone, even when it is given the sound of a call. */
@Composable
private fun rememberTextStart(go: () -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val ask = rememberPermissionRequest { go() }
    return { if (Graph.settings.textWriter.value == Writer.PHONE && !Health.granted(ctx, Manifest.permission.RECORD_AUDIO)) ask(listOf(Manifest.permission.RECORD_AUDIO)) else go() }
}

/** Why the voice could not take over: said once, on the ordinary call screen. */
@Composable
fun TextProblem() {
    val ui by Graph.text.ui.collectAsStateWithLifecycle()
    val why = ui.problem.takeIf { !ui.active } ?: return
    LaunchedEffect(why) { delay(9_000); Graph.text.dismiss() }
    RedNote(stringResource(why) + " " + stringResource(R.string.text_mic_shut))
}

/**
 * For a button at the bottom that the keyboard covers: the same one up here. Its place is always kept, so that nothing
 * moves; it is only seen while the other one is not. @param button told whether it may be pressed.
 */
@Composable
internal fun UnderKeys(button: @Composable (Boolean) -> Unit) {
    val keys = WindowInsets.ime
    val density = LocalDensity.current
    val up by remember(keys, density) { derivedStateOf { keys.getBottom(density) > with(density) { 120.dp.roundToPx() } } }
    val seen by animateFloatAsState(if (up) 1f else 0f, tween(160), label = "under keys")
    Box(Modifier.graphicsLayer { alpha = seen }.then(if (up) Modifier else Modifier.clearAndSetSemantics { })) { button(up) }
}

/**
 * The keyboard slides over [below], which stays where it is, and carries [above] with it. Nothing is taken away and put
 * back, and only this is laid out again while it moves. @param under what this layout has beneath it already.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverKeys(under: Dp, above: @Composable () -> Unit, below: @Composable () -> Unit) {
    val keys = WindowInsets.ime
    val bars = WindowInsets.systemBarsIgnoringVisibility
    Layout(listOf(above, below)) { (a, b), c ->
        val free = c.copy(minHeight = 0)
        val up = a.map { it.measure(free) }
        val down = b.map { it.measure(free) }
        val high = up.sumOf { it.height } + 12.dp.roundToPx()
        val base = down.maxOfOrNull { it.height } ?: 0
        val low = maxOf(base, keys.getBottom(this) - bars.getBottom(this) - under.roundToPx())
        layout(c.maxWidth, high + low) {
            var y = 0
            up.forEach { it.placeRelative(0, y); y += it.height }
            down.forEach { it.placeRelative(0, high + low - it.height) }
        }
    }
}

/** On or off at the touch, and plain to see. */
@Composable
private fun Loud(on: Boolean, enabled: Boolean) = Box(
    Modifier.size(48.dp).springy(0.14f).clip(CircleShape).toggleable(on, enabled = enabled, role = Role.Switch) { CallManager.setSpeaker(it) }, contentAlignment = Alignment.Center,
) {
    Box(Modifier.size(38.dp).clip(CircleShape).background(if (on) Color.White else Color.Transparent), contentAlignment = Alignment.Center) {
        AppIcon(R.drawable.ic_volume_up, stringResource(R.string.speaker), Modifier.size(24.dp), if (on) Color(0xFF14161B) else Color.White)
    }
}

/** Both sides of the conversation, the last words at the bottom. */
@Composable
fun TextTalk(ui: TextUi, loud: Boolean, modifier: Modifier = Modifier) {
    val list = rememberLazyListState()
    var more by rememberSaveable { mutableStateOf(false) }
    val keys = LocalSoftwareKeyboardController.current
    val field = LocalFocusManager.current
    val ask = ui.asking && ui.lines.any { it.mine && it.told == TextUi.Told.SAID }
    // Built from the bottom: the last words stay above the field by themselves, whatever the keyboard does. Only a new line has to be brought into sight.
    LaunchedEffect(ui.lines.size, ask) { if (list.layoutInfo.totalItemsCount > 0) list.animateScrollToItem(0) }
    Column(modifier.padding(vertical = 10.dp).callGlass(28.dp, Color.Black, 0.24f)) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AppIcon(if (ui.speaking) R.drawable.ic_volume_up else if (ui.hearing) R.drawable.ic_hearing else R.drawable.ic_mic_off, tint = Color.White, modifier = Modifier.size(22.dp))
            Text(
                stringResource(
                    when {
                        ui.state == TextUi.State.WAITING -> R.string.text_waiting
                        ui.state == TextUi.State.OPENING -> R.string.assistant_connecting
                        ui.speaking -> R.string.text_speaking
                        ui.hearing -> R.string.text_hearing
                        else -> R.string.text_quiet
                    },
                ),
                style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (ui.speaking) IconAction(R.drawable.ic_close, R.string.text_cut) { Graph.text.cut() }
            UnderKeys { up -> Loud(loud, up) }
            IconAction(R.drawable.ic_settings, R.string.text_options) { keys?.hide(); field.clearFocus(); more = true }
        }
        val note = ui.problem?.let { stringResource(it) } ?: if (ui.openMic) stringResource(R.string.text_open_mic) else null
        if (note != null) RedNote(note)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, contentPadding = PaddingValues(14.dp), reverseLayout = true, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)) {
            // Among the lines: above the keyboard there is not always room for both.
            if (ask) item(key = -1) { HeardQuestion(R.string.text_heard_alone, Graph.text::heard) }
            items(ui.lines.asReversed(), key = { it.id }) { l ->
                val lost = l.told == TextUi.Told.LOST
                Bubble(l.text, l.mine, !l.sure || l.told == TextUi.Told.WAITING, if (lost) ({ Graph.text.again(l.id) }) else null) {
                    if (lost) Text(stringResource(R.string.text_not_said), style = MaterialTheme.typography.labelMedium, color = Color.White, modifier = Modifier.padding(top = 3.dp, end = 6.dp))
                }
            }
        }
    }
    if (more) TextOptions(ui) { more = false }
}

/** @param under the room beneath it on the screen. */
@Composable
fun TextControls(ui: TextUi, calls: CallsUi, call: UiCall, under: Dp) {
    var text by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val own by Graph.settings.textPhrases.flow.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val phrases = own.ifEmpty { remember(ui.language) { phrases(Tongues.words(ctx, ui.language).first) } }
    fun send() { if (text.isNotBlank()) { Graph.text.say(text); text = "" } }
    // The keyboard is what this screen is for, except the first time: a question comes before it.
    LaunchedEffect(ui.asking, ui.state) { if (ui.state == TextUi.State.ON && !ui.asking) { delay(350); runCatching { focus.requestFocus() } } }
    OverKeys(under, {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(phrases) { p -> GlassChip(null, p) { Graph.text.say(p, ui.language.takeIf { own.isEmpty() }) } } }
            SpeakField(text, { if (it.length > text.length) Graph.text.typing(it); text = it.take(600); if ('\n' in it) { text = text.replace("\n", ""); send() } }, R.string.text_hint, focus = focus, onSend = ::send)
        }
    }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Top) {
            RoundGlass(R.drawable.ic_mic, stringResource(R.string.text_back), Modifier.weight(1f), size = 64.dp) { Graph.text.stop() }
            RoundGlass(R.drawable.ic_call_end, stringResource(R.string.hang_up), Modifier.weight(1f), CallColors.hangUp, 0.82f, 76.dp) { CallManager.hangUp(call.id) }
            val loud = calls.audio.speaker
            RoundGlass(R.drawable.ic_volume_up, stringResource(R.string.speaker), Modifier.weight(1f), veil = if (loud) 0.92f else 0.13f, size = 64.dp, on = loud) { CallManager.setSpeaker(!loud) }
        }
    }
}

/** The app's own ready-made sentences, in the language of the conversation. */
fun phrases(ctx: android.content.Context): List<String> = listOf(R.string.text_p1, R.string.text_p2, R.string.text_p3, R.string.text_p4, R.string.text_p5, R.string.text_p6).map { ctx.getString(it) }

/** What can still be changed while somebody is on the line. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextOptions(ui: TextUi, onClose: () -> Unit) = ModalBottomSheet(modifier = Modifier.taps(), onDismissRequest = onClose) {
    val ctx = LocalContext.current
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.text_call), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 8.dp))
        Group {
            TextChoices { Graph.text.write(it) }
            if (ui.known.size > 1) ChoiceRow(
                stringResource(R.string.text_language), if (Graph.text.chosen) ui.language else "",
                listOf("" to stringResource(R.string.text_language_auto, Tongues.name(ctx, ui.language))) + ui.known.map { it to Tongues.name(ctx, it) }, null, R.drawable.ic_languages,
            ) { Graph.text.language(it.ifEmpty { null }) }
        }
        Group(stringResource(R.string.text_other)) {
            NavRow(stringResource(R.string.text_other_none), null, R.drawable.ic_volume_off, chevron = false) { Graph.text.other(false); onClose() }
            NavRow(stringResource(R.string.text_other_twice), null, R.drawable.ic_volume_up, chevron = false) { Graph.text.other(true); onClose() }
        }
    }
}
