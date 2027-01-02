// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.lyo.callrec.adb.AdbDiscovery
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.LinkWay
import io.github.joynix28.dialer.system.Device
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.system.OwnLink
import io.github.joynix28.dialer.system.PairService
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.ui.open
import io.github.joynix28.dialer.ui.components.Check
import io.github.joynix28.dialer.ui.components.CheckLine
import io.github.joynix28.dialer.ui.components.Expandable
import io.github.joynix28.dialer.ui.components.FeatureCard
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.Perks
import io.github.joynix28.dialer.ui.components.RadioRow
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import kotlinx.coroutines.launch

/** Shizuku or the app itself: the same service, so the same functions. Which of them is there decides which is proposed first. */
@Composable
fun LinkChoice(onOwn: () -> Unit) {
    if (!OwnLink.possible) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val way by Graph.settings.linkWay.flow.collectAsStateWithLifecycle()
    val paired by OwnLink.paired.collectAsStateWithLifecycle()
    fun pick(w: LinkWay) {
        Graph.settings.linkWay.value = w
        // Nothing of the app's own yet: it is made ready first.
        if (w == LinkWay.OWN && !paired) onOwn() else scope.launch { if (OwnLink.leads) OwnLink.open(ctx, again = true); Graph.recorder.shizuku.recompute() }
    }
    Group(stringResource(R.string.link_which)) {
        RadioRow(stringResource(R.string.link_auto), way == LinkWay.AUTO, stringResource(R.string.link_auto_text)) { pick(LinkWay.AUTO) }
        RadioRow(stringResource(R.string.shizuku), way == LinkWay.SHIZUKU, stringResource(R.string.link_shizuku_text)) { pick(LinkWay.SHIZUKU) }
        RadioRow(stringResource(R.string.link_own), way == LinkWay.OWN, stringResource(R.string.link_own_text)) { pick(LinkWay.OWN) }
        NavRow(stringResource(if (paired) R.string.own_settings else R.string.own_prepare), stringResource(if (paired) R.string.own_settings_text else R.string.own_prepare_text), R.drawable.ic_link, onClick = onOwn)
    }
}

/** The page of Android with that switch lit up, for the phones that follow the hint. */
private fun debugging(ctx: Context, key: String = "toggle_adb_wireless") {
    val i = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).putExtra(":settings:fragment_args_key", key).putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", key) })
    ctx.open(i)
}

/** The app in place of Shizuku, step by step: what is done is ticked by itself, one button at a time. @param onConsole null at first launch. */
@Composable
fun OwnLinkPage(onBack: () -> Unit, onConsole: (() -> Unit)?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val paired by OwnLink.paired.collectAsStateWithLifecycle()
    val service by OwnLink.service.collectAsStateWithLifecycle()
    val status by OwnLink.status.collectAsStateWithLifecycle()
    val resumed = rememberResumeCount()
    var version by remember { mutableIntStateOf(0) }
    val developer = remember(resumed, version) { OwnLink.developer(ctx) }
    val wireless = remember(resumed, version, service) { OwnLink.wireless(ctx) }
    val usb = remember(resumed, version, service) { OwnLink.usbDebugging(ctx) }
    val alone = remember(resumed, version, service) { OwnLink.canSwitch(ctx) }
    val works = service != null
    LaunchedEffect(resumed) { if (OwnLink.wanted) OwnLink.open(ctx) }
    fun again() { scope.launch { OwnLink.open(ctx, again = true); version++ } }
    fun pair() {
        if (!PairService.start(ctx)) messages.show(ctx.getString(R.string.pair_failed))
        debugging(ctx)
    }
    // The code is typed in a notification: without them there is nowhere to write it.
    val tell = rememberPermissionRequest { ok -> if (ok) pair() else messages.show(ctx.getString(R.string.pair_needs_notifications)) }

    Page(stringResource(R.string.link_own), onBack = onBack) { p ->
        GroupColumn(p) {
            FeatureCard(
                R.drawable.ic_link, Hue.health, stringResource(if (works) R.string.own_works else if (status.busy) R.string.own_starting else if (paired) R.string.own_state_off else R.string.own_intro_title),
                if (works) stringResource(R.string.own_works_text) else status.why?.let { why(ctx, it) } ?: stringResource(status.step?.let(::doing) ?: if (paired) R.string.own_paired_text else R.string.own_intro), works, null, busy = status.busy,
            ) {
                if (paired && !works) Button({ if (status.why == OwnLink.Trouble.DEBUGGING) debugging(ctx) else if (status.why == OwnLink.Trouble.PAIR_AGAIN) pair() else again() }, Modifier.fillMaxWidth().heightIn(min = 50.dp), enabled = !status.busy) {
                    Text(stringResource(when (status.why) { OwnLink.Trouble.DEBUGGING -> R.string.own_wireless_open; OwnLink.Trouble.PAIR_AGAIN -> R.string.pair; else -> R.string.start }))
                }
            }
            if (!paired) {
                Group(stringResource(R.string.what_to_do)) {
                    CheckLine(if (developer) Check.YES else Check.MAYBE, stringResource(R.string.own_step_dev), stringResource(if (developer) R.string.ready else R.string.own_step_dev_text), if (developer) null else stringResource(R.string.open)) { ctx.open(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) }
                    CheckLine(if (wireless) Check.YES else Check.MAYBE, stringResource(R.string.own_step_wireless), stringResource(if (wireless) R.string.ready else R.string.own_step_wireless_text), if (wireless) null else stringResource(R.string.open)) { debugging(ctx) }
                    CheckLine(Check.MAYBE, stringResource(R.string.own_step_pair), stringResource(R.string.own_step_pair_text))
                }
                Button({ if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Health.granted(ctx, Manifest.permission.POST_NOTIFICATIONS)) tell(listOf(Manifest.permission.POST_NOTIFICATIONS)) else pair() }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.pair), style = MaterialTheme.typography.titleMedium)
                }
                if (Device.isXiaomi) Text(stringResource(R.string.pair_xiaomi), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
                Expandable(stringResource(R.string.pair_by_hand)) { ByHand() }
            } else {
                Group(stringResource(R.string.own_lasts)) {
                    // What decides whether it survives: said in plain words, with the switch beside it.
                    CheckLine(if (alone) Check.YES else Check.NO, stringResource(R.string.own_alone), stringResource(if (alone) R.string.own_alone_yes else R.string.own_alone_no), if (alone || !works) null else stringResource(R.string.allow)) {
                        scope.launch { runCatching { service?.setUp("secure") }; version++; if (!OwnLink.canSwitch(ctx)) messages.show(ctx.getString(if (Device.isXiaomi) R.string.con_cannot_give_xiaomi else R.string.con_cannot_give_text)) }
                    }
                    CheckLine(if (usb) Check.YES else Check.NO, stringResource(R.string.own_usb), stringResource(if (usb) R.string.own_usb_yes else R.string.own_usb_no), if (usb) null else stringResource(R.string.turn_on)) {
                        if (OwnLink.useUsb(ctx)) { version++; again() } else debugging(ctx, "enable_adb")
                    }
                }
                Group {
                    SwitchRow(stringResource(R.string.own_remind), Graph.settings.shizukuReminder, stringResource(R.string.own_reminder_text), R.drawable.ic_notifications)
                    if (onConsole != null) NavRow(stringResource(R.string.con_title), stringResource(R.string.con_short), R.drawable.ic_history, onClick = onConsole)
                    NavRow(stringResource(R.string.own_forget), stringResource(R.string.own_forget_text), R.drawable.ic_delete, danger = true, chevron = false) { scope.launch { OwnLink.forget(ctx); version++ } }
                }
            }
            Group(stringResource(if (works) R.string.perks_on else R.string.own_perks)) { Perks(works, quiet = true) }
        }
    }
}

/** What the attempt is at, so that a wait never looks like nothing. */
private fun doing(s: OwnLink.Step): Int = when (s) { OwnLink.Step.LOOK -> R.string.own_doing_look; OwnLink.Step.CONNECT -> R.string.own_doing_connect; OwnLink.Step.START -> R.string.own_doing_start }

private fun why(ctx: Context, t: OwnLink.Trouble): String = ctx.getString(
    when (t) { OwnLink.Trouble.WIFI -> R.string.own_why_wifi; OwnLink.Trouble.DEBUGGING -> R.string.own_why_debugging; OwnLink.Trouble.PAIR_AGAIN -> R.string.own_why_pair; OwnLink.Trouble.NO_ANSWER -> R.string.own_why_silent },
)

/** For the phones whose notifications cannot be written in: both windows side by side, code and port copied by hand. */
@Composable
private fun ByHand() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    var code by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.pair_by_hand_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            @Composable fun field(value: String, label: Int, most: Int, onChange: (String) -> Unit) = OutlinedTextField(
                value, { onChange(it.filter(Char::isDigit).take(most)) }, Modifier.weight(1f), label = { Text(stringResource(label)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            field(code, R.string.pair_code, 6) { code = it }
            field(port, R.string.port, 5) { port = it }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilledTonalButton(enabled = !busy, onClick = {
                busy = true
                scope.launch { val p = AdbDiscovery.port(ctx, AdbDiscovery.PAIRING, 8_000); busy = false; if (p != null) port = p.toString() else messages.show(ctx.getString(R.string.pair_no_port)) }
            }) { Text(stringResource(R.string.find_port)) }
            Button(enabled = !busy && code.length == 6 && port.length >= 4, onClick = {
                busy = true
                scope.launch { val said = OwnLink.pair(ctx, port.toInt(), code); busy = false; if (said != null) messages.show(ctx.getString(R.string.pair_refused_text)) else code = "" }
            }) { Text(stringResource(R.string.pair)) }
        }
    }
}

/** At first launch, on the phones where Shizuku is not there yet: the app does it itself, or Shizuku is fetched. */
@Composable
fun LinkOffer(state: ShizukuWatch.State?, onOwn: () -> Unit) {
    if (state != ShizukuWatch.State.NOT_INSTALLED || !OwnLink.possible) return
    Group { NavRow(stringResource(R.string.link_own), stringResource(R.string.link_own_offer), R.drawable.ic_link, onClick = onOwn) }
}
