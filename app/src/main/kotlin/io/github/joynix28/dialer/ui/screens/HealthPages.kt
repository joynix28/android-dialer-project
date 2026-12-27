// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.system.Device
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.LightStatusBarIcons
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.open
import io.github.joynix28.dialer.ui.theme.rings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class ItemText(val icon: Int, val title: Int, val text: Int, val action: Int)

private fun textOf(i: Health.Item) = when (i) {
    Health.Item.DEFAULT_APP -> ItemText(R.drawable.ic_call, R.string.h_default, R.string.h_default_text, R.string.choose)
    Health.Item.PERMISSIONS -> ItemText(R.drawable.ic_verified, R.string.h_permissions, R.string.h_permissions_text, R.string.allow)
    Health.Item.FULL_SCREEN -> ItemText(R.drawable.ic_notifications, R.string.h_full_screen, R.string.h_full_screen_text, R.string.open)
    Health.Item.POPUPS -> ItemText(R.drawable.ic_layers, R.string.h_popups, R.string.h_popups_text, R.string.open)
    Health.Item.BATTERY -> ItemText(R.drawable.ic_battery, R.string.h_battery, R.string.h_battery_text, R.string.allow)
    Health.Item.AUTOSTART -> ItemText(R.drawable.ic_autostart, R.string.h_autostart, R.string.h_autostart_text, R.string.open)
    Health.Item.OVERLAY -> ItemText(R.drawable.ic_bubble, R.string.h_overlay, R.string.h_overlay_text, R.string.open)
    Health.Item.RECORDING -> ItemText(R.drawable.ic_record, R.string.h_recording, R.string.h_recording_text, R.string.open)
}

/** Opens the system question "use Joynix Phone as the phone app?". */
@Composable
fun rememberDefaultAppRequest(onDone: () -> Unit = {}): () -> Unit {
    val ctx = LocalContext.current
    val messages = LocalMessages.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onDone() }
    return {
        val i = Health.defaultAppIntent(ctx)
        if (i == null) messages.show(ctx.getString(R.string.no_telephony))
        // Some systems block the direct question for apps installed by hand; their own page still works.
        else runCatching { launcher.launch(i) }.onFailure { ctx.open(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
    }
}

@Composable
private fun rememberFix(nav: Navigator?, onChange: () -> Unit): (Health.Item) -> Unit {
    val ctx = LocalContext.current
    val default = rememberDefaultAppRequest(onChange)
    val ask = rememberPermissionRequest { onChange() }
    return { i ->
        when (i) {
            Health.Item.DEFAULT_APP -> default()
            Health.Item.PERMISSIONS -> ask(Health.missingPermissions(ctx).ifEmpty { Health.permissions })
            Health.Item.FULL_SCREEN -> ctx.open(Health.fullScreenIntent(ctx))
            Health.Item.POPUPS -> ctx.open(Device.xiaomiPermissions(ctx))
            Health.Item.BATTERY -> ctx.open(Device.batteryIntent(ctx))
            Health.Item.AUTOSTART -> ctx.open(Device.autostartIntent(ctx) ?: Device.appInfo(ctx))
            Health.Item.OVERLAY -> ctx.open(Health.overlayIntent(ctx))
            Health.Item.RECORDING -> { nav?.open(Dest.SET_RECORDING); Unit }
        }
    }
}

@Composable
private fun rememberChecks(version: Int): List<Health.Check> {
    val ctx = LocalContext.current
    val resumed = rememberResumeCount()
    val c by produceState(emptyList<Health.Check>(), resumed, version) { value = withContext(Dispatchers.IO) { Health.check(ctx) } }
    return c
}

/** Every condition for calls to ring and show on time, with a way to fix each one. */
@Composable
fun HealthPage(nav: Navigator) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val checks = rememberChecks(version)
    val fix = rememberFix(nav) { version++ }
    Page(stringResource(R.string.health), onBack = nav::back) { p ->
        GroupColumn(p) {
            Group { checks.forEach { CheckRow(it) { fix(it.item) } } }
            Group(stringResource(R.string.trouble)) {
                NavRow(stringResource(R.string.restricted), stringResource(R.string.restricted_text), R.drawable.ic_lock) { ctx.open(Device.appInfo(ctx)) }
                NavRow(stringResource(R.string.notif_settings), stringResource(R.string.notif_settings_text), R.drawable.ic_notifications) {
                    ctx.open(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                }
            }
        }
    }
}

@Composable
private fun CheckRow(c: Health.Check, onFix: () -> Unit) {
    val t = textOf(c.item)
    val scheme = MaterialTheme.colorScheme
    val ok = c.status == Health.Status.OK
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(t.icon, tint = if (c.status == Health.Status.MISSING) scheme.error else scheme.onSurfaceVariant)
        HSpace(16.dp)
        Column(Modifier.weight(1f)) {
            Text(stringResource(t.title), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(t.text), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        HSpace(10.dp)
        if (ok) AppIcon(R.drawable.ic_check, stringResource(R.string.ready), Modifier.padding(12.dp), scheme.primary)
        else if (c.status == Health.Status.MISSING) Button(onClick = onFix) { Text(stringResource(t.action)) }
        else FilledTonalButton(onClick = onFix) { Text(stringResource(t.action)) }
    }
}

// --- First launch

private enum class Step { WELCOME, DEFAULT, PERMISSIONS, SYSTEM, DONE }

/** Four short steps, each skippable: nothing here is needed to look around. */
@Composable
fun Onboarding(onDone: () -> Unit) {
    var step by rememberSaveable { mutableStateOf(Step.WELCOME) }
    var version by remember { mutableIntStateOf(0) }
    val checks = rememberChecks(version)
    val fix = rememberFix(null) { version++ }
    val c = MaterialTheme.colorScheme
    BackHandler(step != Step.WELCOME) { step = Step.entries[step.ordinal - 1] }

    fun next() { if (step == Step.DONE) onDone() else step = Step.entries[step.ordinal + 1] }
    fun missing(i: Health.Item) = checks.any { it.item == i && it.status != Health.Status.OK }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.background)) {
        val wide = maxWidth > maxHeight
        val hero: @Composable (Modifier) -> Unit = { m -> Hero(step, m) }
        val body: @Composable (Modifier) -> Unit = { m ->
            Column(m.padding(horizontal = 24.dp, vertical = 20.dp), horizontalAlignment = Alignment.Start) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 18.dp)) {
                    Step.entries.forEach { s ->
                        val fill by animateColorAsState(if (s.ordinal <= step.ordinal) c.primary else c.surfaceContainerHighest, label = "progress")
                        Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(fill))
                    }
                }
                AnimatedContent(
                    step, Modifier.weight(1f).fillMaxWidth(), label = "step",
                    transitionSpec = {
                        val d = if (targetState.ordinal > initialState.ordinal) 1 else -1
                        (slideInHorizontally(tween(280)) { d * it / 5 } + fadeIn(tween(220, 40))) togetherWith (slideOutHorizontally(tween(200)) { -d * it / 8 } + fadeOut(tween(140)))
                    },
                ) { s ->
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val (title, text) = when (s) {
                            Step.WELCOME -> R.string.app_name to R.string.ob_welcome
                            Step.DEFAULT -> R.string.ob_default to R.string.h_default_text
                            Step.PERMISSIONS -> R.string.ob_permissions to R.string.ob_permissions_text
                            Step.SYSTEM -> R.string.ob_system to R.string.ob_system_text
                            Step.DONE -> R.string.ob_done to R.string.ob_done_text
                        }
                        Text(stringResource(title), style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
                        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
                        if (s == Step.SYSTEM) {
                            val items = listOf(Health.Item.FULL_SCREEN, Health.Item.POPUPS, Health.Item.AUTOSTART, Health.Item.BATTERY)
                            Group { checks.filter { it.item in items }.forEach { k -> CheckRow(k) { fix(k.item) } } }
                        }
                    }
                }
                val action = when {
                    step == Step.DEFAULT && missing(Health.Item.DEFAULT_APP) -> R.string.default_banner_action to { fix(Health.Item.DEFAULT_APP) }
                    step == Step.PERMISSIONS && missing(Health.Item.PERMISSIONS) -> R.string.allow to { fix(Health.Item.PERMISSIONS) }
                    else -> null
                }
                Button(onClick = action?.second ?: ::next, modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(action?.first ?: if (step == Step.DONE) R.string.start else R.string.next), style = MaterialTheme.typography.titleMedium)
                }
                if (action != null) TextButton(onClick = ::next, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) { Text(stringResource(R.string.later)) }
            }
        }
        if (wide) Row(Modifier.fillMaxSize()) {
            hero(Modifier.weight(0.8f).fillMaxHeight())
            body(Modifier.weight(1f).fillMaxHeight().safeDrawingPadding())
        } else Column(Modifier.fillMaxSize()) {
            hero(Modifier.fillMaxWidth().weight(if (step == Step.SYSTEM) 0.34f else 0.8f))
            // The coloured part already covers the status bar.
            body(Modifier.weight(1f).widthIn(max = 640.dp).align(Alignment.CenterHorizontally).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)))
            LightStatusBarIcons()
        }
    }
}

/** The app's picture: a call, and the rings it sends around. */
@Composable
private fun Hero(step: Step, modifier: Modifier) {
    val icon = when (step) {
        Step.WELCOME -> R.drawable.ic_call
        Step.DEFAULT -> R.drawable.ic_touch_app
        Step.PERMISSIONS -> R.drawable.ic_shield
        Step.SYSTEM -> R.drawable.ic_settings
        Step.DONE -> R.drawable.ic_check
    }
    val wave = rememberInfiniteTransition(label = "wave")
    val phase by wave.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "phase")
    val c = io.github.joynix28.dialer.ui.theme.CallColors.answer
    Box(modifier.clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)).background(Color(0xFF10573A)), contentAlignment = Alignment.Center) {
        Box(Modifier.size(104.dp).rings(4, 54.dp, 0.17f) { phase }.clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            AnimatedContent(icon, label = "icon") { AppIcon(it, tint = c, modifier = Modifier.size(48.dp)) }
        }
    }
}
