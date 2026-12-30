// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.telecom

import android.app.KeyguardManager
import android.content.Context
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
import io.github.joynix28.dialer.core.Locales
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.spam.SpamAction
import io.github.joynix28.dialer.spam.SpamReason
import io.github.joynix28.dialer.system.DeadMode
import io.github.joynix28.dialer.system.Reminders
import io.github.joynix28.dialer.system.ShizukuShell
import io.github.joynix28.dialer.ui.call.CallActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import rikka.shizuku.Shizuku

/** Bound by Telecom while calls exist and this app is the default phone app. */
class InCall : InCallService() {
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var notifier: CallNotifier
    private lateinit var ring: RingEffects
    private lateinit var proximity: ProximityLock
    private lateinit var bubble: Bubble
    private var lastPhase: CallPhase? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Locales.own(base))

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
            // What the switchboard is doing is only written in the notification.
            combine(CallManager.ui, Graph.recorder.ui, CallActivity.visible, io.github.joynix28.dialer.ui.MainActivity.visible, Graph.desk.ui) { calls, rec, visible, home, _ -> Triple(calls, rec, visible || home) }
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
        if (calls.ringing == null) ring.stop() else if (calls.calls.any { it.phase == CallPhase.ACTIVE }) ring.talking()
        if (p == lastPhase) return
        val before = lastPhase
        lastPhase = p
        val s = Graph.settings
        if (p == CallPhase.ACTIVE && (before == CallPhase.DIALING || before == CallPhase.RINGING) && s.vibrateOnAnswer.value) Haptics.tick(this)
        // Somebody who only spoke with the switchboard comes and goes unnoticed.
        if (before != null && before.live && before != CallPhase.DESK && (p == null || !p.live) && s.vibrateOnEnd.value) Haptics.tick(this, 2)
        val reached = calls.primary?.takeIf { p == CallPhase.ACTIVE && it.number.isNotBlank() }?.number
        if (reached != null) Graph.scope.launch(Dispatchers.IO) { Reminders.done(applicationContext, reached) }
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallManager.attach(this)
        val id = CallManager.add(call)
        // The switchboard answers in the user's place: nothing rings, nothing is shown yet.
        CallManager.ui.value.calls.firstOrNull { it.id == id && it.phase == CallPhase.DESK }?.let { c ->
            notifier.quiet = true
            notifier.refresh()
            if (Graph.desk.take(c)) { if (Graph.desk.rings) ring.prepare(c); return }
            CallManager.letRing(id)
        }
        val now = CallManager.ui.value
        val ringing = now.calls.firstOrNull { it.id == id && it.phase == CallPhase.RINGING } ?: now.ringing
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
        // The phone rings for somebody already: this one is shown beside them, and nothing begins again.
        if (now.ringing?.id.let { it != null && it != ringing.id }) { notifier.refresh(); return }
        present(ringing)
    }

    /** The phone rings for this call, and shows it. Main thread. */
    fun present(ringing: UiCall) {
        ring.start(ringing)
        Logbook.add("ring", "phone ${if (deviceInUse()) "in use" else "asleep"}, shown as ${Graph.settings.incomingStyle.value}${if (ringing.greeted) ", greeted before" else ""}")
        if (!ringing.greeted) { assist(ringing); desk(ringing) }
        val fullScreen = Graph.settings.incomingStyle.value == IncomingStyle.FULL_SCREEN
        notifier.quiet = CallActivity.visible.value && CallActivity.fullSize
        if (!deviceInUse()) {
            // The full-screen intent does the work; starting the screen too covers phones that ignore it.
            notifier.refresh()
            openScreen()
        } else if (fullScreen) {
            notifier.quiet = true
            notifier.refresh()
            openScreen()
            // HyperOS, ColorOS and others may silently refuse to open a window from the background.
            // For somebody who is greeted already every second counts: the phone was not ringing until now.
            main.postDelayed({ ensureVisible(0) }, if (ringing.greeted) GREETED_CHECK_MS else FIRST_CHECK_MS)
        } else notifier.refresh()
    }

    /** The phone rings by turns for somebody who waits long. */
    fun rest(on: Boolean) { if (on) ring.rest() else CallManager.ui.value.ringing?.let { ring.more(it) } }

    /** The switchboard takes it when nobody has come to the phone by then. */
    private fun desk(ringing: UiCall) {
        val left = Graph.desk.waits(ringing) ?: return
        main.postDelayed({
            val all = CallManager.ui.value.calls
            val c = all.firstOrNull { it.id == ringing.id && it.phase == CallPhase.RINGING } ?: return@postDelayed
            // Somebody who talks already, or tries to call, is not disturbed any further.
            if (all.size > 1) return@postDelayed
            Logbook.add("call", "${c.id}: nobody came, the switchboard answers")
            CallManager.hold(c.id, CallPhase.DESK)
            if (Graph.desk.take(c)) { if (Graph.desk.rings) ring.prepare(c) } else { CallManager.letRing(c.id); CallManager.ui.value.ringing?.let(::present) }
        }, left)
    }

    /** The assistant may take it after a while. */
    private fun assist(ringing: UiCall) {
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
    }

    private fun ensureVisible(attempt: Int) {
        if (CallManager.ui.value.ringing == null || CallActivity.visible.value) return
        // Shizuku may open any window, whatever the maker of the phone thinks of windows that open by themselves.
        if (!CallActivity.created && attempt == 0 && runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            Graph.scope.launch(Dispatchers.IO) { Logbook.bad("ring", "the call screen did not open, asked again through Shizuku: " + ShizukuShell.run("am start --user current -n $packageName/${CallActivity::class.java.name} -f 0x10040000", 3_000).lines().last()) }
            main.postDelayed({ ensureVisible(1) }, NEXT_CHECK_MS)
        } else if (CallActivity.created && attempt < 2) {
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
        if (!Graph.desk.active) ring.forget()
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
        ring.forget()
        proximity.release()
        bubble.hide()
        notifier.clear()
        CallManager.detach(this)
        super.onDestroy()
    }

    private companion object {
        const val FIRST_CHECK_MS = 1_800L
        const val GREETED_CHECK_MS = 1_000L
        const val NEXT_CHECK_MS = 1_000L
    }
}
