// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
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
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.data.Contact
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Avatar
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.FeatureCard
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.SliderRow
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.open
import io.github.joynix28.dialer.widget.Widgets
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

// --- The same person twice

/** People kept in two places that Android has not joined by itself. The lists already show them once. */
@Composable
fun TwinsPage(nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val all by Graph.contacts.all.collectAsStateWithLifecycle()
    var version by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val groups by produceState<List<List<Contact>>?>(null, all, version) { value = Graph.contacts.twins() }
    fun join(l: List<List<Contact>>) {
        if (busy) return
        busy = true
        scope.launch {
            val done = l.count { g -> Graph.contacts.link(g.flatMap { it.ids }) }
            // Android puts them together in its own time.
            delay(700)
            busy = false; version++
            messages.show(if (done == l.size) ctx.resources.getQuantityString(R.plurals.joined_n, done, done) else ctx.getString(R.string.save_failed))
        }
    }
    Page(stringResource(R.string.twins), onBack = nav::back) { p ->
        val g = groups
        LazyColumn(contentPadding = p, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (g == null) { item { CircularProgressIndicator(Modifier.padding(40.dp)) }; return@LazyColumn }
            if (g.isEmpty()) { item { EmptyState(R.drawable.ic_check, stringResource(R.string.twins_none), stringResource(R.string.twins_none_text)) }; return@LazyColumn }
            item {
                Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.twins_text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp))
                    Button(enabled = !busy, onClick = { join(g) }, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                        if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp) else Text(pluralStringResource(R.plurals.join_all, g.size, g.size), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            items(g, key = { it.first().id }) { l ->
                Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().animateItem()) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        l.forEach { c ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Avatar(c.name, c.photoUri, 44.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(c.name, style = MaterialTheme.typography.titleMedium)
                                    val from = c.origins.sorted().map { originName(it) }.joinToString(", ")
                                    Text(listOfNotNull(c.phones.joinToString(", ") { Labels.number(it.number) }.ifBlank { null }, from.ifBlank { null }).joinToString("\n"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        FilledTonalButton(enabled = !busy, onClick = { join(listOf(l)) }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.join)) }
                    }
                }
            }
        }
    }
}

// --- Shizuku, in words anybody can follow

@Composable
fun ShizukuPage(nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val resumed = rememberResumeCount()
    var state by remember { mutableStateOf<ShizukuWatch.State?>(null) }
    // It changes in another app: this page has to notice by itself.
    LaunchedEffect(resumed) { while (true) { val now = ShizukuWatch.state(ctx, 800); if (now != state) { state = now; ShizukuWatch.check(ctx); Widgets.refresh(ctx) }; delay(1_500) } }
    val s = state
    val ready = s == ShizukuWatch.State.READY
    Page(stringResource(R.string.shizuku), onBack = nav::back) { p ->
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
                        Text(stringResource(when (s) { null -> R.string.shizuku_looking; ShizukuWatch.State.READY -> R.string.shizuku_works; else -> s.text }), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(if (ready) R.string.shizuku_nothing else R.string.shizuku_what), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (s != null && !ready) {
                val steps = when (s) {
                    ShizukuWatch.State.NOT_INSTALLED -> listOf(R.string.shizuku_step_install, R.string.shizuku_step_start, R.string.shizuku_step_back)
                    ShizukuWatch.State.STOPPED -> listOf(R.string.shizuku_step_open, R.string.shizuku_step_start, R.string.shizuku_step_back)
                    else -> listOf(R.string.shizuku_step_allow)
                }
                Group(stringResource(R.string.what_to_do)) { Steps(steps.map { stringResource(it) }) }
                Button(
                    onClick = {
                        when (s) {
                            ShizukuWatch.State.NOT_ALLOWED -> scope.launch { runCatching { Graph.recorder.shizuku.testAndRepair() }; state = ShizukuWatch.state(ctx) }
                            else -> ctx.open(ShizukuWatch.openIntent(ctx) ?: ShizukuWatch.installIntent())
                        }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) { Text(stringResource(when (s) { ShizukuWatch.State.NOT_INSTALLED -> R.string.w_install; ShizukuWatch.State.NOT_ALLOWED -> R.string.allow; else -> R.string.shizuku_open }), style = MaterialTheme.typography.titleMedium) }
            }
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
private fun simple(on: Boolean) = with(Graph.settings) {
    val touched = setOf("text_scale", "strong_contrast", "keypad_size", "key_weight", "bar_size", "bar_labels", "answer_style", "density", "calm", "glass_level", "backdrop", "favourite_size")
    if (on) {
        simpleBefore.value = JSONObject(export().filterKeys { it in touched } as Map<*, *>).toString()
        textScale.value = 1.25f; strongContrast.value = true; keypadSize.value = KeypadSize.LARGE; keyWeight.value = KeyWeight.BOLD; barSize.value = BarSize.LARGE; barLabels.value = BarLabels.ALWAYS
        answerStyle.value = AnswerStyle.BUTTONS; density.value = Density.AIRY; calm.value = true; glass.value = GlassLevel.OFF; backdrop.value = Backdrop.PLAIN
    } else {
        val o = runCatching { JSONObject(simpleBefore.value) }.getOrDefault(JSONObject())
        import(o.keys().asSequence().associateWith { o.getString(it) })
        simpleBefore.value = ""
    }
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
