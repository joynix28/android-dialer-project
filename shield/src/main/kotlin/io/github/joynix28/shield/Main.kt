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
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.assistant.Pcm
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.mark.Finder
import io.github.joynix28.mark.Marker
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
        if (BuildConfig.DEBUG) intent.getStringExtra("wish")?.let { w -> Shield.want(this, Wish.valueOf(w)) }
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(if (dark) darkColorScheme(primary = Color(0xFF6EDB98), onPrimary = Color(0xFF00391A), background = Color(0xFF0D1210), surface = Color(0xFF171D19), surfaceVariant = Color(0xFF232B26), secondaryContainer = Color(0xFF1F4A31), onSecondaryContainer = Color(0xFFBDEFCF))
            else lightColorScheme(primary = Color(0xFF128A48), background = Color(0xFFF3FAF5), surface = Color.White, surfaceVariant = Color(0xFFE6F1EA), secondaryContainer = Color(0xFFCDEFD9), onSecondaryContainer = Color(0xFF04391B))) { Screen() }
        }
    }
}

@Composable
private fun Screen() {
    val ctx = LocalContext.current
    val now by Shield.now.collectAsStateWithLifecycle()
    val wish by Shield.wish.collectAsStateWithLifecycle()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { if (Shield.wish.value != Wish.NEVER) Guard.start(ctx); while (isActive) { delay(1_000); tick++ } }
    val shizuku = remember(tick) { Shell.state(ctx) }
    fun has(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    val wanted = remember { listOfNotNull(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 }) }
    val granted = remember(tick) { wanted.all(::has) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val c = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(c.background), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.safeDrawingPadding().widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, color = c.onBackground, modifier = Modifier.padding(start = 6.dp, top = 6.dp).semantics { heading() })
            Status(now)
            if (now.step == Step.LEFT_ALONE || now.step == Step.NO_WAY) FilledTonalButton({ Guard.protect(ctx) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.protect_this)) }
            if (shizuku != Shell.State.READY || !granted) Card(R.string.to_do) {
                if (!granted) Todo(R.string.need_mic, R.string.allow) { ask.launch(wanted.toTypedArray()) }
                if (shizuku != Shell.State.READY) Todo(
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
            Card(R.string.which_calls) {
                listOf(Wish.ALWAYS to (R.string.w_always to R.string.w_always_text), Wish.NEXT to (R.string.w_next to R.string.w_next_text), Wish.NEVER to (R.string.w_never to R.string.w_never_text)).forEach { (w, t) ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).selectable(wish == w, role = Role.RadioButton) { Shield.want(ctx, w) }.padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(stringResource(t.first), style = MaterialTheme.typography.titleMedium); Text(stringResource(t.second), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant) }
                        RadioButton(wish == w, null, Modifier.padding(start = 10.dp))
                    }
                }
            }
            Trial(has(Manifest.permission.RECORD_AUDIO)) { ask.launch(wanted.toTypedArray()) }
            Card(R.string.good_to_know) {
                listOf(R.string.k_who, R.string.k_time, R.string.k_apps).forEach { Text("•  " + stringResource(it), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) }
            }
            TextButton({ ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", report(ctx))) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.report)) }
        }
    }
}

private fun report(ctx: Context) = "Shield ${BuildConfig.VERSION_NAME}, ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\nShizuku ${Shell.state(ctx)}, wish ${Shield.wish.value}, now ${Shield.now.value}, way ${Shield.good}\n\n${Journal.text()}"

@Composable
private fun Status(n: Now) {
    val good = n.step == Step.ON || n.step == Step.WAITING; val bad = n.step == Step.NO_WAY || n.step == Step.NO_SHIZUKU
    val a by animateColorAsState(if (good) Color(0xFF14994F) else if (bad) Color(0xFFC0392B) else Color(0xFF5F6B65), label = "a"); val b by animateColorAsState(if (good) Color(0xFF0B6B52) else if (bad) Color(0xFF8E1F2F) else Color(0xFF3C4642), label = "b")
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Brush.linearGradient(listOf(a, b))).padding(22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_shield), null, Modifier.size(30.dp), Color.White) }
        Column { Text(stringResource(Guard.title(n)), style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.SemiBold); Text(Guard.text(LocalContext.current, n), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.94f)) }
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
        Button(enabled = left == 0 && !playing, onClick = {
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
