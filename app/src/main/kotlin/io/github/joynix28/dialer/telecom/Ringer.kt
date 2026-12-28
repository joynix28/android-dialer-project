// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.telecom

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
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
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.RingVibration
import io.github.joynix28.dialer.core.Settings
import io.github.joynix28.dialer.data.Caller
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

    private val rise = object : Runnable {
        override fun run() {
            val t = tone ?: return
            val part = ((SystemClock.elapsedRealtime() - startedAt) / RISE_MS.toFloat()).coerceIn(0f, 1f)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) t.volume = 0.08f + 0.92f * part * part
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

    private fun vibrate(v: RingVibration, preview: Boolean) {
        val pattern = pattern(v) ?: if (v == RingVibration.PHONE && !preview && phoneVibrates()) pattern(RingVibration.LONG) else null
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
