// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Locales
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.MessagesHost
import io.github.joynix28.dialer.ui.components.OfflineDialog
import io.github.joynix28.dialer.ui.components.rememberMessages
import io.github.joynix28.dialer.ui.screens.Onboarding
import io.github.joynix28.dialer.ui.components.Watched
import io.github.joynix28.dialer.ui.theme.JoynixTheme
import io.github.joynix28.dialer.ui.theme.isAppDark
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var request by mutableStateOf<ShellRequest?>(null)

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Locales.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) request = read(intent)
        setContent {
            val dark = isAppDark()
            SystemBars(dark)
            JoynixTheme(dark) {
                Watched {
                val messages = rememberMessages()
                CompositionLocalProvider(LocalMessages provides messages) {
                    Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
                        Box(Modifier.fillMaxSize()) {
                            val ready by Graph.settings.onboardingDone.flow.collectAsStateWithLifecycle()
                            if (ready) CallHost { AppShell(request) { request = null } }
                            else Onboarding { Graph.settings.onboardingDone.value = true }
                            if (ready) OfflineDialog()
                            MessagesHost(messages, Modifier.align(Alignment.BottomCenter))
                        }
                    }
                }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Permissions may have changed in the system settings.
        Graph.contacts.recheckAccess()
        Graph.callLogs.recheckAccess()
        // The small window would cover the keypad and the lists.
        io.github.joynix28.dialer.ui.call.CallActivity.putAway()
        lifecycleScope.launch { io.github.joynix28.dialer.system.ShizukuWatch.run { check(applicationContext); schedule(applicationContext) } }
    }

    override fun onStart() { super.onStart(); shown.value = true }
    override fun onStop() { shown.value = false; super.onStop() }

    /** Keys no text field wanted. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val k = when (keyCode) {
            KeyEvent.KEYCODE_ESCAPE -> {
                // One thing at a time: the keyboard on screen first, then the selection, the search or the page.
                val bars = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                val ime = androidx.core.view.WindowInsetsCompat.Type.ime()
                if (androidx.core.view.ViewCompat.getRootWindowInsets(window.decorView)?.isVisible(ime) == true) bars.hide(ime) else onBackPressedDispatcher.onBackPressed()
                return true
            }
            KeyEvent.KEYCODE_DEL -> '\b'
            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_CALL -> '\n'
            else -> event.unicodeChar.toChar().takeIf { it in "0123456789*#+" }
        }
        if (k == null || event.isCtrlPressed || event.isAltPressed) return super.onKeyDown(keyCode, event)
        return keys.tryEmit(k) || super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        request = read(intent)
    }

    /** Contacts in a file, opened or shared from another app. Nothing is saved before a yes on the page. */
    private fun cards(i: Intent): Uri? {
        val u = when (i.action) {
            Intent.ACTION_VIEW -> i.data
            Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM)
            else -> null
        }
        return u?.takeIf { it.scheme == "content" && i.type?.contains("vcard") == true }
    }

    private fun read(i: Intent?): ShellRequest? = if (i != null && cards(i) != null) ShellRequest.Open(Tab.MORE, Dest.TRANSFER, cards(i).toString()) else when (i?.action) {
        Intent.ACTION_DIAL, Intent.ACTION_VIEW -> {
            val number = i.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart
            // DIAL without a number asks for the keypad; VIEW without one is "show the call log".
            if (number != null) ShellRequest.Dial(number) else ShellRequest.Open(Tab.PHONE, keypad = i.action == Intent.ACTION_DIAL)
        }
        Intent.ACTION_CALL_BUTTON -> ShellRequest.Open(Tab.PHONE)
        ACTION_OPEN -> when (i.getStringExtra(EXTRA_TARGET)) {
            TARGET_MISSED -> ShellRequest.Open(Tab.PHONE, keypad = false, missed = true)
            TARGET_RECENTS -> ShellRequest.Open(Tab.PHONE, keypad = false)
            TARGET_KEYPAD -> ShellRequest.Open(Tab.PHONE, keypad = true)
            TARGET_FAVOURITES -> ShellRequest.Open(Tab.FAVOURITES)
            TARGET_FILTERED -> ShellRequest.Open(null, Dest.FILTERED)
            TARGET_AI -> ShellRequest.Open(null, Dest.SET_AI)
            TARGET_RECORDING_SET -> ShellRequest.Open(null, Dest.SET_RECORDING)
            TARGET_DEAD -> ShellRequest.Open(null, Dest.DEAD)
            TARGET_UPDATES -> ShellRequest.Open(null, Dest.UPDATES)
            TARGET_SHIZUKU -> ShellRequest.Open(null, Dest.SHIZUKU)
            TARGET_LINK -> ShellRequest.Open(null, Dest.SET_ADB)
            TARGET_APPS -> ShellRequest.Open(null, Dest.SET_APPS)
            TARGET_PROTECTION -> ShellRequest.Open(null, Dest.PROTECTION)
            TARGET_RECORDINGS -> ShellRequest.Open(null, Dest.RECORDINGS)
            TARGET_NEW_CONTACT -> ShellRequest.Open(Tab.CONTACTS, Dest.EDIT_CONTACT, "new:" + i.getStringExtra(EXTRA_NUMBER).orEmpty())
            TARGET_CONTACTS -> ShellRequest.Open(Tab.CONTACTS)
            TARGET_DESK -> ShellRequest.Open(null, Dest.DESK)
            TARGET_MESSAGES -> ShellRequest.Open(null, Dest.MESSAGES, i.getStringExtra(EXTRA_NUMBER).orEmpty())
            TARGET_SUMMARY -> ShellRequest.Open(null, Dest.SUMMARY, i.getStringExtra(EXTRA_NUMBER).orEmpty())
            else -> null
        }
        else -> null
    }

    companion object {
        private const val ACTION_OPEN = "io.github.joynix28.dialer.OPEN"
        private const val EXTRA_TARGET = "target"
        private const val EXTRA_NUMBER = "number"
        const val TARGET_MISSED = "missed"
        const val TARGET_RECENTS = "recents"
        const val TARGET_KEYPAD = "keypad"
        const val TARGET_FAVOURITES = "favourites"
        const val TARGET_FILTERED = "filtered"
        const val TARGET_AI = "ai"
        const val TARGET_RECORDING_SET = "recording"
        const val TARGET_DEAD = "dead"
        const val TARGET_UPDATES = "updates"
        const val TARGET_SHIZUKU = "shizuku"
        const val TARGET_LINK = "link"
        const val TARGET_APPS = "apps"
        const val TARGET_PROTECTION = "protection"
        const val TARGET_RECORDINGS = "recordings"
        const val TARGET_NEW_CONTACT = "new_contact"
        const val TARGET_CONTACTS = "contacts"
        const val TARGET_DESK = "desk"
        const val TARGET_MESSAGES = "messages"
        private const val TARGET_SUMMARY = "summary"

        val keys = kotlinx.coroutines.flow.MutableSharedFlow<Char>(extraBufferCapacity = 32)
        internal val shown = kotlinx.coroutines.flow.MutableStateFlow(false)
        /** On screen: no floating window is needed, the bar at the top leads back to the call. */
        val visible: kotlinx.coroutines.flow.StateFlow<Boolean> = shown

        fun summary(ctx: Context, callId: String): Intent = intent(ctx, TARGET_SUMMARY).putExtra(EXTRA_NUMBER, callId)

        /** The messages left with the switchboard, this one open. */
        fun message(ctx: Context, callId: String): Intent = intent(ctx, TARGET_MESSAGES).putExtra(EXTRA_NUMBER, callId)

        fun intent(ctx: Context, target: String): Intent = Intent(ctx, MainActivity::class.java)
            .setAction(ACTION_OPEN).putExtra(EXTRA_TARGET, target)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        fun newContact(ctx: Context, number: String): Intent = intent(ctx, TARGET_NEW_CONTACT).putExtra(EXTRA_NUMBER, number)
    }
}

/** Transparent bars whose icons follow the app's own theme, not the system's. */
@Composable
fun ComponentActivity.SystemBars(dark: Boolean) = DisposableEffect(dark) {
    val clear = android.graphics.Color.TRANSPARENT
    enableEdgeToEdge(SystemBarStyle.auto(clear, clear) { dark }, SystemBarStyle.auto(clear, clear) { dark })
    // The content already keeps clear of the bar: no grey veil behind three-button navigation.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
    onDispose { }
}

/**
 * Invisible: calls the number it is given, asking for a SIM or a confirmation if needed.
 * Used by widgets, shortcuts and notifications. Not exported.
 */
class PlaceCallActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Locales.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val number = intent.data?.schemeSpecificPart
        if (intent.data?.scheme == "voicemail") { if (io.github.joynix28.dialer.telecom.Placer.voicemail(this) != io.github.joynix28.dialer.telecom.Placer.Result.Done) toast(R.string.voicemail_none); finish(); return }
        if (number.isNullOrBlank()) { finish(); return }
        setContent {
            JoynixTheme {
                Watched {
                CallHost(onDone = { finish() }, onCancel = { finish() }) {
                    val caller = LocalCaller.current
                    // Recreated by a rotation only while a question was open: ask it again.
                    LaunchedEffect(number) { caller.call(number) }
                }
                }
            }
        }
    }

    companion object {
        fun intent(ctx: Context, number: String): Intent = Intent(ctx, PlaceCallActivity::class.java)
            .setAction(Intent.ACTION_CALL).setData(Uri.fromParts("tel", number, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)

        fun voicemail(ctx: Context): Intent = intent(ctx, "").setData(Uri.fromParts("voicemail", "", null))
    }
}
