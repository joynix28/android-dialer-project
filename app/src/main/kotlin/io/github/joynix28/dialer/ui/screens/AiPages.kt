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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.ai.AiException
import io.github.joynix28.dialer.ai.CallSummary
import io.github.joynix28.dialer.ai.Keys
import io.github.joynix28.dialer.core.AiProvider
import io.github.joynix28.dialer.core.AssistantAuto
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.LocalCaller
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.IconTile
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.RadioRow
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.Tag
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.copy
import io.github.joynix28.dialer.ui.open
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private fun name(p: AiProvider) = when (p) { AiProvider.NONE -> ""; AiProvider.GEMINI -> "Google Gemini"; AiProvider.GROQ -> "Groq"; AiProvider.CLOUDFLARE -> "Cloudflare Workers AI" }
private fun keyPage(p: AiProvider) = when (p) {
    AiProvider.GROQ -> "https://console.groq.com/keys"
    AiProvider.CLOUDFLARE -> "https://dash.cloudflare.com/profile/api-tokens"
    else -> "https://aistudio.google.com/apikey"
}

/** Which service thinks, with whose key, and what is sent to it. */
@Composable
fun AiPage(nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = Graph.settings
    val provider by s.aiProvider.flow.collectAsStateWithLifecycle()
    val known by Graph.keys.known.collectAsStateWithLifecycle()
    val seen by s.aiConsentSeen.flow.collectAsStateWithLifecycle()
    var wanted by rememberSaveable { mutableStateOf<AiProvider?>(null) }
    var ask by rememberSaveable { mutableStateOf<Keys.Name?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember(provider) { mutableStateOf<String?>(null) }
    val ready = AiClient.ready(provider, known)

    Page(stringResource(R.string.set_ai), onBack = nav::back) { p ->
        GroupColumn(p) {
            Text(stringResource(R.string.ai_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            Group(stringResource(R.string.ai_provider)) {
                RadioRow(stringResource(R.string.ai_none), provider == AiProvider.NONE, null) { s.aiProvider.value = AiProvider.NONE }
                listOf(AiProvider.GEMINI to R.string.ai_gemini_text, AiProvider.GROQ to R.string.ai_groq_text, AiProvider.CLOUDFLARE to R.string.ai_cloudflare_text).forEach { (x, t) ->
                    RadioRow(name(x), provider == x, stringResource(t)) { if (seen) s.aiProvider.value = x else wanted = x }
                }
            }
            if (provider != AiProvider.NONE) Group(stringResource(R.string.ai_key)) {
                @Composable fun key(n: Keys.Name, label: Int) = NavRow(stringResource(label), stringResource(if (n in known) R.string.ai_key_saved else R.string.ai_key_none), R.drawable.ic_key, chevron = false) { ask = n }
                when (provider) {
                    AiProvider.CLOUDFLARE -> { key(Keys.Name.CLOUDFLARE_ACCOUNT, R.string.ai_account); key(Keys.Name.CLOUDFLARE_TOKEN, R.string.ai_token) }
                    AiProvider.GROQ -> key(Keys.Name.GROQ, R.string.ai_your_key)
                    else -> key(Keys.Name.GEMINI, R.string.ai_your_key)
                }
                NavRow(stringResource(R.string.ai_key_get), keyPage(provider).removePrefix("https://"), R.drawable.ic_link) { ctx.open(Intent(Intent.ACTION_VIEW, Uri.parse(keyPage(provider)))) }
                InfoRow(stringResource(R.string.ai_test), result ?: stringResource(R.string.ai_test_text), R.drawable.ic_check) {
                    if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    else FilledTonalButton(enabled = ready, onClick = {
                        busy = true
                        scope.launch {
                            result = runCatching { ctx.getString(R.string.ai_test_ok, AiClient.current()!!.test()) }.getOrElse { t -> AiException.of(t).let { e -> ctx.getString(e.kind.text) + if (e.detail.isBlank()) "" else " (${e.detail})" } }
                            busy = false
                        }
                    }) { Text(stringResource(R.string.test)) }
                }
            }
            Group(stringResource(R.string.ai_uses)) {
                SwitchRow(stringResource(R.string.ai_auto), s.aiAutoSummary, stringResource(R.string.ai_auto_text), R.drawable.ic_ai, enabled = ready)
                NavRow(stringResource(R.string.assistant), stringResource(R.string.assistant_text), R.drawable.ic_assistant) { nav.open(Dest.SET_ASSISTANT) }
            }
            Group { InfoRow(stringResource(R.string.ai_privacy), stringResource(R.string.ai_privacy_text), R.drawable.ic_lock) }
        }
    }
    wanted?.let { w -> AiConsent({ wanted = null }) { wanted = null; s.aiConsentSeen.value = true; s.aiProvider.value = w } }
    ask?.let { n ->
        TextDialog(
            stringResource(if (n == Keys.Name.CLOUDFLARE_ACCOUNT) R.string.ai_account else R.string.ai_your_key), "", stringResource(R.string.ai_key), { ask = null }, stringResource(R.string.ai_key_help),
            keyboard = KeyboardType.Password, validate = { true },
        ) { v -> Graph.keys.set(n, v); result = null }
    }
}

/** What leaves the phone, to whom, and what the law asks. Before the first use, never again. */
@Composable
fun AiConsent(onDismiss: () -> Unit, onAccept: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, icon = { AppIcon(R.drawable.ic_ai) }, title = { Text(stringResource(R.string.ai_consent_title)) }, text = { Text(stringResource(R.string.ai_consent_text)) },
    confirmButton = { TextButton(onClick = onAccept) { Text(stringResource(R.string.understood)) } }, dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
)

/** The assistant that answers calls. */
@Composable
fun AssistantPage(nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = Graph.settings
    val on by s.assistant.flow.collectAsStateWithLifecycle()
    val provider by s.aiProvider.flow.collectAsStateWithLifecycle()
    val known by Graph.keys.known.collectAsStateWithLifecycle()
    val proven by s.assistantProven.flow.collectAsStateWithLifecycle()
    val name by s.assistantName.flow.collectAsStateWithLifecycle()
    val question by s.assistantQuestion.flow.collectAsStateWithLifecycle()
    val summaries by Graph.db.summaries.collectAsStateWithLifecycle(emptyList())
    var edit by rememberSaveable { mutableStateOf(0) }
    var consent by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    val ready = AiClient.ready(provider, known)
    fun check() {
        busy = true
        scope.launch {
            val probe = withContext(Dispatchers.IO) {
                if (!Graph.recorder.privilegedSupported || ShizukuWatch.state(ctx, 1_500) != ShizukuWatch.State.READY) return@withContext null
                Graph.recorder.shizuku.recompute()
                withTimeoutOrNull(5_000) { Graph.recorder.shizuku.service.first { it != null } }?.let { x -> runCatching { x.bridgeProbe() to x.bridgeInfo() }.getOrNull() }
            }
            result = when {
                probe == null -> ctx.getString(R.string.assistant_no_shizuku)
                probe.first == 1 -> { s.assistantRefused.value = ""; ctx.getString(R.string.assistant_probe_yes) }
                else -> ctx.getString(R.string.assistant_probe_no) + probe.second?.let { " ($it)" }.orEmpty()
            }
            busy = false
        }
    }

    Page(stringResource(R.string.assistant), onBack = nav::back) { p ->
        GroupColumn(p) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    IconTile(R.drawable.ic_assistant, Hue.ai, 44.dp)
                    Text(stringResource(R.string.assistant_intro), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Group {
                SwitchRow(stringResource(R.string.assistant_on), on, stringResource(if (ready) R.string.assistant_on_text else R.string.assistant_needs_ai), R.drawable.ic_assistant, enabled = ready || on) { v ->
                    if (v && !s.aiConsentSeen.value) consent = true else s.assistant.value = v
                }
                if (!ready) NavRow(stringResource(R.string.set_ai), stringResource(R.string.set_ai_text), R.drawable.ic_ai) { nav.open(Dest.SET_AI) }
                NavRow(stringResource(R.string.assistant_demo), stringResource(R.string.assistant_demo_text), R.drawable.ic_play_arrow) { nav.open(Dest.DEMO) }
                InfoRow(stringResource(R.string.assistant_check), result ?: stringResource(if (proven == android.os.Build.FINGERPRINT) R.string.assistant_proven else R.string.assistant_check_text), R.drawable.ic_bolt) {
                    if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp) else FilledTonalButton(onClick = ::check) { Text(stringResource(R.string.test)) }
                }
            }
            Group(stringResource(R.string.assistant_says)) {
                Text(
                    "« " + (if (name.isBlank()) stringResource(R.string.assistant_hello) else stringResource(R.string.assistant_hello_name, name)) + " " + question.ifBlank { stringResource(R.string.assistant_question) } + " »",
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
                NavRow(stringResource(R.string.assistant_name), name.ifBlank { stringResource(R.string.none) }, R.drawable.ic_person) { edit = 1 }
                NavRow(stringResource(R.string.assistant_ask), question.ifBlank { stringResource(R.string.assistant_question) }, R.drawable.ic_message) { edit = 2 }
                InfoRow(stringResource(R.string.assistant_fixed), stringResource(R.string.assistant_fixed_text), R.drawable.ic_lock)
            }
            Group(stringResource(R.string.assistant_when)) {
                ChoiceRow(
                    stringResource(R.string.assistant_auto), s.assistantAuto,
                    listOf(AssistantAuto.NEVER to stringResource(R.string.assistant_auto_never), AssistantAuto.SUSPICIOUS to stringResource(R.string.assistant_auto_suspicious), AssistantAuto.UNKNOWN to stringResource(R.string.assistant_auto_unknown)),
                    stringResource(if (proven == android.os.Build.FINGERPRINT) R.string.assistant_auto_text else R.string.assistant_auto_locked), R.drawable.ic_autostart, enabled = proven == android.os.Build.FINGERPRINT,
                )
                ChoiceRow(stringResource(R.string.assistant_minutes), s.assistantMinutes, listOf(2, 3, 5, 10).map { it to Labels.delay(ctx, it) }, null, R.drawable.ic_schedule)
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
                        Text(s.summary, style = MaterialTheme.typography.bodyLarge)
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
