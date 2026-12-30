// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import io.github.joynix28.dialer.core.WidgetLook
import io.github.joynix28.dialer.system.Device
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.Page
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
                Segments(
                    listOf(WidgetLook.AUTO to R.string.theme_system, WidgetLook.LIGHT to R.string.theme_light, WidgetLook.DARK to R.string.theme_dark, WidgetLook.ACCENT to R.string.w_coloured).map { it.first to stringResource(it.second) }, look,
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                ) { s.widgetLook.value = it }
                SliderRow(stringResource(R.string.w_opacity), sliding, 0f..100f, 19, "${sliding.roundToInt()} %", onDone = { s.widgetVeil.value = sliding.roundToInt() }) { sliding = it }
            }
            WidgetKind.entries.forEach { k ->
                Sample(k, "$look/$veil") {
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

@Composable
private fun Sample(k: WidgetKind, look: String, onAdd: () -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val accent = Color(LocalLook.current.accent)
    val views by produceState<RemoteViews?>(null, look, k) { value = withContext(Dispatchers.IO) { runCatching { k.make().draw(ctx, -1, k.w, k.h) }.getOrNull() } }
    Surface(shape = MaterialTheme.shapes.extraLarge, color = c.surfaceContainer) {
        Column(Modifier.fillMaxWidth()) {
            // A home screen has a picture behind it: a see-through widget has to be judged on one.
            Box(
                Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(accent.turned(30f), accent, accent.turned(-50f)))).padding(horizontal = 12.dp, vertical = 20.dp).clearAndSetSemantics { },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.width(k.w.dp).height(k.h.dp).clip(RoundedCornerShape(24.dp))) {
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
