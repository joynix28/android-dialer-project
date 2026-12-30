// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.call

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.assistant.Bridge
import io.github.joynix28.dialer.core.FloatingMode
import io.github.joynix28.dialer.core.Locales
import io.github.joynix28.dialer.telecom.CallActionReceiver
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.CallsUi
import io.github.joynix28.dialer.telecom.LouderVoice
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.rememberMessages
import io.github.joynix28.dialer.ui.components.Watched
import io.github.joynix28.dialer.ui.theme.JoynixTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Full-screen call, over the lock screen if needed. Shrinks to a floating window when left. */
class CallActivity : ComponentActivity() {
    private var small by mutableStateOf(false)
    private var volume: android.widget.Toast? = null

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Locales.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        created = true
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        volumeControlStream = AudioManager.STREAM_VOICE_CALL
        // White icons on both bars: the background is always a deep colour.
        val clear = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(SystemBarStyle.dark(clear), SystemBarStyle.dark(clear))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        small = isInPictureInPictureMode
        fullSize = !small
        handle(intent)

        setContent {
            JoynixTheme(dark = true) {
                Watched {
                CompositionLocalProvider(LocalMessages provides rememberMessages()) {
                    CallRoot(small, onMinimise = ::minimise)
                }
                }
            }
        }
        lifecycleScope.launch {
            var before: CallPhase? = null
            var watched = false
            CallManager.ui.collect { ui ->
                val p = ui.primary?.phase
                // The user did not come to the phone: the switchboard goes on without a screen, unless somebody opened it to watch.
                if (before == null) watched = p == CallPhase.DESK
                val left = before == CallPhase.RINGING && p == CallPhase.DESK && !watched
                before = p
                if (left || ui.calls.isEmpty() && ui.ended == null) { finishAndRemoveTask(); return@collect }
                val waiting = ui.calls.any { it.phase == CallPhase.RINGING || it.phase == CallPhase.DIALING }
                if (waiting) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                updatePip(ui)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        if (i?.action != ACTION_ANSWER) return
        CallManager.answer()
        // Coming back to this screen later must not answer another call.
        i.action = null
    }

    override fun onStart() { super.onStart(); shown.value = true; here = java.lang.ref.WeakReference(this) }
    override fun onStop() { shown.value = false; super.onStop() }
    override fun onDestroy() { created = false; if (here?.get() === this) here = null; super.onDestroy() }

    /** While it rings, the volume keys silence the phone and nothing else. */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if ((keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) && CallManager.ui.value.ringing != null) { CallManager.silence(); return true }
        if ((keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) && LouderVoice.key(this, keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP)) return true
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) Bridge.key(keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP)?.let { v ->
            volume?.cancel()
            volume = android.widget.Toast.makeText(this, getString(R.string.x_is, getString(R.string.speaker), "$v %"), android.widget.Toast.LENGTH_SHORT).also { it.show() }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    // --- Floating window

    private fun canFloat(ui: CallsUi): Boolean = Graph.settings.floating.value == FloatingMode.PIP &&
        packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE) &&
        ui.primary?.phase.let { it == CallPhase.ACTIVE || it == CallPhase.DIALING || it == CallPhase.HOLDING }

    private fun pipParams(ui: CallsUi): PictureInPictureParams {
        val b = PictureInPictureParams.Builder().setAspectRatio(Rational(5, 6)).setActions(
            listOf(
                action(R.drawable.ic_mic_off, if (ui.audio.muted) R.string.unmute else R.string.mute, CallActionReceiver.MUTE),
                action(R.drawable.ic_call_end, R.string.hang_up, CallActionReceiver.HANG_UP),
                action(R.drawable.ic_volume_up, if (ui.audio.speaker) R.string.earpiece else R.string.speaker, CallActionReceiver.SPEAKER),
            ),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) b.setAutoEnterEnabled(canFloat(ui)).setSeamlessResizeEnabled(false)
        return b.build()
    }

    private fun action(icon: Int, label: Int, what: String): RemoteAction {
        val intent: PendingIntent = CallActionReceiver.intent(this, what)
        return RemoteAction(Icon.createWithResource(this, icon), getString(label), getString(label), intent)
    }

    private fun updatePip(ui: CallsUi) { runCatching { setPictureInPictureParams(pipParams(ui)) } }

    /** Leaves the screen without leaving the call. */
    private fun minimise() {
        val ui = CallManager.ui.value
        val floated = canFloat(ui) && runCatching { enterPictureInPictureMode(pipParams(ui)) }.getOrDefault(false)
        if (!floated) moveTaskToBack(true)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Android 12 and later do this by themselves, with a better animation.
        val ui = CallManager.ui.value
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && canFloat(ui)) runCatching { enterPictureInPictureMode(pipParams(ui)) }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        small = isInPictureInPictureMode
        fullSize = !small
    }

    companion object {
        const val ACTION_ANSWER = "io.github.joynix28.dialer.ANSWER"
        private val shown = MutableStateFlow(false)
        private var here: java.lang.ref.WeakReference<CallActivity>? = null

        /** Closes the floating window, not the call. */
        fun putAway() { here?.get()?.takeIf { it.isInPictureInPictureMode }?.moveTaskToBack(true) }

        /** On screen, full size or floating. */
        val visible: StateFlow<Boolean> = shown

        /** Not shrunk to a floating window. */
        var fullSize = true
            private set

        /** False when the system refused to open the screen at all. */
        var created = false
            private set

        fun intent(ctx: Context): Intent = Intent(ctx, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
