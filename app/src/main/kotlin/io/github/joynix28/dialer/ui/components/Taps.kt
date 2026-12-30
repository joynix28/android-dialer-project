// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.system.Witness

/** A whole window whose touches are written down. */
@Composable
fun Watched(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().taps(), propagateMinConstraints = true) { content() }

/**
 * Writes down what is touched in this window, by the app's own words only: a name, a number or a key of the keypad
 * is "something of the user". Only looks at the finger, never takes it.
 */
fun Modifier.taps(): Modifier = composed {
    val view = LocalView.current
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    onGloballyPositioned { place[0] = it }.pointerInput(view) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            while (true) {
                val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                // A list or a page being moved.
                if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop * 1.5f) return@awaitEachGesture
                if (c.pressed) continue
                if (Logbook.on) runCatching { place[0]?.takeIf { it.isAttached }?.localToRoot(c.position)?.let { note(view, it, c.uptimeMillis - down.uptimeMillis > 420) } }
                return@awaitEachGesture
            }
        }
    }
}

private fun note(view: View, at: Offset, long: Boolean) {
    val root = (view as? RootForTest)?.semanticsOwner?.rootSemanticsNode ?: return
    val n = find(root, at)
    val how = if (long) "held" else "touched"
    if (n == null) { Logbook.add("touch", "$how: nothing there, at ${(at.x * 100 / view.width.coerceAtLeast(1)).toInt()} % × ${(at.y * 100 / view.height.coerceAtLeast(1)).toInt()} %"); return }
    val c = n.config
    val said = c.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + c.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    val name = if (c.contains(SemanticsActions.SetText)) "a text field" else Witness.ours(said) ?: "something of the user"
    val state = listOfNotNull(
        when (c.getOrNull(SemanticsProperties.ToggleableState)) { ToggleableState.On -> "was on"; ToggleableState.Off -> "was off"; else -> null },
        if (c.contains(SemanticsProperties.Disabled)) "greyed" else null,
    )
    Logbook.add("touch", "$how: $name" + if (state.isEmpty()) "" else state.joinToString(prefix = " (", postfix = ")"))
}

/** The smallest thing under the finger that answers to it, or that would if it were not greyed. */
private fun find(n: SemanticsNode, at: Offset): SemanticsNode? {
    for (c in n.children.asReversed()) if (c.boundsInRoot.contains(at)) find(c, at)?.let { return it }
    val c = n.config
    return n.takeIf { c.contains(SemanticsActions.OnClick) || c.contains(SemanticsActions.SetText) || c.contains(SemanticsProperties.Disabled) }
}
