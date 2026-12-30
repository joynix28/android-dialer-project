// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import io.github.joynix28.dialer.BuildConfig
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.system.Device
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.system.MobileData
import io.github.joynix28.dialer.system.Net
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.telecom.Haptics
import io.github.joynix28.dialer.telecom.Ringer
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.copy
import kotlin.math.log10
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Each part of the phone a call relies on, checked in one tap, and a report to paste in a bug. */
@Composable
fun TestsPage(nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf<String?>(null) }
    val ringer = remember(ctx) { Ringer(ctx) }
    DisposableEffect(ringer) { onDispose { ringer.stop() } }
    val mic = rememberPermissionRequest { ok -> if (ok) running = "mic" }

    @Composable
    fun test(id: String, title: Int, text: String?, icon: Int, onStart: () -> Unit) = InfoRow(stringResource(title), text, icon) {
        FilledTonalButton(onClick = { if (running == id) running = null else { running = id; onStart() } }) { Text(stringResource(if (running == id) R.string.stop else R.string.test)) }
    }

    Page(stringResource(R.string.tests), onBack = nav::back) { p ->
        GroupColumn(p) {
            Group(stringResource(R.string.tests_sound)) {
                test("mic", R.string.test_mic, stringResource(R.string.test_mic_text), R.drawable.ic_mic) {
                    if (!Health.granted(ctx, Manifest.permission.RECORD_AUDIO)) { running = null; mic(listOf(Manifest.permission.RECORD_AUDIO)) }
                }
                if (running == "mic") MicLevel()
                test("earpiece", R.string.test_earpiece, stringResource(R.string.test_earpiece_text), R.drawable.ic_earpiece) {
                    scope.launch {
                        val t = runCatching { ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80) }.getOrNull()
                        t?.startTone(ToneGenerator.TONE_SUP_RINGTONE, 2500)
                        delay(2600); t?.release()
                        if (running == "earpiece") running = null
                    }
                }
                test("ring", R.string.test_ring, null, R.drawable.ic_music) {
                    ringer.start(null, "")
                    scope.launch { delay(5_000); if (running == "ring") running = null }
                }
                if (running != "ring") androidx.compose.runtime.LaunchedEffect(running) { ringer.stop() }
                test("vibrate", R.string.test_vibration, null, R.drawable.ic_vibration) {
                    runCatching { Haptics.vibrator(ctx)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), -1)) }
                    scope.launch { delay(900); if (running == "vibrate") running = null }
                }
            }
            Group(stringResource(R.string.tests_sensors)) {
                test("near", R.string.test_proximity, stringResource(R.string.test_proximity_text), R.drawable.ic_touch_app) {}
                if (running == "near") Near()
            }
            Group(stringResource(R.string.tests_links)) {
                var data by remember { mutableStateOf<MobileData.Answer?>(null) }
                val words = when (data) { null -> R.string.data_test; MobileData.Answer.WORKS -> R.string.data_works; MobileData.Answer.NO_SIGNAL -> R.string.data_none; MobileData.Answer.CLOSED -> R.string.data_closed }
                test("data", R.string.data_title, stringResource(if (running == "data") R.string.data_testing else words), R.drawable.ic_cell_tower) {
                    if (Net.missing()) running = null else scope.launch { data = MobileData.test(ctx); if (running == "data") running = null }
                }
                if (data == MobileData.Answer.CLOSED) NavRow(stringResource(R.string.data_open), null, R.drawable.ic_settings) { Device.openFirst(ctx, MobileData.pages(ctx).reversed()) }
                ShizukuTest()
                NavRow(stringResource(R.string.con_title), stringResource(R.string.con_short), R.drawable.ic_history) { nav.open(io.github.joynix28.dialer.ui.Dest.CONSOLE) }
            }
            Group(stringResource(R.string.report)) {
                val text by produceState("") { value = withContext(Dispatchers.IO) { report(ctx) } }
                NavRow(stringResource(R.string.report_copy), stringResource(R.string.report_copy_text), R.drawable.ic_content_copy, chevron = false) { ctx.copy(text) }
                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
            }
        }
    }
}

/** State of Shizuku in words, and a button that tries for real. Used here, at first launch and in the recorder settings. */
@Composable
fun ShizukuTest(onChanged: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var version by remember { mutableStateOf(0) }
    val state by produceState<ShizukuWatch.State?>(null, version) { value = ShizukuWatch.state(ctx, waitMs = 1_500) }
    var result by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val possible = Graph.recorder.privilegedSupported
    InfoRow(
        stringResource(R.string.shizuku),
        result ?: if (!possible) stringResource(R.string.needs_android12) else state?.let { stringResource(it.text) }, R.drawable.ic_bolt,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
        else FilledTonalButton(
            enabled = possible && state != null,
            onClick = {
                when (state) {
                    ShizukuWatch.State.NOT_INSTALLED -> ctx.startActivity(ShizukuWatch.installIntent())
                    ShizukuWatch.State.STOPPED -> { ShizukuWatch.openIntent(ctx)?.let { ctx.startActivity(it) }; version++ }
                    else -> {
                        busy = true
                        scope.launch {
                            result = runCatching { Graph.recorder.shizuku.testAndRepair() }.getOrElse { it.message }
                            if (ShizukuWatch.state(ctx) == ShizukuWatch.State.READY) { Graph.settings.shizukuUsed.value = true; ShizukuWatch.hide(ctx) }
                            busy = false; version++; onChanged()
                        }
                    }
                }
            },
        ) { Text(stringResource(when (state) { ShizukuWatch.State.NOT_INSTALLED -> R.string.install; ShizukuWatch.State.STOPPED -> R.string.open; else -> R.string.test })) }
    }
}

@SuppressLint("MissingPermission") // started only once the permission is there
@Composable
private fun MicLevel() {
    val level by produceState(0f) {
        withContext(Dispatchers.IO) {
            val rate = 16_000
            val size = maxOf(AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), 3200)
            val r = runCatching { AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size) }.getOrNull() ?: return@withContext
            try {
                r.startRecording()
                val buf = ShortArray(1600)
                while (currentCoroutineContext().isActive) {
                    val n = r.read(buf, 0, buf.size)
                    if (n <= 0) break
                    var sum = 0.0
                    for (i in 0 until n) sum += buf[i].toDouble() * buf[i]
                    val db = 20 * log10(sqrt(sum / n) / 32768 + 1e-6)
                    value = ((db + 60) / 50).toFloat().coerceIn(0f, 1f)
                }
            } finally { runCatching { r.stop() }; r.release() }
        }
    }
    val shown by animateFloatAsState(level, label = "mic")
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        Box(Modifier.fillMaxWidth(shown.coerceAtLeast(0.02f)).height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
    }
}

@Composable
private fun Near() {
    val ctx = LocalContext.current
    var near by remember { mutableStateOf<Boolean?>(null) }
    DisposableEffect(ctx) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val s = sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) { near = e.values[0] < minOf(e.sensor.maximumRange, 5f) }
            override fun onAccuracyChanged(x: Sensor?, a: Int) = Unit
        }
        if (s != null) sm.registerListener(l, s, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(l) }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(16.dp).clip(CircleShape).background(if (near == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
        Text(stringResource(when (near) { null -> R.string.test_waiting; true -> R.string.test_near; false -> R.string.test_far }), style = MaterialTheme.typography.bodyLarge)
    }
}

/** Nothing personal: no number, no name, no account. */
internal suspend fun report(ctx: android.content.Context): String = buildString {
    appendLine("Téléphone ${BuildConfig.VERSION_NAME}, joynix28")
    appendLine("${Device.model}, ${Build.MODEL} (${Device.skin}), Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
    appendLine("ABI: ${Build.SUPPORTED_ABIS.joinToString()}")
    appendLine("SIM: ${Graph.sims.list().size}, ${Graph.sims.countryIso}")
    appendLine("Shizuku: ${ShizukuWatch.state(ctx)}, way ${Graph.settings.shizukuWay.value} by ${Graph.recorder.shizuku.way}, why not ${Graph.recorder.shizuku.trouble.value}, administrator ${io.github.joynix28.dialer.system.Admin.active(ctx)}, root asked ${Graph.settings.useRoot.value}, linked ${io.github.joynix28.dialer.system.RootLink.service.value != null}, own link: paired ${io.github.joynix28.dialer.system.OwnLink.paired.value}, there ${io.github.joynix28.dialer.system.OwnLink.service.value != null}, ${io.github.joynix28.dialer.system.OwnLink.status.value.why}")
    appendLine("Recording: ${runCatching { Graph.recorder.readiness().name }.getOrDefault("?")}")
    appendLine("AI: first ${Graph.settings.aiProvider.value}; " + io.github.joynix28.dialer.ai.Doors.all().joinToString { d -> "$d " + (io.github.joynix28.dialer.ai.Doors.said.value[d]?.let { it.why?.kind?.name ?: "works" } ?: "not asked yet") })
    val a = Graph.settings
    appendLine("Assistant: on ${a.assistant.value}, way ${a.assistantWay.value}, heard ${a.assistantProven.value == Build.FINGERPRINT}, refused ${a.assistantRefused.value == Build.FINGERPRINT}")
    // Outside a call this only says what the phone declares: a real call is the only proof.
    Graph.recorder.shizuku.service.value?.let { s -> appendLine("Call audio: " + runCatching { "${s.bridgeProbe()} ${s.bridgeInfo()}" }.getOrElse { it.message }) }
    Health.check(ctx).forEach { appendLine("${it.item}: ${it.status}") }
    val journal = Journal.text()
    if (journal.isNotEmpty()) { appendLine(); appendLine(journal) }
}.trim()
