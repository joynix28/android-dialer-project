// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.telecom

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.InCallService
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.IncomingStyle
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.spam.SpamAction
import io.github.joynix28.dialer.spam.SpamReason
import io.github.joynix28.dialer.system.DeadMode
import io.github.joynix28.dialer.system.Reminders
import io.github.joynix28.dialer.ui.call.CallActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Bound by Telecom while calls exist and this app is the default phone app. */
class InCall : InCallService() {
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var notifier: CallNotifier
    private lateinit var ring: RingEffects
    private lateinit var proximity: ProximityLock
    private lateinit var bubble: Bubble
    private var lastPhase: CallPhase? = null

    override fun onCreate() {
        super.onCreate()
        Logbook.add("call", "Android opens the call service")
        notifier = CallNotifier(this)
        ring = RingEffects(this)
        proximity = ProximityLock(this)
        bubble = Bubble(this)
        CallManager.attach(this)
        scope.launch { LouderVoice.follow(applicationContext) }
        scope.launch { io.github.joynix28.dialer.voice.Lab.follow(applicationContext) }
        scope.launch {
            combine(CallManager.ui, Graph.recorder.ui, CallActivity.visible, io.github.joynix28.dialer.ui.MainActivity.visible) { calls, rec, visible, home -> Triple(calls, rec, visible || home) }
                .collect { (calls, rec, visible) ->
                    // The ringing screen is up: a banner on top of it would hide the caller.
                    if (CallActivity.visible.value && calls.ringing != null && CallActivity.fullSize) notifier.quiet = true
                    notifier.update(calls, rec)
                    proximity.update(calls)
                    bubble.update(calls, visible)
                    onPhase(calls)
                }
        }
    }

    private fun onPhase(calls: CallsUi) {
        val p = calls.primary?.phase
        if (calls.ringing == null) ring.stop()
        if (p == lastPhase) return
        val before = lastPhase
        lastPhase = p
        val s = Graph.settings
        if (p == CallPhase.ACTIVE && (before == CallPhase.DIALING || before == CallPhase.RINGING) && s.vibrateOnAnswer.value) Haptics.tick(this)
        if (before != null && before.live && (p == null || !p.live) && s.vibrateOnEnd.value) Haptics.tick(this, 2)
        val reached = calls.primary?.takeIf { p == CallPhase.ACTIVE && it.number.isNotBlank() }?.number
        if (reached != null) Graph.scope.launch(Dispatchers.IO) { Reminders.done(applicationContext, reached) }
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.attach(this)
        CallManager.add(call)
        val ui = CallManager.ui.value
        val ringing = ui.ringing
        if (ringing == null) {
            openScreen()
            return
        }
        // Refused here rather than by the filter, because only a ringing call can be answered with a message.
        if (ringing.verdict?.reason == SpamReason.DEAD_MODE) {
            notifier.quiet = true
            CallManager.decline(ringing.id, if (ringing.canReplyByText) DeadMode.reply(this, ringing.number) else null)
            return
        }
        // Filtered calls stay in the shade: no screen, no sound.
        if (ringing.verdict?.action == SpamAction.SILENCE) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) CallManager.silence()
            notifier.quiet = true; notifier.refresh(); return }
        ring.start(ringing)
        Logbook.add("ring", "phone ${if (deviceInUse()) "in use" else "asleep"}, shown as ${Graph.settings.incomingStyle.value}")
        Graph.assistant.prepare()
        val since = android.os.SystemClock.elapsedRealtime()
        Graph.scope.launch {
            if (!Graph.assistant.takesAlone(ringing)) return@launch
            // Everything slow while it rings: it then answers when it was told to, not two seconds later.
            runCatching { Graph.assistant.missing() }
            // Some time for the user to pick up first.
            val left = Graph.settings.assistantAfter.value * 1_000L - (android.os.SystemClock.elapsedRealtime() - since)
            main.postDelayed({ if (CallManager.ui.value.ringing?.id == ringing.id) Graph.assistant.take(ringing.id) }, left.coerceAtLeast(0))
        }
        val fullScreen = Graph.settings.incomingStyle.value == IncomingStyle.FULL_SCREEN
        notifier.quiet = CallActivity.visible.value && CallActivity.fullSize
        if (!deviceInUse()) {
            // The full-screen intent does the work; starting the screen too covers phones that ignore it.
            openScreen()
        } else if (fullScreen) {
            notifier.quiet = true
            notifier.refresh()
            openScreen()
            // HyperOS, ColorOS and others may silently refuse to open a window from the background.
            main.postDelayed({ ensureVisible(0) }, FIRST_CHECK_MS)
        }
    }

    private fun ensureVisible(attempt: Int) {
        if (CallManager.ui.value.ringing == null || CallActivity.visible.value) return
        if (CallActivity.created && attempt < 2) {
            main.postDelayed({ ensureVisible(attempt + 1) }, NEXT_CHECK_MS)
        } else {
            Logbook.bad("ring", "the call screen did not open, the notification takes over")
            notifier.quiet = false
            notifier.refresh()
        }
    }

    private fun openScreen() {
        runCatching {
            startActivity(CallActivity.intent(this).addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION))
        }.onFailure { Logbook.bad("ring", "call screen refused", it) }
    }

    private fun deviceInUse(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        val km = getSystemService(KeyguardManager::class.java)
        return pm?.isInteractive == true && km?.isKeyguardLocked != true
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallManager.remove(call)
        if (CallManager.ui.value.calls.isEmpty()) notifier.quiet = false
    }

    /** User opened the app or pressed "return to call" somewhere in the system. */
    override fun onBringToForeground(showDialpad: Boolean) {
        super.onBringToForeground(showDialpad)
        openScreen()
    }

    fun hush() = ring.stop()

    override fun onSilenceRinger() {
        super.onSilenceRinger()
        ring.stop()
    }

    override fun onCanAddCallChanged(canAddCall: Boolean) = CallManager.onCanAdd(canAddCall)

    @Deprecated("Replaced by call endpoints on Android 14")
    @Suppress("DEPRECATION")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) = CallManager.onAudioState(audioState)

    override fun onMuteStateChanged(isMuted: Boolean) = CallManager.onMute(isMuted)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) = CallManager.onEndpoint(callEndpoint)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: MutableList<CallEndpoint>) = CallManager.onEndpoints(availableEndpoints)

    override fun onDestroy() {
        Logbook.add("call", "Android closes the call service")
        main.removeCallbacksAndMessages(null)
        scope.cancel()
        ring.stop()
        proximity.release()
        bubble.hide()
        notifier.clear()
        CallManager.detach(this)
        super.onDestroy()
    }

    private companion object {
        const val FIRST_CHECK_MS = 1_800L
        const val NEXT_CHECK_MS = 1_000L
    }
}
