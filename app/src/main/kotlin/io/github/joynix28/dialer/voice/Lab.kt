// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.system.Net
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.UiCall
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.call.GlassChip
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.OfflineCard
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.ShizukuGap
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.rememberShizuku
import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.copy
import io.github.joynix28.dialer.ui.screens.Chip as Choice
import io.github.joynix28.dialer.ui.screens.report
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The user's voice, changed during a call. Off until asked for, and everything is fetched only then. */
object Lab {
    @Volatile private var made: Voices? = null
    internal fun voices(ctx: Context): Voices = made ?: synchronized(this) { made ?: Voices(ctx.applicationContext).also { made = it } }

    /** The line is held for the user's voice, changed or only signed. */
    val busy: StateFlow<Boolean> = VoiceCall.busy
    val changed: StateFlow<Boolean> = VoiceCall.changed
    suspend fun follow(ctx: Context) = VoiceCall.follow(ctx)
    fun recover(ctx: Context) = VoiceCall.recover(ctx)

    /** The engine is made for processors of 64 bits; older ones would be too slow anyway. */
    private val possible = android.os.Process.is64Bit()

    @Composable
    fun Row(nav: Navigator) = if (!possible) Unit else NavRow(stringResource(R.string.lab_title), stringResource(R.string.lab_short), R.drawable.ic_voice) { nav.open(Dest.VOICE_LAB) }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun Chip(call: UiCall) {
        if (!possible) return
        val ctx = LocalContext.current
        val v = voices(ctx)
        val shown by v.on.collectAsStateWithLifecycle()
        val ready by v.ready.collectAsStateWithLifecycle()
        val said by VoiceCall.now.collectAsStateWithLifecycle()
        val changed by VoiceCall.changed.collectAsStateWithLifecycle()
        // The line may be held for Protector alone: this button is not about that.
        val now = if (changed) said else VoiceCall.Now()
        val picked by v.picked.collectAsStateWithLifecycle()
        val calls by CallManager.ui.collectAsStateWithLifecycle()
        val assistant by Graph.assistant.ui.collectAsStateWithLifecycle()
        var open by remember { mutableStateOf(false) }
        if (!shown || !ready || call.emergency || !VoiceCall.fits(calls) || assistant.active) return
        val other = now.state == VoiceCall.State.ON || now.state == VoiceCall.State.WAITING
        val early = call.phase == CallPhase.DIALING
        GlassChip(R.drawable.ic_voice, if (other) picked.label else stringResource(R.string.lab_mine), on = other) { open = true }
        if (open) ModalBottomSheet(modifier = Modifier.taps(), onDismissRequest = { open = false }) {
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(R.string.lab_title), style = MaterialTheme.typography.titleLarge)
                Text(words(now), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val on = other || now.state == VoiceCall.State.OPENING
                val ask = rememberPermissionRequest { ok -> if (ok) VoiceCall.start(ctx) }
                if (on) FilledTonalButton({ VoiceCall.stop() }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.lab_stop)) }
                else Button({ if (Health.granted(ctx, Manifest.permission.RECORD_AUDIO)) VoiceCall.start(ctx) else ask(listOf(Manifest.permission.RECORD_AUDIO)) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(if (early) R.string.lab_ready else R.string.lab_start)) }
                if (now.state == VoiceCall.State.WAITING) {
                    val trial by VoiceCall.trial.collectAsStateWithLifecycle()
                    FilledTonalButton({ VoiceCall.listen() }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = trial == 0) { Text(trying(trial)) }
                }
                if (now.state == VoiceCall.State.ON) {
                    FilledTonalButton({ VoiceCall.other(ctx, twice = false) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.lab_deaf)) }
                    FilledTonalButton({ VoiceCall.other(ctx, twice = true) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.lab_twice)) }
                }
                Picker(v)
                if (now.state == VoiceCall.State.ON) {
                    Text(stringResource(R.string.lab_way_text), style = MaterialTheme.typography.titleSmall)
                    FilledTonalButton({ VoiceCall.heard(ctx, VoiceCall.Heard.ALONE); open = false }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.lab_alone)) }
                    FilledTonalButton({ VoiceCall.heard(ctx, VoiceCall.Heard.BOTH) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.lab_both)) }
                    FilledTonalButton({ VoiceCall.heard(ctx, VoiceCall.Heard.NOTHING) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.lab_nothing)) }
                }
            }
        }
    }

    @Composable
    private fun trying(step: Int): String = stringResource(when (step) { 1 -> R.string.lab_speak; 2 -> R.string.lab_working; 3 -> R.string.lab_playing; else -> R.string.lab_try })

    @Composable
    private fun words(n: VoiceCall.Now): String = when (n.state) {
        VoiceCall.State.OFF -> stringResource(R.string.lab_off)
        VoiceCall.State.WAITING -> stringResource(R.string.lab_waiting)
        VoiceCall.State.OPENING -> stringResource(if (n.step == 0) R.string.lab_opening else R.string.lab_other)
        VoiceCall.State.ON -> listOfNotNull(stringResource(if (n.sure || n.pure) R.string.lab_pure else R.string.lab_on), if (n.late > 0) stringResource(R.string.lab_late, n.late) else null, if (n.slow) stringResource(R.string.lab_slow) else null).joinToString(" ")
        VoiceCall.State.NO_SHIZUKU -> stringResource(R.string.lab_no_shizuku)
        VoiceCall.State.NO_WAY -> stringResource(R.string.lab_no_way)
        VoiceCall.State.NO_MIC -> stringResource(R.string.lab_no_mic)
        VoiceCall.State.BROKEN -> stringResource(R.string.lab_broken)
    }

    @OptIn(ExperimentalLayoutApi::class)
    @Composable
    private fun Picker(v: Voices) {
        val picked by v.picked.collectAsStateWithLifecycle()
        val shift by v.shift.collectAsStateWithLifecycle()
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                VOICES.forEach { x -> Choice(x.label, x == picked) { v.pick(x) } }
            }
            Text(stringResource(if (shift == 0) R.string.lab_pitch else if (shift > 0) R.string.lab_higher else R.string.lab_lower), style = MaterialTheme.typography.titleSmall)
            Slider(shift.toFloat(), { v.shift(it.roundToInt()) }, valueRange = -6f..6f, steps = 11)
        }
    }

    @Composable
    fun Page(nav: Navigator) {
        val ctx = LocalContext.current
        val v = voices(ctx)
        val scope = rememberCoroutineScope()
        val messages = LocalMessages.current
        val on by v.on.collectAsStateWithLifecycle()
        val ready by v.ready.collectAsStateWithLifecycle()
        val progress by v.progress.collectAsStateWithLifecycle()
        val shizuku = rememberShizuku()
        // 0 nothing, 1 listening, 2 working, 3 playing.
        var trial by remember { mutableStateOf(0) }
        fun test() { if (trial == 0) scope.launch { runCatching { hear(v) { trial = it } }.onFailure { messages.show(ctx.getString(R.string.lab_trial_broken)) }; trial = 0 } }
        val ask = rememberPermissionRequest { ok -> if (ok) test() }
        Page(stringResource(R.string.lab_title), onBack = nav::back) { p ->
            GroupColumn(p) {
                // Android only opens the sound of calls from version 13 on. Below, the voices can still be tried.
                val able = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
                if (!able) Group { InfoRow(stringResource(R.string.lab_old), stringResource(R.string.lab_old_text), R.drawable.ic_info) } else ShizukuGap(shizuku, R.string.lab_no_shizuku) { nav.open(Dest.SHIZUKU) }
                if (!ready) OfflineCard()
                Group {
                    if (ready) SwitchRow(stringResource(R.string.lab_button), on, stringResource(R.string.lab_button_text), R.drawable.ic_voice, enabled = able && (shizuku == ShizukuWatch.State.READY || on)) { v.switch(it) }
                    else Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.lab_fetch_text), style = MaterialTheme.typography.bodyLarge)
                        progress?.let { x -> LinearProgressIndicator({ x }, Modifier.fillMaxWidth()) }
                        // Goes on when the page is left: the app's own scope.
                        Button(enabled = progress == null, onClick = { if (!Net.missing()) Graph.scope.launch { if (v.fetch() != null) messages.show(ctx.getString(R.string.lab_fetch_failed)) } }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(if (progress == null) R.string.lab_fetch else R.string.lab_fetching)) }
                    }
                }
                if (ready) {
                    Group(stringResource(R.string.lab_voices)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Picker(v)
                            FilledTonalButton(enabled = trial == 0, onClick = { if (Health.granted(ctx, Manifest.permission.RECORD_AUDIO)) test() else ask(listOf(Manifest.permission.RECORD_AUDIO)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                                Text(trying(trial))
                            }
                        }
                    }
                    Group { NavRow(stringResource(R.string.lab_forget), stringResource(R.string.lab_forget_text), R.drawable.ic_delete, chevron = false) { VoiceCall.stop(); v.switch(false); scope.launch(Dispatchers.IO) { v.forget() } } }
                }
                Group { NavRow(stringResource(R.string.lab_report), stringResource(R.string.lab_report_text), R.drawable.ic_content_copy, chevron = false) { scope.launch { ctx.copy(withContext(Dispatchers.IO) { report(ctx) }) } } }
                Group { InfoRow(stringResource(R.string.lab_care), stringResource(R.string.lab_care_text), R.drawable.ic_info) }
            }
        }
    }

    /** Four seconds in, the same four seconds out, in the voice picked. */
    @SuppressLint("MissingPermission")
    private suspend fun hear(v: Voices, step: (Int) -> Unit) {
        step(1)
        val x = withContext(Dispatchers.IO) {
            val rate = 16_000
            val r = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(rate, AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)))
            try {
                r.startRecording()
                val b = ShortArray(rate * 4)
                var got = 0
                while (got < b.size) { val n = r.read(b, got, minOf(1_600, b.size - got)); if (n <= 0) error("no microphone"); got += n }
                b
            } finally { r.release() }
        }
        step(2)
        val y = withContext(Dispatchers.Default) {
            Changer(v).use { c -> val out = ArrayList<ShortArray>(); for (i in 0 until x.size / 640) out += c.push(x.copyOfRange(i * 640, (i + 1) * 640)); ShortArray(out.sumOf { it.size }).also { all -> var at = 0; out.forEach { it.copyInto(all, at); at += it.size } } }
        }
        step(3)
        play(null, y) { true }
    }

    /** @param ctx during a call: through the loudspeaker or the headset, the phone is not at the ear. */
    internal suspend fun play(ctx: Context?, y: ShortArray, going: () -> Boolean) {
        if (y.isEmpty()) return
        val t = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(16_000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(y.size * 2).build()
        try { t.write(y, 0, y.size); 
            if (ctx != null) ctx.getSystemService(AudioManager::class.java)?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.let { all ->
                val own = setOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET)
                if (all.none { it.type in own }) all.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.let { t.preferredDevice = it }
            }
            t.play()
            var left = y.size * 1000L / 16_000 + 200
            while (left > 0 && going()) { delay(minOf(left, 100)); left -= 100 }
        } finally { t.release() }
    }
}
