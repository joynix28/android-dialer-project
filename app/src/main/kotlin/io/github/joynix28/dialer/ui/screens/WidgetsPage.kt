// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Corners
import io.github.joynix28.dialer.core.WidgetDisc
import io.github.joynix28.dialer.core.WidgetLook
import io.github.joynix28.dialer.system.Device
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.Plate
import io.github.joynix28.dialer.ui.components.Segments
import io.github.joynix28.dialer.ui.components.SliderRow
import io.github.joynix28.dialer.ui.components.noTouch
import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.open
import io.github.joynix28.dialer.ui.theme.LocalLook
import io.github.joynix28.dialer.ui.theme.turned
import io.github.joynix28.dialer.widget.WidgetKind
import io.github.joynix28.dialer.widget.Widgets
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Every widget as it will look on the home screen, drawn by the same code, with a button to place it. */
@Composable
fun WidgetsPage(nav: Navigator) {
    val ctx = LocalContext.current
    val messages = LocalMessages.current
    val s = Graph.settings
    val look by s.widgetLook.flow.collectAsStateWithLifecycle()
    val veil by s.widgetVeil.flow.collectAsStateWithLifecycle()
    val disc by s.widgetDisc.flow.collectAsStateWithLifecycle()
    val corners by s.widgetCorners.flow.collectAsStateWithLifecycle()
    var sliding by remember(veil) { mutableFloatStateOf(veil.toFloat()) }
    val scope = rememberCoroutineScope()
    val life = LocalLifecycleOwner.current.lifecycle
    var help by remember { mutableStateOf(false) }
    if (help) AlertDialog(
        modifier = Modifier.taps(), onDismissRequest = { help = false }, title = { Text(stringResource(R.string.w_help)) },
        text = { Steps(listOf(stringResource(R.string.w_help_1), stringResource(R.string.w_help_2), stringResource(if (Device.isXiaomi) R.string.w_help_3_xiaomi else R.string.w_help_3))) },
        confirmButton = { TextButton({ help = false }) { Text(stringResource(R.string.understood)) } },
        dismissButton = if (Device.isXiaomi) ({ TextButton({ help = false; ctx.open(Device.xiaomiPermissions(ctx)) }) { Text(stringResource(R.string.w_help_allow)) } }) else null,
    )
    Page(stringResource(R.string.widgets), onBack = nav::back, actions = { IconAction(R.drawable.ic_info, R.string.w_help) { help = true } }) { p ->
        GroupColumn(p) {
            Group(stringResource(R.string.w_style)) {
                Pictures(
                    listOf(WidgetLook.AUTO to R.string.theme_system, WidgetLook.LIGHT to R.string.theme_light, WidgetLook.DARK to R.string.theme_dark, WidgetLook.BLACK to R.string.w_black, WidgetLook.ACCENT to R.string.w_coloured, WidgetLook.SUNSET to R.string.ps_sunset, WidgetLook.CLEAR to R.string.w_clear),
                    look, { s.widgetLook.value = it }, 62.dp,
                ) { k -> LookSketch(k) }
                // The clear one has its own veil, always the same.
                if (look != WidgetLook.CLEAR)                 SliderRow(stringResource(R.string.w_opacity), sliding, 0f..100f, 19, "${sliding.roundToInt()} %", onDone = { s.widgetVeil.value = sliding.roundToInt() }) { sliding = it }
            }
            Group(stringResource(R.string.w_disc)) {
                Segments(listOf(WidgetDisc.ROUND to R.string.shape_circle, WidgetDisc.SOFT to R.string.shape_squircle, WidgetDisc.FLOWER to R.string.shape_flower, WidgetDisc.NONE to R.string.shape_none).map { it.first to stringResource(it.second) }, disc, Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) { s.widgetDisc.value = it }
            }
            Group(stringResource(R.string.st_corners)) {
                Segments(listOf(Corners.SHARP to R.string.st_sharp, Corners.SOFT to R.string.st_soft, Corners.ROUND to R.string.st_round).map { it.first to stringResource(it.second) }, corners, Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) { s.widgetCorners.value = it }
            }
            WidgetKind.entries.forEach { k ->
                WidgetSample(k, "$look/$veil/$disc/$corners") {
                    val before = Widgets.count(ctx, k)
                    val asked = Widgets.place(ctx, k)
                    scope.launch {
                        // Some home screens, Xiaomi's among them, refuse without a word: ask how it went, not whether it was asked.
                        if (asked) { delay(1_200); snapshotFlow { life.currentState }.first { it.isAtLeast(Lifecycle.State.RESUMED) }; delay(900) }
                        if (Widgets.count(ctx, k) > before) messages.show(ctx.getString(R.string.w_done)) else help = true
                    }
                }
            }
        }
    }
}

/** The card, its icon and two lines, in the colours of that choice. */
@Composable
private fun LookSketch(k: WidgetLook) {
    val c = MaterialTheme.colorScheme
    val accent = Color(LocalLook.current.accent)
    val night = Color(0xFF1B1E24)
    val card: Brush = when (k) {
        WidgetLook.AUTO -> Brush.linearGradient(0.5f to Color.White, 0.5f to night)
        WidgetLook.LIGHT -> SolidColor(Color.White)
        WidgetLook.DARK -> SolidColor(night)
        WidgetLook.BLACK -> SolidColor(Color.Black)
        WidgetLook.ACCENT -> SolidColor(c.primary)
        WidgetLook.SUNSET -> Brush.linearGradient(listOf(Color(0xFFD1451B), Color(0xFFB02A6B), Color(0xFF5B2BA8)))
        WidgetLook.CLEAR -> SolidColor(Color.Black.copy(alpha = 0.3f))
    }
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(accent.turned(30f), accent, accent.turned(-50f)))).padding(10.dp)) {
        Row(Modifier.fillMaxSize().clip(RoundedCornerShape(11.dp)).background(card).padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            val plain = k == WidgetLook.AUTO || k == WidgetLook.LIGHT || k == WidgetLook.DARK || k == WidgetLook.BLACK
            Box(Modifier.size(18.dp).clip(CircleShape).background(if (plain) accent else Color.White.copy(alpha = 0.85f)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val ink = if (k == WidgetLook.LIGHT) night else if (k == WidgetLook.AUTO) Color(0xFF8A8F99) else Color.White
                Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(ink))
                Box(Modifier.fillMaxWidth(0.6f).height(3.dp).clip(CircleShape).background(ink.copy(alpha = 0.6f)))
            }
        }
    }
}

@Composable
private fun WidgetSample(k: WidgetKind, look: String, onAdd: () -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val accent = Color(LocalLook.current.accent)
    val views by produceState<RemoteViews?>(null, look, k) { value = withContext(Dispatchers.IO) { runCatching { k.make().draw(ctx, -1, k.w, k.h) }.getOrNull() } }
    Plate(shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.fillMaxWidth()) {
            // A home screen has a picture behind it: a see-through widget has to be judged on one.
            Box(
                Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(accent.turned(30f), accent, accent.turned(-50f)))).padding(horizontal = 12.dp, vertical = 20.dp).clearAndSetSemantics { },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.widthIn(max = k.w.dp).fillMaxWidth().height(k.h.dp)) {
                    views?.let { v ->
                        AndroidView(
                            { FrameLayout(it) }, Modifier.matchParentSize(),
                            update = { box -> box.removeAllViews(); runCatching { v.apply(ctx.applicationContext, box) }.onSuccess { box.addView(it) } },
                        )
                        // A picture, not a widget: nothing under the finger does anything here.
                        Box(Modifier.matchParentSize().clearAndSetSemantics { }.then(Modifier.noTouch()))
                    }
                }
            }
            Row(Modifier.padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(k.title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(k.text), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                }
                HSpace(8.dp)
                FilledTonalButton(onClick = onAdd) { Text(stringResource(R.string.add)) }
            }
        }
    }
}
