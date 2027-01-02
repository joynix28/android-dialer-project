// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.CardStyle
import io.github.joynix28.dialer.core.RowSwipe
import io.github.joynix28.dialer.ui.theme.CallColors
import io.github.joynix28.dialer.ui.theme.LocalLook
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * One row of a white card whose rows are separate lazy items: only the first and the last
 * have round corners, and thin lines separate the others.
 */
@Composable
fun CardItem(first: Boolean, last: Boolean, modifier: Modifier = Modifier, lineInset: Dp = 74.dp, content: @Composable () -> Unit) {
    val r = 22.dp * LocalLook.current.corners.scale
    val shape = RoundedCornerShape(topStart = if (first) r else 0.dp, topEnd = if (first) r else 0.dp, bottomStart = if (last) r else 0.dp, bottomEnd = if (last) r else 0.dp)
    val line = MaterialTheme.colorScheme.outlineVariant
    // The line around the card, of which each row draws its part: the rest of it lies outside, cut off.
    val edge = if (LocalLook.current.cards != CardStyle.OUTLINED) Modifier else Modifier.drawBehind {
        val k = r.toPx()
        val up = if (first) 0f else 2 * k
        drawRoundRect(line, Offset(0f, -up), Size(size.width, size.height + up + if (last) 0f else 2 * k), CornerRadius(k), Stroke(2.dp.toPx()))
    }
    Column(modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(shape).background(plateColor()).then(edge)) {
        content()
        if (!last) HorizontalDivider(Modifier.padding(start = if (LocalLook.current.photos) lineInset else 18.dp), thickness = 0.7.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    }
}

/**
 * Pull towards the end to call, towards the start to write. The row always comes back, and letting
 * go early changes nothing. Screen readers use the buttons of the row instead.
 */
@Composable
fun SwipeRow(enabled: Boolean, onCall: () -> Unit, onMessage: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val on by Graph.settings.rowSwipe.flow.collectAsStateWithLifecycle()
    // By default a finger moving sideways turns the page, wherever it lands.
    if (!enabled || on != RowSwipe.ACTIONS) { Box(modifier) { content() }; return }
    val view = LocalView.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val limit = with(LocalDensity.current) { 84.dp.toPx() }
    val x = remember { Glide() }
    var armed by remember { mutableStateOf(false) }
    val call by rememberUpdatedState(onCall)
    val write by rememberUpdatedState(onMessage)
    val towardsEnd = if (rtl) -x.value else x.value
    val drag = rememberDraggableState { d ->
        // Past the limit the row resists: there is nothing further.
        x.set(x.value + if (abs(x.value) > limit && d * x.value > 0) d * 0.25f else d)
        val now = abs(x.value) >= limit
        if (now != armed) { armed = now; if (now) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }
    Box(modifier) {
        if (x.value != 0f) {
            val calling = towardsEnd > 0
            Box(Modifier.matchParentSize().background(if (calling) CallColors.answer else MaterialTheme.colorScheme.primary).padding(horizontal = 26.dp)) {
                AppIcon(
                    if (calling) R.drawable.ic_call else R.drawable.ic_message, tint = if (calling) Color.White else MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.align(if (calling) Alignment.CenterStart else Alignment.CenterEnd).graphicsLayer { val k = 0.8f + 0.35f * (abs(x.value) / limit).coerceAtMost(1f); scaleX = k; scaleY = k }.size(26.dp),
                )
            }
        }
        Box(
            Modifier.offset { IntOffset(if (rtl) -x.value.roundToInt() else x.value.roundToInt(), 0) }.background(plateColor().let { if (it == Color.Transparent && x.value != 0f) MaterialTheme.colorScheme.background else it })
                .draggable(drag, Orientation.Horizontal, onDragStopped = {
                    val act = armed
                    val calling = (if (rtl) -x.value else x.value) > 0
                    armed = false
                    if (act) if (calling) call() else write()
                    x.to(0f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow))
                }),
        ) { content() }
    }
}
