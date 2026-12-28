// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.system.Device
import io.github.joynix28.dialer.ui.open
import io.github.joynix28.dialer.ui.theme.LocalDark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** Short confirmations at the bottom of the window, one at a time. */
@Stable
class Messages(private val scope: CoroutineScope) {
    internal val host = SnackbarHostState()

    fun show(text: String, action: String? = null, onAction: () -> Unit = {}) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            val r = host.showSnackbar(text, action, duration = if (action == null) SnackbarDuration.Short else SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) onAction()
        }
    }
}

val LocalMessages = staticCompositionLocalOf<Messages> { error("Messages missing") }

@Composable
fun rememberMessages(): Messages {
    val scope = rememberCoroutineScope()
    return remember(scope) { Messages(scope) }
}

@Composable
fun MessagesHost(messages: Messages, modifier: Modifier = Modifier) =
    SnackbarHost(messages.host, modifier.navigationBarsPadding().padding(bottom = 84.dp, start = 8.dp, end = 8.dp))

/** Work that goes on only while somebody looks: a clock in a page left open in the background empties the battery for nothing. */
@Composable
fun WhileSeen(vararg keys: Any?, block: suspend CoroutineScope.() -> Unit) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, *keys) { owner.repeatOnLifecycle(Lifecycle.State.STARTED, block) }
}

/**
 * Asks for permissions, and falls back to the app's system page when Android no longer
 * shows the question (refused twice).
 */
@Composable
fun rememberPermissionRequest(onResult: (allGranted: Boolean) -> Unit = {}): (List<String>) -> Unit {
    val ctx = LocalContext.current
    var askedAt by remember { mutableLongStateOf(0L) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        Graph.contacts.recheckAccess()
        Graph.callLogs.recheckAccess()
        val ok = res.isNotEmpty() && res.values.all { it }
        // An answer this fast did not come from a person.
        if (!ok && SystemClock.elapsedRealtime() - askedAt < 400) ctx.open(Device.appInfo(ctx))
        onResult(ok)
    }
    return { list ->
        askedAt = SystemClock.elapsedRealtime()
        launcher.launch(list.toTypedArray())
    }
}

/** Increases each time the window comes back to the front, to re-read what system pages may have changed. */
@Composable
fun rememberResumeCount(): Int {
    var n by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { n++ }
    return n
}

/** How many parts of each window want white icons: a page that closes must not take them from the bar above it. */
private val whiteIcons = java.util.WeakHashMap<android.view.Window, Int>()

/** White status bar icons while a page draws a deep colour under them. */
@Composable
fun LightStatusBarIcons(enabled: Boolean = true) {
    val view = LocalView.current
    val dark = LocalDark.current
    if (!enabled) return
    DisposableEffect(view, dark) {
        val w = view.context.activity()?.window
        val c = w?.let { WindowCompat.getInsetsController(it, view) }
        if (w != null) whiteIcons[w] = (whiteIcons[w] ?: 0) + 1
        c?.isAppearanceLightStatusBars = false
        onDispose {
            val left = (whiteIcons[w] ?: 1) - 1
            if (w != null) whiteIcons[w] = left
            if (left <= 0) c?.isAppearanceLightStatusBars = !dark
        }
    }
}
