// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.recording

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.AppCallMode
import io.github.joynix28.dialer.core.Locales
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.system.Notices
import io.github.joynix28.dialer.telecom.CallManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Calls of other apps: WhatsApp, Signal, Telegram, Discord… Off until asked for. Android announces none of them, but
 * every one puts the phone in the same mode while it lasts, which any app may watch; the privileged service then says
 * whose it is, and hands over the two voices (AppCallTap).
 *
 * That service has to be ready before the call begins, so this one stays, in plain sight, as long as the setting is on.
 */
object AppCalls {
    /** Those proposed by name. Another app that behaves the same is recorded too, and can be left alone afterwards. */
    val known = listOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.thoughtcrime.securesms", "org.telegram.messenger", "org.telegram.messenger.web", "com.discord", "com.instagram.android", "com.snapchat.android", "com.facebook.orca",
        "com.viber.voip", "com.google.android.apps.tachyon", "com.google.android.apps.meetings", "com.microsoft.teams", "us.zoom.videomeetings", "com.skype.raider", "ch.threema.app", "jp.naver.line.android", "com.tencent.mm", "im.vector.app", "io.element.android.x",
    )

    val possible: Boolean get() = Graph.recorder.privilegedSupported
    val on: Boolean get() = possible && Graph.settings.appCalls.value != AppCallMode.OFF && Graph.settings.recordConsentSeen.value

    enum class State { OFF, /** The privileged service is not there. */ ASLEEP, /** This phone does not let the voices be copied. */ REFUSED, READY }
    internal val state = MutableStateFlow(State.OFF)
    val now: StateFlow<State> = state

    fun installed(ctx: Context): List<String> = known.filter { runCatching { ctx.packageManager.getPackageInfo(it, 0) }.isSuccess }
    fun label(ctx: Context, app: String): String? = runCatching { ctx.packageManager.run { getApplicationLabel(getApplicationInfo(app, 0)).toString() } }.getOrNull()

    /** The package behind a recording, null for an ordinary call. */
    fun appOf(method: String): String? = method.substringAfter(':', "").ifEmpty { null }

    /** The service there or gone, as the settings say. Asked after each change, and whenever the app starts. */
    fun follow(ctx: Context) {
        val i = Intent(ctx, AppCallService::class.java)
        if (!on) { ctx.stopService(i); return }
        // From the background Android may refuse: the next time the app is opened will do.
        runCatching { ctx.startForegroundService(i) }.onFailure { Logbook.bad("apps", "not started: ${it.javaClass.simpleName}") }
    }
}

@SuppressLint("NewApi") // [AppCalls.possible] is Android 12
class AppCallService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val modes = AudioManager.OnModeChangedListener { look(it) }
    private var watching = false
    /** From the first sound of a call to a moment after its last. */
    private var call: Job? = null
    private var app: String? = null
    private var since = 0L
    private var ending: Job? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Locales.own(base))
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        show()
        if (!AppCalls.on) { stopSelf(); return START_NOT_STICKY }
        when (intent?.action) {
            RECORD -> app?.let { record(it, byHand = true) }
            STOP -> Graph.recorder.stop(byHand = true)
        }
        if (!watching) watch()
        return START_STICKY
    }

    private fun watch() {
        watching = true
        runCatching { audio.addOnModeChangedListener(mainExecutor, modes) }
        scope.launch { Graph.recorder.shizuku.service.collectLatest { s ->
            if (s == null) {
                // Between two recordings the link is let go, its process stays: taken up again at once. Otherwise it is asked for now and then.
                delay(1_200)
                while (isActive) { if (withContext(Dispatchers.IO) { Graph.recorder.shizuku.link(9_000) } != null) break; set(AppCalls.State.ASLEEP); delay(60_000) }
            } else {
                val armed = withContext(Dispatchers.IO) { runCatching { s.hearApps(true) to s.hearInfo() }.getOrElse { false to it.message } }
                if (!armed.first) Logbook.bad("apps", "refused: ${armed.second}")
                set(if (armed.first) AppCalls.State.READY else AppCalls.State.REFUSED)
            }
        } }
        scope.launch { Graph.recorder.ui.collectLatest { show() } }
        look(audio.mode)
    }

    private fun set(s: AppCalls.State) { if (AppCalls.state.value != s) { AppCalls.state.value = s; Logbook.add("apps", s.name.lowercase()); show() } }

    /** A route that changes makes the mode flicker: a call is over once it has been for a moment. */
    private fun look(mode: Int) {
        if (mode == AudioManager.MODE_IN_COMMUNICATION) { ending?.cancel(); if (call?.isActive != true && app == null) call = scope.launch { begins() } }
        else if (app != null || call?.isActive == true) { ending?.cancel(); ending = scope.launch { delay(1_500); if (audio.mode != AudioManager.MODE_IN_COMMUNICATION) over() } }
    }

    private suspend fun begins() {
        // Ours, or a call over Wi-Fi of the phone itself: the ordinary recorder has it.
        if (CallManager.ui.value.calls.isNotEmpty()) return
        var who = ""
        // The mode comes first, the voices a moment later.
        for (i in 0 until 20) {
            who = withContext(Dispatchers.IO) { runCatching { Graph.recorder.shizuku.service.value?.appInCall() }.getOrNull().orEmpty() }
            if (who.isNotEmpty()) break
            delay(300)
        }
        if (who.isEmpty() || who == packageName || CallManager.ui.value.calls.isNotEmpty()) { Logbook.add("apps", "a call of nobody we know"); return }
        if (who in Graph.settings.appCallsSkip.value) { Logbook.add("apps", "left alone, by choice"); return }
        app = who; since = System.currentTimeMillis()
        Logbook.add("apps", "a call begins")
        if (Graph.settings.appCalls.value == AppCallMode.ALL) record(who) else Notices.appCallAsk(this, AppCalls.label(this, who), action(RECORD))
        show()
    }

    private fun record(who: String, byHand: Boolean = false) {
        Notices.hideAppCallAsk(this)
        if (Graph.recorder.app != null) return
        Graph.recorder.start(RecordedCall("", AppCalls.label(this, who) ?: getString(R.string.app_calls), incoming = true, app = who, id = "$who $since"), auto = !byHand)
    }

    private fun over() {
        call?.cancel()
        Notices.hideAppCallAsk(this)
        if (app != null) Logbook.add("apps", "the call is over")
        app = null
        if (Graph.recorder.app != null || Graph.recorder.forbidden) Graph.recorder.stop()
        show()
    }

    private fun action(what: String): PendingIntent = PendingIntent.getService(this, what.hashCode(), Intent(this, AppCallService::class.java).setAction(what), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun show() {
        val ui = Graph.recorder.ui.value
        val recording = ui.busy && Graph.recorder.app != null
        val name = app?.let { AppCalls.label(this, it) }
        val n = Notices.appCalls(this, AppCalls.state.value, name, if (recording) ui.startedAt else 0, if (recording) action(STOP) else if (app != null) action(RECORD) else null)
        runCatching { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) startForeground(Notices.ID_APPS, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(Notices.ID_APPS, n) }
            .onFailure { Logbook.bad("apps", "not shown: ${it.javaClass.simpleName}"); stopSelf() }
    }

    override fun onDestroy() {
        if (watching) runCatching { audio.removeOnModeChangedListener(modes) }
        if (app != null) over()
        scope.cancel()
        AppCalls.state.value = AppCalls.State.OFF
        // Nobody listens any more: the phone is not asked for copies of what other apps say.
        Graph.scope.launch(Dispatchers.IO) { runCatching { Graph.recorder.shizuku.service.value?.hearApps(false) } }
        super.onDestroy()
    }

    private companion object {
        const val RECORD = "record"
        const val STOP = "stop"
    }
}
