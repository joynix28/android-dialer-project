// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.AnswerStyle
import io.github.joynix28.dialer.core.Backdrop
import io.github.joynix28.dialer.core.BarLabels
import io.github.joynix28.dialer.core.BarSize
import io.github.joynix28.dialer.core.Density
import io.github.joynix28.dialer.core.GlassLevel
import io.github.joynix28.dialer.core.KeyWeight
import io.github.joynix28.dialer.core.KeypadSize
import io.github.joynix28.dialer.system.OwnLink
import io.github.joynix28.dialer.system.RootLink
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.FeatureCard
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.Perks
import io.github.joynix28.dialer.ui.components.SliderRow
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.WhileSeen
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.open
import io.github.joynix28.dialer.widget.Widgets
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// --- The same person twice

// --- Shizuku, in words anybody can follow

@Composable
fun ShizukuPage(nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val resumed = rememberResumeCount()
    var state by remember { mutableStateOf<ShizukuWatch.State?>(null) }
    // It changes in another app: this page has to notice by itself.
    WhileSeen(resumed) { while (true) { val seen = ShizukuWatch.state(ctx, 800)
        // "It works" is only said once our own part has answered.
        if (seen == ShizukuWatch.State.READY || seen == ShizukuWatch.State.NO_LINK) Graph.recorder.shizuku.recompute()
        val link = Graph.recorder.shizuku
        val now = if (Graph.recorder.privilegedSupported && seen == ShizukuWatch.State.READY && link.service.value == null && RootLink.service.value == null && OwnLink.service.value == null) null else seen
        if (now != state) { state = now; if (now != null) ShizukuWatch.check(ctx); Widgets.refresh(ctx) }; delay(if (now == null) 400 else 1_500) } }
    val s = state
    val ready = s == ShizukuWatch.State.READY
    val ours by OwnLink.service.collectAsStateWithLifecycle()
    Page(stringResource(R.string.link_title), onBack = nav::back) { p ->
        GroupColumn(p) {
            val c = MaterialTheme.colorScheme
            val color = if (s == null) c.surfaceContainer else if (ready) Color(0xFF15803D) else Color(0xFFC62828)
            val ink = if (s == null) c.onSurface else Color.White
            Surface(shape = MaterialTheme.shapes.extraLarge, color = color, contentColor = ink) {
                Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(54.dp).clip(CircleShape).background(ink.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        if (s == null) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp) else AppIcon(if (ready) R.drawable.ic_check else R.drawable.ic_bolt, tint = ink, modifier = Modifier.size(28.dp))
                    }
                    Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                        Text(stringResource(when (s) { null -> R.string.shizuku_looking; ShizukuWatch.State.READY -> if (ours != null) R.string.own_works else R.string.shizuku_works; else -> s.text }), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(if (ready) R.string.shizuku_nothing else R.string.shizuku_what), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (s != null && !ready) {
                val steps = when (s) {
                    ShizukuWatch.State.NOT_INSTALLED -> listOf(R.string.shizuku_step_install, R.string.shizuku_step_start, R.string.shizuku_step_back)
                    ShizukuWatch.State.STOPPED -> listOf(R.string.shizuku_step_open, R.string.shizuku_step_start, R.string.shizuku_step_back)
                    ShizukuWatch.State.OWN_OFF -> listOf(R.string.own_state_off)
                    ShizukuWatch.State.NO_LINK -> listOf(R.string.nolink_step_test, R.string.nolink_step_restart, R.string.nolink_step_send)
                    else -> listOf(R.string.shizuku_step_allow)
                }
                Group(stringResource(R.string.what_to_do)) { Steps(steps.map { stringResource(it) }) }
                Button(
                    onClick = {
                        when (s) {
                            ShizukuWatch.State.NOT_ALLOWED -> scope.launch { runCatching { Graph.recorder.shizuku.testAndRepair() }; state = ShizukuWatch.state(ctx) }
                            ShizukuWatch.State.NO_LINK -> nav.open(Dest.CONSOLE)
                            ShizukuWatch.State.OWN_OFF -> nav.open(Dest.SET_ADB)
                            else -> ctx.open(ShizukuWatch.openIntent(ctx) ?: ShizukuWatch.installIntent())
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) { Text(stringResource(when (s) { ShizukuWatch.State.NOT_INSTALLED -> R.string.w_install; ShizukuWatch.State.NOT_ALLOWED -> R.string.allow; ShizukuWatch.State.NO_LINK -> R.string.con_title; ShizukuWatch.State.OWN_OFF -> R.string.open; else -> R.string.shizuku_open }), style = MaterialTheme.typography.titleMedium) }
            }
            LinkChoice { nav.open(Dest.SET_ADB) }
            if (Graph.recorder.privilegedSupported) {
                KeepGroup(s)
                // Only about Shizuku: of no use to those who do without.
                if (ours == null && s != ShizukuWatch.State.OWN_OFF) StopsGroup()
                Group { NavRow(stringResource(R.string.con_title), stringResource(R.string.con_short), R.drawable.ic_history) { nav.open(Dest.CONSOLE) } }
            }
            if (RootLink.possible) {
                val root by Graph.settings.useRoot.flow.collectAsStateWithLifecycle()
                val link by RootLink.service.collectAsStateWithLifecycle()
                var asking by remember { mutableStateOf(false) }
                val refused = root && link == null && !asking
                Group(stringResource(R.string.root_group)) {
                    SwitchRow(stringResource(R.string.root_use), root, stringResource(if (asking) R.string.root_asking else if (link != null) R.string.root_works else if (refused) R.string.root_refused else R.string.root_text), R.drawable.ic_lock) { on ->
                        Graph.settings.useRoot.value = on
                        if (!on) { RootLink.close(); Graph.recorder.shizuku.recompute() }
                        else scope.launch { asking = true; RootLink.open(ctx, again = true); asking = false; Graph.recorder.shizuku.recompute(); state = ShizukuWatch.state(ctx) }
                    }
                }
            }
            if (s != null) Group(stringResource(if (ready) R.string.perks_on else R.string.perks_off)) { Perks(ready, quiet = true) }
            Group {
                SwitchRow(stringResource(R.string.shizuku_reminder), Graph.settings.shizukuReminder, stringResource(R.string.shizuku_reminder_help), R.drawable.ic_notifications)
                NavRow(stringResource(R.string.shizuku_widget), stringResource(R.string.w_shizuku_text), R.drawable.ic_widgets) { nav.open(Dest.WIDGETS) }
            }
        }
    }
}

/** Numbered, one line each: what to do next, for people who follow instructions once a year. */
@Composable
fun Steps(steps: List<String>) = Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    val c = MaterialTheme.colorScheme
    steps.forEachIndexed { i, t ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(30.dp).clip(CircleShape).background(c.primaryContainer), contentAlignment = Alignment.Center) { Text("${i + 1}", style = MaterialTheme.typography.titleSmall, color = c.onPrimaryContainer) }
            Text(t, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        }
    }
}

// --- Easier to see, to touch and to hear

/** Larger and plainer in one switch. What it replaces is kept, and comes back when it is switched off. */
internal fun simple(on: Boolean) = with(Graph.settings) {
    val touched = setOf("text_scale", "strong_contrast", "keypad_size", "key_weight", "bar_size", "bar_labels", "answer_style", "density", "calm", "glass_level", "backdrop", "favourite_size")
    if (on) {
        keep(simpleBefore, touched)
        textScale.value = 1.25f; strongContrast.value = true; keypadSize.value = KeypadSize.LARGE; keyWeight.value = KeyWeight.BOLD; barSize.value = BarSize.LARGE; barLabels.value = BarLabels.ALWAYS
        answerStyle.value = AnswerStyle.BUTTONS; density.value = Density.AIRY; calm.value = true; glass.value = GlassLevel.OFF; backdrop.value = Backdrop.PLAIN
    } else back(simpleBefore)
}

@Composable
fun EasePage(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val before by s.simpleBefore.flow.collectAsStateWithLifecycle()
    val zoom by s.textScale.flow.collectAsStateWithLifecycle()
    var sliding by remember(zoom) { mutableFloatStateOf(zoom) }
    val answer by s.answerStyle.flow.collectAsStateWithLifecycle()
    val keys by s.keypadSize.flow.collectAsStateWithLifecycle()
    Page(stringResource(R.string.ease), onBack = nav::back) { p ->
        GroupColumn(p) {
            FeatureCard(R.drawable.ic_accessibility, Hue.contacts, stringResource(R.string.ease_simple), stringResource(R.string.ease_simple_text), before.isNotEmpty(), { simple(it) })
            Group(stringResource(R.string.ease_see)) {
                SliderRow(stringResource(R.string.text_size), sliding, 0.85f..1.6f, 14, "${(sliding * 100).roundToInt()} %", onDone = { s.textScale.value = sliding }) { sliding = it }
                SwitchRow(stringResource(R.string.strong_contrast), s.strongContrast, stringResource(R.string.strong_contrast_text), R.drawable.ic_visibility)
                SwitchRow(stringResource(R.string.st_calm), s.calm, stringResource(R.string.ease_calm_text), R.drawable.ic_busy)
            }
            Group(stringResource(R.string.ease_touch)) {
                SwitchRow(stringResource(R.string.ease_keys), keys == KeypadSize.LARGE, null, R.drawable.ic_dialpad) { s.keypadSize.value = if (it) KeypadSize.LARGE else KeypadSize.NORMAL }
                SwitchRow(stringResource(R.string.ease_buttons), answer == AnswerStyle.BUTTONS, stringResource(R.string.ease_buttons_text), R.drawable.ic_call) { s.answerStyle.value = if (it) AnswerStyle.BUTTONS else AnswerStyle.SLIDE }
                SwitchRow(stringResource(R.string.confirm_calls), s.confirmCall, null, R.drawable.ic_check)
            }
            Group(stringResource(R.string.ease_hear)) {
                SwitchRow(stringResource(R.string.speak_caller), s.speakCaller, stringResource(R.string.speak_caller_help), R.drawable.ic_volume_up)
                SwitchRow(stringResource(R.string.flash_ring), s.flashOnRing, null, R.drawable.ic_flash_on)
            }
            NavRowCard { NavRow(stringResource(R.string.ease_system), stringResource(R.string.ease_system_text), R.drawable.ic_settings) { ctx.open(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
        }
    }
}

@Composable
private fun NavRowCard(content: @Composable () -> Unit) = Group { content() }
