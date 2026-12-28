// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.Manifest
import android.content.Intent
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.data.Sims
import io.github.joynix28.dialer.system.Device
import io.github.joynix28.dialer.system.Ims
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.telecom.Placer
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.LocalCaller
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.components.WhileSeen
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.components.rememberShizuku
import io.github.joynix28.dialer.ui.copy
import io.github.joynix28.dialer.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Each SIM as the modem sees it, and the system pages that go with calls. */
@Composable
fun NetworkPage(nav: Navigator) {
    val ctx = LocalContext.current
    val resumed = rememberResumeCount()
    var tick by remember { mutableIntStateOf(0) }
    WhileSeen { while (true) { delay(5_000); tick++ } }
    val radios by produceState<List<Sims.Radio>?>(null, resumed, tick) { value = withContext(Dispatchers.IO) { Graph.sims.radios() } }
    val ask = rememberPermissionRequest { tick++ }
    Page(stringResource(R.string.network), onBack = nav::back) { p ->
        GroupColumn(p) {
            val list = radios
            if (list != null && list.isEmpty()) EmptyState(
                R.drawable.ic_sim_card, stringResource(R.string.sims_empty_title), stringResource(R.string.sims_empty_text), actionLabel = stringResource(R.string.allow),
                onAction = { ask(listOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_PHONE_NUMBERS)) },
            )
            list.orEmpty().forEach { r -> SimCard(r) }
            val sub = list?.firstOrNull()?.sim?.subId ?: -1
            // Opens the maker's own page; when only a general one exists, says what to look for there.
            fun go(name: Int, pages: List<Intent>) { if (!Device.openFirst(ctx, pages)) ctx.toast(ctx.getString(R.string.look_for, ctx.getString(name))) }
            Group(stringResource(R.string.operator_services)) {
                NavRow(stringResource(R.string.voicemail), stringResource(R.string.voicemail_call), R.drawable.ic_voicemail) { if (Placer.voicemail(ctx) != Placer.Result.Done) ctx.toast(R.string.voicemail_none) }
                NavRow(stringResource(R.string.voicemail_settings), null, R.drawable.ic_settings) { go(R.string.voicemail, Device.voicemailPages(sub)) }
                NavRow(stringResource(R.string.call_forwarding), null, R.drawable.ic_call_split) { go(R.string.call_forwarding, Device.forwardingPages(sub)) }
                NavRow(stringResource(R.string.call_waiting), stringResource(R.string.call_settings_text), R.drawable.ic_call) { go(R.string.call_waiting, Device.callPages(sub)) }
                NavRow(stringResource(R.string.codes), stringResource(R.string.codes_text), R.drawable.ic_code) { nav.open(Dest.CODES) }
            }
            Group(stringResource(R.string.phone_pages, Device.skin)) {
                NavRow(stringResource(R.string.mobile_network), null, R.drawable.ic_signal) { go(R.string.mobile_network, Device.simPages(sub)) }
                NavRow(stringResource(R.string.wifi_calling), stringResource(R.string.wifi_calling_text), R.drawable.ic_wifi_call) { go(R.string.wifi_calling, Device.wifiCallingPages(sub)) }
                NavRow(stringResource(R.string.calling_accounts), stringResource(R.string.calling_accounts_text), R.drawable.ic_sim_card) { go(R.string.calling_accounts, Device.accountPages()) }
            }
        }
    }
}

@Composable
private fun SimCard(r: Sims.Radio) {
    val ctx = LocalContext.current
    Group("${r.sim.position}. ${r.sim.label}") {
        InfoRow(
            r.operator.ifBlank { stringResource(R.string.no_network) },
            listOfNotNull(
                stringResource(if (r.sim.embedded) R.string.esim else R.string.sim_card), stringResource(R.string.roaming).takeIf { r.roaming },
                stringResource(R.string.no_service).takeIf { !r.inService },
            ).joinToString(", "),
            R.drawable.ic_sim_card,
        ) { Bars(r.bars) }
        InfoRow(stringResource(R.string.voice_network), r.voiceNetwork, R.drawable.ic_call)
        InfoRow(stringResource(R.string.data_network), r.dataNetwork, R.drawable.ic_signal)
        if (r.sim.number.isNotBlank()) {
            val n = Labels.number(r.sim.number)
            NavRow(n, stringResource(R.string.tap_to_copy), R.drawable.ic_person, chevron = false) { ctx.copy(Labels.plainNumber(r.sim.number)) }
        }
        ImsSwitches(r.sim.subId)
        if (r.voicemail.isNotBlank()) InfoRow(stringResource(R.string.voicemail), Labels.number(r.voicemail), R.drawable.ic_voicemail)
    }
}

/** Wi-Fi and 4G calling, switched here when Shizuku can reach the modem's settings. */
@Composable
private fun ImsSwitches(subId: Int) {
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    val state by produceState<Ims.State?>(null, subId, version) { value = Ims.read(subId) }
    val shizuku = rememberShizuku()
    LaunchedEffect(shizuku) { version++ }
    val s = state
    if (s == null) {
        // Shown, and grey: people look for it here. The system page below does the same thing.
        if (shizuku != null && shizuku != ShizukuWatch.State.READY && Graph.recorder.privilegedSupported) SwitchRow(stringResource(R.string.wifi_calling), false, stringResource(R.string.gap_wifi), R.drawable.ic_wifi_call, enabled = false) {}
        return
    }
    if (s.wifi != null) SwitchRow(stringResource(R.string.wifi_calling), s.wifi, stringResource(R.string.wifi_calling_shizuku), R.drawable.ic_wifi_call) { on -> scope.launch { Ims.setWifi(subId, on); version++ } }
    if (s.volte != null) SwitchRow(stringResource(R.string.volte), s.volte, stringResource(R.string.volte_text), R.drawable.ic_cell_tower) { on -> scope.launch { Ims.setVolte(subId, on); version++ } }
}

@Composable
private fun Bars(level: Int) {
    val c = MaterialTheme.colorScheme
    val spoken = stringResource(R.string.signal_n, level.coerceAtLeast(0))
    Row(Modifier.semantics { contentDescription = spoken }, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(4) { i -> Box(Modifier.width(6.dp).height((8 + i * 5).dp).clip(RoundedCornerShape(2.dp)).background(if (i < level) c.primary else c.surfaceContainerHighest)) }
    }
}

private data class Code(val title: Int, val code: String, /** Label of the value to ask, 0 when there is none. */ val ask: Int = 0)

private val forwarding = listOf(
    Code(R.string.code_forward_all, "**21*%s#", R.string.forward_to), Code(R.string.code_forward_busy, "**67*%s#", R.string.forward_to),
    Code(R.string.code_forward_no_answer, "**61*%s#", R.string.forward_to), Code(R.string.code_forward_unreachable, "**62*%s#", R.string.forward_to),
    Code(R.string.code_forward_check, "*#21#"), Code(R.string.code_forward_cancel, "##002#"),
)
private val identity = listOf(Code(R.string.code_hide_once, "#31#%s", R.string.number), Code(R.string.code_hide_check, "*#31#"))
private val waiting = listOf(Code(R.string.code_waiting_on, "*43#"), Code(R.string.code_waiting_off, "#43#"), Code(R.string.code_waiting_check, "*#43#"))
private val phone = listOf(Code(R.string.code_imei, "*#06#"), Code(R.string.code_testing, "*#*#4636#*#*"))

/** Standard GSM codes, so nobody has to remember them. The operator answers on the screen. */
@Composable
fun CodesPage(nav: Navigator) {
    val caller = LocalCaller.current
    var ask by remember { mutableStateOf<Code?>(null) }
    @Composable fun list(title: Int, codes: List<Code>) = Group(stringResource(title)) {
        codes.forEach { c -> NavRow(stringResource(c.title), c.code.replace("%s", "…"), chevron = false) { if (c.ask != 0) ask = c else caller.call(c.code) } }
    }
    Page(stringResource(R.string.codes), onBack = nav::back) { p ->
        GroupColumn(p) {
            Text(
                stringResource(R.string.codes_help), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            list(R.string.codes_forward, forwarding)
            list(R.string.codes_identity, identity)
            list(R.string.codes_waiting, waiting)
            list(R.string.codes_phone, phone)
        }
    }
    ask?.let { c ->
        TextDialog(
            stringResource(c.title), "", stringResource(c.ask), { ask = null }, keyboard = KeyboardType.Phone, validate = { v -> v.count { it.isDigit() } >= 3 },
            confirm = stringResource(R.string.send),
        ) { v -> caller.call(c.code.replace("%s", io.github.joynix28.dialer.core.PhoneNumbers.dialable(v))) }
    }
}
