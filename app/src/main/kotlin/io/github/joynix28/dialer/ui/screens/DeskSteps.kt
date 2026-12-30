// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.assistant.Tongues
import io.github.joynix28.dialer.core.AssistantVoice
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.data.Sim
import io.github.joynix28.dialer.desk.DeskKeys
import io.github.joynix28.dialer.desk.DeskOutside
import io.github.joynix28.dialer.desk.DeskPlan
import io.github.joynix28.dialer.desk.DeskSlot
import io.github.joynix28.dialer.desk.DeskWait
import io.github.joynix28.dialer.desk.DeskWho
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.FeatureCard
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.RadioRow
import io.github.joynix28.dialer.ui.components.SpanRow
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.components.TimeDialog
import io.github.joynix28.dialer.ui.components.clickableRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The way of a caller, with the names it has on the call screen. WHO and WHEN come before it. */
enum class DeskStep(val icon: Int, val title: Int) {
    WHO(R.drawable.ic_group, R.string.desk_who), WHEN(R.drawable.ic_schedule, R.string.desk_when),
    WELCOME(R.drawable.ic_desk, R.string.desk_step_welcome), WAIT(R.drawable.ic_music, R.string.desk_step_hold), RING(R.drawable.ic_notifications, R.string.desk_step_ring),
    TOLD(R.drawable.ic_megaphone, R.string.desk_step_told), MESSAGE(R.drawable.ic_voicemail, R.string.desk_step_message),
}

internal fun every(ctx: Context, sec: Int): String = if (sec == 0) ctx.getString(R.string.mode_off) else ctx.getString(R.string.desk_every, if (sec <= 90) Labels.seconds(ctx, sec) else Labels.span(ctx, sec * 1_000))
internal fun voiceName(v: AssistantVoice): Int = when (v) { AssistantVoice.KORE -> R.string.voice_1; AssistantVoice.AOEDE -> R.string.voice_2; AssistantVoice.PUCK -> R.string.voice_3; AssistantVoice.CHARON -> R.string.voice_4 }
private val speeds = listOf(70 to R.string.desk_speed_1, 85 to R.string.desk_speed_2, 100 to R.string.desk_speed_3, 118 to R.string.desk_speed_4, 140 to R.string.desk_speed_5)
internal fun speed(v: Int): Int = speeds.minBy { kotlin.math.abs(it.first - v) }.second

/** What happens there, in a line or two. */
private fun tells(ctx: Context, p: DeskPlan, s: DeskStep): String = when (s) {
    DeskStep.WHO, DeskStep.WHEN -> ""
    DeskStep.WELCOME -> about(ctx, p, DeskSlot.WELCOME)
    DeskStep.WAIT -> listOfNotNull(
        about(ctx, p, DeskSlot.MUSIC), if (p.pauseMs == 0) ctx.getString(R.string.desk_sum_now) else ctx.getString(R.string.desk_sum_pause, Labels.span(ctx, p.pauseMs)),
    ).joinToString("\n")
    DeskStep.RING -> if (p.rings) ctx.getString(R.string.desk_sum_ring, Labels.span(ctx, p.ringSec * 1_000)) else ctx.getString(R.string.desk_rings_not)
    DeskStep.TOLD -> about(ctx, p, DeskSlot.AWAY)
    DeskStep.MESSAGE -> if (!p.message) ctx.getString(R.string.desk_no_message) else listOfNotNull(
        ctx.getString(R.string.desk_sum_most, Labels.span(ctx, p.messageSec * 1_000)), if (p.keys && p.press.end != DeskKeys.NONE) ctx.getString(R.string.desk_sum_end, p.press.end) else null,
        if (p.keys && p.press.again != DeskKeys.NONE) ctx.getString(R.string.desk_sum_again, p.press.again) else null,
    ).joinToString(", ")
}

/** One way of receiving people: whose calls, and what they go through. */
@Composable
fun DeskPlanPage(id: Int, nav: Navigator) {
    val ctx = LocalContext.current
    val plans = rememberPlans()
    val x = plans.firstOrNull { it.id == id }
    if (x == null) { LaunchedEffect(Unit) { nav.back() }; return }
    /** 1 the name, 2 the name said, 3 delete. */
    var edit by rememberSaveable { mutableIntStateOf(0) }
    Page(title(ctx, x), onBack = nav::back, actions = { if (plans.size > 1) IconAction(R.drawable.ic_delete, R.string.delete) { edit = 3 } }) { p ->
        GroupColumn(p) {
            Group {
                NavRow(stringResource(R.string.desk_business), x.business.ifBlank { stringResource(R.string.desk_business_text) }, R.drawable.ic_work) { edit = 2 }
                if (plans.size > 1 || x.name.isNotBlank()) NavRow(stringResource(R.string.desk_plan_name), title(ctx, x), R.drawable.ic_edit) { edit = 1 }
                NavRow(stringResource(R.string.desk_try), null, R.drawable.ic_play_arrow) { nav.open(Dest.DESK_TRY, x.id) }
            }
            Group(stringResource(R.string.desk_who_calls)) {
                NavRow(stringResource(R.string.desk_who), whose(x) + if (x.except.isEmpty()) "" else ". " + stringResource(R.string.desk_except) + " : " + numbers(x.except, R.string.desk_except_none), R.drawable.ic_group) { nav.open(Dest.DESK_STEP, "$id:WHO") }
                NavRow(stringResource(R.string.desk_when), hours(ctx, x) ?: stringResource(R.string.desk_all_day), R.drawable.ic_schedule) { nav.open(Dest.DESK_STEP, "$id:WHEN") }
            }
            Group(stringResource(R.string.desk_path)) {
                val all = DeskStep.entries.filter { it > DeskStep.WHEN && (x.rings || it != DeskStep.WELCOME && it != DeskStep.WAIT) }
                all.forEachIndexed { i, s -> StepRow(s, tells(ctx, x, s), i == 0, i == all.lastIndex) { nav.open(Dest.DESK_STEP, "$id:$s") } }
            }
        }
    }
    if (edit == 1) TextDialog(stringResource(R.string.desk_plan_name), title(ctx, x), stringResource(R.string.name), { edit = 0 }) { t -> Graph.desk.save(x.copy(name = t.trim().take(40).takeIf { it != ctx.getString(R.string.desk_plan_n, x.id) }.orEmpty())) }
    if (edit == 2) TextDialog(stringResource(R.string.desk_business), x.business, stringResource(R.string.name), { edit = 0 }, stringResource(R.string.desk_business_help)) { Graph.desk.save(x.copy(business = it.trim().take(60))) }
    if (edit == 3) ConfirmDialog(stringResource(R.string.desk_plan_delete, title(ctx, x)), stringResource(R.string.desk_plan_delete_text), stringResource(R.string.delete), danger = true, onDismiss = { edit = 0 }) { edit = 0; nav.back(); Graph.desk.remove(x.id) }
}

/** A stop on the way, tied to the one before and the one after. */
@Composable
private fun StepRow(s: DeskStep, text: String, first: Boolean, last: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickableRow(onClick = onClick).drawBehind {
            val x = 34.dp.toPx().let { if (layoutDirection == LayoutDirection.Rtl) size.width - it else it }
            drawLine(c.outlineVariant, Offset(x, if (first) size.height / 2 else 0f), Offset(x, if (last) size.height / 2 else size.height), 2.dp.toPx())
        }.heightIn(min = 72.dp).padding(start = 14.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(c.primaryContainer), contentAlignment = Alignment.Center) { AppIcon(s.icon, tint = c.onPrimaryContainer, modifier = Modifier.size(21.dp)) }
        HSpace(14.dp)
        Column(Modifier.weight(1f)) {
            Text(stringResource(s.title), style = MaterialTheme.typography.bodyLarge)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        HSpace(8.dp)
        AppIcon(R.drawable.ic_chevron_right, tint = c.outline, modifier = Modifier.size(20.dp))
    }
}

/** All that can be chosen about one stop. @param arg "<reception>:<step>" */
@Composable
fun DeskStepPage(arg: String, nav: Navigator) {
    val x = rememberPlans().firstOrNull { it.id == arg.substringBefore(':').toIntOrNull() }
    val step = DeskStep.entries.firstOrNull { it.name == arg.substringAfter(':') }
    if (x == null || step == null) { LaunchedEffect(Unit) { nav.back() }; return }
    val player = rememberDeskPlayer()
    fun save(p: DeskPlan) { player.stop(); Graph.desk.save(p) }
    @Composable fun Slot(s: DeskSlot) = SlotRow(x, s, player) { player.stop(); nav.open(Dest.DESK_SOUND, "${x.id}:$s") }
    Page(stringResource(step.title), onBack = nav::back) { p ->
        GroupColumn(p) {
            when (step) {
                DeskStep.WHO -> Who(x, nav, ::save)
                DeskStep.WHEN -> When(x, ::save)
                DeskStep.WELCOME -> {
                    Group {
                        Slot(DeskSlot.WELCOME)
                        SwitchRow(stringResource(R.string.desk_under), x.under, stringResource(R.string.desk_under_text), R.drawable.ic_layers) { save(x.copy(under = it)) }
                    }
                    Group {
                        ChoiceRow(
                            stringResource(R.string.desk_after), x.afterSec, (listOf(0, 3, 5, 8, 10, 15, 20) + x.afterSec).distinct().sorted().map { it to if (it == 0) stringResource(R.string.desk_at_once) else stringResource(R.string.desk_after_n, Labels.seconds(LocalContext.current, it)) },
                            stringResource(R.string.desk_after_text), R.drawable.ic_call,
                        ) { save(x.copy(afterSec = it)) }
                    }
                }
                DeskStep.WAIT -> {
                    Group { Slot(DeskSlot.MUSIC) }
                    Group {
                        SpanRow(
                            stringResource(R.string.desk_pause), x.pauseMs, listOf(0, 500, 800, 1_000, 2_000, 3_000, 5_000, 10_000, 20_000, 30_000, 60_000, 120_000, 300_000, 600_000), 0..DeskPlan.MOST_WAIT * 1_000,
                            stringResource(R.string.desk_pause_text), R.drawable.ic_hourglass, { if (it == 0) stringResource(R.string.desk_at_once) else Labels.span(LocalContext.current, it) },
                        ) { save(x.copy(pauseMs = it)) }
                    }
                    Again(x, ::save) { Slot(DeskSlot.HOLD) }
                    if (x.message && x.keys) Group {
                        Key(R.string.desk_skip, x.press.skip, R.drawable.ic_skip, stringResource(R.string.desk_skip_text)) { save(x.copy(press = x.press.copy(skip = it))) }
                        if (x.press.skip != DeskKeys.NONE) Slot(DeskSlot.LEAVE)
                    }
                }
                DeskStep.RING -> Group {
                    SwitchRow(stringResource(R.string.desk_rings), x.rings, stringResource(if (x.rings) R.string.desk_rings_text else R.string.desk_rings_not), R.drawable.ic_notifications) { save(x.copy(rings = it)) }
                    if (x.rings) {
                        SpanRow(
                            stringResource(R.string.desk_ring_long), x.ringSec * 1_000, listOf(10, 15, 20, 25, 30, 45, 60, 90, 120, 180, 300, 600).map { it * 1_000 }, 5_000..DeskPlan.MOST_WAIT * 1_000, stringResource(R.string.desk_ring_long_text), R.drawable.ic_hourglass,
                        ) { save(x.copy(ringSec = it / 1_000)) }
                        ChoiceRow(
                            stringResource(R.string.desk_beat), x.burstSec to x.restSec, (listOf(0 to 0, 10 to 10, 15 to 15, 20 to 40, 30 to 60, 30 to 120) + (x.burstSec to x.restSec)).distinct().map { b ->
                                b to if (b.first == 0) stringResource(R.string.desk_beat_always) else LocalContext.current.let { ctx -> stringResource(R.string.desk_beat_n, Labels.span(ctx, b.first * 1_000), Labels.span(ctx, b.second * 1_000)) }
                            }, stringResource(R.string.desk_beat_text), R.drawable.ic_vibration,
                        ) { save(x.copy(burstSec = it.first, restSec = it.second)) }
                        ChoiceRow(
                            stringResource(R.string.desk_wait), x.wait, listOf(DeskWait.MUSIC to stringResource(R.string.desk_wait_music), DeskWait.TONE to stringResource(R.string.desk_wait_tone), DeskWait.SILENCE to stringResource(R.string.desk_wait_nothing)), null, R.drawable.ic_hearing,
                        ) { save(x.copy(wait = it)) }
                    }
                }
                DeskStep.TOLD -> Group {
                    Slot(DeskSlot.AWAY)
                    if (x.rings) Slot(DeskSlot.BUSY)
                    if (!x.always && x.outside == DeskOutside.MESSAGE) Slot(DeskSlot.CLOSED)
                }
                DeskStep.MESSAGE -> Message(x, ::save) { Slot(it) }
            }
        }
    }
}

/** "Please hold" that comes back. */
@Composable
private fun Again(x: DeskPlan, save: (DeskPlan) -> Unit, slot: @Composable () -> Unit) = Group {
    val ctx = LocalContext.current
    SpanRow(stringResource(R.string.desk_hold), x.holdSec * 1_000, listOf(0, 10, 15, 20, 30, 45, 60, 90, 120).map { it * 1_000 }, 5_000..DeskPlan.MOST_WAIT * 1_000, stringResource(R.string.desk_hold_text), R.drawable.ic_repeat, { every(ctx, it / 1_000) }) { save(x.copy(holdSec = it / 1_000)) }
    if (x.holdSec > 0) slot()
}

/** One key of the caller. @param taken by something else at the same moment. */
@Composable
private fun Key(title: Int, now: Char, icon: Int, text: String? = null, taken: String = "", onPick: (Char) -> Unit) = ChoiceRow(
    stringResource(title), now, listOf(DeskKeys.NONE to stringResource(R.string.desk_key_none)) + DeskKeys.ALL.filter { it == now || it !in taken }.map { it to stringResource(R.string.desk_key_n, it.toString()) }, text, icon,
) { onPick(it) }

@Composable
private fun Message(x: DeskPlan, save: (DeskPlan) -> Unit, slot: @Composable (DeskSlot) -> Unit) {
    val ctx = LocalContext.current
    Group {
        SwitchRow(stringResource(R.string.desk_take), x.message, stringResource(R.string.desk_take_text), R.drawable.ic_voicemail) { save(x.copy(message = it)) }
        if (x.message) {
            slot(DeskSlot.BEEP)
            SpanRow(stringResource(R.string.desk_longest), x.messageSec * 1_000, listOf(30, 60, 120, 180, 300, 600).map { it * 1_000 }, 10_000..DeskPlan.MOST_WAIT * 1_000, null, R.drawable.ic_hourglass) { save(x.copy(messageSec = it / 1_000)) }
            ChoiceRow(stringResource(R.string.desk_quiet), x.quietSec, (listOf(0, 3, 4, 5, 6, 8, 10, 15, 20, 30) + x.quietSec).distinct().sorted().map { it to if (it == 0) stringResource(R.string.mode_off) else Labels.seconds(ctx, it) }, null, R.drawable.ic_volume_off) { save(x.copy(quietSec = it)) }
        }
    }
    if (!x.message) return
    Group {
        SwitchRow(stringResource(R.string.desk_keys), x.keys, stringResource(R.string.desk_keys_text), R.drawable.ic_dialpad) { save(x.copy(keys = it)) }
        if (x.keys) {
            val k = x.press
            Key(R.string.desk_key_end, k.end, R.drawable.ic_check, null, "${k.again}${k.hear}") { save(x.copy(press = k.copy(end = it))) }
            Key(R.string.desk_key_again, k.again, R.drawable.ic_replay, null, "${k.end}${k.hear}") { save(x.copy(press = k.copy(again = it))) }
            Key(R.string.desk_key_hear, k.hear, R.drawable.ic_hearing, null, "${k.end}${k.again}") { save(x.copy(press = k.copy(hear = it))) }
            if (k.again != DeskKeys.NONE || k.hear != DeskKeys.NONE) slot(DeskSlot.AGAIN)
        }
    }
    Group { slot(DeskSlot.BYE) }
}

@Composable
private fun Who(x: DeskPlan, nav: Navigator, save: (DeskPlan) -> Unit) {
    val sims by produceState(emptyList<Sim>()) { value = withContext(Dispatchers.IO) { Graph.sims.list() } }
    Group {
        ChoiceRow(stringResource(R.string.desk_who_calls), x.who, DeskWho.entries.map { it to stringResource(who(it)) }, stringResource(R.string.desk_who_text), R.drawable.ic_group) { save(x.copy(who = it)) }
        if (x.who == DeskWho.LISTED) NavRow(stringResource(R.string.desk_only), numbers(x.only, R.string.desk_only_none), R.drawable.ic_dialpad) { nav.open(Dest.DESK_NUMBERS, "${x.id}:only") }
        NavRow(stringResource(R.string.desk_except), numbers(x.except, R.string.desk_except_none), R.drawable.ic_block) { nav.open(Dest.DESK_NUMBERS, "${x.id}:except") }
        if (x.who != DeskWho.HIDDEN && x.who != DeskWho.STRANGERS) SwitchRow(stringResource(R.string.desk_stars), x.sparesStars, stringResource(R.string.desk_stars_text), R.drawable.ic_star) { save(x.copy(sparesStars = it)) }
        if (sims.size > 1 || x.line != 0) ChoiceRow(stringResource(R.string.desk_line), x.line, listOf(0 to stringResource(R.string.desk_line_any)) + sims.sortedBy { it.position }.map { it.position to it.label }, null, R.drawable.ic_sim_card) { save(x.copy(line = it)) }
    }
}

@Composable
private fun When(x: DeskPlan, save: (DeskPlan) -> Unit) {
    val ctx = LocalContext.current
    /** 1 from, 2 until. */
    var edit by rememberSaveable { mutableIntStateOf(0) }
    Group {
        Days(x.days) { save(x.copy(days = it)) }
        SwitchRow(stringResource(R.string.desk_all_day), x.allDay, null, R.drawable.ic_schedule) { v -> save(if (v) x.copy(from = 0, until = 0) else x.copy(from = 9 * 60, until = 18 * 60)) }
        if (!x.allDay) {
            NavRow(stringResource(R.string.from), Labels.minuteOfDay(ctx, x.from), chevron = false) { edit = 1 }
            NavRow(stringResource(R.string.until), Labels.minuteOfDay(ctx, x.until), chevron = false) { edit = 2 }
        }
        if (!x.always) ChoiceRow(
            stringResource(R.string.desk_outside), x.outside, listOf(DeskOutside.RING to stringResource(R.string.desk_outside_ring), DeskOutside.MESSAGE to stringResource(R.string.desk_outside_message)), null, R.drawable.ic_bedtime,
        ) { save(x.copy(outside = it)) }
    }
    if (edit == 1) TimeDialog(stringResource(R.string.from), x.from, { edit = 0 }) { save(x.copy(from = it)) }
    if (edit == 2) TimeDialog(stringResource(R.string.until), x.until, { edit = 0 }) { save(x.copy(until = it)) }
}

/** Which of the phone's voices speaks, how fast and how high. */
@Composable
fun DeskVoicePage(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val messages = LocalMessages.current
    val player = rememberDeskPlayer()
    val known = remember { Tongues.known(ctx) }
    var language by rememberSaveable { mutableStateOf(known.first()) }
    val chosen by s.deskVoices.flow.collectAsStateWithLifecycle()
    val pace by s.deskSpeed.flow.collectAsStateWithLifecycle()
    val pitch by s.deskPitch.flow.collectAsStateWithLifecycle()
    val now = chosen.firstOrNull { it.startsWith("$language=") }?.substringAfter('=')
    val voices by produceState<List<String>?>(null, language) { value = null; value = Graph.desk.sounds.voices(language).first }
    LaunchedEffect(chosen, pace, pitch) { Graph.desk.prepare(1_500) }
    fun pick(v: String?) { player.stop(); s.deskVoices.value = chosen.filterNot { it.startsWith("$language=") } + listOfNotNull(v?.let { "$language=$it" }) }
    fun hear(key: String, v: String) = player.toggle(key, { messages.show(ctx.getString(R.string.desk_sounds_missing)) }) { Graph.desk.sounds.sample(Tongues.words(ctx, language).first.getString(R.string.desk_say_welcome), language, v)?.let(::reading) }
    Page(stringResource(R.string.desk_voice_pick), onBack = nav::back) { p ->
        GroupColumn(p) {
            if (known.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { known.forEach { l -> Chip(Tongues.name(ctx, l), l == language) { player.stop(); language = l } } }
            Group {
                ChoiceRow(stringResource(R.string.desk_speed), speeds.minBy { kotlin.math.abs(it.first - pace) }.first, speeds.map { it.first to stringResource(it.second) }, null, R.drawable.ic_tune) { s.deskSpeed.value = it }
                ChoiceRow(
                    stringResource(R.string.desk_pitch), pitch, listOf(78 to R.string.desk_pitch_1, 90 to R.string.desk_pitch_2, 100 to R.string.desk_speed_3, 110 to R.string.desk_pitch_4, 125 to R.string.desk_pitch_5).map { it.first to stringResource(it.second) }, null, R.drawable.ic_waves,
                ) { s.deskPitch.value = it }
            }
            Group {
                Voiced(stringResource(R.string.desk_voice_usual), now == null, player.playing == "usual", { hear("usual", "") }) { pick(null) }
                voices.orEmpty().forEachIndexed { i, v -> Voiced(stringResource(R.string.desk_voice_n, i + 1), now == v, player.playing == v, { hear(v, v) }) { pick(v) } }
                if (voices?.isEmpty() == true) InfoRow(stringResource(R.string.desk_sounds_missing), null, R.drawable.ic_info)
                NavRow(stringResource(R.string.desk_voice_more), stringResource(R.string.desk_voice_more_text), R.drawable.ic_settings) { runCatching { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            }
        }
    }
}

@Composable
private fun Voiced(title: String, on: Boolean, playing: Boolean, onHear: () -> Unit, onPick: () -> Unit) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.weight(1f)) { RadioRow(title, on, onClick = onPick) }
    IconAction(if (playing) R.drawable.ic_pause else R.drawable.ic_play_arrow, if (playing) R.string.stop else R.string.play, Modifier.padding(end = 8.dp), onClick = onHear)
}

/** What somebody hears who is put on hold in the middle of a call. */
@Composable
fun HoldPage(nav: Navigator) {
    val s = Graph.settings
    val on by s.holdSound.flow.collectAsStateWithLifecycle()
    val x = rememberHold()
    val provenOn by s.assistantProven.flow.collectAsStateWithLifecycle()
    val refused by s.assistantRefused.flow.collectAsStateWithLifecycle()
    val possible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val usable = possible && refused != Build.FINGERPRINT && provenOn == Build.FINGERPRINT
    val player = rememberDeskPlayer()
    fun save(p: DeskPlan) { player.stop(); Graph.desk.save(p) }
    @Composable fun Slot(k: DeskSlot) = SlotRow(x, k, player) { player.stop(); nav.open(Dest.DESK_SOUND, "${DeskPlan.HOLD}:$k") }
    LaunchedEffect(on) { if (on) Graph.desk.prepare(600) }
    Page(stringResource(R.string.hold_page), onBack = nav::back) { p ->
        GroupColumn(p) {
            FeatureCard(
                R.drawable.ic_pause, Hue.desk, stringResource(R.string.hold_on),
                stringResource(if (!possible) R.string.assistant_needs_13 else if (refused == Build.FINGERPRINT) R.string.desk_no_phone else if (!usable) R.string.desk_unproven else R.string.hold_on_text), on && usable, { s.holdSound.value = it }, enabled = on || usable,
            )
            if (!usable && possible && refused != Build.FINGERPRINT) Group { NavRow(stringResource(R.string.assistant_check), null, R.drawable.ic_verified) { nav.open(Dest.SET_TEXT) } }
            Group(stringResource(R.string.hold_hears)) { Slot(DeskSlot.WELCOME); Slot(DeskSlot.MUSIC) }
            Again(x, ::save) { Slot(DeskSlot.HOLD) }
            Group(stringResource(R.string.desk_know)) { InfoRow(stringResource(R.string.hold_second), stringResource(R.string.hold_second_text), R.drawable.ic_swap_calls) }
        }
    }
}

@Composable
internal fun rememberHold(): DeskPlan { val line by Graph.settings.holdPlan.flow.collectAsStateWithLifecycle(); return remember(line) { Graph.holdLine.plan(line) } }
