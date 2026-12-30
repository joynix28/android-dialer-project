// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.FilterStyle
import io.github.joynix28.dialer.data.CallEntry
import io.github.joynix28.dialer.data.CallGroup
import io.github.joynix28.dialer.data.CallKind
import io.github.joynix28.dialer.data.CallRow
import io.github.joynix28.dialer.ui.BarSample
import io.github.joynix28.dialer.ui.call.CallSample
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.KeypadGrid
import io.github.joynix28.dialer.ui.components.Plate
import io.github.joynix28.dialer.ui.components.TabHeader
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.noTouch
import io.github.joynix28.dialer.ui.theme.glass
import io.github.joynix28.dialer.ui.theme.glassSource
import io.github.joynix28.dialer.ui.theme.homeBackdrop
import io.github.joynix28.dialer.ui.theme.rememberGlassState

/** The screens of the app, themselves and not drawings of them, with people invented. */
enum class Sample { CALLS, KEYPAD, RINGING, TALKING }

private val WIDE = 384.dp
private const val SHAPE = 384f / 812f

/** Two phones side by side, measured smaller and otherwise like the real one. A touch shows them in full. */
@Composable
fun Samples(first: Sample, second: Sample, modifier: Modifier = Modifier) {
    var full by remember { mutableStateOf<Sample?>(null) }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
        listOf(first, second).forEach { s -> MiniPhone(s) { full = s } }
    }
    full?.let { s -> FullSample(s, { full = if (s == first) second else first }) { full = null } }
}

@Composable
private fun MiniPhone(sample: Sample, onOpen: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val label = stringResource(R.string.see_full)
    val shape = RoundedCornerShape(20.dp)
    BoxWithConstraints(
        Modifier.fillMaxHeight().aspectRatio(SHAPE, matchHeightConstraintsFirst = true).clip(shape).background(Color.Black).border(3.dp, Color(0xFF14161B), shape).border(1.dp, c.outline.copy(alpha = 0.5f), shape)
            .clickableRow(onClick = onOpen).clearAndSetSemantics { contentDescription = label; role = Role.Button; onClick { onOpen(); true } },
    ) {
        val real = LocalDensity.current
        // Every size of the screen follows: the text, the glass, the space between things.
        CompositionLocalProvider(LocalDensity provides Density(real.density * (maxWidth / WIDE), real.fontScale.coerceAtMost(1.15f))) {
            Box(Modifier.fillMaxSize().consumeWindowInsets(WindowInsets.safeDrawing)) { Screen(sample, moves = false, top = 26) }
        }
        Box(Modifier.matchParentSize().clickableRow(onClick = onOpen))
    }
}

@Composable
private fun FullSample(sample: Sample, onOther: () -> Unit, onClose: () -> Unit) = Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Screen(sample, moves = true, top = 0)
        // A picture: nothing on it answers, hangs up or records.
        Box(Modifier.matchParentSize().noTouch().clearAndSetSemantics { })
        Column(Modifier.align(Alignment.CenterEnd).padding(end = 10.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.62f)).padding(4.dp)) {
            IconAction(R.drawable.ic_swap_calls, R.string.see_other, tint = Color.White, onClick = onOther)
            IconAction(R.drawable.ic_close, R.string.close, tint = Color.White, onClick = onClose)
        }
    }
}

@Composable
private fun Screen(sample: Sample, moves: Boolean, top: Int) = when (sample) {
    Sample.CALLS -> Home(false, top)
    Sample.KEYPAD -> Home(true, top)
    Sample.RINGING -> CallSample(true, moves)
    Sample.TALKING -> CallSample(false, moves)
}

private val people = listOf(
    Triple("Léa Martin", CallKind.INCOMING, 32), Triple("Hugo Bernard", CallKind.MISSED, 95), Triple("Inès Petit", CallKind.OUTGOING, 141),
    Triple(null, CallKind.INCOMING, 1290), Triple("Papa", CallKind.OUTGOING, 1440), Triple("Camille Roux", CallKind.INCOMING, 1615),
)

@Composable
private fun rows(): List<CallRow> = remember {
    val now = System.currentTimeMillis()
    people.mapIndexed { i, (n, k, m) -> CallRow(CallGroup(listOf(CallEntry(i.toLong(), if (n == null) "0148217603" else "061234567$i", false, k, now - m * 60_000L, 60))), null, n, null, if (n == null) "" else "Mobile", null) }
}

@Composable
private fun Home(keypad: Boolean, top: Int) {
    val c = MaterialTheme.colorScheme
    val s = Graph.settings
    val level by s.glass.flow.collectAsStateWithLifecycle()
    val filters by s.filterStyle.flow.collectAsStateWithLifecycle()
    val size by s.keypadSize.flow.collectAsStateWithLifecycle()
    val script by s.keypadScript.flow.collectAsStateWithLifecycle()
    val bar by s.barSize.flow.collectAsStateWithLifecycle()
    val glass = rememberGlassState(level)
    val all = rows()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().glassSource(glass).homeBackdrop().padding(top = top.dp)) {
            TabHeader(stringResource(R.string.tab_calls)) {
                if (filters == FilterStyle.BUTTON) IconAction(R.drawable.ic_tune, R.string.filter_calls) {}
                IconAction(R.drawable.ic_search, R.string.search) {}
                IconAction(R.drawable.ic_more_vert, R.string.more_options) {}
            }
            if (filters == FilterStyle.WORDS) Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(R.string.filter_all, R.string.filter_missed, R.string.filter_incoming).forEachIndexed { i, t -> Chip(stringResource(t), i == 0) {} }
            }
            listOf(R.string.today to all.take(3), R.string.yesterday to all.drop(3)).forEach { (day, l) ->
                DayTitle(stringResource(day))
                Plate(Modifier.padding(horizontal = 12.dp).fillMaxWidth()) { Column { l.forEach { CallItem(it, false, false, emptyMap(), {}, {}, {}) } } }
            }
        }
        if (keypad) Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().glass(glass, 30.dp, c.surfaceContainer, c.outlineVariant, veil = (level.veil + 0.26f).coerceAtMost(0.94f), blur = 20.dp).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("06 12 34", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 26.dp, bottom = 12.dp))
            KeypadGrid(56.dp * size.scale, script, Modifier.widthIn(max = 420.dp), keyColor = c.surfaceContainerHigh.copy(alpha = 0.55f), onKey = {}, onLong = { false })
            Spacer(Modifier.height(bar.height.dp + 22.dp).navigationBarsPadding())
        }
        BarSample(keypad, glass, Modifier.align(Alignment.BottomCenter))
    }
}
