// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.userservice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.util.Log

/**
 * What the other person says in a call of another app: WhatsApp, Signal, Telegram, Discord… Such a call never goes
 * through the modem. The app plays the voice like any sound, marked as the voice of a call, and Android can hand a
 * copy of what carries that mark to whoever holds CAPTURE_VOICE_COMMUNICATION_OUTPUT, which the shell does.
 *
 * The copy is asked for by a rule, and Android looks at its rules when a sound begins, not after: [arm] has to come
 * before the call. A rule nobody reads costs nothing. The voice goes on playing where it was, in the earpiece.
 *
 * All of it is hidden from ordinary apps and may be missing on some phones: every step says so instead of throwing.
 */
@SuppressLint("PrivateApi", "DiscouragedPrivateApi", "SoonBlockedPrivateApi", "BlockedPrivateApi", "MissingPermission", "NewApi")
internal class AppCallTap(private val ctx: Context) {
    private var policy: Any? = null
    private var mix: Any? = null
    /** For the logs. */
    @Volatile var info = ""
        private set

    private val audio: AudioManager? by lazy {
        // Like the bridge: bound to the shell's identity.
        runCatching { AudioManager::class.java.getConstructor(Context::class.java).newInstance(ctx) }.getOrNull() ?: ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    val armed: Boolean get() = policy != null

    @Synchronized
    fun arm(): Boolean {
        if (armed) return true
        // Phones differ in whose name they want to read on such a rule.
        for (who in listOf(ctx, null)) {
            val done = runCatching { register(who) }.onFailure { info = "rule: " + cause(it) }.getOrDefault(false)
            if (done) { info = "armed"; Log.i(TAG, "app calls: armed, named=${who != null}"); return true }
        }
        Log.w(TAG, "app calls: $info")
        return false
    }

    private fun register(who: Context?): Boolean {
        val rules = Class.forName("$AUDIO.audiopolicy.AudioMixingRule\$Builder")
        val rule = rules.getConstructor().newInstance().also { b ->
            // Sounds that are played, as opposed to those that are captured.
            runCatching { rules.getMethod("setTargetMixRole", INT).invoke(b, 0) }
            rules.getMethod("addMixRule", INT, Any::class.java).invoke(b, MATCH_USAGE, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).build())
            runCatching { rules.getMethod("voiceCommunicationCaptureAllowed", Boolean::class.javaPrimitiveType).invoke(b, true) }
        }.let { rules.getMethod("build").invoke(it) }
        val mixes = Class.forName("$AUDIO.audiopolicy.AudioMix\$Builder")
        val m = mixes.getDeclaredConstructor(Class.forName("$AUDIO.audiopolicy.AudioMixingRule")).apply { isAccessible = true }.newInstance(rule).also { b ->
            mixes.getMethod("setFormat", AudioFormat::class.java).invoke(b, format(AudioFormat.CHANNEL_OUT_MONO))
            mixes.getMethod("setRouteFlags", INT).invoke(b, COPY_AND_PLAY)
        }.let { mixes.getMethod("build").invoke(it) }!!
        val policies = Class.forName("$AUDIO.audiopolicy.AudioPolicy\$Builder")
        val p = policies.getConstructor(Context::class.java).newInstance(*arrayOf<Any?>(who)).also { b ->
            policies.getMethod("addMix", m.javaClass).invoke(b, m)
        }.let { policies.getMethod("build").invoke(it) }!!
        val said = AudioManager::class.java.getDeclaredMethod("registerAudioPolicyStatic", p.javaClass).apply { isAccessible = true }.invoke(null, p) as Int
        if (said != 0) { info = "rule refused: $said"; return false }
        policy = p; mix = m
        return true
    }

    @Synchronized
    fun disarm() {
        val p = policy ?: return
        policy = null; mix = null; info = ""
        runCatching { AudioManager::class.java.getDeclaredMethod("unregisterAudioPolicyAsyncStatic", p.javaClass).apply { isAccessible = true }.invoke(null, p) }.onFailure { Log.w(TAG, "app calls: not disarmed, ${cause(it)}") }
    }

    /** The copy itself. May be opened in the middle of a call. On the main thread, like every capture here. */
    @Synchronized
    fun open(rate: Int): AudioRecord? {
        if (!arm()) return null
        val m = mix ?: return null
        val made = runCatching { read(m, rate) }.onFailure { info = "copy: " + cause(it) }.getOrNull()
            ?: runCatching { policy!!.javaClass.getMethod("createAudioRecordSink", m.javaClass).invoke(policy, m) as? AudioRecord }.onFailure { info += ", sink: " + cause(it) }.getOrNull()
        if (made?.state == AudioRecord.STATE_INITIALIZED) { info = "copy open"; return made }
        runCatching { made?.release() }
        Log.w(TAG, "app calls: $info")
        return null
    }

    /** What AudioPolicy does by itself, with the identity that captures need here. */
    private fun read(m: Any, rate: Int): AudioRecord {
        val address = m.javaClass.getMethod("getRegistration").invoke(m) as String
        val b = AudioAttributes.Builder()
        AudioAttributes.Builder::class.java.getMethod("setInternalCapturePreset", INT).invoke(b, MediaRecorder.AudioSource.REMOTE_SUBMIX)
        val tag = AudioAttributes.Builder::class.java.getMethod("addTag", String::class.java)
        tag.invoke(b, "addr=$address"); tag.invoke(b, "fixedVolume")
        val r = AudioRecord.Builder().setContext(ctx)
        AudioRecord.Builder::class.java.getMethod("setAudioAttributes", AudioAttributes::class.java).invoke(r, b.build())
        val f = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()
        return r.setAudioFormat(f).setBufferSizeInBytes(maxOf(rate / 2, 2 * AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT))).build()
    }

    private fun format(mask: Int) = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(mask).build()

    /** The app that plays or records the voice of a call right now, by the name of its package; "" for none. */
    fun talking(): String {
        val a = audio ?: return ""
        val pm = ServiceContext.get().packageManager
        val uids = LinkedHashSet<Int>()
        runCatching {
            a.activePlaybackConfigurations.filter { it.audioAttributes.usage == AudioAttributes.USAGE_VOICE_COMMUNICATION }
                .sortedByDescending { runCatching { AudioPlaybackConfiguration::class.java.getMethod("isActive").invoke(it) as Boolean }.getOrDefault(false) }
                .forEach { uids += AudioPlaybackConfiguration::class.java.getMethod("getClientUid").invoke(it) as Int }
        }.onFailure { info = "players: " + cause(it) }
        runCatching {
            a.activeRecordingConfigurations.filter { it.clientAudioSource == MediaRecorder.AudioSource.VOICE_COMMUNICATION }
                .forEach { uids += AudioRecordingConfiguration::class.java.getMethod("getClientUid").invoke(it) as Int }
        }.onFailure { info = "recorders: " + cause(it) }
        // Below that number live Android and the telephone itself.
        return uids.filter { it % 100_000 >= 10_000 }.firstNotNullOfOrNull { runCatching { pm.getPackagesForUid(it)?.firstOrNull() }.getOrNull() }.orEmpty()
    }

    private fun cause(t: Throwable): String = (t.cause ?: t).let { it.javaClass.simpleName + ": " + it.message }

    companion object {
        private const val TAG = "Callrec"
        private const val AUDIO = "android.media"
        private val INT = Int::class.javaPrimitiveType
        private const val MATCH_USAGE = 1     // AudioMixingRule.RULE_MATCH_ATTRIBUTE_USAGE
        private const val COPY_AND_PLAY = 3   // AudioMix.ROUTE_FLAG_LOOP_BACK_RENDER: without it the phone falls silent
        /** That of the rule, and of everything recorded here. */
        private const val RATE = 16_000
        /** In place of a MediaRecorder.AudioSource: the voice of another app. Known to the app as Strategy.AppCall. */
        const val SOURCE = 1_001
    }
}
