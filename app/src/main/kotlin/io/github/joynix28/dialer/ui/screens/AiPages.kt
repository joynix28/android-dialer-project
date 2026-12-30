// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.ai.AiException
import io.github.joynix28.dialer.ai.CallSummary
import io.github.joynix28.dialer.ai.Doors
import io.github.joynix28.dialer.ai.Keys
import io.github.joynix28.dialer.ai.Summaries
import io.github.joynix28.dialer.assistant.Tongues
import io.github.joynix28.dialer.core.AiProvider
import io.github.joynix28.dialer.core.AssistantAuto
import io.github.joynix28.dialer.core.AssistantCount
import io.github.joynix28.dialer.core.AssistantMoment
import io.github.joynix28.dialer.core.AssistantPace
import io.github.joynix28.dialer.core.AssistantVoice
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.RecordMode
import io.github.joynix28.dialer.system.Net
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.LocalCaller
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Check
import io.github.joynix28.dialer.ui.components.CheckLine
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.Expandable
import io.github.joynix28.dialer.ui.components.FeatureCard
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.OfflineCard
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.RadioRow
import io.github.joynix28.dialer.ui.components.ShizukuGap
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.Tag
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.components.TimeDialog
import io.github.joynix28.dialer.ui.components.rememberOffline
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.components.rememberShizuku
import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.copy
import io.github.joynix28.dialer.ui.open
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun name(p: AiProvider) = when (p) { AiProvider.NONE -> ""; AiProvider.MISTRAL -> "Mistral"; AiProvider.GEMINI -> "Google Gemini"; AiProvider.GROQ -> "Groq"; AiProvider.CLOUDFLARE -> "Cloudflare Workers AI" }
internal fun keyPage(p: AiProvider) = when (p) {
    AiProvider.MISTRAL -> "https://console.mistral.ai/api-keys"
    AiProvider.GROQ -> "https://console.groq.com/keys"
    AiProvider.CLOUDFLARE -> "https://dash.cloudflare.com/profile/api-tokens"
    else -> "https://aistudio.google.com/apikey"
}

/**
 * One thing to enter, a key. Everything else follows from it: whose it is, whether it works, and
 * summaries that leave by themselves when a call ends.
 */
@Composable
fun AiPage(nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = Graph.settings
    val counts by Graph.keys.counts.collectAsStateWithLifecycle()
    val auto by s.aiAutoSummary.flow.collectAsStateWithLifecycle()
    val mode by s.recordMode.flow.collectAsStateWithLifecycle()
    val recordings by Graph.db.recordings.collectAsStateWithLifecycle(emptyList())
    val states by Graph.summaries.states.collectAsStateWithLifecycle()
    val summaries by Graph.db.summaries.collectAsStateWithLifecycle(emptyList())
    val said by Doors.said.collectAsStateWithLifecycle()
    var legal by remember { mutableStateOf(false) }
    val offline = rememberOffline()
    val ready = AiClient.keyed(counts) && !offline
    // One service that answers is enough for everything to work.
    val doors = remember(counts) { Doors.all() }
    val down = ready && doors.all { said[it]?.why != null }

    Page(stringResource(R.string.set_ai), onBack = nav::back) { p ->
        GroupColumn(p) {
            OfflineCard()
            FeatureCard(
                R.drawable.ic_ai, Hue.ai, stringResource(R.string.ai_auto),
                when {
                    offline -> stringResource(R.string.net_stopped_text)
                    !ready -> stringResource(R.string.ai_need_key)
                    down -> said[doors.first()]?.why?.let { why(ctx, it) }.orEmpty()
                    !auto -> stringResource(R.string.ai_auto_text)
                    else -> stringResource(R.string.ai_ready_text)
                },
                ready && auto && !down, { if (!Net.missing()) s.aiAutoSummary.value = it }, enabled = ready || offline,
            )
            AiServices()
            Group(stringResource(R.string.ai_uses)) {
                // A summary is made from the recording: without one there is nothing to send.
                SwitchRow(stringResource(R.string.ai_record_all), mode == RecordMode.ALL, stringResource(R.string.ai_record_all_text), R.drawable.ic_record) { on ->
                    if (on && !s.recordConsentSeen.value) legal = true else s.recordMode.value = if (on) RecordMode.ALL else RecordMode.MANUAL
                }
                val last = recordings.firstOrNull()
                if (ready && last != null) {
                    val state = states[last.callId]
                    val done = summaries.any { it.callId == last.callId }
                    CheckLine(
                        if (state is Summaries.State.Working) Check.WAIT else if (state is Summaries.State.Failed) Check.NO else if (done) Check.YES else Check.MAYBE, stringResource(R.string.ai_try),
                        if (state is Summaries.State.Failed) why(ctx, state) else (last.name ?: Labels.number(last.number).ifBlank { stringResource(R.string.hidden_number) }) + ", " + Labels.dayAndTime(ctx, last.startedAt),
                        if (state is Summaries.State.Working) null else stringResource(if (done) R.string.open else R.string.test),
                    ) { if (done) nav.open(Dest.SUMMARY, last.callId) else Graph.summaries.request(last) }
                }
                NavRow(stringResource(R.string.recordings), stringResource(R.string.ai_all_text), R.drawable.ic_notes) { nav.open(Dest.RECORDINGS) }
                NavRow(stringResource(R.string.assistant), stringResource(R.string.assistant_text), R.drawable.ic_assistant) { nav.open(Dest.SET_ASSISTANT) }
            }
            Group { InfoRow(stringResource(R.string.ai_privacy), stringResource(R.string.ai_privacy_text), R.drawable.ic_lock) }
        }
    }
    if (legal) LegalDialog(first = true, onDismiss = { legal = false }) { legal = false; s.recordConsentSeen.value = true; s.recordMode.value = RecordMode.ALL }
}

/** The reason in our words, with those of the service when they help: a crowd needs no explanation, then the service's own, which is what a search engine knows. */
fun why(ctx: android.content.Context, f: Summaries.State.Failed): String = why(ctx, f.why) + if (f.again) " " + ctx.getString(R.string.ai_again) else ""
fun why(ctx: android.content.Context, e: AiException): String = ctx.getString(e.kind.text) + if (e.detail.isBlank() || e.passing) "" else " (${e.detail})"

/** What leaves the phone, to whom, and what the law asks. Before the first use, never again. */
@Composable
fun AiConsent(onDismiss: () -> Unit, onAccept: () -> Unit) = AlertDialog(
    modifier = Modifier.taps(), onDismissRequest = onDismiss, icon = { AppIcon(R.drawable.ic_ai) }, title = { Text(stringResource(R.string.ai_consent_title)) }, text = { Text(stringResource(R.string.ai_consent_text)) },
    confirmButton = { TextButton(onClick = onAccept) { Text(stringResource(R.string.understood)) } }, dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
)

/** The assistant that answers calls: what it needs, checked for real, then what it says and when. */
@Composable
fun AssistantPage(nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val s = Graph.settings
    val on by s.assistant.flow.collectAsStateWithLifecycle()
    val provider by s.aiProvider.flow.collectAsStateWithLifecycle()
    val counts by Graph.keys.counts.collectAsStateWithLifecycle()
    val auto by s.assistantAuto.flow.collectAsStateWithLifecycle()
    val count by s.assistantCount.flow.collectAsStateWithLifecycle()
    val moment by s.assistantMoment.flow.collectAsStateWithLifecycle()
    val from by s.assistantFrom.flow.collectAsStateWithLifecycle()
    val until by s.assistantUntil.flow.collectAsStateWithLifecycle()
    val mind by s.assistantMind.flow.collectAsStateWithLifecycle()
    val provenOn by s.assistantProven.flow.collectAsStateWithLifecycle()
    val refusedOn by s.assistantRefused.flow.collectAsStateWithLifecycle()
    val name by s.assistantName.flow.collectAsStateWithLifecycle()
    val question by s.assistantQuestion.flow.collectAsStateWithLifecycle()
    val summaries by Graph.db.summaries.collectAsStateWithLifecycle(emptyList())
    val resumed = rememberResumeCount()
    var version by remember { mutableIntStateOf(0) }
    val shizuku = rememberShizuku()
    val stopped = shizuku != null && shizuku != ShizukuWatch.State.READY
    var edit by rememberSaveable { mutableStateOf(0) }
    var consent by rememberSaveable { mutableStateOf(false) }
    var voice by remember { mutableStateOf<Boolean?>(null) }
    var speaking by remember { mutableStateOf(false) }
    val offline = rememberOffline()
    val ready = AiClient.keyed(counts) && !offline
    val proven = provenOn == android.os.Build.FINGERPRINT
    val refused = refusedOn == android.os.Build.FINGERPRINT
    val voiceId by s.assistantVoice.flow.collectAsStateWithLifecycle()
    LaunchedEffect(on, ready, name, question, voiceId) { if (on && ready) { delay(1_500); Graph.assistant.rehearse() } }
    val possible = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU

    Page(stringResource(R.string.assistant), onBack = nav::back) { p ->
        GroupColumn(p) {
            OfflineCard()
            if (possible) ShizukuGap(shizuku, R.string.gap_assistant) { nav.open(Dest.SHIZUKU) }
            FeatureCard(
                R.drawable.ic_assistant, Hue.assistant, stringResource(R.string.assistant_on),
                stringResource(
                    when {
                        !possible -> R.string.assistant_needs_13
                        refused -> R.string.assistant_withdrawn
                        offline -> R.string.net_stopped_text
                        !ready -> R.string.assistant_needs_ai
                        stopped && on -> R.string.assistant_paused
                        !on -> R.string.assistant_intro
                        else -> R.string.assistant_silent
                    },
                ),
                on && ready && !refused && !stopped, { v -> if (v && Net.missing()) Unit else if (v && !s.aiConsentSeen.value) consent = true else s.assistant.value = v }, enabled = offline || possible && ready && !refused && !stopped,
            )
            Group(stringResource(R.string.assistant_needs)) {
                CheckLine(if (ready) Check.YES else Check.NO, stringResource(R.string.ai_your_key), stringResource(if (offline) R.string.net_stopped else if (ready) R.string.ai_key_saved else R.string.assistant_needs_ai), if (ready) null else stringResource(R.string.open)) { nav.open(Dest.SET_AI) }
                CheckLine(
                    when (shizuku) { null -> Check.WAIT; ShizukuWatch.State.READY -> Check.YES; else -> Check.NO }, stringResource(R.string.shizuku), shizuku?.let { stringResource(it.text) },
                    if (shizuku == null || shizuku == ShizukuWatch.State.READY) null else stringResource(R.string.open),
                ) { nav.open(Dest.SHIZUKU) }
                CheckLine(
                    if (speaking) Check.WAIT else when (voice) { null -> Check.MAYBE; true -> Check.YES; false -> Check.NO }, stringResource(R.string.assistant_voice),
                    stringResource(if (voice == false) R.string.assistant_no_voice else R.string.assistant_voice_text), if (speaking) null else stringResource(R.string.play),
                ) { speaking = true; scope.launch { voice = Graph.assistant.preview(); speaking = false } }
                CheckLine(
                    if (proven) Check.YES else if (refused) Check.NO else Check.MAYBE, stringResource(R.string.assistant_check),
                    stringResource(if (proven) R.string.assistant_proven else if (refused) R.string.assistant_no_phone else R.string.assistant_check_text), if (refused || proven) stringResource(R.string.retry) else null,
                ) { Graph.assistant.tryAgain(); messages.show(ctx.getString(R.string.assistant_again)) }
            }
            Group(stringResource(R.string.assistant_says)) {
                Text(stringResource(R.string.quoted, Graph.assistant.greeting()), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
                NavRow(stringResource(R.string.assistant_name), name.ifBlank { stringResource(R.string.none) }, R.drawable.ic_person) { edit = 1 }
                NavRow(stringResource(R.string.assistant_ask), question.ifBlank { stringResource(R.string.assistant_question) }, R.drawable.ic_message) { edit = 2 }
                NavRow(stringResource(R.string.languages), Tongues.known(ctx).joinToString(", ") { Tongues.name(ctx, it) }, R.drawable.ic_languages) { nav.open(Dest.LANGUAGES) }
                InfoRow(stringResource(R.string.assistant_fixed), stringResource(R.string.assistant_fixed_text), R.drawable.ic_lock)
                NavRow(stringResource(R.string.assistant_demo), stringResource(R.string.assistant_demo_text), R.drawable.ic_play_arrow) { nav.open(Dest.DEMO) }
            }
            Group(stringResource(R.string.assistant_auto)) {
                ChoiceRow(
                    stringResource(R.string.assistant_auto_text), s.assistantAuto,
                    listOf(
                        AssistantAuto.NEVER to stringResource(R.string.assistant_auto_never), AssistantAuto.SUSPICIOUS to stringResource(R.string.assistant_auto_suspicious), AssistantAuto.UNKNOWN to stringResource(R.string.assistant_auto_unknown),
                        AssistantAuto.CONTACTS to stringResource(R.string.assistant_auto_contacts), AssistantAuto.EVERYONE to stringResource(R.string.assistant_auto_everyone),
                    ),
                    if (proven) null else stringResource(R.string.assistant_auto_locked), R.drawable.ic_autostart, enabled = proven,
                )
                if (proven && auto != AssistantAuto.NEVER) {
                    ChoiceRow(
                        stringResource(R.string.assistant_count), s.assistantCount,
                        listOf(AssistantCount.ALWAYS to R.string.assistant_count_always, AssistantCount.SECOND to R.string.assistant_count_second, AssistantCount.THIRD to R.string.assistant_count_third, AssistantCount.FIRST to R.string.assistant_count_first).map { it.first to stringResource(it.second) },
                        stringResource(R.string.assistant_count_text), R.drawable.ic_call,
                    )
                    if (count != AssistantCount.ALWAYS) ChoiceRow(stringResource(R.string.assistant_window), s.assistantWindow, listOf(5, 15, 60, 180, 1440, 10080).map { it to Labels.delay(ctx, it) }, null, R.drawable.ic_history)
                    ChoiceRow(
                        stringResource(R.string.assistant_moment), s.assistantMoment,
                        listOf(AssistantMoment.ANY to R.string.assistant_moment_any, AssistantMoment.SILENT to R.string.assistant_moment_silent, AssistantMoment.HOURS to R.string.assistant_moment_hours).map { it.first to stringResource(it.second) }, null, R.drawable.ic_schedule,
                    )
                    if (moment == AssistantMoment.HOURS) {
                        NavRow(stringResource(R.string.from), Labels.minuteOfDay(ctx, from), chevron = false) { edit = 3 }
                        NavRow(stringResource(R.string.until), Labels.minuteOfDay(ctx, until), chevron = false) { edit = 4 }
                    }
                    ChoiceRow(stringResource(R.string.assistant_after), s.assistantAfter, listOf(1, 3, 6, 10, 15, 20).map { it to Labels.seconds(ctx, it) }, stringResource(R.string.assistant_after_text), R.drawable.ic_notifications)
                    if (auto == AssistantAuto.CONTACTS || auto == AssistantAuto.EVERYONE) SwitchRow(stringResource(R.string.assistant_spares), s.assistantSpares, stringResource(R.string.assistant_spares_text), R.drawable.ic_star)
                }
            }
            val keyed = AiProvider.entries.filter { AiClient.count(it, counts) > 0 }
            Group(stringResource(R.string.assistant_who)) {
                val choices = listOf(AiProvider.NONE to stringResource(R.string.assistant_choose_app)) + keyed.map { it to name(it) }
                ChoiceRow(stringResource(R.string.assistant_mind), s.assistantMind, choices, stringResource(R.string.assistant_mind_text), R.drawable.ic_assistant, enabled = keyed.isNotEmpty())
                ChoiceRow(stringResource(R.string.assistant_writer), s.assistantWriter, choices, stringResource(R.string.assistant_writer_text), R.drawable.ic_notes, enabled = keyed.isNotEmpty())
                if (keyed.isNotEmpty() && AiProvider.GROQ !in keyed) NavRow(stringResource(R.string.assistant_groq_tip), stringResource(R.string.assistant_groq_tip_text), R.drawable.ic_ai) { nav.open(Dest.SET_AI) }
            }
            Group(stringResource(R.string.assistant_manner)) {
                ChoiceRow(stringResource(R.string.assistant_minutes), s.assistantMinutes, listOf(2, 3, 5, 10, 15).map { it to Labels.delay(ctx, it) }, null, R.drawable.ic_schedule)
                ChoiceRow(
                    stringResource(R.string.assistant_pace), s.assistantPace,
                    listOf(AssistantPace.QUICK to stringResource(R.string.assistant_pace_quick), AssistantPace.CALM to stringResource(R.string.assistant_pace_calm), AssistantPace.PATIENT to stringResource(R.string.assistant_pace_patient)),
                    stringResource(R.string.assistant_pace_text), R.drawable.ic_schedule,
                )
                SwitchRow(stringResource(R.string.assistant_beep), s.assistantBeep, stringResource(R.string.assistant_beep_text), R.drawable.ic_music)
                if ((mind.takeIf { it in keyed } ?: provider) == AiProvider.GEMINI) ChoiceRow(
                    stringResource(R.string.assistant_voice_choice), s.assistantVoice,
                    listOf(AssistantVoice.KORE to R.string.voice_1, AssistantVoice.AOEDE to R.string.voice_2, AssistantVoice.PUCK to R.string.voice_3, AssistantVoice.CHARON to R.string.voice_4).map { it.first to stringResource(it.second) },
                    stringResource(R.string.assistant_voice_choice_text), R.drawable.ic_voice,
                )
            }
            val mine = summaries.filter { it.assistant }.take(20)
            if (mine.isNotEmpty()) Group(stringResource(R.string.assistant_calls)) {
                mine.forEach { x ->
                    NavRow(x.name ?: Labels.number(x.number).ifBlank { stringResource(R.string.hidden_number) }, Labels.dayAndTime(ctx, x.startedAt) + "\n" + x.title.ifBlank { x.text }, R.drawable.ic_assistant) { nav.open(Dest.SUMMARY, x.callId) }
                }
            }
        }
    }
    if (consent) AiConsent({ consent = false }) { consent = false; s.aiConsentSeen.value = true; s.assistant.value = true }
    if (edit == 1) TextDialog(stringResource(R.string.assistant_name), name, stringResource(R.string.name), { edit = 0 }, stringResource(R.string.assistant_name_help)) { s.assistantName.value = it.trim().take(60) }
    if (edit == 2) TextDialog(stringResource(R.string.assistant_ask), question.ifBlank { stringResource(R.string.assistant_question) }, stringResource(R.string.message), { edit = 0 }, multiline = true) { s.assistantQuestion.value = it.trim().take(300) }
    if (edit == 3) TimeDialog(stringResource(R.string.from), from, { edit = 0 }) { s.assistantFrom.value = it }
    if (edit == 4) TimeDialog(stringResource(R.string.until), until, { edit = 0 }) { s.assistantUntil.value = it }
}

/** One call in a page: the few lines first, everything that was said under them. */
@Composable
fun SummaryPage(callId: String, nav: Navigator) {
    val ctx = LocalContext.current
    val caller = LocalCaller.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val row by produceState<Pair<Boolean, io.github.joynix28.dialer.data.SummaryRow?>>(false to null, callId) { Graph.db.summary(callId).collect { value = true to it } }
    val r = row.second
    if (r == null) {
        Page(stringResource(R.string.summary), onBack = nav::back) { p -> if (row.first) EmptyState(R.drawable.ic_ai, stringResource(R.string.summary_gone), stringResource(R.string.summary_gone_text), Modifier.padding(p)) }
        return
    }
    val s = remember(r.json) { runCatching { CallSummary.parse(r.json) }.getOrDefault(CallSummary(r.title, r.text)) }
    val who = r.name ?: Labels.number(r.number).ifBlank { stringResource(R.string.hidden_number) }
    val me = stringResource(R.string.me)
    val robot = stringResource(R.string.assistant)
    fun speaker(w: CallSummary.Who) = when (w) { CallSummary.Who.ME -> me; CallSummary.Who.OTHER -> who; CallSummary.Who.ASSISTANT -> robot; CallSummary.Who.UNKNOWN -> "" }
    val text = remember(s, who) {
        buildString {
            appendLine("$who, ${Labels.full(ctx, r.startedAt)}")
            if (s.title.isNotBlank()) appendLine(s.title)
            appendLine(s.summary)
            s.points.forEach { appendLine("- $it") }
            if (s.actions.isNotEmpty()) { appendLine(); appendLine(ctx.getString(R.string.summary_actions)); s.actions.forEach { appendLine("- $it") } }
            if (s.dates.isNotEmpty()) { appendLine(); s.dates.forEach { appendLine("- ${it.text}") } }
        }.trim()
    }
    Page(
        who, onBack = nav::back,
        actions = {
            IconAction(R.drawable.ic_content_copy, R.string.copy) { ctx.copy(text) }
            IconAction(R.drawable.ic_share, R.string.share) { ctx.open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)) }
        },
    ) { p ->
        GroupColumn(p) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
                SelectionContainer {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppIcon(if (r.assistant) R.drawable.ic_assistant else R.drawable.ic_ai, tint = Hue.ai, modifier = Modifier.size(20.dp))
                            Text(Labels.full(ctx, r.startedAt) + if (r.durationMs > 0) ", " + Labels.clock(r.durationMs / 1000) else "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (s.importance >= 2) Tag(stringResource(R.string.urgent), color = MaterialTheme.colorScheme.errorContainer, onColor = MaterialTheme.colorScheme.onErrorContainer)
                        }
                        if (s.title.isNotBlank()) Text(s.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                        if (s.summary.isNotBlank()) Text(s.summary, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (r.number.isNotBlank()) FilledTonalButton(onClick = { caller.call(r.number) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.call_back)) }
                if (r.number.isNotBlank()) FilledTonalButton(onClick = {
                    scope.launch {
                        val key = PhoneNumbers.key(r.number, Graph.sims.countryIso)
                        val old = withContext(Dispatchers.IO) { Graph.db.noteNow(key) }
                        Graph.db.setNote(key, listOf(old, s.summary).filter { it.isNotBlank() }.joinToString("\n"))
                        messages.show(ctx.getString(R.string.summary_noted))
                    }
                }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.summary_to_note)) }
            }
            if (s.points.isNotEmpty()) Group(stringResource(R.string.summary_points)) { s.points.forEach { Bullet(it, MaterialTheme.colorScheme.primary) } }
            if (s.actions.isNotEmpty()) Group(stringResource(R.string.summary_actions)) { s.actions.forEach { Bullet(it, Hue.ring) } }
            if (s.dates.isNotEmpty()) Group(stringResource(R.string.summary_dates)) {
                s.dates.forEach { d -> NavRow(d.text, if (d.start.isEmpty()) null else stringResource(R.string.add_to_calendar), R.drawable.ic_event, chevron = false, enabled = d.start.isNotEmpty()) { event(d, who)?.let { ctx.open(it) } } }
            }
            if (s.transcript.isNotEmpty()) Group(stringResource(R.string.transcript)) {
                SelectionContainer {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        s.transcript.forEach { t ->
                            Column {
                                val by = speaker(t.who)
                                if (by.isNotEmpty()) Text(by, style = MaterialTheme.typography.labelLarge, color = if (t.who == CallSummary.Who.OTHER) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(t.text, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
            Text(stringResource(R.string.summary_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            Group { NavRow(stringResource(R.string.summary_delete), null, R.drawable.ic_delete, danger = true, chevron = false) { scope.launch { Graph.db.deleteSummary(callId); nav.back() } } }
        }
    }
}

@Composable
private fun Bullet(text: String, color: Color) = Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    AppIcon(R.drawable.ic_check, tint = color, modifier = Modifier.padding(top = 2.dp).size(18.dp))
    Text(text, style = MaterialTheme.typography.bodyLarge)
}

private fun event(d: CallSummary.Moment, who: String): Intent? = runCatching {
    val day = d.start.length == 10
    val at = if (day) LocalDate.parse(d.start).atStartOfDay() else LocalDateTime.parse(d.start)
    val ms = at.atZone(if (day) java.time.ZoneOffset.UTC else ZoneId.systemDefault()).toInstant().toEpochMilli()
    Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE, d.text).putExtra(CalendarContract.Events.DESCRIPTION, who)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, ms).putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, day)
}.getOrNull()
