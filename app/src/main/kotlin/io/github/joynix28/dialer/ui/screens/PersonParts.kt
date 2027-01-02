// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.data.CallEntry
import io.github.joynix28.dialer.data.CallKind
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Avatar
import io.github.joynix28.dialer.ui.components.BackAction
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.LightStatusBarIcons
import io.github.joynix28.dialer.ui.components.LocalBackRoom
import io.github.joynix28.dialer.ui.components.LocalInPane
import io.github.joynix28.dialer.ui.components.LocalShell
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.topInset
import io.github.joynix28.dialer.ui.theme.PersonTone
import io.github.joynix28.dialer.ui.theme.rings

/** Page of a person or a number: a coloured header the cards slide over. */
@Composable
fun PersonScaffold(
    title: String, subtitle: String?, avatarName: String, photoUri: String?, tone: PersonTone, onBack: () -> Unit, onPhoto: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit, content: LazyListScope.() -> Unit,
) {
    val panes = LocalShell.current.panes
    val short = LocalShell.current.short
    val list = rememberLazyListState()
    val density = LocalDensity.current
    val collapsed by remember {
        derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > with(density) { 110.dp.toPx() } }
    }
    val bar by animateColorAsState(if (collapsed) tone.deep else tone.deep.copy(alpha = 0f), label = "bar")
    val titleAlpha = animateFloatAsState(if (collapsed) 1f else 0f, label = "title")
    LightStatusBarIcons(!panes)
    val inset = WindowInsets.safeDrawing.asPaddingValues()
    val top = topInset()
    val outer = if (panes) Modifier.padding(start = 12.dp, end = 12.dp, top = top + 8.dp) else Modifier
    val headerTop = if (panes) 0.dp else top

    Box(Modifier.fillMaxSize().then(outer)) {
        LazyColumn(
            Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = inset.calculateBottomPadding() + 24.dp + LocalBackRoom.current),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "header") {
                Header(title, subtitle, avatarName, photoUri, tone, onPhoto, headerTop, short, if (panes) RoundedCornerShape(28.dp) else RoundedCornerShape(0.dp)) {
                    // Gone before it slides under the buttons of the bar.
                    if (list.firstVisibleItemIndex > 0) 0f else 1f - (list.firstVisibleItemScrollOffset / with(density) { 76.dp.toPx() }).coerceIn(0f, 1f)
                }
            }
            content()
        }
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Row(
                Modifier.fillMaxWidth()
                    .then(if (panes) Modifier.clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) else Modifier)
                    .background(bar).padding(top = headerTop)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .heightIn(min = 56.dp).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!LocalInPane.current) BackAction(ground = Color.White.copy(alpha = 0.16f), onBack = onBack) else HSpace(14.dp)
                Text(
                    title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).graphicsLayer { alpha = titleAlpha.value }.padding(horizontal = 6.dp),
                )
                actions()
            }
        }
    }
}

@Composable
private fun Header(
    title: String, subtitle: String?, avatarName: String, photoUri: String?, tone: PersonTone, onPhoto: (() -> Unit)?, top: androidx.compose.ui.unit.Dp, short: Boolean, shape: RoundedCornerShape, seen: () -> Float,
) {
    Box(Modifier.fillMaxWidth().clip(shape).background(tone.deep), contentAlignment = Alignment.Center) {
        Row(
            Modifier.widthIn(max = 720.dp).fillMaxWidth().graphicsLayer { alpha = seen() }.padding(start = 24.dp, end = 24.dp, top = top + if (short) 60.dp else 84.dp, bottom = 52.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Text(
                    title, color = Color.White, style = MaterialTheme.typography.headlineLarge, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    fontSize = if (title.length > 22) 27.sp else 32.sp, lineHeight = if (title.length > 22) 33.sp else 38.sp,
                    modifier = Modifier.semantics { heading() },
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp))
                }
            }
            Box(contentAlignment = Alignment.BottomEnd) {
                Avatar(
                    avatarName, photoUri, 108.dp,
                    Modifier.rings(3, 58.dp, 0.12f).clip(CircleShape).then(if (onPhoto != null) Modifier.clickableRow(onClickLabel = stringResource(R.string.choose_photo), onClick = onPhoto) else Modifier), inverse = true,
                )
                if (onPhoto != null) Box(Modifier.size(32.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    AppIcon(R.drawable.ic_camera, tint = tone.deep, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/** Keeps cards readable on wide windows. */
@Composable
fun CardSlot(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Box(modifier.widthIn(max = 720.dp).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) { content() }

/** Takes [by] less room than it needs and sits higher by as much, over the previous item. */
private fun Modifier.pullUp(by: androidx.compose.ui.unit.Dp): Modifier = layout { m, c ->
    val p = m.measure(c)
    val d = by.roundToPx()
    layout(p.width, (p.height - d).coerceAtLeast(0)) { p.place(0, -d) }
}

/** First card: straddles the coloured header. */
@Composable
fun ActionsCard(content: @Composable RowScope.() -> Unit) = CardSlot(Modifier.pullUp(28.dp)) {
    Group(solid = true) { Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly, content = content) }
}

/** Recent calls with one person; the bar compares how long they lasted. */
@Composable
fun HistoryCard(entries: List<CallEntry>, color: Color, onAll: () -> Unit) {
    if (entries.isEmpty()) return
    val shown = entries.take(4)
    val longest = shown.maxOf { it.durationSec }.coerceAtLeast(1)
    CardSlot {
        Group(stringResource(R.string.last_calls)) {
            shown.forEach { HistoryRow(it, longest, color) }
            if (entries.size > shown.size) {
                Text(
                    androidx.compose.ui.res.pluralStringResource(R.plurals.see_all_calls, entries.size, entries.size), color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.fillMaxWidth().clickableRow(onClick = onAll).padding(horizontal = 18.dp, vertical = 16.dp),
                )
            }
        }
    }
}

@Composable
fun HistoryRow(e: CallEntry, longest: Long, color: Color, showDay: Boolean = true) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val lost = e.kind == CallKind.MISSED || e.kind == CallKind.REJECTED || e.kind == CallKind.BLOCKED
    // Very large letters need the whole width for the date.
    val bars = LocalDensity.current.fontScale < 1.5f
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(kindIcon(e.kind), stringResource(Labels.kind(e.kind)), Modifier.size(20.dp), if (e.kind == CallKind.MISSED) c.error else c.onSurfaceVariant)
        HSpace(14.dp)
        Text(
            if (showDay) Labels.dayAndTime(ctx, e.dateMillis) else Labels.time(ctx, e.dateMillis), style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1.25f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (!bars) HSpace(10.dp) else Box(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            if (e.durationSec > 0) {
                val part = (e.durationSec.toFloat() / longest).coerceIn(0.04f, 1f)
                Box(Modifier.fillMaxWidth(part).height(8.dp).clip(CircleShape).background(color.copy(alpha = 0.8f)))
            }
        }
        Text(
            if (lost || e.durationSec == 0L) stringResource(if (lost) Labels.kind(e.kind) else R.string.no_answer) else Labels.clock(e.durationSec),
            style = MaterialTheme.typography.bodyMedium, color = if (e.kind == CallKind.MISSED) c.error else c.onSurfaceVariant, maxLines = 1,
        )
    }
}

@Composable
fun BottomGap(h: Int = 8) = Spacer(Modifier.height(h.dp))
