// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.telecom

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Binder
import android.os.Build
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.Louder
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.voice.Lab
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/**
 * What the other person says, a little louder. Two things, from the surest to the least sure: the
 * call's own volume at its highest, then, with Shizuku and the phone at the ear, a louder copy of
 * the voice in place of the original (see CallBooster in the userservice module). The original only
 * goes down once the copy is known to carry sound, and comes back at the first doubt.
 */
internal object LouderVoice {
    private data class Want(val louder: Louder, val device: Int?)

    @Volatile private var amplifying = false

    /** For as long as the call service lives. */
    suspend fun follow(ctx: Context) = combine(CallManager.ui, Graph.recorder.ui, Graph.settings.louder.flow, Graph.assistant.ui, combine(Lab.busy, Lab.changed, Graph.text.ui, Graph.desk.ui) { v, c, t, d -> (v && c || t.active || d.closing) to v }) { calls, rec, louder, assistant, (voice, held) ->
        val c = calls.primary
        if (louder == Louder.OFF || c == null || c.phase != CallPhase.ACTIVE || assistant.active || voice) null
        else Want(
            louder,
            // The loudspeaker would send the louder voice back to whoever is talking. A recording needs the same source: it goes first.
            // So does the line, held for a voice that is only signed: the call's own volume is all there is then.
            if (c.emergency || rec.busy || held || !Graph.recorder.privilegedSupported) null else when (calls.audio.route?.kind) { RouteKind.EARPIECE -> AudioDeviceInfo.TYPE_BUILTIN_EARPIECE; RouteKind.WIRED -> wired(ctx); else -> null },
        )
    }.distinctUntilChanged().collectLatest { w ->
        if (w == null) return@collectLatest
        withContext(Dispatchers.IO) {
            val am = ctx.getSystemService(AudioManager::class.java) ?: return@withContext
            runCatching { am.setStreamVolume(CALL, am.getStreamMaxVolume(CALL), 0) }
            // Some makers have a switch of their own for this; the others ignore the question.
            runCatching { if (am.getParameters("volume_boost").contains("volume_boost=")) am.setParameters("volume_boost=on") }
            // The end of a recording and a change of route settle within a moment.
            delay(400)
            if (w.device != null) amplify(ctx, am, w.louder, w.device)
        }
    }

    private fun wired(ctx: Context): Int? = ctx.getSystemService(AudioManager::class.java)?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.map { it.type }
        ?.firstOrNull { it == AudioDeviceInfo.TYPE_WIRED_HEADSET || it == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it == AudioDeviceInfo.TYPE_USB_HEADSET }

    private suspend fun amplify(ctx: Context, am: AudioManager, louder: Louder, device: Int) {
        val service = Health.helper(ctx) ?: return
        val s = Graph.settings
        try {
            val r = runCatching { service.startBoost(if (louder == Louder.LITTLE) 5 else 9, device, token) }.getOrDefault(0)
            Journal.add("louder", "start $r, ${runCatching { service.boostInfo() }.getOrNull()}")
            if (r != 7) return
            // Even a silent caller sends some noise: none at all means this phone gives no copy.
            var alive = false
            for (i in 0 until 25) { delay(120); if (service.boostPeak() > 0) { alive = true; break } }
            if (!alive) { Journal.add("louder", "nothing to hear in the copy"); return }

            val music = am.getStreamVolume(MUSIC)
            val most = am.getStreamMaxVolume(MUSIC)
            s.louderBefore.value = music
            // One step above the lowest leaves room to notice the volume key that lowers.
            val rest = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) am.getStreamMinVolume(CALL) else 0) + if (am.getStreamMaxVolume(CALL) >= 7) 1 else 0
            am.setStreamVolume(MUSIC, (s.louderLevel.value * most / 100f).roundToInt().coerceIn(1, most), 0)
            am.setStreamVolume(CALL, rest, 0)
            service.openBoost(true)
            amplifying = true
            var none = 0
            while (none < 12) {
                delay(250)
                val p = service.boostPeak()
                if (p < 0) break
                none = if (p == 0) none + 1 else 0
                // The volume keys still move the call's own volume: pass it on to the one that is heard.
                val now = am.getStreamVolume(CALL)
                if (now != rest) { am.setStreamVolume(CALL, rest, 0); step(am, if (now > rest) 1 else -1) }
            }
            Journal.add("louder", "the copy stopped, back to the ordinary sound")
        } catch (e: android.os.RemoteException) {
            Journal.add("louder", "service lost: ${e.javaClass.simpleName}", true)
        } finally {
            withContext(NonCancellable) { amplifying = false; restore(am); runCatching { service.stopBoost() } }
        }
    }

    private fun step(am: AudioManager, by: Int) {
        val most = am.getStreamMaxVolume(MUSIC)
        // A sixteenth at a time, whatever the number of steps this phone has.
        val v = (am.getStreamVolume(MUSIC) + by * maxOf(1, most / 16)).coerceIn(1, most)
        am.setStreamVolume(MUSIC, v, AudioManager.FLAG_SHOW_UI)
        Graph.settings.louderLevel.value = v * 100 / most
    }

    /** The volume keys on the call screen. @return false when the ordinary volume is the right one. */
    fun key(ctx: Context, up: Boolean): Boolean {
        if (!amplifying) return false
        ctx.getSystemService(AudioManager::class.java)?.let { runCatching { step(it, if (up) 1 else -1) } }
        return true
    }

    private fun restore(am: AudioManager) {
        val s = Graph.settings
        if (s.louderBefore.value < 0) return
        runCatching { am.setStreamVolume(CALL, am.getStreamMaxVolume(CALL), 0) }
        runCatching { am.setStreamVolume(MUSIC, s.louderBefore.value, 0) }
        s.louderBefore.value = -1
    }

    /** After a crash in the middle of a call. */
    fun recover(ctx: Context) { if (!amplifying) ctx.getSystemService(AudioManager::class.java)?.let(::restore) }

    private val token = Binder()
    private const val CALL = AudioManager.STREAM_VOICE_CALL
    private const val MUSIC = AudioManager.STREAM_MUSIC
}
