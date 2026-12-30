// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.system.Witness
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.copy
import io.github.joynix28.dialer.ui.open
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the user may want to see alone. Empty: everything. */
private enum class Sort(val title: Int, val of: Set<String>) {
    ALL(R.string.log_all, emptySet()),
    BAD(R.string.log_bad, emptySet()),
    CALLS(R.string.log_calls, setOf("call", "spam", "recording", "ring")),
    SOUND(R.string.log_sound, setOf("sound", "louder")),
    TALK(R.string.log_talk, setOf("text", "assistant", "voice", "ai", "http", "summary")),
    TOUCH(R.string.log_touch, setOf("touch", "screen", "setting", "widget", "app")),
    SHIZUKU(R.string.shizuku, setOf("shizuku", "rights")),
}

/** The phone and its settings, every line kept, then what Android itself wrote about the app. */
private suspend fun everything(ctx: Context): String = withContext(Dispatchers.IO) {
    report(ctx) + "\n\n=== ${ctx.getString(R.string.log_title)} ===\n" + Logbook.whole() + "\n=== Android ===\n" + Witness.android()
}

/** Everything the app does, while it does it. */
@Composable
fun LogPage(nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    var sort by rememberSaveable { mutableStateOf(Sort.ALL) }
    var follow by rememberSaveable { mutableStateOf(true) }
    var clear by remember { mutableStateOf(false) }
    val lines by produceState(emptyList<String>(), sort) {
        // A few times a second is live enough, and leaves the phone to its work.
        Logbook.count.collect {
            value = withContext(Dispatchers.Default) { Logbook.all().let { l -> when (sort) { Sort.ALL -> l; Sort.BAD -> l.filter(Logbook::wrong); else -> l.filter { x -> Logbook.subject(x) in sort.of } } } }
            delay(200)
        }
    }
    val list = rememberLazyListState()
    LaunchedEffect(lines, follow) { if (follow && lines.isNotEmpty()) list.scrollToItem(lines.lastIndex) }
    // Somebody who scrolls up wants to read: the lines stop running away. Back at the end, they go on.
    LaunchedEffect(list) { list.interactionSource.interactions.collect { if (it is DragInteraction.Start) follow = false } }
    LaunchedEffect(list) { snapshotFlow { !list.isScrollInProgress && !list.canScrollForward }.collect { if (it) follow = true } }
    Page(stringResource(R.string.log_title), onBack = nav::back, large = false, actions = { IconAction(R.drawable.ic_delete, R.string.log_clear) { clear = true } }) { p ->
        Column(Modifier.fillMaxSize().padding(p).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.log_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Sort.entries.forEach { s -> Chip(stringResource(s.title), s == sort) { sort = s; follow = true } }
            }
            Box(Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.large).background(Color(0xFF10151C))) {
                if (lines.isEmpty()) Text(stringResource(R.string.log_empty), color = Color(0xFFA9B4C2), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.align(Alignment.Center).padding(24.dp))
                LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    items(lines) { l -> Text(l.drop(6), color = ink(l), fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp) }
                }
                if (!follow) Button(onClick = { follow = true }, modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)) { Text(stringResource(R.string.log_live)) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // The clipboard has little room: the end is what matters. The file holds everything.
                FilledTonalButton(onClick = { scope.launch { ctx.copy(everything(ctx).takeLast(150_000)); messages.show(ctx.getString(R.string.con_copied)) } }, modifier = Modifier.weight(1f).heightIn(min = 50.dp)) { Text(stringResource(R.string.con_copy)) }
                Button(onClick = {
                    scope.launch {
                        val u = withContext(Dispatchers.IO) {
                            val f = File(ctx.cacheDir, "share").apply { mkdirs() }.resolve("telephone-logs-${LocalDate.now()}.txt")
                            f.writeText(everything(ctx))
                            FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                        }
                        ctx.open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
                    }
                }, modifier = Modifier.weight(1f).heightIn(min = 50.dp)) { Text(stringResource(R.string.share)) }
            }
        }
    }
    if (clear) ConfirmDialog(stringResource(R.string.log_clear), stringResource(R.string.log_clear_text), stringResource(R.string.delete), danger = true, onDismiss = { clear = false }) { clear = false; Logbook.clear() }
}

/** Trouble in red; each subject keeps its own colour, so that a call can be followed at a glance. */
private fun ink(l: String): Color = if (Logbook.wrong(l)) Color(0xFFFF8A80) else when (Logbook.subject(l)) {
    "call", "spam", "ring" -> Color(0xFF7EE0A1)
    "sound", "louder" -> Color(0xFF7FD3F7)
    "text", "assistant", "voice" -> Color(0xFFFFD479)
    "ai", "http", "summary" -> Color(0xFFC9B2FF)
    "touch", "setting" -> Color.White
    else -> Color(0xFFB9C4D2)
}
