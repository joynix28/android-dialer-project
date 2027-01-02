// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.voice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ui.call.GlassChip
import io.github.joynix28.dialer.ui.components.taps

/** Protector has the user's voice signed: said in the call itself, with the way back at hand for when the other person hears nothing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignedChip() {
    val on by VoiceCall.signs.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    if (!on) return
    val ctx = LocalContext.current
    GlassChip(R.drawable.ic_shield, stringResource(R.string.sg_on), on = true) { open = true }
    if (open) ModalBottomSheet(modifier = Modifier.taps(), onDismissRequest = { open = false }) {
        val now by VoiceCall.now.collectAsStateWithLifecycle()
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.sg_title), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.sg_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(if (now.sure) R.string.sg_sure else R.string.sg_ask), style = MaterialTheme.typography.bodyMedium)
            Button({ VoiceCall.unheard(ctx); open = false }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.sg_deaf)) }
            FilledTonalButton({ VoiceCall.other(ctx, twice = false) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.lab_deaf)) }
            FilledTonalButton({ VoiceCall.other(ctx, twice = true) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.lab_twice)) }
        }
    }
}
