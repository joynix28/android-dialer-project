// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.telecom

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.telecom.TelecomManager
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.system.Net
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object Haptics {
    fun vibrator(ctx: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else ctx.getSystemService(Vibrator::class.java)

    /** One firm knock, stronger than a keyboard's. */
    fun heavy(ctx: Context) { runCatching { vibrator(ctx)?.vibrate(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK) else VibrationEffect.createOneShot(30, 255)) } }

    fun tick(ctx: Context, times: Int = 1) {
        val pattern = LongArray(times * 2) { if (it % 2 == 0) 90L else 60L }
        runCatching { vibrator(ctx)?.vibrate(VibrationEffect.createWaveform(pattern, -1)) }
    }
}

/**
 * Extras while the phone rings: torch, flip to silence, spoken name, and the sounds chosen in the
 * app. Android keeps ringing by itself in every other case, see [Ringer].
 */
class RingEffects(private val ctx: Context) {
    private val main = Handler(Looper.getMainLooper())
    private val sensors = ctx.getSystemService(SensorManager::class.java)
    private val camera = ctx.getSystemService(CameraManager::class.java)
    @Volatile private var active = false
    private var over = false
    /** Quiet for a while, on purpose. */
    private var resting = false
    private var torchId: String? = null
    private var torchOn = false
    private var tts: TextToSpeech? = null
    private var wasFaceUp = false
    private val ringer = Ringer(ctx)

    private val flip = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            val z = e.values[2]
            if (z > 6f) wasFaceUp = true
            // Only a real flip counts, not a phone already lying on its screen.
            if (wasFaceUp && z < -8f) {
                silence(ctx)
                stop()
            }
        }
        override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
    }

    private val blink = object : Runnable {
        override fun run() {
            val id = torchId ?: return
            torchOn = !torchOn
            runCatching { camera?.setTorchMode(id, torchOn) }
            main.postDelayed(this, if (torchOn) 120 else 480)
        }
    }

    /** The switchboard has them: it will ring, but only in a moment. */
    fun prepare(call: UiCall) {
        Graph.scope.launch(Dispatchers.IO) {
            // First the line of the caller, who is waiting.
            delay(1_200)
            ringer.ready(call.copy(caller = Graph.contacts.callerNow(call.number)))
        }
    }

    fun forget() = ringer.forget()

    fun start(call: UiCall) {
        if (active) return
        active = true
        resting = false
        val s = Graph.settings
        // The switchboard has a line open: Android would not ring as usual.
        over = call.greeted || Graph.desk.active
        // The name was looked up a moment ago by the filter: this only reads its answer.
        val ours = Ringer.promised(call.number)
        if (over || ours) Graph.scope.launch(Dispatchers.IO) {
            val known = call.copy(caller = Graph.contacts.callerNow(call.number))
            // Answered in the meantime: the sound of the call must not stay shut.
            if (over) { if (active) Graph.desk.room(true); if (active) ringer.startOver(known) else Graph.desk.room(false) }
            else withContext(Dispatchers.Main) { if (active) ringer.start(known) }
        }
        if (s.flipToSilence.value) {
            wasFaceUp = false
            sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(flip, it, SensorManager.SENSOR_DELAY_NORMAL) }
        }
        if (s.flashOnRing.value) {
            torchId = runCatching {
                camera?.cameraIdList?.firstOrNull { camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
            }.getOrNull()
            main.post(blink)
        }
        val audio = ctx.getSystemService(AudioManager::class.java)
        // The voice would go to the earpiece as well.
        if (s.speakCaller.value && !over && audio?.ringerMode == AudioManager.RINGER_MODE_NORMAL) speak(call)
    }

    private fun speak(call: UiCall) {
        // The contact name is looked up in the background: give it a moment.
        main.postDelayed({
            if (!active) return@postDelayed
            val c = CallManager.ui.value.ringing ?: call
            val who = c.name ?: if (c.hidden) ctx.getString(R.string.hidden_number) else ctx.getString(R.string.unknown_caller)
            tts = TextToSpeech(ctx) { status ->
                val engine = tts
                if (status == TextToSpeech.SUCCESS && active && engine != null) {
                    engine.setAudioAttributes(
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
                    )
                    Net.keepHome(engine)
                    engine.speak(ctx.getString(R.string.speak_caller_text, who), TextToSpeech.QUEUE_FLUSH, null, "caller")
                }
            }
        }, 700)
    }

    /** Between two bursts of ringing. */
    fun rest() { if (active) { stop(); resting = true } }
    /** The user wanted quiet in the meantime: it stays quiet. */
    fun more(call: UiCall) { if (resting) start(call) }

    /** The user has picked up one of two callers: what the app plays by itself for the other one would drown them. */
    fun talking() { if (over) stop() }

    fun stop() {
        resting = false
        if (!active) return
        active = false
        ringer.stop()
        if (over) Graph.scope.launch(Dispatchers.IO) { Graph.desk.room(false) }
        sensors?.unregisterListener(flip)
        main.removeCallbacksAndMessages(null)
        torchId?.let { runCatching { camera?.setTorchMode(it, false) } }
        torchId = null
        torchOn = false
        tts?.let { runCatching { it.stop(); it.shutdown() } }
        tts = null
    }

    companion object {
        @SuppressLint("MissingPermission") // granted to the default phone app
        fun silence(ctx: Context) {
            runCatching { ctx.getSystemService(TelecomManager::class.java)?.silenceRinger() }
        }
    }
}

/** Turns the screen off against the ear, only when the earpiece is in use. */
class ProximityLock(ctx: Context) {
    private val lock: PowerManager.WakeLock? = ctx.getSystemService(PowerManager::class.java)?.let { pm ->
        if (pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
            pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "joynix:proximity").apply { setReferenceCounted(false) }
        } else {
            null
        }
    }

    @SuppressLint("WakelockTimeout") // released with the call
    fun update(ui: CallsUi) {
        val l = lock ?: return
        val talking = ui.calls.any { it.phase == CallPhase.ACTIVE || it.phase == CallPhase.DIALING || it.phase == CallPhase.HOLDING }
        val want = talking && ui.ringing == null && ui.audio.route?.kind == RouteKind.EARPIECE && Graph.settings.proximity.value
        if (want && !l.isHeld) l.acquire()
        if (!want && l.isHeld) l.release(PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY)
    }

    fun release() { lock?.let { if (it.isHeld) it.release() } }
}
