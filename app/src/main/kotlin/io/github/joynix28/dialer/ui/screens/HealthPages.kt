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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.GlassLevel
import io.github.joynix28.dialer.system.Device
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.system.MobileData
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Check
import io.github.joynix28.dialer.ui.components.CheckLine
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.LightStatusBarIcons
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.NoInternetRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.Perks
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.components.rememberShizuku
import io.github.joynix28.dialer.ui.components.shizukuAction
import io.github.joynix28.dialer.ui.components.shizukuGo
import io.github.joynix28.dialer.ui.open
import io.github.joynix28.dialer.ui.theme.glass
import io.github.joynix28.dialer.ui.theme.glassSource
import io.github.joynix28.dialer.ui.theme.rememberGlassState
import io.github.joynix28.dialer.ui.theme.rings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ItemText(val icon: Int, val title: Int, val text: Int, val action: Int)

private fun textOf(i: Health.Item) = when (i) {
    Health.Item.DEFAULT_APP -> ItemText(R.drawable.ic_call, R.string.h_default, R.string.h_default_text, R.string.choose)
    Health.Item.PERMISSIONS -> ItemText(R.drawable.ic_verified, R.string.h_permissions, R.string.h_permissions_text, R.string.allow)
    Health.Item.RESTRICTED -> ItemText(R.drawable.ic_lock, R.string.restricted_title, Device.restrictedHint, R.string.open)
    Health.Item.FULL_SCREEN -> ItemText(R.drawable.ic_notifications, R.string.h_full_screen, R.string.h_full_screen_text, R.string.open)
    Health.Item.POPUPS -> ItemText(R.drawable.ic_layers, R.string.h_popups, R.string.h_popups_text, R.string.open)
    Health.Item.BATTERY -> ItemText(R.drawable.ic_battery, R.string.h_battery, R.string.h_battery_text, R.string.allow)
    Health.Item.DATA -> ItemText(R.drawable.ic_cell_tower, R.string.data_title, R.string.data_held, R.string.allow)
    Health.Item.AUTOSTART -> ItemText(R.drawable.ic_autostart, R.string.h_autostart, Device.autostartHint, R.string.open)
    Health.Item.OVERLAY -> ItemText(R.drawable.ic_bubble, R.string.h_overlay, R.string.h_overlay_text, R.string.open)
    Health.Item.ACCESSIBILITY -> ItemText(R.drawable.ic_accessibility, R.string.h_accessibility, R.string.h_accessibility_text, R.string.open)
    Health.Item.SHIZUKU -> ItemText(R.drawable.ic_bolt, R.string.shizuku, R.string.h_shizuku_text, R.string.test)
    Health.Item.RECORDING -> ItemText(R.drawable.ic_record, R.string.h_recording, R.string.h_recording_text, R.string.open)
}

/** Their names, for a list of several. */
@Composable
fun namesOf(items: List<Health.Item?>): String =
    android.icu.text.ListFormatter.getInstance(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]).format(items.map { stringResource(if (it == null) R.string.admin_title else textOf(it).title) })

/** Opens the system question "use this app as the phone app?". */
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
    var askRestricted by rememberSaveable { mutableStateOf(false) }
    if (askRestricted) ConfirmDialog(
        stringResource(R.string.restricted_title), stringResource(R.string.restricted_check), stringResource(R.string.restricted_yes), onDismiss = { askRestricted = false },
    ) { askRestricted = false; Graph.settings.restrictedDone.value = android.os.Build.FINGERPRINT; onChange() }
    return { i ->
        when (i) {
            Health.Item.DEFAULT_APP -> default()
            Health.Item.RESTRICTED -> { askRestricted = true; ctx.open(Device.appInfo(ctx)) }
            Health.Item.PERMISSIONS -> ask(Health.missingPermissions(ctx).ifEmpty { Health.permissions })
            Health.Item.FULL_SCREEN -> ctx.open(Health.fullScreenIntent(ctx))
            Health.Item.POPUPS -> ctx.open(Device.xiaomiPermissions(ctx))
            Health.Item.BATTERY -> ctx.open(Device.batteryIntent(ctx))
            Health.Item.DATA -> { Device.openFirst(ctx, MobileData.pages(ctx)); Unit }
            Health.Item.AUTOSTART -> ctx.open(Device.autostartIntent(ctx) ?: Device.appInfo(ctx))
            Health.Item.OVERLAY -> ctx.open(Health.overlayIntent(ctx))
            Health.Item.ACCESSIBILITY -> ctx.open(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Health.Item.SHIZUKU -> Unit // has its own row, see ShizukuTest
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
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text(Device.model, style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.device_line, Device.skin, android.os.Build.VERSION.RELEASE), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            QuickSetUp(checks) { version++ }
            val (needed, more) = checks.partition { it.item !in extras }
            Group(stringResource(R.string.h_calls)) { needed.forEach { CheckRow(it) { fix(it.item) } } }
            Group(stringResource(R.string.h_more)) {
                more.filter { it.item != Health.Item.SHIZUKU }.forEach { CheckRow(it) { fix(it.item) } }
                if (more.any { it.item == Health.Item.SHIZUKU }) {
                    ShizukuTest { version++ }
                    SwitchRow(stringResource(R.string.shizuku_reminder), Graph.settings.shizukuReminder, stringResource(R.string.shizuku_reminder_help), R.drawable.ic_notifications)
                }
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                val told by produceState("", version, rememberResumeCount()) { value = withContext(Dispatchers.IO) { runCatching { Graph.recorder.shizuku.service.value?.restrictedSettings() }.getOrNull().orEmpty() } }
                val open = told == "allow" || io.github.joynix28.dialer.system.MicAccessService.isEnabled(ctx)
                Group(stringResource(R.string.restricted_title)) {
                    CheckLine(if (open) Check.YES else if (told.isNotEmpty()) Check.NO else Check.MAYBE, stringResource(R.string.restricted_title), stringResource(if (open) R.string.res_done else R.string.res_unknown))
                    if (!open) {
                        NavRow(stringResource(R.string.res_step_1), stringResource(R.string.res_step_1_text), R.drawable.ic_accessibility) { ctx.open(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        NavRow(stringResource(R.string.res_step_2), stringResource(Device.restrictedHint), R.drawable.ic_lock) { ctx.open(Device.appInfo(ctx)) }
                    }
                }
            }
            Group(stringResource(R.string.trouble)) {
                NavRow(stringResource(R.string.notif_settings), stringResource(R.string.notif_settings_text), R.drawable.ic_notifications) {
                    ctx.open(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                }
            }
        }
    }
}

/** With Shizuku, one press instead of a walk through the system pages. Shown only when there is something left to grant. */
@Composable
private fun QuickSetUp(checks: List<Health.Check>, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val resumed = rememberResumeCount()
    val ready by produceState(false, resumed, checks) { value = ShizukuWatch.state(ctx, 800) == ShizukuWatch.State.READY }
    var busy by remember { mutableStateOf(false) }
    val left = Health.quick(checks)
    if (!ready || left.isEmpty()) return
    val c = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = c.primaryContainer, contentColor = c.onPrimaryContainer) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AppIcon(R.drawable.ic_bolt, modifier = Modifier.size(28.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.quick_title), style = MaterialTheme.typography.titleMedium)
                    Text(left.map { stringResource(textOf(it).title) }.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Button(enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), onClick = {
                busy = true
                scope.launch {
                    val refused = Health.grant(ctx, left)
                    busy = false
                    messages.show(if (refused.isEmpty()) ctx.getString(R.string.quick_done) else ctx.getString(R.string.quick_left, refused.joinToString(", ") { ctx.getString(textOf(it).title) }))
                    onDone()
                }
            }) { if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = c.onPrimary) else Text(stringResource(R.string.quick_go)) }
        }
    }
}

private val extras = setOf(Health.Item.ACCESSIBILITY, Health.Item.SHIZUKU, Health.Item.RECORDING)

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

private enum class Step { WELCOME, DEFAULT, PERMISSIONS, SYSTEM, BACKGROUND, INTERNET, EXTRAS, SHIZUKU, DONE }

/** Short steps, each skippable: nothing here is needed to look around. */
@Composable
fun Onboarding(onDone: () -> Unit) {
    var step by rememberSaveable { mutableStateOf(Step.WELCOME) }
    var version by remember { mutableIntStateOf(0) }
    var own by rememberSaveable { mutableStateOf(false) }
    if (own) { BackHandler { own = false; version++ }; OwnLinkPage({ own = false; version++ }, null); return }
    val checks = rememberChecks(version)
    val fix = rememberFix(null) { version++ }
    val c = MaterialTheme.colorScheme
    val shizuku = rememberShizuku()
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    // Older phones cannot use it: no page about what they will not have.
    val steps = remember { Step.entries.filter { it != Step.SHIZUKU || Graph.recorder.privilegedSupported } }
    BackHandler(step != Step.WELCOME) { step = steps[steps.indexOf(step) - 1] }

    fun next() { if (step == Step.DONE) onDone() else step = steps[steps.indexOf(step) + 1] }
    fun missing(i: Health.Item) = checks.any { it.item == i && it.status != Health.Status.OK }

    BoxWithConstraints(Modifier.fillMaxSize().background(c.background)) {
        val wide = maxWidth > maxHeight
        val hero: @Composable (Modifier) -> Unit = { m -> Hero(step, m) }
        val body: @Composable (Modifier) -> Unit = { m ->
            Column(m.padding(horizontal = 24.dp, vertical = 20.dp), horizontalAlignment = Alignment.Start) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 18.dp)) {
                    steps.forEach { s ->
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
                            Step.BACKGROUND -> R.string.ob_background to R.string.ob_background_text
                            Step.INTERNET -> R.string.net_title to R.string.net_step_text
                            Step.EXTRAS -> R.string.ob_extras to R.string.ob_extras_text
                            Step.SHIZUKU -> R.string.ob_shizuku to if (shizuku == ShizukuWatch.State.READY) R.string.ob_shizuku_ready else R.string.ob_shizuku_text
                            Step.DONE -> R.string.ob_done to R.string.ob_done_text
                        }
                        Text(stringResource(title), style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
                        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
                        val items = when (s) {
                            Step.SYSTEM -> listOf(Health.Item.RESTRICTED, Health.Item.FULL_SCREEN, Health.Item.POPUPS)
                            Step.BACKGROUND -> listOf(Health.Item.BATTERY, Health.Item.AUTOSTART)
                            Step.EXTRAS -> listOf(Health.Item.ACCESSIBILITY)
                            else -> emptyList()
                        }
                        if (s == Step.SYSTEM || s == Step.BACKGROUND) QuickSetUp(checks) { version++ }
                        if (items.isNotEmpty()) Group {
                            checks.filter { it.item in items }.forEach { k -> CheckRow(k) { fix(k.item) } }
                        }
                        if (s == Step.INTERNET) Group { NoInternetRow() }
                        if (s == Step.SHIZUKU) LinkOffer(shizuku) { own = true }
                        if (s == Step.SHIZUKU) Group(stringResource(if (shizuku == ShizukuWatch.State.READY) R.string.perks_on else R.string.perks_off)) { Perks(shizuku == ShizukuWatch.State.READY) }
                    }
                }
                val action = when {
                    step == Step.DEFAULT && missing(Health.Item.DEFAULT_APP) -> R.string.default_banner_action to { fix(Health.Item.DEFAULT_APP) }
                    step == Step.PERMISSIONS && missing(Health.Item.PERMISSIONS) -> R.string.allow to { fix(Health.Item.PERMISSIONS) }
                    step == Step.SHIZUKU && shizuku != null && shizuku != ShizukuWatch.State.READY -> shizukuAction(shizuku) to { scope.launch { shizukuGo(ctx, shizuku); version++ }; Unit }
                    else -> null
                }
                Button(onClick = action?.second ?: ::next, modifier = Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(action?.first ?: if (step == Step.DONE) R.string.start else R.string.next), style = MaterialTheme.typography.titleMedium)
                }
                if (action != null) TextButton(onClick = ::next, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) { Text(stringResource(if (step == Step.SHIZUKU) R.string.ob_shizuku_skip else R.string.later)) }
            }
        }
        if (wide) Row(Modifier.fillMaxSize()) {
            hero(Modifier.weight(0.8f).fillMaxHeight())
            body(Modifier.weight(1f).fillMaxHeight().safeDrawingPadding())
        } else Column(Modifier.fillMaxSize()) {
            hero(Modifier.fillMaxWidth().weight(if (step == Step.SYSTEM || step == Step.BACKGROUND || step == Step.INTERNET || step == Step.EXTRAS || step == Step.SHIZUKU) 0.42f else 0.8f))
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
        Step.SYSTEM -> R.drawable.ic_notifications
        Step.BACKGROUND -> R.drawable.ic_battery
        Step.INTERNET -> R.drawable.ic_globe
        Step.EXTRAS -> R.drawable.ic_tune
        Step.SHIZUKU -> R.drawable.ic_bolt
        Step.DONE -> R.drawable.ic_check
    }
    val wave = rememberInfiniteTransition(label = "wave")
    val phase by wave.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "phase")
    val glass = rememberGlassState(GlassLevel.LIGHT)
    Box(modifier.clip(RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)), contentAlignment = Alignment.Center) {
        Box(
            Modifier.matchParentSize().glassSource(glass).background(Brush.linearGradient(listOf(Color(0xFF0B3B2A), Color(0xFF15803D), Color(0xFF0E7490)))),
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(64.dp).rings(6, 30.dp, 0.42f) { phase }) }
        Box(Modifier.size(132.dp).glass(glass, 66.dp, Color.White, Color.White.copy(alpha = 0.5f), solid = Color(0xFF1D8F57), veil = 0.1f), contentAlignment = Alignment.Center) {
            AnimatedContent(icon, label = "icon") { AppIcon(it, tint = Color.White, modifier = Modifier.size(56.dp)) }
        }
    }
}
