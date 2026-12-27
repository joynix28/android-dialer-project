// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue

/**
 * A position that follows the finger at once, then glides to its place. Moving it needs no
 * coroutine: with `Animatable.snapTo`, the last moves of a quick swipe can be applied after the
 * finger left, and the thing stays stuck half-way.
 *
 * @param range never left, even by a spring that overshoots. Give one as soon as the value sizes
 * something: a height or a padding just under zero stops the app.
 */
@Stable
class Glide(initial: Float = 0f, private val range: ClosedFloatingPointRange<Float> = Float.NEGATIVE_INFINITY..Float.POSITIVE_INFINITY) {
    var value by mutableFloatStateOf(initial)
        private set

    /** Where it is, or where it is going. */
    var target by mutableFloatStateOf(initial)
        private set
    private var turn = 0

    /** Under the finger. Stops any movement in progress. */
    fun set(v: Float) { turn++; value = v.coerceIn(range); target = value }

    /** @return false when a finger or another movement took over on the way. */
    suspend fun to(v: Float, spec: AnimationSpec<Float>): Boolean {
        val mine = ++turn
        target = v
        animate(value, v, animationSpec = spec) { x, _ -> if (mine == turn) value = x.coerceIn(range) }
        if (mine == turn) value = v.coerceIn(range)
        return mine == turn
    }
}
