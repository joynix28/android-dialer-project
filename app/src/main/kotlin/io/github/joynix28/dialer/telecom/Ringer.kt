// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.telecom

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.provider.Settings.System as SystemSettings
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.assistant.Bridge
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.RingVibration
import io.github.joynix28.dialer.core.Settings
import io.github.joynix28.dialer.data.Caller
import io.github.joynix28.dialer.desk.DeskSounds
import io.github.joynix28.dialer.spam.SpamAction
import io.github.joynix28.dialer.spam.SpamVerdict
import io.github.joynix28.dialer.system.Health

/**
 * Ringtones by category, rising volume and vibration patterns.
 *
 * Android rings by itself with the phone's sound or the contact's own one. Only when the user
 * asked for something it cannot do does the app take over: the call is then announced as silent
 * to Android ([takesOver], before the first ring) and played here ([start]). In every doubtful case,
 * silent mode, Do Not Disturb, headset, second call, Android keeps the job.
 */
class Ringer(private val ctx: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private var tone: Ringtone? = null
    private var focus: AudioFocusRequest? = null
    private var vibrating = false
    private var startedAt = 0L
    /** In place of [tone] while another line is open: the part that holds it rings, see RingOver, or else [player]. */
    @Volatile private var far: Bridge? = null
    private var player: MediaPlayer? = null
    @Volatile private var turn = 0
    /** Opened before it is needed, for the call it is meant for: the phone then rings at the very moment it was told to. */
    private var waiting: Pair<String, MediaPlayer>? = null
    private var awaited: String? = null

    private val rise = object : Runnable {
        override fun run() {
            if (tone == null && player == null && far == null) return
            val part = ((SystemClock.elapsedRealtime() - startedAt) / RISE_MS.toFloat()).coerceIn(0f, 1f)
            val v = 0.08f + 0.92f * part * part
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) tone?.volume = v
            runCatching { player?.setVolume(v, v) }
            far?.ringVolume(v)
            if (part < 1f) main.postDelayed(this, 200)
        }
    }

    private val again = Runnable { tone?.let { if (!it.isPlaying) runCatching { it.play() } } }

    /** @param preview from the settings: plays whatever the ringer mode allows, without vibration if [vibration] is PHONE. */
    fun start(call: UiCall?, preview: String? = null, vibration: RingVibration = Graph.settings.ringVibration.value) {
        stop()
        val s = Graph.settings
        val uri = if (preview != null) address(ctx, preview) else sound(s, call)?.let { address(ctx, it) }
        startedAt = SystemClock.elapsedRealtime()
        if (uri != null) {
            val usage = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            // A sound file that was deleted must not mean silence.
            tone = (runCatching { RingtoneManager.getRingtone(ctx, uri) }.getOrNull() ?: RingtoneManager.getRingtone(ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)))?.apply {
                audioAttributes = usage
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) { isLooping = true; volume = if (s.ringRise.value) 0.08f else 1f }
            }
            focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(usage).build().also { audio?.requestAudioFocus(it) }
            runCatching { tone?.play() }
            // Android 17 refuses sound until the call's foreground service is up: try once more.
            main.postDelayed(again, 600)
            if (s.ringRise.value) main.post(rise)
        }
        vibrate(vibration, preview != null)
    }

    /** The switchboard is greeting this caller, the phone will ring in a moment. Not on the main thread. */
    fun ready(call: UiCall) {
        synchronized(this) { awaited = call.id }
        if (audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val p = sound(Graph.settings, call)?.let { address(ctx, it) }?.let(::open) ?: return
        synchronized(this) { if (awaited == call.id && waiting == null) waiting = call.id to p else p.release() }
    }

    /** It will not ring for them any more. */
    fun forget() = synchronized(this) { awaited = null; waiting?.second?.release(); waiting = null }

    /**
     * Rings although a line is open: the switchboard has greeted this caller, or is talking to somebody else. Android
     * would send a ringtone to the earpiece then: it is played here, on the loudspeaker. And as nothing of this is a
     * ringing call to Android, silent mode and Do Not Disturb are looked at here too. Not on the main thread.
     */
    fun startOver(call: UiCall) {
        val asked = SystemClock.elapsedRealtime()
        val my = synchronized(this) { ++turn }
        val s = Graph.settings
        val mode = audio?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        val let = letThrough(call)
        Logbook.add("ring", "over an open line, ringer mode $mode, ${if (let) "" else "held back by Do Not Disturb, "}volume ${audio?.getStreamVolume(AudioManager.STREAM_RING)} of ${audio?.getStreamMaxVolume(AudioManager.STREAM_RING)}")
        if (!let) return
        val uri = if (mode == AudioManager.RINGER_MODE_NORMAL) sound(s, call)?.let { address(ctx, it) } else null
        // From here, not from the main thread: the call screen is being drawn there, and the ring would wait for it.
        synchronized(this) { if (turn == my && mode != AudioManager.RINGER_MODE_SILENT) vibrate(s.ringVibration.value, false, mode == AudioManager.RINGER_MODE_VIBRATE) }
        val held = synchronized(this) { awaited = null; waiting.also { waiting = null } }
        val early = held?.second?.takeIf { uri != null && held.first == call.id }
        if (held != null && early == null) held.second.release()
        // The phone's own sound is open to everybody, a file of the user may not be.
        val p = early ?: if (uri == null) null else listOf(uri, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)).distinct().firstNotNullOfOrNull(::open)
        if (uri != null && p == null) Logbook.bad("ring", "no ringtone could be opened")
        if (uri == null) return
        val v = if (s.ringRise.value) 0.08f else 1f
        synchronized(this) {
            if (turn != my) { p?.release(); return }
            player = p
            startedAt = SystemClock.elapsedRealtime()
            runCatching { p?.setVolume(v, v); p?.start() }.onFailure { Logbook.bad("ring", "ringtone refused", it) }
        }
        val late = SystemClock.elapsedRealtime() - asked
        if (s.ringRise.value) main.post(rise)
        // Told to ring is not rung: Android 17 silences an app that is not on the screen, and a phone may send this to the ear.
        Thread.sleep(500)
        val line = Graph.desk.line
        if (turn != my) return
        val playing = p != null && runCatching { p.isPlaying }.getOrDefault(false)
        val out = runCatching { p?.routedDevice?.type }.getOrNull()
        fun ear() = if (p == null) "" else line?.ringHeard(runCatching { p.audioSessionId }.getOrDefault(0)).orEmpty()
        var heard = ear()
        // A sound that has only just begun may not have reached its volume: nothing is changed because of one look.
        if ("weak" in heard) { Thread.sleep(700); if (turn != my) return; heard = ear().let { if ("weak" in it) it else "$it, at first weak" } }
        if (turn != my) return
        // The test on an emulator asks for the other way, see tools/device/deep.py.
        val good = !(Build.HARDWARE == "ranchu" && java.io.File(ctx.filesDir, "ring-far").exists()) && playing && (out == null || out == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER || out == 24 /* the same, kept from breaking */) && (s.ringRise.value || !heard.endsWith("weak") || heard.endsWith("at first weak"))
        Logbook.add("ring", "the ringtone comes out of $out, ${if (playing) "playing" else "not playing"}, begun after $late ms${if (early != null) ", opened ahead" else ""}, $heard")
        if (good || line == null) return
        // The part that holds the line rings then, see RingOver. Android keeps a copy of the phone's own ringtone that every app may read.
        if (!listOfNotNull(uri, Uri.parse("content://settings/system/ringtone_cache"), address(ctx, "")).distinct().firstNotNullOfOrNull { Graph.desk.sounds.ringtone(it) }.let { it != null && turn == my && line.ring(it, DeskSounds.RING_RATE, v) }) { Logbook.bad("ring", "the line cannot ring by itself either: ${line.ringInfo()}"); return }
        val here = synchronized(this) {
            if (turn == my) { far = line; player = null; p?.let { runCatching { it.stop() }; it.release() } }
            turn == my
        }
        if (!here) { line.ringStop(); return }
        Thread.sleep(900)
        if (turn == my) Logbook.bad("ring", "not heard as it should be, the line rings by itself: ${line.ringInfo()}")
    }

    private fun open(uri: Uri): MediaPlayer? {
        val p = MediaPlayer()
        return runCatching {
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            p.setDataSource(ctx, uri)
            audio?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.let { p.preferredDevice = it }
            p.isLooping = true
            p.prepare()
            p
        }.onFailure { Logbook.bad("ring", "this ringtone does not open", it); p.release() }.getOrNull()
    }

    private fun letThrough(call: UiCall): Boolean {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return true
        val f = nm.currentInterruptionFilter
        if (f == NotificationManager.INTERRUPTION_FILTER_ALL || f == NotificationManager.INTERRUPTION_FILTER_UNKNOWN) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        return runCatching { nm.matchesCallFilter(Uri.fromParts("tel", call.number, null)) }.getOrDefault(false)
    }

    private fun vibrate(v: RingVibration, preview: Boolean, must: Boolean = false) {
        val pattern = pattern(v) ?: if (v == RingVibration.PHONE && !preview && (must || phoneVibrates())) pattern(RingVibration.LONG) else null
        if (pattern == null) return
        val e = VibrationEffect.createWaveform(pattern, 0)
        vibrating = runCatching {
            val vib = Haptics.vibrator(ctx)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) vib?.vibrate(e, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_RINGTONE))
            else @Suppress("DEPRECATION") vib?.vibrate(e, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build())
        }.isSuccess
    }

    /** The phone's own "vibrate when ringing" switch, under the names manufacturers gave it. */
    private fun phoneVibrates(): Boolean = listOf("vibrate_when_ringing", "vibrate_in_normal").firstNotNullOfOrNull { k ->
        runCatching { SystemSettings.getInt(ctx.contentResolver, k) }.getOrNull()
    } != 0

    fun stop() {
        main.removeCallbacks(rise)
        main.removeCallbacks(again)
        synchronized(this) {
            turn++
            far?.ringStop()
            far = null
            player?.let { runCatching { it.stop() }; it.release() }
            player = null
        }
        tone?.let { runCatching { it.stop() } }
        tone = null
        focus?.let { audio?.abandonAudioFocusRequest(it) }
        focus = null
        if (vibrating) runCatching { Haptics.vibrator(ctx)?.cancel() }
        vibrating = false
    }

    companion object {
        const val SILENT = "silent"
        private const val RISE_MS = 14_000L
        private const val PROMISE_MS = 15_000L

        @Volatile private var promise: Pair<String, Long>? = null

        fun pattern(v: RingVibration): LongArray? = when (v) {
            RingVibration.PHONE, RingVibration.OFF -> null
            RingVibration.SHORT -> longArrayOf(0, 180, 1100)
            RingVibration.LONG -> longArrayOf(0, 1000, 1000)
            RingVibration.HEARTBEAT -> longArrayOf(0, 120, 110, 220, 950)
            RingVibration.QUICK -> longArrayOf(0, 90, 90, 90, 90, 90, 700)
        }

        /** "" the phone's sound, [SILENT] none, anything else an address. Null: no sound. */
        private fun address(ctx: Context, choice: String): Uri? = when (choice) {
            "" -> RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_RINGTONE) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            SILENT -> null
            else -> Uri.parse(choice)
        }

        /** The contact's own sound first, then the category, then the line, then the phone. */
        private fun sound(s: Settings, call: UiCall?): String? {
            val c = call?.caller
            c?.ringtone?.takeIf { it.isNotBlank() }?.let { return it }
            val category = category(s, c, call?.verdict)
            if (category.isNotEmpty()) return category
            val slot = Graph.sims.find(call?.simId)?.position
            return when (slot) { 1 -> s.ringSim1.value; 2 -> s.ringSim2.value; else -> "" }
        }

        private fun category(s: Settings, c: Caller?, v: SpamVerdict?): String = when {
            v?.action == SpamAction.WARN && s.ringSuspicious.value.isNotEmpty() -> s.ringSuspicious.value
            c == null -> s.ringUnknown.value
            c.starred && s.ringFavourites.value.isNotEmpty() -> s.ringFavourites.value
            else -> s.ringContacts.value
        }

        /**
         * Asked before the phone rings. True: tell Android to stay silent, [InCall] will ring.
         * Blocking lookups happened already: [caller] and [verdict] come from the filter.
         */
        @SuppressLint("MissingPermission")
        fun takesOver(ctx: Context, number: String?, caller: Caller?, verdict: SpamVerdict): Boolean {
            // Android 9 cannot be asked to stay silent: both would ring.
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return false
            val s = Graph.settings
            val category = category(s, caller, verdict).isNotEmpty() && caller?.ringtone.isNullOrBlank()
            val line = s.ringSim1.value.isNotEmpty() || s.ringSim2.value.isNotEmpty()
            if (!category && !line && !s.ringRise.value && s.ringVibration.value == RingVibration.PHONE) return false
            val audio = ctx.getSystemService(AudioManager::class.java) ?: return false
            val calm = ctx.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
            val ok = Health.isDefaultApp(ctx) && audio.ringerMode == AudioManager.RINGER_MODE_NORMAL && calm == NotificationManager.INTERRUPTION_FILTER_ALL &&
                !CallManager.ui.value.inCall && audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).none { it.type in headsets }
            promise = if (ok) PhoneNumbers.key(number, Graph.sims.countryIso) to SystemClock.elapsedRealtime() else null
            return ok
        }

        /** Android was told to be silent for another reason: if the phone has to ring, it is up to the app. */
        fun promise(number: String) { promise = PhoneNumbers.key(number, Graph.sims.countryIso) to SystemClock.elapsedRealtime() }

        /** True once, for the call [takesOver] was asked about. */
        fun promised(number: String): Boolean {
            val p = promise ?: return false
            promise = null
            return SystemClock.elapsedRealtime() - p.second < PROMISE_MS && p.first == PhoneNumbers.key(number, Graph.sims.countryIso)
        }

        /** They ring by themselves, with sounds the app cannot send them. */
        private val headsets = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_HEARING_AID, 26 /* BLE headset, API 31 */, 27, 30,
        )

        fun title(ctx: Context, choice: String): String? = when (choice) {
            "", SILENT -> null
            else -> runCatching { RingtoneManager.getRingtone(ctx, Uri.parse(choice))?.getTitle(ctx) }.getOrNull()
        }
    }
}
