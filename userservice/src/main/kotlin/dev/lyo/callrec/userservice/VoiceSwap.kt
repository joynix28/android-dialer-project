// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.userservice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.Process
import android.telecom.TelecomManager
import android.util.Log
import java.io.FileInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * What an app hears as the microphone of its call, given by us: WhatsApp, Signal, Telegram, Discord… The rule is the
 * twin of the one in [AppCallTap]: Android sends whoever records with the mark of a call to a microphone that does not
 * exist, and plays into it what we write.
 *
 * Android looks at its rules when a recording begins: [arm] has to come before the call. An armed rule without a voice
 * would leave the other person in silence: [watch] takes it away as soon as nothing comes for a second, and Android gives the
 * app its real microphone back. The same happens by itself when this process dies.
 *
 * Android looks for the microphone of an ordinary call with that very mark, in nobody's name (number 0): without an exception
 * for it, every ordinary call of the phone would get the microphone that does not exist, and the other person would hear
 * nothing for as long as the rule is there. Never armed without that exception, and taken away during those calls all the same.
 */
@SuppressLint("PrivateApi", "DiscouragedPrivateApi", "SoonBlockedPrivateApi", "BlockedPrivateApi", "MissingPermission", "NewApi")
internal class VoiceSwap(private val ctx: Context) {
    private var policy: Any? = null
    private var mix: Any? = null
    /** Every microphone, not only that of calls: for an app that calls with an ordinary one, and only while it does. */
    @Volatile private var wide = false
    private var track: AudioTrack? = null
    private var pipe: ParcelFileDescriptor? = null
    @Volatile private var fedAt = 0L
    /** Android falls over when two write to one track at the same time. */
    private val pen = Any()
    @Volatile private var frames = 0L
    /** For the logs. */
    @Volatile var info = ""
        private set

    private val audio: AudioManager? by lazy {
        // Like the bridge: bound to the shell's identity.
        runCatching { AudioManager::class.java.getConstructor(Context::class.java).newInstance(ctx) }.getOrNull() ?: ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    @Synchronized
    fun arm(): Boolean {
        if (policy != null) return true
        // Our own microphone keeps the mark of a call, for its echo cancelling: it must not be sent to itself.
        for (own in listOf(true, false)) for (who in listOf(ctx, null)) { // Two exceptions may be one too many: then only that of ordinary calls.
            val done = runCatching { register(who, own) }.onFailure { info = "rule: " + cause(it) }.getOrDefault(false)
            if (done) { info = "armed, named=${who != null}, own=$own"; Log.i(TAG, "swap: $info"); return true }
        }
        Log.w(TAG, "swap: $info")
        return false
    }

    private fun register(who: Context?, own: Boolean): Boolean {
        val rules = Class.forName("android.media.audiopolicy.AudioMixingRule\$Builder")
        val rule = rules.getConstructor().newInstance().also { b ->
            rules.getMethod("setTargetMixRole", INT).invoke(b, INJECTOR)
            val mark = AudioAttributes.Builder().also { AudioAttributes.Builder::class.java.getMethod("setInternalCapturePreset", INT).invoke(it, MediaRecorder.AudioSource.VOICE_COMMUNICATION) }.build()
            rules.getMethod("addMixRule", INT, Any::class.java).invoke(b, MATCH_PRESET, mark)
            if (wide) for (source in OTHERS) rules.getMethod("addMixRule", INT, Any::class.java).invoke(b, MATCH_PRESET, AudioAttributes.Builder().also { AudioAttributes.Builder::class.java.getMethod("setInternalCapturePreset", INT).invoke(it, source) }.build())
            rules.getMethod("excludeMixRule", INT, Any::class.java).invoke(b, MATCH_UID, NOBODY)
            if (own && Process.myUid() != NOBODY) rules.getMethod("excludeMixRule", INT, Any::class.java).invoke(b, MATCH_UID, Process.myUid())
        }.let { rules.getMethod("build").invoke(it) }
        val mixes = Class.forName("android.media.audiopolicy.AudioMix\$Builder")
        val m = mixes.getDeclaredConstructor(Class.forName("android.media.audiopolicy.AudioMixingRule")).apply { isAccessible = true }.newInstance(rule).also { b ->
            mixes.getMethod("setFormat", AudioFormat::class.java).invoke(b, format)
            mixes.getMethod("setRouteFlags", INT).invoke(b, LOOP_BACK)
        }.let { mixes.getMethod("build").invoke(it) }!!
        val policies = Class.forName("android.media.audiopolicy.AudioPolicy\$Builder")
        val p = policies.getConstructor(Context::class.java).newInstance(*arrayOf<Any?>(who)).also { b -> policies.getMethod("addMix", m.javaClass).invoke(b, m) }.let { policies.getMethod("build").invoke(it) }!!
        val said = AudioManager::class.java.getDeclaredMethod("registerAudioPolicyStatic", p.javaClass).apply { isAccessible = true }.invoke(null, p) as Int
        if (said != 0) { info = "rule refused: $said"; return false }
        policy = p; mix = m
        // First with a voice behind it: silence would be heard as silence.
        val t = onMain { source(m, p) }
        if (t == null) { val why = info; disarm(); info = "no way in: $why"; return false }
        track = t
        t.play()
        fedAt = now()
        Thread({ watch() }, "swap-watch").apply { isDaemon = true; start() }
        return true
    }

    /** What AudioPolicy.createAudioTrackSource does, with the identity needed here; that one itself if it fails. */
    private fun source(m: Any, p: Any): AudioTrack? {
        val made = runCatching {
            val address = m.javaClass.getMethod("getRegistration").invoke(m) as String
            val a = AudioAttributes.Builder().setUsage(VIRTUAL_SOURCE)
            AudioAttributes.Builder::class.java.getMethod("addTag", String::class.java).invoke(a, "addr=$address")
            AudioTrack.Builder().setAudioAttributes(a.build()).setAudioFormat(format).setBufferSizeInBytes(maxOf(RATE / 5 * 2, AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT))).build()
        }.onFailure { info = "track: " + cause(it) }.getOrNull()?.takeIf { it.state == AudioTrack.STATE_INITIALIZED }
        return made ?: runCatching { p.javaClass.getMethod("createAudioTrackSource", m.javaClass).invoke(p, m) as? AudioTrack }.onFailure { info += ", source: " + cause(it) }.getOrNull()?.takeIf { it.state == AudioTrack.STATE_INITIALIZED }
    }

    /** Somebody listens to us and nothing comes: the real microphone, at once. The rule comes back with the next [arm]. */
    private fun watch() {
        val silence = ByteArray(FRAME * 2)
        /** Since when somebody listens to us without hearing anything. */
        var hungry = 0L
        while (true) {
            Thread.sleep(200)
            val t = synchronized(this) { if (policy == null) return; track } ?: return
            val dry = now() - fedAt
            // Never in the middle of a voice: it would be torn apart.
            if (dry > 60 && pipe == null) runCatching { synchronized(pen) { if (track === t) t.write(silence, 0, silence.size, AudioTrack.WRITE_NON_BLOCKING) } }
            // Nobody listens most of the time: only their waiting counts, and whoever speaks gets three seconds to begin.
            hungry = if (dry > 1_000 && listening().startsWith("!")) (if (hungry == 0L) now() else hungry) else 0L
            if (hungry != 0L && now() - hungry > 3_000) { Log.w(TAG, "swap: nothing comes, the real microphone is given back"); disarm(); info = "given back: nothing came"; return }
        }
    }

    @Synchronized
    fun start(voice: ParcelFileDescriptor): Boolean {
        stop()
        val t = track ?: run { runCatching { voice.close() }; return false }
        pipe = voice
        fedAt = now(); frames = 0
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val b = ByteArray(FRAME * 2)
            runCatching {
                FileInputStream(voice.fileDescriptor).use { i ->
                    while (pipe === voice) {
                        var got = 0
                        while (got < b.size) { val n = i.read(b, got, b.size - got); if (n < 0) return@use; got += n }
                        if (synchronized(pen) { if (track === t) t.write(b, 0, b.size, AudioTrack.WRITE_BLOCKING) else -1 } < 0) break
                        fedAt = now(); frames++
                    }
                }
            }.onFailure { info = "voice: " + cause(it) }
            runCatching { voice.close() }
        }, "swap-voice").apply { isDaemon = true; priority = Thread.MAX_PRIORITY - 1; start() }
        info = "speaking"
        return true
    }

    @Synchronized
    fun stop() { val p = pipe; pipe = null; runCatching { p?.close() }; if (p != null) info = "spoke for ${frames / 50} s" }

    @Synchronized
    fun disarm() {
        stop()
        val p = policy ?: return
        policy = null; mix = null
        // Nobody is writing to it any more.
        synchronized(pen) { runCatching { track?.release() }; track = null }
        runCatching { AudioManager::class.java.getDeclaredMethod("unregisterAudioPolicyAsyncStatic", p.javaClass).apply { isAccessible = true }.invoke(null, p) }.onFailure { Log.w(TAG, "swap: not disarmed, ${cause(it)}") }
    }

    @Synchronized
    fun widen(on: Boolean): Boolean {
        if (on == wide) return policy != null
        wide = on; disarm()
        return arm()
    }

    /** Somebody who records during a call, but not as calls do. */
    fun other(): String = runCatching {
        val c = audio?.activeRecordingConfigurations?.firstOrNull { it.clientAudioSource in OTHERS && uid(it) % 100_000 >= 10_000 }
        if (c == null) "" else ServiceContext.get().packageManager.getPackagesForUid(uid(c))?.firstOrNull().orEmpty()
    }.getOrDefault("")

    fun listening(): String {
        val a = audio ?: return ""
        val c = runCatching {
            a.activeRecordingConfigurations.filter { it.clientAudioSource == MediaRecorder.AudioSource.VOICE_COMMUNICATION || wide && it.clientAudioSource in OTHERS }.firstOrNull { uid(it) % 100_000 >= 10_000 }
        }.onFailure { info = "recorders: " + cause(it) }.getOrNull() ?: return ""
        val name = runCatching { ServiceContext.get().packageManager.getPackagesForUid(uid(c))?.firstOrNull() }.getOrNull() ?: return ""
        // Android often does not name a microphone that does not exist: only another one, named, is not ours.
        val there = runCatching { c.audioDevice }.getOrNull()
        return (if (policy != null && (there == null || there.type == AudioDeviceInfo.TYPE_REMOTE_SUBMIX)) "!" else "") + name
    }

    private fun uid(c: AudioRecordingConfiguration) = AudioRecordingConfiguration::class.java.getMethod("getClientUid").invoke(c) as Int

    /** Nothing may ever stand between somebody and the emergency services. */
    fun emergency(): Int {
        val t = runCatching { TelecomManager::class.java.getDeclaredConstructor(Context::class.java).apply { isAccessible = true }.newInstance(ctx) }.getOrNull() ?: ctx.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return -1
        return runCatching { if (TelecomManager::class.java.getMethod("isInEmergencyCall").invoke(t) as Boolean) 1 else 0 }.getOrDefault(-1)
    }

    private fun <T> onMain(block: () -> T): T? {
        var out: T? = null
        val done = CountDownLatch(1)
        val work = Runnable { runCatching { out = block() }.onFailure { info = cause(it) }; done.countDown() }
        if (Looper.getMainLooper().thread === Thread.currentThread()) work.run() else Handler(Looper.getMainLooper()).post(work)
        done.await(2, TimeUnit.SECONDS)
        return out
    }

    private fun now() = android.os.SystemClock.elapsedRealtime()
    private fun cause(t: Throwable): String = (t.cause ?: t).let { it.javaClass.simpleName + ": " + it.message }

    private companion object {
        const val TAG = "Callrec"
        val INT = Int::class.javaPrimitiveType
        const val INJECTOR = 1        // AudioMixingRule.MIX_ROLE_INJECTOR
        val OTHERS = listOf(MediaRecorder.AudioSource.MIC, MediaRecorder.AudioSource.DEFAULT)
        const val MATCH_PRESET = 2    // AudioMixingRule.RULE_MATCH_ATTRIBUTE_CAPTURE_PRESET
        const val MATCH_UID = 4       // AudioMixingRule.RULE_MATCH_UID
        const val NOBODY = 0          // who the microphone of an ordinary call is looked for, see AudioPolicyManager::updateCallRoutingInternal
        const val LOOP_BACK = 2       // AudioMix.ROUTE_FLAG_LOOP_BACK
        const val VIRTUAL_SOURCE = 15 // AudioAttributes.USAGE_VIRTUAL_SOURCE
        const val RATE = 16_000
        const val FRAME = RATE / 50
        val format: AudioFormat = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
    }
}
