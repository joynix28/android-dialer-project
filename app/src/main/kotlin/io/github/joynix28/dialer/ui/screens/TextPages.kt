// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.Manifest
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.assistant.PhoneEar
import io.github.joynix28.dialer.assistant.Tongues
import io.github.joynix28.dialer.assistant.Voice
import io.github.joynix28.dialer.core.Languages
import io.github.joynix28.dialer.core.RingButton
import io.github.joynix28.dialer.core.Speaker
import io.github.joynix28.dialer.core.Writer
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.call.phrases
import io.github.joynix28.dialer.ui.components.Check
import io.github.joynix28.dialer.ui.components.CheckLine
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.FeatureCard
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.ShizukuGap
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberOffline
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.components.rememberShizuku
import java.text.Collator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Who speaks and who writes: the phone alone, or the user's AI service. Also shown during a call. */
@Composable
fun TextChoices(onWriter: (Writer) -> Unit) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val speaker by s.textSpeaker.flow.collectAsStateWithLifecycle()
    val writer by s.textWriter.flow.collectAsStateWithLifecycle()
    val counts by Graph.keys.counts.collectAsStateWithLifecycle()
    val ready = AiClient.keyed(counts) && !rememberOffline()
    /** What waits for the user's consent. */
    var wait by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun ai(go: () -> Unit) { if (s.aiConsentSeen.value) go() else wait = go }
    val mic = rememberPermissionRequest { onWriter(Writer.PHONE) }
    ChoiceRow(
        stringResource(R.string.text_speaker), if (ready) speaker else Speaker.PHONE, listOfNotNull(Speaker.PHONE to stringResource(R.string.text_by_phone), (Speaker.AI to stringResource(R.string.text_by_ai)).takeIf { ready }),
        stringResource(if (speaker == Speaker.AI && ready) R.string.text_speaker_ai else R.string.text_speaker_phone), R.drawable.ic_voice,
    ) { v -> if (v == Speaker.AI) ai { s.textSpeaker.value = v } else s.textSpeaker.value = v }
    ChoiceRow(
        stringResource(R.string.text_writer), if (writer == Writer.AI && !ready) Writer.NONE else writer,
        listOfNotNull(Writer.NONE to stringResource(R.string.text_writer_none), Writer.PHONE to stringResource(R.string.text_by_phone), (Writer.AI to stringResource(R.string.text_by_ai)).takeIf { ready }),
        stringResource(when (writer) { Writer.NONE -> R.string.text_writer_none_text; Writer.PHONE -> R.string.text_writer_phone; Writer.AI -> if (ready) R.string.text_writer_ai else R.string.text_no_ai }), R.drawable.ic_notes,
    ) { v ->
        when {
            v == Writer.AI -> ai { onWriter(v) }
            v == Writer.PHONE && !Health.granted(ctx, Manifest.permission.RECORD_AUDIO) -> mic(listOf(Manifest.permission.RECORD_AUDIO))
            else -> onWriter(v)
        }
    }
    wait?.let { go -> AiConsent({ wait = null }) { wait = null; s.aiConsentSeen.value = true; go() } }
}

/** Typing instead of talking: what it needs, who speaks, who writes, and the sentences always at hand. */
@Composable
fun TextPage(nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = Graph.settings
    val on by s.textCall.flow.collectAsStateWithLifecycle()
    val writer by s.textWriter.flow.collectAsStateWithLifecycle()
    val hello by s.textHello.flow.collectAsStateWithLifecycle()
    val helloOwn by s.textHelloOwn.flow.collectAsStateWithLifecycle()
    val name by s.assistantName.flow.collectAsStateWithLifecycle()
    val provenOn by s.assistantProven.flow.collectAsStateWithLifecycle()
    val refusedOn by s.assistantRefused.flow.collectAsStateWithLifecycle()
    val own by s.textPhrases.flow.collectAsStateWithLifecycle()
    val ticked by s.languages.flow.collectAsStateWithLifecycle()
    val first by s.languageFirst.flow.collectAsStateWithLifecycle()
    val counts by Graph.keys.counts.collectAsStateWithLifecycle()
    val shizuku = rememberShizuku()
    val offline = rememberOffline()
    val possible = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val proven = provenOn == Build.FINGERPRINT
    val refused = refusedOn == Build.FINGERPRINT
    val known = remember(ticked, first) { Tongues.known(ctx) }
    val list = own.ifEmpty { phrases(ctx) }
    var speaking by remember { mutableStateOf(false) }
    var voice by remember { mutableStateOf<Boolean?>(null) }
    /** Phrase being edited, -1 for a new one, -2 for none, -3 for the first sentence, -4 for the name. */
    var edit by rememberSaveable { mutableIntStateOf(-2) }

    Page(stringResource(R.string.text_call), onBack = nav::back) { p ->
        GroupColumn(p) {
            if (possible) ShizukuGap(shizuku, R.string.text_gap) { nav.open(Dest.SHIZUKU) }
            FeatureCard(
                R.drawable.ic_keyboard, Hue.assistant, stringResource(R.string.text_call), stringResource(if (!possible) R.string.assistant_needs_13 else if (refused) R.string.text_no_phone else R.string.text_intro),
                on && possible && !refused,
                { v ->
                    // A phone that cannot write speech down says it here, not during the first call.
                    if (v && !on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && s.textWriter.value == Writer.PHONE && PhoneEar.kind(ctx) == PhoneEar.Kind.NONE) s.textWriter.value = Writer.NONE
                    s.textCall.value = v
                    // Somebody who chose their own buttons has to find this one too.
                    if (v && RingButton.TEXT.name !in s.ringButtons.value) s.ringButtons.value += RingButton.TEXT.name
                },
                enabled = possible && !refused,
            )
            Group(stringResource(R.string.assistant_needs)) {
                CheckLine(
                    when (shizuku) { null -> Check.WAIT; ShizukuWatch.State.READY -> Check.YES; else -> Check.NO }, stringResource(R.string.shizuku), shizuku?.let { stringResource(it.text) },
                    if (shizuku == null || shizuku == ShizukuWatch.State.READY) null else stringResource(R.string.open),
                ) { nav.open(Dest.SHIZUKU) }
                CheckLine(
                    if (speaking) Check.WAIT else when (voice) { null -> Check.MAYBE; true -> Check.YES; false -> Check.NO }, stringResource(R.string.text_voice), stringResource(if (voice == false) R.string.text_no_voice else R.string.text_voice_text),
                    if (speaking) null else stringResource(R.string.play),
                ) { speaking = true; scope.launch { voice = Graph.text.preview(); speaking = false } }
                CheckLine(
                    if (proven) Check.YES else if (refused) Check.NO else Check.MAYBE, stringResource(R.string.assistant_check), stringResource(if (proven) R.string.assistant_proven else if (refused) R.string.assistant_no_phone else R.string.assistant_check_text),
                    if (refused || proven) stringResource(R.string.retry) else null,
                ) { Graph.assistant.tryAgain() }
            }
            Group(stringResource(R.string.text_who)) {
                TextChoices { s.textWriter.value = it }
                if (!AiClient.keyed(counts) || offline) NavRow(stringResource(if (offline) R.string.net_stopped else R.string.text_add_ai), stringResource(R.string.text_add_ai_text), R.drawable.ic_ai, enabled = !offline) { nav.open(Dest.SET_AI) }
                NavRow(stringResource(R.string.languages), known.joinToString(", ") { Tongues.name(ctx, it) }, R.drawable.ic_languages) { nav.open(Dest.LANGUAGES) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && writer != Writer.AI) PhoneWords(known)
            Group(stringResource(R.string.text_first)) {
                SwitchRow(stringResource(R.string.text_hello), s.textHello, stringResource(R.string.text_hello_text), R.drawable.ic_message)
                if (hello) {
                    NavRow(stringResource(R.string.text_hello_words), stringResource(R.string.quoted, remember(helloOwn, name, writer, known) { Graph.text.greeting() }), R.drawable.ic_edit) { edit = -3 }
                    if (helloOwn.isBlank()) NavRow(stringResource(R.string.assistant_name), name.ifBlank { stringResource(R.string.none) }, R.drawable.ic_person) { edit = -4 }
                }
            }
            Group(stringResource(R.string.text_during)) {
                SwitchRow(stringResource(R.string.text_loud), s.textLoud, stringResource(R.string.text_loud_text), R.drawable.ic_volume_up)
                SwitchRow(stringResource(R.string.text_beep), s.textBeep, stringResource(R.string.text_beep_text), R.drawable.ic_music)
                SwitchRow(stringResource(R.string.text_keep), s.textKeep, stringResource(R.string.text_keep_text), R.drawable.ic_history)
            }
            Group(stringResource(R.string.text_phrases)) {
                list.forEachIndexed { i, r ->
                    Row(Modifier.fillMaxWidth().clickableRow { edit = i }.heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(r, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                        if (list.size > 1) IconAction(R.drawable.ic_close, R.string.remove) { s.textPhrases.value = list - r }
                    }
                }
                if (list.size < 20) NavRow(stringResource(R.string.text_phrase_add), null, R.drawable.ic_add, chevron = false) { edit = -1 }
            }
        }
    }
    if (edit >= -1) TextDialog(stringResource(if (edit < 0) R.string.text_phrase_add else R.string.reply_edit), list.getOrNull(edit).orEmpty(), stringResource(R.string.message), { edit = -2 }, multiline = true, validate = { it.isNotBlank() }) { t ->
        val clean = t.trim().replace('\n', ' ').take(300)
        s.textPhrases.value = (if (edit < 0) list + clean else list.toMutableList().also { if (edit in it.indices) it[edit] = clean }).distinct()
        edit = -2
    }
    if (edit == -3) TextDialog(stringResource(R.string.text_hello_words), Graph.text.greeting(), stringResource(R.string.message), { edit = -2 }, stringResource(R.string.text_hello_help), multiline = true) { t ->
        // Emptied, or left as it was: the app's own, which follows the language and the settings.
        val clean = t.trim().replace('\n', ' ').take(400)
        if (clean != Graph.text.greeting()) s.textHelloOwn.value = clean
        edit = -2
    }
    if (edit == -4) TextDialog(stringResource(R.string.assistant_name), name, stringResource(R.string.name), { edit = -2 }, stringResource(R.string.assistant_name_help)) { s.assistantName.value = it.trim().take(60) }
}

/** What the phone can write down by itself, language by language. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun PhoneWords(known: List<String>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val resumed = rememberResumeCount()
    var again by remember { mutableIntStateOf(0) }
    val kind = remember(resumed) { PhoneEar.kind(ctx) }
    val states by produceState<Map<String, PhoneEar.Has>?>(null, known, resumed, again) {
        if (kind == PhoneEar.Kind.NONE) return@produceState
        value = known.associateWith { PhoneEar.has(ctx, it) }
    }
    Group(stringResource(R.string.text_words)) {
        if (kind == PhoneEar.Kind.NONE) CheckLine(Check.NO, stringResource(R.string.text_words_none), stringResource(R.string.text_no_ear))
        else known.forEach { l ->
            val h = states?.get(l)
            CheckLine(
                when (h) { null, PhoneEar.Has.COMING -> Check.WAIT; PhoneEar.Has.YES -> Check.YES; PhoneEar.Has.UNKNOWN -> Check.MAYBE; else -> Check.NO }, Tongues.name(ctx, l),
                when (h) {
                    null -> null
                    PhoneEar.Has.YES -> stringResource(if (kind == PhoneEar.Kind.LOCAL) R.string.text_words_yes else R.string.text_words_other)
                    PhoneEar.Has.TO_DOWNLOAD -> stringResource(R.string.text_words_get)
                    PhoneEar.Has.COMING -> stringResource(R.string.text_words_coming)
                    PhoneEar.Has.NO -> stringResource(R.string.text_words_no)
                    PhoneEar.Has.UNKNOWN -> stringResource(R.string.text_words_unknown)
                },
                if (h == PhoneEar.Has.TO_DOWNLOAD) stringResource(R.string.text_words_load) else null,
            ) { scope.launch { PhoneEar.download(ctx, l); delay(1_500); again++ } }
        }
    }
}

/** The languages heard and spoken in calls, by the assistant as well as by the typed voice. */
@Composable
fun LanguagesPage(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val ticked by s.languages.flow.collectAsStateWithLifecycle()
    val first by s.languageFirst.flow.collectAsStateWithLifecycle()
    val known = remember(ticked, first) { Tongues.known(ctx) }
    // In the order they had when the page opened: a row that jumps away under the finger is a wrong tap.
    val order = remember { val by = Collator.getInstance(ctx.resources.configuration.locales[0]); known + (Languages.all - known.toSet()).sortedWith { a, b -> by.compare(Tongues.name(ctx, a), Tongues.name(ctx, b)) } }
    val voices by produceState<Map<String, Boolean?>>(emptyMap(), known) { val v = Voice(ctx.applicationContext); try { for (l in known) { value = value + (l to v.has(Tongues.locale(ctx, l))) } } finally { v.close() } }
    Page(stringResource(R.string.languages), onBack = nav::back) { p ->
        GroupColumn(p) {
            Text(stringResource(R.string.languages_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            Group {
                SwitchRow(stringResource(R.string.languages_auto), ticked.isEmpty(), stringResource(R.string.languages_auto_text), R.drawable.ic_languages) { s.languages.value = if (it) emptyList() else known }
                if (known.size > 1) ChoiceRow(stringResource(R.string.languages_first), known.first(), known.map { it to Tongues.name(ctx, it) }, stringResource(R.string.languages_first_text), R.drawable.ic_message) { s.languageFirst.value = it }
            }
            Group(stringResource(R.string.languages_all)) {
                order.forEach { l ->
                    val on = l in known
                    SwitchRow(Tongues.name(ctx, l), on, if (on && voices[l] == false) stringResource(R.string.languages_no_voice) else null) { v ->
                        // The last one stays: a conversation needs a language.
                        s.languages.value = if (v) known + l else (known - l).ifEmpty { known }
                    }
                }
            }
        }
    }
}
