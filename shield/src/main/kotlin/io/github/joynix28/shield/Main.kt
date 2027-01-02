// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.shield

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button as WideButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.assistant.Pcm
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.mark.Finder
import io.github.joynix28.mark.Marker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class Main : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        // For the tests, on an emulator only.
        if (BuildConfig.DEBUG && intent.getBooleanExtra("on", false)) Shield.turn(this, true)
        setContent {
            val theme by Shield.theme.collectAsStateWithLifecycle()
            val tint by Shield.tint.collectAsStateWithLifecycle()
            val dark = theme == Theme.DARK || theme == Theme.SYSTEM && isSystemInDarkTheme()
            LaunchedEffect(dark) { WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark } }
            val ink = Color(if (dark) tint.dark else tint.light)
            val card = if (dark) Color(0xFF171C1A) else Color.White
            MaterialTheme(
                if (dark) darkColorScheme(primary = ink, onPrimary = Color(0xFF10201A), background = Color(0xFF0C100E), surface = card, surfaceVariant = Color(0xFF252C29), secondaryContainer = ink.copy(alpha = 0.2f).compositeOver(card), onSecondaryContainer = ink)
                else lightColorScheme(primary = ink, background = ink.copy(alpha = 0.05f).compositeOver(card), surface = card, surfaceVariant = Color(0xFFE8EEEB), secondaryContainer = ink.copy(alpha = 0.15f).compositeOver(card), onSecondaryContainer = ink),
            ) { Screen() }
        }
    }
}

@Composable
private fun Screen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val now by Shield.now.collectAsStateWithLifecycle()
    val on by Shield.on.collectAsStateWithLifecycle()
    val auto by Shield.auto.collectAsStateWithLifecycle()
    val way by Shield.way.collectAsStateWithLifecycle()
    val strong by Shield.strong.collectAsStateWithLifecycle()
    val native by Shield.native.collectAsStateWithLifecycle()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { if (Shield.on.value) Guard.start(ctx); while (isActive) { delay(1_000); tick++ } }
    // Asked away from the screen: another app that does not answer must not freeze this one.
    val shizuku = produceState<Shell.State?>(null) { while (true) { value = withContext(Dispatchers.IO) { Shell.state(ctx) }; delay(1_000) } }.value
    val phone = remember(tick) { Shell.phoneApp(ctx) != null }
    val admin = remember(tick) { Admin.active(ctx) }
    fun has(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    val wanted = remember { listOfNotNull(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 }) }
    val granted = remember(tick) { wanted.all(::has) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    // The phone app does what Shizuku does: one of the two is enough.
    val needShizuku = shizuku != null && shizuku != Shell.State.READY && (way == Way.SHIZUKU || way == Way.AUTO && !phone)
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(c.background), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.safeDrawingPadding().widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, color = c.onBackground, modifier = Modifier.fillMaxWidth().padding(start = 6.dp).semantics { heading() })
            Power(on, now) { if (!on && !granted) ask.launch(wanted.toTypedArray()); Shield.turn(ctx, !on) }
            Text(stringResource(if (on && now.step == Step.OFF) R.string.s_linking else Guard.title(now)), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = c.onBackground, textAlign = TextAlign.Center)
            Text(if (on && now.step == Step.OFF) stringResource(R.string.t_linking) else Guard.text(ctx, now), style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 20.dp))
            if (now.step == Step.ON) FilledTonalButton({ Guard.say(ctx) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.say_now)) }
            if (on && now.step == Step.NO_LINK) {
                WideButton({ Guard.again(ctx) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.try_again)) }
                // Where its own link is opened.
                if (phone && way != Way.SHIZUKU) FilledTonalButton({ Shell.phoneApp(ctx)?.let { ctx.packageManager.getLaunchIntentForPackage(it) }?.let { runCatching { ctx.startActivity(it) } } }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.open_phone)) }
            }
            // Its update is looked for in its own pages.
            if (on && now.why == R.string.t_phone_old) FilledTonalButton({ Shell.phoneApp(ctx)?.let { ctx.packageManager.getLaunchIntentForPackage(it) }?.let { runCatching { ctx.startActivity(it) } } }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.open_phone)) }
            else if (on && (now.step == Step.LEFT_ALONE || now.step == Step.NO_WAY)) FilledTonalButton({ Guard.protect(ctx) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.protect_this)) }
            if (needShizuku || !granted) Card(R.string.to_do) {
                if (!granted) Todo(R.string.need_mic, R.string.allow) { ask.launch(wanted.toTypedArray()) }
                if (needShizuku) Todo(
                    when (shizuku) { Shell.State.MISSING -> R.string.need_shizuku; Shell.State.STOPPED -> R.string.need_start; else -> R.string.need_allow },
                    when (shizuku) { Shell.State.MISSING -> R.string.install; Shell.State.STOPPED -> R.string.open; else -> R.string.allow },
                ) {
                    when (shizuku) {
                        Shell.State.MISSING -> runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))) }
                        Shell.State.STOPPED -> ctx.packageManager.getLaunchIntentForPackage(Shell.PACKAGE)?.let { ctx.startActivity(it) }
                        else -> Shell.ask()
                    }
                }
            }
            Card(R.string.protection) {
                Toggle(R.string.auto, if (auto) R.string.auto_yes else R.string.auto_no, auto) { Shield.auto(it) }
                Toggle(R.string.strong, R.string.strong_text, strong) { Shield.strong(it) }
                Toggle(R.string.native_ear, R.string.native_ear_text, native) { Shield.native(it) }
            }
            Refusal()
            Link(way, phone)
            Card(R.string.app) {
                Toggle(R.string.admin, R.string.admin_text, admin) { if (it) runCatching { ctx.startActivity(Admin.ask(ctx)) } else { Admin.leave(ctx); tick++ } }
                Todo(R.string.widget_text, R.string.add) { Button.place(ctx) }
                Update(scope)
            }
            Look()
            Trial(has(Manifest.permission.RECORD_AUDIO)) { ask.launch(wanted.toTypedArray()) }
            Card(R.string.good_to_know) {
                listOf(R.string.k_who, R.string.k_time, R.string.k_apps).forEach { Text("•  " + stringResource(it), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) }
            }
            TextButton({ ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", report(ctx))) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.report)) }
        }
    }
}

private fun report(ctx: Context) = "Protector ${BuildConfig.VERSION_NAME}, ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\nShizuku ${Shell.state(ctx)}, phone app ${Shell.phoneApp(ctx)}, way ${Shield.way.value} by ${Shell.by.value}, on ${Shield.on.value} auto ${Shield.auto.value}, now ${Shield.now.value}, call way ${Shield.good}\n\n${Journal.text()}"

/** The only thing most people will ever touch. Waves leave it while a voice is protected. */
@Composable
private fun Power(on: Boolean, n: Now, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val bad = on && (n.step == Step.NO_WAY || n.step == Step.NO_LINK)
    val ink by animateColorAsState(if (bad) Color(0xFFC0392B) else if (on) c.primary else c.outline, label = "ink")
    val live = n.step == Step.ON || n.step == Step.OPENING
    val phase = if (live) rememberInfiniteTransition(label = "waves").animateFloat(0f, 1f, infiniteRepeatable(tween(2_200, easing = LinearEasing)), label = "phase").value else 0.5f
    val label = stringResource(if (on) R.string.stop else R.string.start)
    Box(
        Modifier.size(270.dp).drawBehind { if (on) for (i in 0..2) { val x = (i + phase) / 3f; drawCircle(ink, 88.dp.toPx() + 46.dp.toPx() * x, alpha = 0.26f * (1 - x)) } },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(176.dp).clip(CircleShape).background(Brush.linearGradient(listOf(ink, ink.copy(alpha = 0.72f).compositeOver(Color(0xFF0A2A30))))).toggleable(on, role = Role.Switch) { onClick() }.semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(R.drawable.ic_shield), null, Modifier.size(84.dp), Color.White.copy(alpha = if (on) 1f else 0.8f)) }
    }
}

/** What every recorder hears: words. */
@Composable
private fun Refusal() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val say by Shield.say.collectAsStateWithLifecycle()
    val law by Shield.law.collectAsStateWithLifecycle()
    val tongue by Shield.tongue.collectAsStateWithLifecycle()
    val own by Shield.own.collectAsStateWithLifecycle()
    var playing by remember { mutableStateOf(false) }
    var mute by remember { mutableStateOf(false) }
    Card(R.string.refusal) {
        Toggle(R.string.say, R.string.say_text, say) { Shield.say(it) }
        Toggle(R.string.law, R.string.law_text, law) { Shield.law(it) }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tongue.entries.forEach { t -> Pill(t.label, t == tongue) { Shield.tongue(t); mute = false } }
        }
        OutlinedTextField(own, { Shield.own(it) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.own)) }, placeholder = { Text(tongue.short + if (law) " " + tongue.law else "") }, minLines = 2)
        if (mute) Text(stringResource(R.string.no_voice), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(6.dp))
        FilledTonalButton(enabled = !playing, onClick = { scope.launch { playing = true; val s = Spoken.sound(ctx); mute = s == null; if (s != null) runCatching { play(s) }; playing = false } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.hear)) }
    }
}

@Composable
private fun Link(way: Way, phone: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val by by Shell.by.collectAsStateWithLifecycle()
    var asking by remember { mutableStateOf(false) }
    var refused by remember { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme
    Card(R.string.link) {
        listOf(Way.AUTO to (R.string.way_auto to R.string.way_auto_text), Way.SHIZUKU to (R.string.way_shizuku to R.string.way_shizuku_text), Way.PHONE to (R.string.way_phone to R.string.way_phone_text)).forEach { (w, t) ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).selectable(way == w, role = Role.RadioButton) { refused = false; Shield.way(ctx, w) }.padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(stringResource(t.first), style = MaterialTheme.typography.titleMedium); Text(stringResource(t.second), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant) }
                RadioButton(way == w, null, Modifier.padding(start = 12.dp))
            }
        }
        by?.let { Text(stringResource(if (it == Way.SHIZUKU) R.string.by_shizuku else R.string.by_phone), style = MaterialTheme.typography.labelLarge, color = c.primary, modifier = Modifier.padding(6.dp)) }
        if (refused) Text(stringResource(if (phone) R.string.phone_refused else R.string.need_phone), style = MaterialTheme.typography.bodyMedium, color = c.error, modifier = Modifier.padding(6.dp))
        if (by != Way.PHONE) FilledTonalButton(enabled = !asking, onClick = { scope.launch { asking = true; Shield.way(ctx, Way.PHONE); delay(400); refused = Shell.soon(ctx) == null; asking = false } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(if (asking) R.string.asking else R.string.ask_phone)) }
    }
}

@Composable
private fun Look() = Card(R.string.look) {
    val theme by Shield.theme.collectAsStateWithLifecycle()
    val tint by Shield.tint.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Theme.SYSTEM to R.string.system, Theme.LIGHT to R.string.light, Theme.DARK to R.string.dark).forEach { (t, l) -> Pill(stringResource(l), theme == t, Modifier.weight(1f)) { Shield.theme(t) } }
    }
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf(Tint.GREEN to R.string.green, Tint.BLUE to R.string.blue, Tint.VIOLET to R.string.violet, Tint.ROSE to R.string.rose).forEach { (t, l) ->
            val name = stringResource(l)
            Box(Modifier.size(52.dp).clip(CircleShape).background(if (tint == t) MaterialTheme.colorScheme.onSurface else Color.Transparent).padding(4.dp).clip(CircleShape).background(Color(t.light)).selectable(tint == t, role = Role.RadioButton) { Shield.tint(t) }.semantics { contentDescription = name })
        }
    }
}

@Composable
private fun Pill(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(
    modifier.clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant).selectable(on, role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center,
) { Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) }

@Composable
private fun Toggle(title: Int, text: Int, on: Boolean, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).toggleable(on, role = Role.Switch, onValueChange = onChange).padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(stringResource(title), style = MaterialTheme.typography.titleMedium); Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    Switch(on, null, Modifier.padding(start = 12.dp))
}

@Composable
private fun Update(scope: CoroutineScope) {
    val ctx = LocalContext.current
    val s by Renew.state.collectAsStateWithLifecycle()
    val part by Renew.part.collectAsStateWithLifecycle()
    val busy = s == Renew.State.LOOKING || s == Renew.State.FETCHING || s == Renew.State.INSTALLING
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.titleMedium)
            Text(
                when (s) {
                    Renew.State.NOTHING -> stringResource(R.string.u_nothing); Renew.State.LOOKING -> stringResource(R.string.u_looking); Renew.State.LATEST -> stringResource(R.string.u_latest)
                    Renew.State.FOUND -> stringResource(R.string.u_found, Renew.release?.version.orEmpty()); Renew.State.FETCHING -> stringResource(R.string.u_fetching, (part * 100).toInt())
                    Renew.State.INSTALLING -> stringResource(R.string.u_installing); Renew.State.FAILED -> stringResource(R.string.u_failed)
                },
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilledTonalButton(enabled = !busy, onClick = {
            if (s != Renew.State.FOUND) scope.launch { Renew.look() }
            else if (!ctx.packageManager.canRequestPackageInstalls()) runCatching { ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName))) }
            else Shield.scope.launch { Renew.install(ctx.applicationContext) }
        }) { Text(stringResource(if (s == Renew.State.FOUND) R.string.install else R.string.u_look)) }
    }
}

@Composable
private fun Card(title: Int, content: @Composable ColumnScope.() -> Unit) = Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp).semantics { heading() })
        content()
    }
}

@Composable
private fun Todo(text: Int, button: Int, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f)); FilledTonalButton(onClick) { Text(stringResource(button)) }
}

/** Fifteen seconds of the user's own voice: is the mark found in it, and can it be heard? */
@Composable
private fun Trial(allowed: Boolean, onAsk: () -> Unit) {
    val scope = rememberCoroutineScope()
    var said by remember { mutableStateOf<ShortArray?>(null) }
    var left by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<Finder?>(null) }
    var playing by remember { mutableStateOf(false) }
    Card(R.string.trial) {
        Text(
            when { left > 0 -> stringResource(R.string.trial_speak, left); result?.found == true -> stringResource(R.string.trial_good); result != null -> stringResource(R.string.trial_bad); else -> stringResource(R.string.trial_text) },
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
        )
        WideButton(enabled = left == 0 && !playing, onClick = {
            if (!allowed) onAsk() else scope.launch {
                result = null; said = null
                val s = runCatching { record { left = it } }.getOrNull(); left = 0
                if (s != null) { said = s; result = withContext(Dispatchers.Default) { Finder().also { f -> val b = Pcm.bytes(marked(s)); f.hear(b, b.size); f.end() } } }
            }
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(if (left > 0) R.string.trial_on else R.string.trial_go)) }
        said?.let { s ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(false to R.string.hear_plain, true to R.string.hear_marked).forEach { (m, t) ->
                    FilledTonalButton(enabled = !playing, onClick = { scope.launch { playing = true; runCatching { play(if (m) marked(s) else s) }; playing = false } }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(stringResource(t)) }
                }
            }
        }
    }
}

private fun marked(s: ShortArray) = s.copyOf().also { Marker().write(it) }

@SuppressLint("MissingPermission")
private suspend fun record(left: (Int) -> Unit): ShortArray = withContext(Dispatchers.IO) {
    val r = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16_000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, 32_000)
    try {
        r.startRecording()
        val b = ShortArray(16_000 * 15); var got = 0
        while (got < b.size && isActive) { left(15 - got / 16_000); val n = r.read(b, got, minOf(1_600, b.size - got)); if (n <= 0) error("no microphone"); got += n }
        b
    } finally { r.release() }
}

private suspend fun play(s: ShortArray) {
    val t = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(16_000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(s.size * 2).build()
    try { t.write(s, 0, s.size); t.play(); delay(s.size / 16L + 200) } finally { t.release() }
}
