// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.RingVibration
import io.github.joynix28.dialer.core.Setting
import io.github.joynix28.dialer.data.Sim
import io.github.joynix28.dialer.telecom.Ringer
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.DelaysDialog
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.components.rememberDelays
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.open
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** A sound for each kind of caller. */
@Composable
fun RingPage(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val ringer = remember(ctx) { Ringer(ctx) }
    DisposableEffect(ringer) { onDispose { ringer.stop() } }
    var playing by remember { mutableStateOf<String?>(null) }
    var target by remember { mutableStateOf<Setting<String>?>(null) }
    LaunchedEffect(playing) { if (playing != null) { delay(8_000); playing = null } else ringer.stop() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val t = target ?: return@rememberLauncherForActivityResult
        target = null
        if (r.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val uri = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        t.value = when (uri) { null -> Ringer.SILENT; RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) -> ""; else -> uri.toString() }
    }
    val sims by produceState(emptyList<Sim>()) { value = withContext(Dispatchers.IO) { Graph.sims.list() } }

    @Composable
    fun tone(title: Int, setting: Setting<String>, icon: Int, label: String = stringResource(title)) {
        val v by setting.flow.collectAsStateWithLifecycle()
        val name by produceState<String?>(null, v) { value = withContext(Dispatchers.IO) { Ringer.title(ctx, v) } }
        val text = when (v) { "" -> stringResource(R.string.ring_as_phone); Ringer.SILENT -> stringResource(R.string.ring_silent); else -> name.orEmpty() }
        Row(
            Modifier.fillMaxWidth().clickableRow {
                playing = null
                target = setting
                runCatching {
                    pick.launch(
                        Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_RINGTONE)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, label).putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, when (v) { "" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE); Ringer.SILENT -> null; else -> Uri.parse(v) }),
                    )
                }
            }.heightIn(min = 60.dp).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIcon(icon, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            HSpace(16.dp)
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
            }
            val on = playing == setting.key
            if (v != Ringer.SILENT) IconAction(if (on) R.drawable.ic_pause else R.drawable.ic_play_arrow, if (on) R.string.pause else R.string.play) {
                playing = if (on) null else setting.key
                if (!on) ringer.start(null, v, RingVibration.OFF)
            }
        }
    }

    Page(stringResource(R.string.set_ring), onBack = nav::back) { p ->
        GroupColumn(p) {
            Group(stringResource(R.string.ring_by_caller)) {
                tone(R.string.ring_contacts, s.ringContacts, R.drawable.ic_contacts)
                tone(R.string.ring_favourites, s.ringFavourites, R.drawable.ic_star)
                tone(R.string.ring_unknown, s.ringUnknown, R.drawable.ic_person)
                tone(R.string.ring_suspicious, s.ringSuspicious, R.drawable.ic_warning)
                NavRow(stringResource(R.string.ring_one), stringResource(R.string.ring_one_text), R.drawable.ic_person_fill) { nav.open(Dest.PICK_CONTACT, PICK_RING) }
            }
            if (sims.size > 1) Group(stringResource(R.string.ring_by_sim)) {
                sims.filter { it.position in 1..2 }.forEach { m -> tone(R.string.ringtone, if (m.position == 1) s.ringSim1 else s.ringSim2, R.drawable.ic_sim_card, "${m.position}. ${m.label}") }
            }
            Group(stringResource(R.string.ring_way)) {
                SwitchRow(stringResource(R.string.ring_rise), s.ringRise, stringResource(R.string.ring_rise_text), R.drawable.ic_volume_up)
                val v by s.ringVibration.flow.collectAsStateWithLifecycle()
                ChoiceRow(
                    stringResource(R.string.ring_vibration), v,
                    listOf(
                        RingVibration.PHONE to stringResource(R.string.ring_as_phone), RingVibration.OFF to stringResource(R.string.ring_silent), RingVibration.SHORT to stringResource(R.string.vib_short),
                        RingVibration.LONG to stringResource(R.string.vib_long), RingVibration.HEARTBEAT to stringResource(R.string.vib_heart), RingVibration.QUICK to stringResource(R.string.vib_quick),
                    ),
                    icon = R.drawable.ic_vibration,
                ) { s.ringVibration.value = it; playing = "vibration"; ringer.start(null, Ringer.SILENT, it) }
                SwitchRow(stringResource(R.string.flash_ring), s.flashOnRing, null, R.drawable.ic_flash_on)
                SwitchRow(stringResource(R.string.speak_caller), s.speakCaller, stringResource(R.string.speak_caller_help), R.drawable.ic_voice)
                NavRow(stringResource(R.string.ringtone_phone), stringResource(R.string.ringtone_text), R.drawable.ic_settings) { ctx.open(Intent(SystemSettings.ACTION_SOUND_SETTINGS)) }
            }
            Text(
                stringResource(R.string.ring_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

/** Ready-made answers and reminder delays. */
@Composable
fun RepliesPage(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val own by s.quickReplies.flow.collectAsStateWithLifecycle()
    val list = own.ifEmpty { defaultReplies() }
    val delays = rememberDelays()
    /** Position being edited, -1 for a new one, -2 for none. */
    var edit by rememberSaveable { mutableStateOf(-2) }
    var minutes by rememberSaveable { mutableStateOf(false) }
    Page(stringResource(R.string.set_replies), onBack = nav::back) { p ->
        GroupColumn(p) {
            Group(stringResource(R.string.quick_replies)) {
                list.forEachIndexed { i, r ->
                    Row(Modifier.fillMaxWidth().clickableRow { edit = i }.heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(r, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                        if (list.size > 1) IconAction(R.drawable.ic_close, R.string.remove) { s.quickReplies.value = list - r }
                    }
                }
                if (list.size < 10) NavRow(stringResource(R.string.reply_add), null, R.drawable.ic_add, chevron = false) { edit = -1 }
            }
            Group { SwitchRow(stringResource(R.string.reply_at_once), s.replyAtOnce, stringResource(R.string.reply_at_once_text), R.drawable.ic_send) }
            Group(stringResource(R.string.remind_me)) {
                NavRow(stringResource(R.string.remind_delays), delays.joinToString(", ") { Labels.delay(ctx, it) }, R.drawable.ic_schedule) { minutes = true }
                SwitchRow(stringResource(R.string.remind_tell), s.remindTell, stringResource(R.string.remind_tell_text), R.drawable.ic_message)
            }
        }
    }
    if (edit > -2) TextDialog(
        stringResource(if (edit < 0) R.string.reply_add else R.string.reply_edit), list.getOrNull(edit).orEmpty(), stringResource(R.string.message), { edit = -2 },
        multiline = true, validate = { it.isNotBlank() },
    ) { t ->
        val clean = t.trim().replace('\n', ' ').take(300)
        s.quickReplies.value = (if (edit < 0) list + clean else list.toMutableList().also { if (edit in it.indices) it[edit] = clean }).distinct()
        edit = -2
    }
    if (minutes) DelaysDialog { minutes = false }
}
