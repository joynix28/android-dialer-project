// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import io.github.joynix28.dialer.ui.theme.LocalLook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * How far a button is pushed in, 0 to 1. It answers the finger itself, at the instant it lands.
 *
 * Compose waits a tenth of a second before it calls a button "pressed" inside anything that scrolls, and
 * every page of this app stands in a pager: a quick touch was only drawn once the finger had left.
 */
@Stable
class Press internal constructor(private val scope: CoroutineScope, private val calm: Boolean) {
    private val push = Animatable(0f)
    private var job: Job? = null
    val amount: Float get() = push.value

    internal fun down() {
        job?.cancel()
        job = scope.launch { if (calm) push.snapTo(1f) else push.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 2_600f)) }
    }

    /** A touch shorter than the movement is still seen whole. */
    internal fun up() {
        val going = job
        job = scope.launch { going?.join(); if (calm) push.snapTo(0f) else push.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 520f)) }
    }
}

@Composable
fun rememberPress(): Press {
    val scope = rememberCoroutineScope()
    val calm = LocalLook.current.calm
    return remember(calm) { Press(scope, calm) }
}

/** Only looks at the finger, never takes it: clicks, long presses and swipes go on as before. */
fun Modifier.watch(p: Press, enabled: Boolean = true, onDown: () -> Unit = {}): Modifier = if (!enabled) this else pointerInput(p) {
    awaitEachGesture {
        val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        p.down()
        onDown()
        try {
            while (true) {
                val c = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == first.id } ?: break
                // A list or the pages took the finger: it is no longer a touch.
                if (!c.pressed || c.isConsumed && c.positionChangeIgnoreConsumed() != Offset.Zero) break
            }
        } finally { p.up() }
    }
}

/** @param depth part of its size it loses; negative: it swells. */
fun Modifier.pushed(p: Press, depth: Float = 0.06f): Modifier = graphicsLayer { val k = 1f - depth * p.amount; scaleX = k; scaleY = k }

/** The usual button: gives way under the finger. */
@Composable
fun Modifier.springy(depth: Float = 0.06f, enabled: Boolean = true): Modifier {
    val p = rememberPress()
    return watch(p, enabled).pushed(p, depth)
}
