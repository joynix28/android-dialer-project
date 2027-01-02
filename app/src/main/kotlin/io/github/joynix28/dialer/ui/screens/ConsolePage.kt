// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Console
import io.github.joynix28.dialer.core.ShizukuWay
import io.github.joynix28.dialer.system.Admin
import io.github.joynix28.dialer.system.Device
import io.github.joynix28.dialer.system.Rights
import io.github.joynix28.dialer.system.ShizukuDoctor
import io.github.joynix28.dialer.system.ShizukuShell
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.Check
import io.github.joynix28.dialer.ui.components.CheckLine
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.WhileSeen
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.copy
import io.github.joynix28.dialer.ui.open
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun words(v: ShizukuDoctor.Verdict) = when (v) {
    ShizukuDoctor.Verdict.NOT_INSTALLED -> R.string.shizuku_state_missing
    ShizukuDoctor.Verdict.STOPPED -> R.string.con_stopped
    ShizukuDoctor.Verdict.NOT_ALLOWED -> R.string.shizuku_state_refused
    ShizukuDoctor.Verdict.WORKS -> R.string.con_works
    ShizukuDoctor.Verdict.WORKS_DIRECT -> R.string.con_works_direct
    ShizukuDoctor.Verdict.FAILS -> R.string.con_fails
}

/** What is copied or shared: the phone, its settings, then every line. */
private suspend fun whole(ctx: Context): String = withContext(Dispatchers.IO) { report(ctx) + "\n\n" + Console.all().joinToString("\n") }

/** What happens between the app and Shizuku, while it happens. */
@Composable
fun ConsolePage(nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val count by Console.count.collectAsStateWithLifecycle()
    val lines = remember(count) { Console.all() }
    val way by Graph.settings.shizukuWay.flow.collectAsStateWithLifecycle()
    var follow by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var verdict by remember { mutableStateOf<ShizukuDoctor.Verdict?>(null) }
    val list = rememberLazyListState()
    LaunchedEffect(count, follow) { if (follow && lines.isNotEmpty()) list.scrollToItem(lines.lastIndex) }
    // The log of the phone too, for as long as somebody reads it.
    WhileSeen {
        val p = withContext(Dispatchers.IO) { ShizukuShell.follow(ctx.packageName) { Console.add("android", it) } }
        try { awaitCancellation() } finally { runCatching { p?.destroy() } }
    }
    Page(stringResource(R.string.con_title), onBack = nav::back) { p ->
        GroupColumn(p) {
            Text(stringResource(R.string.con_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            Button(enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), onClick = {
                busy = true; verdict = null
                scope.launch { verdict = ShizukuDoctor.run(ctx); busy = false; ShizukuWatch.check(ctx) }
            }) {
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp) else Text(stringResource(R.string.con_test), style = MaterialTheme.typography.titleMedium)
            }
            verdict?.let { v -> Group { CheckLine(if (v == ShizukuDoctor.Verdict.WORKS || v == ShizukuDoctor.Verdict.WORKS_DIRECT) Check.YES else Check.NO, stringResource(R.string.con_result), stringResource(words(v)))
                if (ShizukuDoctor.mayGive == false) CheckLine(Check.NO, stringResource(R.string.con_cannot_give), stringResource(if (Device.isXiaomi) R.string.con_cannot_give_xiaomi else R.string.con_cannot_give_text))
            } }
            Box(Modifier.fillMaxWidth().height(420.dp).clip(MaterialTheme.shapes.extraLarge).background(Color(0xFF10151C))) {
                if (lines.isEmpty()) Text(stringResource(R.string.con_empty), color = Color(0xFFA9B4C2), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.align(Alignment.Center).padding(24.dp))
                LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    items(lines) { l -> Text(l, color = ink(l), fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(onClick = { scope.launch { ctx.copy(whole(ctx).takeLast(150_000)); messages.show(ctx.getString(R.string.con_copied)) } }, modifier = Modifier.weight(1f).heightIn(min = 50.dp)) { Text(stringResource(R.string.con_copy)) }
                FilledTonalButton(onClick = {
                    scope.launch {
                        val u = withContext(Dispatchers.IO) {
                            val f = File(ctx.cacheDir, "share").apply { mkdirs() }.resolve("telephone-shizuku-${LocalDate.now()}.txt")
                            f.writeText(whole(ctx))
                            FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                        }
                        ctx.open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
                    }
                }, modifier = Modifier.weight(1f).heightIn(min = 50.dp)) { Text(stringResource(R.string.share)) }
            }
            Group {
                SwitchRow(stringResource(R.string.con_follow), follow, stringResource(R.string.con_follow_text), R.drawable.ic_history) { follow = it }
                ChoiceRow(
                    stringResource(R.string.con_way), way, listOf(ShizukuWay.AUTO to stringResource(R.string.con_way_auto), ShizukuWay.SERVICE to stringResource(R.string.con_way_service), ShizukuWay.DIRECT to stringResource(R.string.con_way_direct)),
                    stringResource(R.string.con_way_text), R.drawable.ic_bolt,
                ) { w -> Graph.settings.shizukuWay.value = w; scope.launch { Graph.recorder.shizuku.again() } }
                NavRow(stringResource(R.string.con_clear), null, R.drawable.ic_delete, chevron = false) { Console.clear() }
            }
        }
    }
}

/** Trouble in red, what works in green, the rest quiet. */
private fun ink(l: String) = when {
    Regex("refused|not come|no link|fails|FATAL|Exception|unable|died|denied|gone|not given|no answer|crash", RegexOption.IGNORE_CASE).containsMatchIn(l) -> Color(0xFFFF8A80)
    Regex("linked|there after|: there|all there|connected|still there|done$").containsMatchIn(l) -> Color(0xFF7EE0A1)
    " check: " in l -> Color.White
    else -> Color(0xFFB9C4D2)
}

/** Why Shizuku stops by itself, from its own manual: what can be read is read, the rest is said. */
@Composable
fun StopsGroup() {
    val ctx = LocalContext.current
    val resumed = rememberResumeCount()
    val on = remember(resumed) {
        fun global(k: String) = runCatching { Settings.Global.getString(ctx.contentResolver, k) }.getOrNull()
        val free = runCatching { ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ShizukuWatch.PACKAGE) }.getOrNull()
        listOf(global("adb_enabled")?.let { it == "1" }, free, global("adb_allowed_connection_time")?.let { it == "0" })
    }
    fun mark(v: Boolean?) = when (v) { true -> Check.YES; false -> Check.NO; null -> Check.MAYBE }
    Group(stringResource(R.string.stops_group)) {
        CheckLine(mark(on[0]), stringResource(R.string.stops_debug), stringResource(R.string.stops_debug_text))
        CheckLine(mark(on[1]), stringResource(R.string.stops_battery), stringResource(R.string.stops_battery_text))
        CheckLine(mark(on[2]), stringResource(R.string.stops_time), stringResource(R.string.stops_time_text))
        CheckLine(Check.MAYBE, stringResource(R.string.stops_usb), stringResource(R.string.stops_usb_text))
        if (Device.isXiaomi) CheckLine(Check.MAYBE, stringResource(R.string.stops_scan), stringResource(R.string.stops_scan_text))
        NavRow(stringResource(R.string.stops_open), null, R.drawable.ic_settings) { ctx.open(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }
    }
}

/** Three things that keep the app, its permissions and Shizuku in place. */
@Composable
fun KeepGroup(state: ShizukuWatch.State?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val resumed = rememberResumeCount()
    var again by remember { mutableStateOf(0) }
    val admin = remember(resumed, again) { Admin.active(ctx) }
    val keep by Graph.settings.rightsKeep.flow.collectAsStateWithLifecycle()
    var busy by remember { mutableStateOf(false) }
    val linked = state == ShizukuWatch.State.READY
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { again++ }
    Group(stringResource(R.string.keep_group)) {
        SwitchRow(stringResource(R.string.keep_rights), keep, stringResource(if (linked || keep) R.string.keep_rights_text else R.string.keep_rights_needs), R.drawable.ic_verified, enabled = !busy && (linked || keep)) { on ->
            busy = true
            scope.launch { val said = Rights.keep(ctx, on); busy = false; if (said.isNotEmpty()) messages.show(ctx.getString(R.string.con_fails)) }
        }
        // Said, so that nobody has to wonder after an update.
        val held by Graph.settings.rightsHeld.flow.collectAsStateWithLifecycle()
        val due by Graph.settings.rightsDue.flow.collectAsStateWithLifecycle()
        if (keep && held.isNotEmpty()) CheckLine(if (due) Check.WAIT else Check.YES, stringResource(if (due) R.string.keep_rights_due else R.string.keep_rights_list), namesOf(Rights.held(held)))
        SwitchRow(stringResource(R.string.admin_title), admin, stringResource(R.string.admin_text), R.drawable.ic_shield, enabled = !busy) { on ->
            busy = true
            scope.launch {
                if (!on) Admin.leave(ctx)
                // Android's question comes when Shizuku cannot do it.
                else if (!linked || !Admin.byShizuku(ctx)) runCatching { ask.launch(Admin.question(ctx)) }
                kotlinx.coroutines.delay(400)
                busy = false; again++; Rights.note(ctx)
            }
        }
        if (linked) NavRow(stringResource(R.string.keep_shizuku), stringResource(if (Build.VERSION.SDK_INT >= 37) R.string.keep_shizuku_text_17 else R.string.keep_shizuku_text), R.drawable.ic_bolt, enabled = !busy, chevron = false) {
            busy = true
            scope.launch { val said = Rights.helpShizuku(ctx); busy = false; messages.show(if (said.isEmpty()) ctx.getString(if (Build.VERSION.SDK_INT >= 37) R.string.keep_shizuku_done_17 else R.string.keep_shizuku_done) else ctx.getString(R.string.keep_shizuku_left, said.take(120))) }
        }
    }
}
