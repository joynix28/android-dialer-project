// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.content.Context
import android.media.AudioManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.assistant.Tongues
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.Speaker
import io.github.joynix28.dialer.data.Sim
import io.github.joynix28.dialer.desk.Desk
import io.github.joynix28.dialer.desk.DeskMessages
import io.github.joynix28.dialer.desk.DeskNumber
import io.github.joynix28.dialer.desk.DeskOutside
import io.github.joynix28.dialer.desk.DeskPlan
import io.github.joynix28.dialer.desk.DeskSlot
import io.github.joynix28.dialer.desk.DeskSounds
import io.github.joynix28.dialer.desk.DeskWait
import io.github.joynix28.dialer.desk.DeskWho
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Check
import io.github.joynix28.dialer.ui.components.CheckLine
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.FeatureCard
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.RowDivider
import io.github.joynix28.dialer.ui.components.Segments
import io.github.joynix28.dialer.ui.components.ShizukuGap
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.components.TimeDialog
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberOffline
import io.github.joynix28.dialer.ui.components.rememberShizuku
import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.components.WhileSeen
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.format.TextStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** What the user called it, or its number. */
fun title(ctx: Context, p: DeskPlan): String = p.name.ifBlank { ctx.getString(R.string.desk_plan_n, p.id) }

@Composable
private fun rememberPlans(): List<DeskPlan> {
    val lines by Graph.settings.deskPlans.flow.collectAsStateWithLifecycle()
    return remember(lines) { Graph.desk.plans(lines) }
}

/** Whose calls and when, in one line. */
@Composable
private fun summary(p: DeskPlan): String {
    val ctx = LocalContext.current
    val who = if (p.who == DeskWho.LISTED) pluralStringResource(R.plurals.numbers_n, p.only.size, p.only.size) else stringResource(who(p.who))
    val days = if (p.days == DeskPlan.ALL_DAYS) null else days(ctx, p.days)
    val hours = if (p.allDay) null else stringResource(R.string.desk_from_to, Labels.minuteOfDay(ctx, p.from), Labels.minuteOfDay(ctx, p.until))
    return listOfNotNull(who, days, hours, if (p.rings) null else stringResource(R.string.desk_no_ring)).joinToString(", ")
}

private fun who(w: DeskWho): Int = when (w) {
    DeskWho.EVERYONE -> R.string.desk_who_everyone; DeskWho.STRANGERS -> R.string.desk_who_strangers; DeskWho.CONTACTS -> R.string.desk_who_contacts
    DeskWho.HIDDEN -> R.string.desk_who_hidden; DeskWho.LISTED -> R.string.desk_who_listed
}

/** "Mon to Fri", or each of them. */
private fun days(ctx: Context, bits: Int): String {
    val l = ctx.resources.configuration.locales[0]
    fun name(i: Int) = DayOfWeek.of(i + 1).getDisplayName(TextStyle.SHORT, l)
    val on = (0..6).filter { bits shr it and 1 == 1 }
    if (on.isEmpty()) return ctx.getString(R.string.desk_no_day)
    return if (on.size > 2 && on.last() - on.first() == on.size - 1) ctx.getString(R.string.desk_from_to, name(on.first()), name(on.last())) else on.joinToString(", ") { name(it) }
}

/** The switchboard: on or off, there or away, who is received how, and what it needs. */
@Composable
fun DeskPage(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val on by s.desk.flow.collectAsStateWithLifecycle()
    val away by s.deskAway.flow.collectAsStateWithLifecycle()
    val last by s.deskTrouble.flow.collectAsStateWithLifecycle()
    val provenOn by s.assistantProven.flow.collectAsStateWithLifecycle()
    val refusedOn by s.assistantRefused.flow.collectAsStateWithLifecycle()
    val openMic by s.assistantOpenMic.flow.collectAsStateWithLifecycle()
    val speaker by s.deskSpeaker.flow.collectAsStateWithLifecycle()
    val counts by Graph.keys.counts.collectAsStateWithLifecycle()
    val ticked by s.languages.flow.collectAsStateWithLifecycle()
    val first by s.languageFirst.flow.collectAsStateWithLifecycle()
    val sounds by Graph.desk.sounds.state.collectAsStateWithLifecycle()
    val messages by remember { Graph.desk.messages.all }.collectAsStateWithLifecycle(emptyList())
    val fresh by s.deskNew.flow.collectAsStateWithLifecycle()
    val plans = rememberPlans()
    val shizuku = rememberShizuku()
    val offline = rememberOffline()
    val possible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val proven = provenOn == Build.FINGERPRINT
    val refused = refusedOn == Build.FINGERPRINT
    val stopped = shizuku != null && shizuku != ShizukuWatch.State.READY
    val usable = possible && !refused && proven && !openMic
    val ai = AiClient.keyed(counts) && !offline
    val known = remember(ticked, first) { Tongues.known(ctx) }
    var consent by rememberSaveable { mutableStateOf(false) }
    /** What waits for the user's consent to send words to their service. */
    var wait by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun ask(go: () -> Unit) { if (s.aiConsentSeen.value) go() else wait = go }
    LaunchedEffect(on, speaker, known) { if (on) Graph.desk.prepare(600) }

    Page(stringResource(R.string.desk), onBack = nav::back) { p ->
        GroupColumn(p) {
            if (possible) ShizukuGap(shizuku, R.string.desk_gap) { nav.open(Dest.SHIZUKU) }
            FeatureCard(
                R.drawable.ic_desk, Hue.desk, stringResource(R.string.desk_on),
                stringResource(
                    when {
                        !possible -> R.string.assistant_needs_13
                        refused -> R.string.desk_no_phone
                        !proven -> R.string.desk_unproven
                        openMic -> R.string.desk_open_mic
                        on && stopped -> R.string.desk_paused
                        !on -> R.string.desk_intro
                        s.helpAwaited -> R.string.desk_help
                        away -> R.string.desk_state_away
                        else -> R.string.desk_state_on
                    },
                ),
                on && usable && !stopped, { v -> if (v && !s.deskConsentSeen.value) consent = true else s.desk.value = v }, enabled = on || usable,
                content = if (!on || !usable) null else ({
                    Segments(listOf(false to stringResource(R.string.desk_here), true to stringResource(R.string.desk_away)), away) { s.deskAway.value = it }
                }),
            )
            Desk.Trouble.entries.firstOrNull { it.name == last }?.takeIf { on && usable && !stopped }?.let { t ->
                Group { NavRow(stringResource(R.string.desk_last_failed), stringResource(t.text), R.drawable.ic_warning, danger = true) { nav.open(if (t == Desk.Trouble.SHIZUKU) Dest.SHIZUKU else Dest.LOGS) } }
            }
            // Silent mode counts for these calls as for the others: said here, or it looks like a fault of the switchboard.
            val quiet = rememberRingerMode()
            if (on && usable && !stopped && !away && quiet != AudioManager.RINGER_MODE_NORMAL) Group {
                val vibrates = quiet == AudioManager.RINGER_MODE_VIBRATE
                InfoRow(stringResource(if (vibrates) R.string.desk_vibrates else R.string.desk_silent), stringResource(if (vibrates) R.string.desk_vibrates_text else R.string.desk_silent_text), if (vibrates) R.drawable.ic_vibration else R.drawable.ic_volume_off)
            }
            Group {
                val n = messages.count { it.callId in fresh }
                NavRow(
                    stringResource(R.string.desk_messages),
                    if (messages.isEmpty()) stringResource(R.string.desk_messages_none) else if (n > 0) pluralStringResource(R.plurals.desk_messages_new, n, n) else pluralStringResource(R.plurals.desk_messages_n, messages.size, messages.size), R.drawable.ic_voicemail,
                ) { nav.open(Dest.MESSAGES) }
                RowDivider(true)
                NavRow(stringResource(R.string.desk_try), stringResource(R.string.desk_try_text), R.drawable.ic_play_arrow) { nav.open(Dest.DESK_TRY, plans.first().id) }
            }
            Group(stringResource(R.string.desk_plans)) {
                plans.forEach { x ->
                    Row(Modifier.fillMaxWidth().clickableRow { nav.open(Dest.DESK_PLAN, x.id) }.heightIn(min = 60.dp).padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(title(ctx, x), style = MaterialTheme.typography.bodyLarge)
                            Text(summary(x), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        HSpace(10.dp)
                        if (plans.size > 1) Switch(x.on, { v -> Graph.desk.save(x.copy(on = v)) }, Modifier.semantics { contentDescription = title(ctx, x) })
                        else AppIcon(R.drawable.ic_chevron_right, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(20.dp))
                    }
                }
                if (plans.size < 12) NavRow(stringResource(R.string.desk_plan_add), stringResource(R.string.desk_plan_add_text), R.drawable.ic_add, chevron = false) {
                    val n = DeskPlan(id = plans.maxOf { it.id } + 1, business = plans.first().business)
                    // The first one is only written down once it is no longer the usual one.
                    if (s.deskPlans.value.isEmpty()) Graph.desk.save(plans.first())
                    Graph.desk.save(n)
                    nav.open(Dest.DESK_PLAN, n.id)
                }
            }
            Group { SwitchRow(stringResource(R.string.desk_car), s.deskCar, stringResource(R.string.desk_car_text), R.drawable.ic_car) }
            Group(stringResource(R.string.desk_voice)) {
                ChoiceRow(
                    stringResource(R.string.text_speaker), if (ai) speaker else Speaker.PHONE, listOfNotNull(Speaker.PHONE to stringResource(R.string.text_by_phone), (Speaker.AI to stringResource(R.string.text_by_ai)).takeIf { ai }),
                    stringResource(when (sounds) { DeskSounds.State.WORKING -> R.string.desk_sounds_working; DeskSounds.State.NO_VOICE -> R.string.desk_sounds_missing; else -> if (speaker == Speaker.AI && ai) R.string.desk_voice_ai else R.string.desk_voice_phone }), R.drawable.ic_voice,
                ) { v -> if (v == Speaker.AI) ask { s.deskSpeaker.value = v } else s.deskSpeaker.value = v }
                val write by s.deskWrite.flow.collectAsStateWithLifecycle()
                SwitchRow(stringResource(R.string.desk_write), write && ai, stringResource(if (ai) R.string.desk_write_text else R.string.desk_write_needs), R.drawable.ic_notes, enabled = ai) { v -> if (v) ask { s.deskWrite.value = true } else s.deskWrite.value = false }
                NavRow(stringResource(R.string.languages), known.joinToString(", ") { Tongues.name(ctx, it) }, R.drawable.ic_languages) { nav.open(Dest.LANGUAGES) }
            }
            Group(stringResource(R.string.assistant_needs)) {
                CheckLine(
                    when (shizuku) { null -> Check.WAIT; ShizukuWatch.State.READY -> Check.YES; else -> Check.NO }, stringResource(R.string.shizuku), shizuku?.let { stringResource(it.text) },
                    if (shizuku == null || shizuku == ShizukuWatch.State.READY) null else stringResource(R.string.open),
                ) { nav.open(Dest.SHIZUKU) }
                CheckLine(
                    if (proven && !openMic) Check.YES else if (refused || openMic) Check.NO else Check.MAYBE, stringResource(R.string.assistant_check),
                    stringResource(if (openMic) R.string.desk_open_mic else if (proven) R.string.assistant_proven else if (refused) R.string.assistant_no_phone else R.string.desk_unproven),
                    if (proven && !openMic) null else stringResource(R.string.open),
                ) { nav.open(Dest.SET_TEXT) }
            }
            Group(stringResource(R.string.desk_know)) {
                InfoRow(stringResource(R.string.desk_know_cost), stringResource(R.string.desk_know_cost_text), R.drawable.ic_euro)
                InfoRow(stringResource(R.string.desk_know_keys), stringResource(R.string.desk_know_keys_text), R.drawable.ic_dialpad)
                InfoRow(stringResource(R.string.desk_know_second), stringResource(R.string.desk_know_second_text), R.drawable.ic_swap_calls)
                InfoRow(stringResource(R.string.desk_know_headset), stringResource(R.string.desk_know_headset_text), R.drawable.ic_headphones)
                InfoRow(stringResource(R.string.desk_know_help), stringResource(R.string.desk_know_help_text), R.drawable.ic_verified)
            }
        }
    }
    if (consent) ConfirmDialog(stringResource(R.string.desk_consent), stringResource(R.string.desk_consent_text), stringResource(R.string.turn_on), onDismiss = { consent = false }) { consent = false; s.deskConsentSeen.value = true; s.desk.value = true }
    wait?.let { go -> AiConsent({ wait = null }) { wait = null; s.aiConsentSeen.value = true; go() } }
}

/** Ringing, vibrating or silent: it changes with a key of the phone while the page is open. */
@Composable
private fun rememberRingerMode(): Int {
    val am = LocalContext.current.getSystemService(AudioManager::class.java)
    var mode by remember { mutableIntStateOf(am?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL) }
    WhileSeen { while (true) { mode = am?.ringerMode ?: mode; delay(1_000) } }
    return mode
}

/** One way of receiving people. */
@Composable
fun DeskPlanPage(id: Int, nav: Navigator) {
    val ctx = LocalContext.current
    val plans = rememberPlans()
    val x = plans.firstOrNull { it.id == id }
    if (x == null) { LaunchedEffect(Unit) { nav.back() }; return }
    fun save(p: DeskPlan) = Graph.desk.save(p)
    val sims by produceState(emptyList<Sim>()) { value = withContext(Dispatchers.IO) { Graph.sims.list() } }
    /** 1 the name, 2 the name said, 3 from, 4 until, 5 delete. */
    var edit by rememberSaveable { mutableIntStateOf(0) }
    var slot by rememberSaveable { mutableStateOf<DeskSlot?>(null) }
    val player = rememberDeskPlayer()

    Page(title(ctx, x), onBack = nav::back, actions = { if (plans.size > 1) IconAction(R.drawable.ic_delete, R.string.delete) { edit = 5 } }) { p ->
        GroupColumn(p) {
            Group {
                NavRow(stringResource(R.string.desk_business), x.business.ifBlank { stringResource(R.string.desk_business_text) }, R.drawable.ic_work) { edit = 2 }
                if (plans.size > 1 || x.name.isNotBlank()) NavRow(stringResource(R.string.desk_plan_name), title(ctx, x), R.drawable.ic_edit) { edit = 1 }
                NavRow(stringResource(R.string.desk_try), null, R.drawable.ic_play_arrow) { nav.open(Dest.DESK_TRY, x.id) }
            }
            Group(stringResource(R.string.desk_who)) {
                ChoiceRow(stringResource(R.string.desk_who_calls), x.who, DeskWho.entries.map { it to stringResource(who(it)) }, stringResource(R.string.desk_who_text), R.drawable.ic_group) { save(x.copy(who = it)) }
                if (x.who == DeskWho.LISTED) NavRow(stringResource(R.string.desk_only), numbers(x.only, R.string.desk_only_none), R.drawable.ic_dialpad) { nav.open(Dest.DESK_NUMBERS, "$id:only") }
                NavRow(stringResource(R.string.desk_except), numbers(x.except, R.string.desk_except_none), R.drawable.ic_block) { nav.open(Dest.DESK_NUMBERS, "$id:except") }
                if (x.who != DeskWho.HIDDEN && x.who != DeskWho.STRANGERS) SwitchRow(stringResource(R.string.desk_stars), x.sparesStars, stringResource(R.string.desk_stars_text), R.drawable.ic_star) { save(x.copy(sparesStars = it)) }
                if (sims.size > 1 || x.line != 0) ChoiceRow(stringResource(R.string.desk_line), x.line, listOf(0 to stringResource(R.string.desk_line_any)) + sims.sortedBy { it.position }.map { it.position to it.label }, null, R.drawable.ic_sim_card) { save(x.copy(line = it)) }
            }
            Group(stringResource(R.string.desk_when)) {
                Days(x.days) { save(x.copy(days = it)) }
                SwitchRow(stringResource(R.string.desk_all_day), x.allDay, null, R.drawable.ic_schedule) { v -> save(if (v) x.copy(from = 0, until = 0) else x.copy(from = 9 * 60, until = 18 * 60)) }
                if (!x.allDay) {
                    NavRow(stringResource(R.string.from), Labels.minuteOfDay(ctx, x.from), chevron = false) { edit = 3 }
                    NavRow(stringResource(R.string.until), Labels.minuteOfDay(ctx, x.until), chevron = false) { edit = 4 }
                }
                if (!x.always) ChoiceRow(
                    stringResource(R.string.desk_outside), x.outside, listOf(DeskOutside.RING to stringResource(R.string.desk_outside_ring), DeskOutside.MESSAGE to stringResource(R.string.desk_outside_message)), null, R.drawable.ic_bedtime,
                ) { save(x.copy(outside = it)) }
            }
            if (x.rings) Group(stringResource(R.string.desk_welcome)) {
                SlotRow(x, DeskSlot.WELCOME, player) { slot = DeskSlot.WELCOME }
                SlotRow(x, DeskSlot.MUSIC, player) { slot = DeskSlot.MUSIC }
                SwitchRow(stringResource(R.string.desk_under), x.under, stringResource(R.string.desk_under_text), R.drawable.ic_layers) { save(x.copy(under = it)) }
            }
            Group(stringResource(R.string.desk_ring)) {
                SwitchRow(stringResource(R.string.desk_rings), x.rings, stringResource(if (x.rings) R.string.desk_rings_text else R.string.desk_rings_not), R.drawable.ic_notifications) { save(x.copy(rings = it)) }
                if (x.rings) {
                    ChoiceRow(stringResource(R.string.desk_pause), x.pauseMs, (listOf(0, 500, 800, 900, 1_000, 1_500, 2_000, 3_000, 5_000) + x.pauseMs).distinct().sorted().map { it to seconds(ctx, it) }, stringResource(R.string.desk_pause_text), R.drawable.ic_schedule) { save(x.copy(pauseMs = it)) }
                    ChoiceRow(stringResource(R.string.desk_ring_long), x.ringSec, (listOf(10, 15, 20, 25, 30, 45, 60) + x.ringSec).distinct().sorted().map { it to Labels.seconds(ctx, it) }, stringResource(R.string.desk_ring_long_text), R.drawable.ic_vibration) { save(x.copy(ringSec = it)) }
                    ChoiceRow(
                        stringResource(R.string.desk_wait), x.wait, listOf(DeskWait.MUSIC to stringResource(R.string.desk_wait_music), DeskWait.TONE to stringResource(R.string.desk_wait_tone), DeskWait.SILENCE to stringResource(R.string.desk_wait_nothing)), null, R.drawable.ic_hearing,
                    ) { save(x.copy(wait = it)) }
                }
            }
            Group(stringResource(R.string.desk_nobody)) {
                SlotRow(x, DeskSlot.AWAY, player) { slot = DeskSlot.AWAY }
                if (x.rings) SlotRow(x, DeskSlot.BUSY, player) { slot = DeskSlot.BUSY }
                if (!x.always && x.outside == DeskOutside.MESSAGE) SlotRow(x, DeskSlot.CLOSED, player) { slot = DeskSlot.CLOSED }
            }
            Group(stringResource(R.string.desk_message)) {
                SwitchRow(stringResource(R.string.desk_take), x.message, stringResource(R.string.desk_take_text), R.drawable.ic_voicemail) { save(x.copy(message = it)) }
                if (x.message) {
                    SlotRow(x, DeskSlot.BEEP, player) { slot = DeskSlot.BEEP }
                    ChoiceRow(stringResource(R.string.desk_longest), x.messageSec, (listOf(30, 60, 120, 180, 300) + x.messageSec).distinct().sorted().map { it to if (it < 60) Labels.seconds(ctx, it) else Labels.delay(ctx, it / 60) }, null, R.drawable.ic_schedule) { save(x.copy(messageSec = it)) }
                    SwitchRow(stringResource(R.string.desk_keys), x.keys, stringResource(R.string.desk_keys_text), R.drawable.ic_dialpad) { save(x.copy(keys = it)) }
                    if (x.keys) SlotRow(x, DeskSlot.AGAIN, player) { slot = DeskSlot.AGAIN }
                    SlotRow(x, DeskSlot.BYE, player) { slot = DeskSlot.BYE }
                }
            }
        }
    }
    slot?.let { k -> SoundSheet(x, k, player, { player.stop(); slot = null }) { save(it) } }
    if (edit == 1) TextDialog(stringResource(R.string.desk_plan_name), title(ctx, x), stringResource(R.string.name), { edit = 0 }) { t -> save(x.copy(name = t.trim().take(40).takeIf { it != ctx.getString(R.string.desk_plan_n, x.id) }.orEmpty())) }
    if (edit == 2) TextDialog(stringResource(R.string.desk_business), x.business, stringResource(R.string.name), { edit = 0 }, stringResource(R.string.desk_business_help)) { save(x.copy(business = it.trim().take(60))) }
    if (edit == 3) TimeDialog(stringResource(R.string.from), x.from, { edit = 0 }) { save(x.copy(from = it)) }
    if (edit == 4) TimeDialog(stringResource(R.string.until), x.until, { edit = 0 }) { save(x.copy(until = it)) }
    if (edit == 5) ConfirmDialog(stringResource(R.string.desk_plan_delete, title(ctx, x)), stringResource(R.string.desk_plan_delete_text), stringResource(R.string.delete), danger = true, onDismiss = { edit = 0 }) { edit = 0; nav.back(); Graph.desk.remove(x.id) }
}

@Composable
fun DeskTryPage(id: Int, nav: Navigator) {
    val plans = rememberPlans()
    // As it was when the rehearsal began.
    val x = remember { plans.firstOrNull { it.id == id } ?: plans.first() }
    io.github.joynix28.dialer.ui.call.DeskTry(x, nav::back)
}

/** "0.8 s", in the user's own way of writing it. */
private fun seconds(ctx: Context, ms: Int): String = if (ms % 1000 == 0 && ms > 0) Labels.seconds(ctx, ms / 1000) else if (ms == 0) ctx.getString(R.string.desk_at_once) else ctx.getString(R.string.desk_seconds, NumberFormat.getInstance(ctx.resources.configuration.locales[0]).format(ms / 1000.0))

@Composable
private fun numbers(l: List<DeskNumber>, none: Int): String {
    val ctx = LocalContext.current
    return if (l.isEmpty()) stringResource(none) else l.take(3).joinToString(", ") { shown(ctx, it) } + if (l.size > 3) "…" else ""
}

/** As a list shows it: a name, or the number itself. */
private fun shown(ctx: Context, n: DeskNumber): String = when (n.kind) {
    DeskNumber.Kind.ONE -> n.name.ifBlank { Labels.number(n.a) }
    DeskNumber.Kind.PREFIX -> n.a + "…"
    DeskNumber.Kind.RANGE -> ctx.getString(R.string.desk_from_to, Labels.number(n.a), Labels.number(n.b))
}

/** Seven round buttons, Monday first: the working week is the first thing one looks for. */
@Composable
private fun Days(bits: Int, onChange: (Int) -> Unit) {
    val ctx = LocalContext.current
    val l = ctx.resources.configuration.locales[0]
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        for (i in 0..6) {
            val on = bits shr i and 1 == 1
            val d = DayOfWeek.of(i + 1)
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(if (on) c.primary else c.surfaceContainerHighest).toggleable(on, role = Role.Checkbox) { onChange(bits xor (1 shl i)) }.semantics { contentDescription = d.getDisplayName(TextStyle.FULL, l) },
                contentAlignment = Alignment.Center,
            ) { Text(d.getDisplayName(TextStyle.NARROW, l), style = MaterialTheme.typography.labelLarge, color = if (on) c.onPrimary else c.onSurfaceVariant, textAlign = TextAlign.Center) }
        }
    }
}

const val PICK_DESK = "desk:"

/** Numbers of a reception, those it takes or those it leaves alone. @param arg "<reception>:only" or "<reception>:except" */
@Composable
fun DeskNumbersPage(arg: String, nav: Navigator) {
    val ctx = LocalContext.current
    val plans = rememberPlans()
    val only = arg.endsWith(":only")
    val x = plans.firstOrNull { it.id == arg.substringBefore(':').toIntOrNull() }
    if (x == null) { LaunchedEffect(Unit) { nav.back() }; return }
    val list = if (only) x.only else x.except
    fun save(l: List<DeskNumber>) = Graph.desk.save(if (only) x.copy(only = l) else x.copy(except = l))
    var add by rememberSaveable { mutableStateOf(false) }
    /** What is being typed. */
    var kind by rememberSaveable { mutableStateOf<DeskNumber.Kind?>(null) }
    var begin by rememberSaveable { mutableStateOf("") }
    Page(
        stringResource(if (only) R.string.desk_only else R.string.desk_except), onBack = nav::back,
        floating = { ExtendedFloatingActionButton(onClick = { add = true }) { AppIcon(R.drawable.ic_add); HSpace(12.dp); Text(stringResource(R.string.add)) } },
    ) { p ->
        GroupColumn(p) {
            if (list.isEmpty()) EmptyState(R.drawable.ic_dialpad, stringResource(if (only) R.string.desk_only_none else R.string.desk_except_none), stringResource(R.string.desk_numbers_text))
            else Group {
                list.forEach { n ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(shown(ctx, n), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (n.kind == DeskNumber.Kind.ONE && n.name.isNotBlank()) Labels.number(n.a) else stringResource(kind(n.kind)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconAction(R.drawable.ic_close, R.string.remove) { save(list - n) }
                    }
                }
            }
        }
    }
    if (add) AlertDialog(
        modifier = Modifier.taps(), onDismissRequest = { add = false }, title = { Text(stringResource(R.string.add)) }, confirmButton = {},
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                NavRow(stringResource(R.string.desk_add_contact), null, R.drawable.ic_person, chevron = false) { add = false; nav.open(Dest.PICK_CONTACT, PICK_DESK + arg) }
                DeskNumber.Kind.entries.forEach { k -> NavRow(stringResource(kind(k)), stringResource(help(k)), icon(k), chevron = false) { add = false; begin = ""; kind = k } }
            }
        },
        dismissButton = { TextButton({ add = false }) { Text(stringResource(R.string.cancel)) } },
    )
    val iso = remember { Graph.sims.countryIso }
    kind?.let { k ->
        // A range is asked for in two steps: each field alone, with the keypad of numbers.
        if (k != DeskNumber.Kind.RANGE) TextDialog(stringResource(kind(k)), "", stringResource(R.string.number), { kind = null }, stringResource(help(k)), keyboard = KeyboardType.Phone, validate = { DeskNumber(k, it).valid(iso) }) { t -> save((list + DeskNumber(k, t.trim())).distinct()) }
        else if (begin.isEmpty()) TextDialog(stringResource(R.string.desk_range_first), "", stringResource(R.string.number), { if (begin.isEmpty()) kind = null }, stringResource(help(k)), keyboard = KeyboardType.Phone, validate = { DeskNumber(DeskNumber.Kind.ONE, it).valid(iso) }, confirm = stringResource(R.string.next)) { begin = it.trim(); kind = k }
        else androidx.compose.runtime.key(begin) {
            TextDialog(stringResource(R.string.desk_range_last), begin, stringResource(R.string.number), { kind = null }, stringResource(R.string.desk_range_last_text, Labels.number(begin)), keyboard = KeyboardType.Phone, validate = { DeskNumber(k, begin, it).valid(iso) }) { t -> save((list + DeskNumber(k, begin, t.trim())).distinct()) }
        }
    }
}

private fun kind(k: DeskNumber.Kind): Int = when (k) { DeskNumber.Kind.ONE -> R.string.desk_number_one; DeskNumber.Kind.PREFIX -> R.string.desk_number_prefix; DeskNumber.Kind.RANGE -> R.string.desk_number_range }
private fun help(k: DeskNumber.Kind): Int = when (k) { DeskNumber.Kind.ONE -> R.string.desk_number_one_text; DeskNumber.Kind.PREFIX -> R.string.desk_number_prefix_text; DeskNumber.Kind.RANGE -> R.string.desk_number_range_text }
private fun icon(k: DeskNumber.Kind): Int = when (k) { DeskNumber.Kind.ONE -> R.drawable.ic_dialpad; DeskNumber.Kind.PREFIX -> R.drawable.ic_keyboard; DeskNumber.Kind.RANGE -> R.drawable.ic_sort }
