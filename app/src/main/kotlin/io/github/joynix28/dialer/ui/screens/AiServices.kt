// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.ai.Door
import io.github.joynix28.dialer.ai.Doors
import io.github.joynix28.dialer.ai.Keys
import io.github.joynix28.dialer.core.AiProvider
import io.github.joynix28.dialer.system.Net
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Check
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.WhileSeen
import io.github.joynix28.dialer.ui.components.rememberOffline
import io.github.joynix28.dialer.ui.open
import kotlin.math.ceil
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Several services, several keys each: the one on top is asked first, the next ones step in when it cannot answer. */
@Composable
internal fun AiServices() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val s = Graph.settings
    val first by s.aiProvider.flow.collectAsStateWithLifecycle()
    val counts by Graph.keys.counts.collectAsStateWithLifecycle()
    val said by Doors.said.collectAsStateWithLifecycle()
    val offline = rememberOffline()
    val tried by s.aiTried.flow.collectAsStateWithLifecycle()
    // Resting times run down while the page is open.
    var tick by remember { mutableIntStateOf(0) }
    WhileSeen { while (true) { delay(1_000); tick++ } }
    val busy = remember { mutableStateMapOf<Door, Boolean>() }
    var remove by remember { mutableStateOf<Door?>(null) }
    val used = remember(counts, first) { Doors.services(first).filter { AiClient.count(it, counts) > 0 } }

    fun test(d: Door) {
        if (busy[d] == true || Net.missing()) return
        busy[d] = true
        scope.launch { runCatching { Doors.test(d) }; s.aiTried.value = (s.aiTried.value + "$d").distinct(); busy.remove(d) }
    }
    // A key nobody has tried yet: the answer should be there before the question.
    LaunchedEffect(counts, offline) { if (!offline) Doors.all().forEach { d -> if ("$d" !in s.aiTried.value) test(d) } }

    if (used.isNotEmpty()) Group(stringResource(R.string.ai_services)) {
        used.forEachIndexed { n, p ->
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = if (n == 0) 6.dp else 14.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name(p), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
                if (n == 0) Text(stringResource(if (used.size > 1) R.string.ai_first else R.string.ai_alone), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 12.dp))
                else TextButton({ s.aiProvider.value = p }) { Text(stringResource(R.string.ai_make_first)) }
            }
            repeat(AiClient.count(p, counts)) { i ->
                val d = Door(p.name, i)
                val x = said[d]
                val rest = tick.let { Doors.rest(d) }
                KeyLine(
                    when { busy[d] == true -> Check.WAIT; x == null -> if ("$d" in tried) Check.YES else Check.MAYBE; x.why == null -> Check.YES; x.why.passing -> Check.MAYBE; else -> Check.NO },
                    stringResource(R.string.ai_key_n, i + 1),
                    when {
                        busy[d] == true -> stringResource(R.string.ai_checking)
                        x?.why != null -> why(ctx, x.why) + if (x.why.passing && rest > 0) "\n" + stringResource(R.string.ai_back_in, wait(rest)) else ""
                        else -> stringResource(if (x == null && "$d" !in tried) R.string.ai_key_saved else R.string.ai_works)
                    },
                    { test(d) },
                ) { remove = d }
            }
        }
    }
    AddKey(used.isEmpty(), counts) { p, d -> if (used.isEmpty()) s.aiProvider.value = p; s.aiAutoSummary.value = s.aiAutoSummary.value || used.isEmpty(); s.aiTried.value = s.aiTried.value - "$d"; Doors.forget(p); test(d) }
    remove?.let { d ->
        ConfirmDialog(stringResource(R.string.ai_remove_ask, name(AiProvider.valueOf(d.service)), d.key + 1), stringResource(R.string.ai_remove_text), stringResource(R.string.ai_key_remove), danger = true, onDismiss = { remove = null }) {
            remove = null
            val p = AiProvider.valueOf(d.service)
            names(p).forEach { Graph.keys.remove(it, d.key) }
            // The next keys moved up by one: what is known of them no longer has the right number.
            s.aiTried.value = s.aiTried.value.filterNot { it.startsWith(d.service + "#") }
            Doors.forget(p)
            messages.show(ctx.getString(R.string.ai_removed))
        }
    }
}

private fun names(p: AiProvider): List<Keys.Name> = when (p) {
    AiProvider.NONE -> emptyList()
    AiProvider.GEMINI -> listOf(Keys.Name.GEMINI)
    AiProvider.GROQ -> listOf(Keys.Name.GROQ)
    AiProvider.MISTRAL -> listOf(Keys.Name.MISTRAL)
    AiProvider.GROK -> listOf(Keys.Name.GROK)
    AiProvider.CLOUDFLARE -> listOf(Keys.Name.CLOUDFLARE_ACCOUNT, Keys.Name.CLOUDFLARE_TOKEN)
}

private fun wait(ms: Long): String = if (ms < 60_000) "${ceil(ms / 1000.0).toInt()} s" else "${ceil(ms / 60_000.0).toInt()} min"

@Composable
private fun KeyLine(state: Check, title: String, text: String, onTest: () -> Unit, onRemove: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(when (state) { Check.YES -> c.primary; Check.NO -> c.error; else -> c.surfaceContainerHighest }), contentAlignment = Alignment.Center) {
            when (state) {
                Check.WAIT -> CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp)
                Check.YES -> AppIcon(R.drawable.ic_check, tint = c.onPrimary, modifier = Modifier.size(16.dp))
                Check.NO -> AppIcon(R.drawable.ic_close, tint = c.onError, modifier = Modifier.size(16.dp))
                Check.MAYBE -> AppIcon(R.drawable.ic_schedule, tint = c.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
        Row {
            IconAction(R.drawable.ic_replay, R.string.ai_test, enabled = state != Check.WAIT, onClick = onTest)
            IconAction(R.drawable.ic_delete, R.string.ai_key_remove, onClick = onRemove)
        }
    }
}

/** Paste, and it is recognised; the rare one that is not only asks whose it is. */
@Composable
private fun AddKey(none: Boolean, counts: Map<Keys.Name, Int>, onAdded: (AiProvider, Door) -> Unit) {
    val ctx = LocalContext.current
    val messages = LocalMessages.current
    // Never kept in saved state: a key does not belong in a bundle.
    var typed by remember { mutableStateOf("") }
    var account by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf(AiProvider.GEMINI) }
    var consent by remember { mutableStateOf(false) }
    val p = AiClient.owner(typed) ?: picked
    val here = AiClient.count(p, counts)
    val whole = typed.isNotBlank() && (p != AiProvider.CLOUDFLARE || account.isNotBlank())

    fun save() {
        if (!whole || Net.missing()) return
        if (!Graph.settings.aiConsentSeen.value) { consent = true; return }
        val k = Graph.keys
        val r = if (p == AiProvider.CLOUDFLARE) {
            // Two halves of one key: both or none. One account may hold several tokens.
            when {
                here >= Keys.MOST -> Keys.Added.FULL
                k.set(Keys.Name.CLOUDFLARE_ACCOUNT, account, here) && k.set(Keys.Name.CLOUDFLARE_TOKEN, typed, here) -> Keys.Added.YES
                else -> Keys.Added.REFUSED
            }
        } else k.add(names(p).single(), typed)
        when (r) {
            Keys.Added.YES -> { typed = ""; account = ""; onAdded(p, Door(p.name, here)) }
            Keys.Added.TWICE -> messages.show(ctx.getString(R.string.ai_key_twice))
            Keys.Added.FULL -> messages.show(ctx.getString(R.string.ai_key_full, name(p), Keys.MOST))
            Keys.Added.REFUSED -> messages.show(ctx.getString(R.string.save_failed))
        }
    }

    Group(stringResource(if (none) R.string.ai_your_key else R.string.ai_add)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AiProvider.entries.filter { it != AiProvider.NONE }.forEach { x -> Chip(name(x).removePrefix("Google ").removeSuffix(" Workers AI").removeSuffix(" (xAI)"), p == x) { picked = x } }
            }
            Text(
                stringResource(when (p) { AiProvider.GROQ -> R.string.ai_groq_text; AiProvider.MISTRAL -> R.string.ai_mistral_text; AiProvider.CLOUDFLARE -> R.string.ai_cloudflare_text; AiProvider.GROK -> R.string.ai_grok_text; else -> R.string.ai_gemini_text }),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AnimatedVisibility(p == AiProvider.CLOUDFLARE) {
                OutlinedTextField(
                    account, { account = it }, label = { Text(stringResource(R.string.ai_account)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                )
            }
            OutlinedTextField(
                typed, { typed = it }, label = { Text(stringResource(if (p == AiProvider.CLOUDFLARE) R.string.ai_token else R.string.ai_key_paste)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                // The keyboard covers the button below: this one stays in sight.
                trailingIcon = if (!whole) null else ({ IconAction(R.drawable.ic_check, R.string.ai_key_save) { save() } }),
                visualTransformation = PasswordVisualTransformation(), supportingText = { Text(stringResource(R.string.ai_key_safe)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { save() }),
            )
            if (whole) Button(onClick = ::save, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.ai_key_save)) }
        }
        NavRow(stringResource(R.string.ai_key_get), keyPage(p).removePrefix("https://"), R.drawable.ic_link) { ctx.open(Intent(Intent.ACTION_VIEW, Uri.parse(keyPage(p)))) }
        if (!none) Text(
            stringResource(R.string.ai_backup_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
    if (consent) AiConsent({ consent = false }) { consent = false; Graph.settings.aiConsentSeen.value = true; save() }
}
