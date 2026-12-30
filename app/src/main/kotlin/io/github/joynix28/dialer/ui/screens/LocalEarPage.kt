// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import io.github.joynix28.dialer.ai.LocalEar
import io.github.joynix28.dialer.assistant.Tongues
import io.github.joynix28.dialer.core.EarModel
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.FeatureCard
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.OfflineCard
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.SwitchRow

/** Those Whisper writes well, besides the user's own. */
private val HEARD = listOf(
    "ar", "bg", "bn", "ca", "cs", "da", "de", "el", "en", "es", "et", "fa", "fi", "fr", "he", "hi", "hr", "hu", "id", "it", "ja", "ko", "lt", "lv", "ms", "nl", "no", "pl", "pt", "ro", "ru", "sk", "sl", "sr", "sv", "sw", "ta", "th", "tr", "uk", "ur", "vi", "zh",
)

/** Calls written down without anybody else: what it takes, which one, in which language. */
@Composable
fun LocalEarPage(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val on by s.ear.flow.collectAsStateWithLifecycle()
    val model by s.earModel.flow.collectAsStateWithLifecycle()
    val here by LocalEar.here.collectAsStateWithLifecycle()
    val state by LocalEar.state.collectAsStateWithLifecycle()
    val counts by Graph.keys.counts.collectAsStateWithLifecycle()
    var drop by remember { mutableStateOf<EarModel?>(null) }
    val ready = model in here

    Page(stringResource(R.string.ear_title), onBack = nav::back) { p ->
        GroupColumn(p) {
            if (here.isEmpty()) OfflineCard()
            FeatureCard(
                R.drawable.ic_ai, Hue.ai, stringResource(R.string.ear_on),
                stringResource(if (!LocalEar.possible) R.string.ear_impossible else if (!ready) R.string.ear_text else if (on) R.string.ear_ready else R.string.ear_off),
                on && ready, { s.ear.value = it }, enabled = LocalEar.possible && ready,
            )
            if (LocalEar.possible) Group(stringResource(R.string.ear_which)) {
                EarModel.entries.forEach { m -> ModelRow(m, m in here, m == model, state, { LocalEar.fetch(ctx, m) }, { LocalEar.stop(ctx) }, { s.earModel.value = m }) { drop = m } }
            }
            Group {
                val known = remember { Tongues.known(ctx) }
                val names = remember { (known + (HEARD - known.toSet()).sortedBy { Tongues.name(ctx, it) }).map { it to Tongues.name(ctx, it) } }
                ChoiceRow(stringResource(R.string.ear_language), s.earLanguage, listOf("" to stringResource(R.string.ear_any)) + names, null, R.drawable.ic_languages)
                if (AiClient.keyed(counts)) SwitchRow(stringResource(R.string.ear_then), s.earThenAi, stringResource(R.string.ear_then_text), R.drawable.ic_notes)
                InfoRow(stringResource(R.string.ear_know), stringResource(R.string.ear_know_text), R.drawable.ic_info)
            }
        }
    }
    drop?.let { m -> ConfirmDialog(stringResource(R.string.ear_drop), stringResource(R.string.ear_drop_text), stringResource(R.string.delete), danger = true, onDismiss = { drop = null }) { drop = null; LocalEar.drop(ctx, m) } }
}

@Composable
private fun ModelRow(m: EarModel, here: Boolean, picked: Boolean, state: LocalEar.State, onFetch: () -> Unit, onStop: () -> Unit, onPick: () -> Unit, onDrop: () -> Unit) {
    val ctx = LocalContext.current
    val part = (state as? LocalEar.State.Fetching)?.takeIf { it.model == m }?.part
    val failed = (state as? LocalEar.State.Failed)?.takeIf { it.model == m }
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(when (m) { EarModel.LIGHT -> R.string.ear_light; EarModel.GOOD -> R.string.ear_good; EarModel.BEST -> R.string.ear_best }), style = MaterialTheme.typography.bodyLarge)
                Text(
                    Labels.size(m.mega * 1_000_000L, ctx) + ". " + stringResource(when (m) { EarModel.LIGHT -> R.string.ear_light_text; EarModel.GOOD -> R.string.ear_good_text; EarModel.BEST -> R.string.ear_best_text }),
                    style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
                )
            }
            when {
                part != null -> IconAction(R.drawable.ic_close, R.string.cancel, onClick = onStop)
                here -> Row(verticalAlignment = Alignment.CenterVertically) { IconAction(R.drawable.ic_delete, R.string.delete, onClick = onDrop); RadioButton(picked, onPick) }
                else -> FilledTonalButton(onFetch, enabled = state !is LocalEar.State.Fetching) { AppIcon(R.drawable.ic_download, stringResource(R.string.ear_get)) }
            }
        }
        if (part != null) {
            LinearProgressIndicator({ part }, Modifier.fillMaxWidth().padding(end = 6.dp))
            Text(stringResource(R.string.ear_getting, Labels.percent(ctx, part)), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
        }
        if (failed != null) Text(stringResource(if (failed.broken) R.string.ear_broken else R.string.ear_cut), style = MaterialTheme.typography.bodyMedium, color = c.error)
    }
}
