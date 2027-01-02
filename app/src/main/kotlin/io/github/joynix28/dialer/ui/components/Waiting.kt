// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ui.theme.LocalLook
import io.github.joynix28.dialer.ui.theme.rememberPersonShape

/** A few seconds, for something that says by itself what it is. A shape that changes into others; a plain ring for those who asked for calm. */
@Composable
fun Waiting(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    if (LocalLook.current.calm) CircularProgressIndicator(modifier.padding(5.dp), color, strokeWidth = 2.5.dp) else LoadingIndicator(modifier, color)
}

/**
 * The list that is coming, before it is there: its cards, its pictures, the place of its words. The eye is already where it will
 * read, and nothing jumps when the names arrive. Usually they do so at once: then none of this is seen.
 */
@Composable
fun ListToCome(modifier: Modifier = Modifier, groups: List<Int> = listOf(3, 4)) {
    val look = LocalLook.current
    val ink = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val shape = rememberPersonShape()
    val seen = remember { Animatable(0f) }
    LaunchedEffect(Unit) { seen.animateTo(1f, tween(260, delayMillis = 140)) }
    val said = stringResource(R.string.list_coming)
    Column(modifier.fillMaxWidth().graphicsLayer { alpha = seen.value }.clearAndSetSemantics { contentDescription = said }) {
        @Composable fun bar(wide: Int, high: Int) = Box(Modifier.width(wide.dp).height(high.dp).clip(CircleShape).background(ink))
        var n = 0
        groups.forEach { count ->
            Box(Modifier.padding(start = 28.dp, top = 22.dp, bottom = 12.dp)) { bar(84, 12) }
            repeat(count) { i ->
                // Names are not all as long as each other.
                val wide = 96 + (n++ * 47) % 88
                CardItem(i == 0, i == count - 1) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 68.dp + look.room * 2).padding(horizontal = if (look.photos) 14.dp else 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (look.photos) Box(Modifier.size(46.dp + look.room).clip(shape).background(ink))
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) { bar(wide, 14); bar(wide * 2 / 3, 10) }
                    }
                }
            }
        }
    }
}
