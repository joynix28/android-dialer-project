// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.AvatarShape
import io.github.joynix28.dialer.system.IconDesign
import io.github.joynix28.dialer.system.IconIdeas
import io.github.joynix28.dialer.system.OwnIcon
import io.github.joynix28.dialer.system.RootIcon
import io.github.joynix28.dialer.system.Symbols
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.PhotoSheet
import io.github.joynix28.dialer.ui.components.SearchField
import io.github.joynix28.dialer.ui.components.SliderRow
import io.github.joynix28.dialer.ui.theme.PersonShape
import io.github.joynix28.dialer.ui.theme.graphicsScale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Bench(val title: Int) { IDEAS(R.string.icon_ideas), SYMBOLS(R.string.icon_symbols), EMOJI(R.string.icon_emoji), COLOURS(R.string.colours), PICTURE(R.string.scene_picture) }

private val groups = listOf(
    "" to R.string.sym_all, "NATURE" to R.string.sym_nature, "PEOPLE" to R.string.sym_people, "GAMES" to R.string.sym_games, "THINGS" to R.string.sym_things, "TALK" to R.string.sym_talk, "MEDIA" to R.string.sym_media,
    "TRAVEL" to R.string.sym_travel, "HEALTH" to R.string.sym_health, "WORK" to R.string.sym_work, "SAFE" to R.string.sym_safe, "SHAPES" to R.string.sym_shapes, "ARROWS" to R.string.sym_arrows,
)

/** An icon of one's own: a symbol, an emoji or a picture, on the colours one wants. What it looks like stays on top. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IconStudio(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val c = MaterialTheme.colorScheme
    val version by s.iconPicture.flow.collectAsStateWithLifecycle()
    var d by remember { mutableStateOf(IconDesign.read(s.iconDesign.value)) }
    var bench by rememberSaveable { mutableStateOf(Bench.IDEAS) }
    var name by remember { mutableStateOf(s.iconName.value) }
    var asking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val symbols by produceState(emptyList<Symbols.Symbol>()) { value = withContext(Dispatchers.IO) { Symbols.all(ctx) } }
    LaunchedEffect(d) { delay(400); s.iconDesign.value = d.write() }

    fun add() = scope.launch {
        s.iconName.value = name.trim(); s.iconDesign.value = d.write()
        val done = withContext(Dispatchers.IO) { OwnIcon.place(ctx, d, name.trim()) }
        messages.show(ctx.getString(when (done) { OwnIcon.Done.ASKED -> R.string.icon_own_asked; OwnIcon.Done.CHANGED -> R.string.icon_own_changed; OwnIcon.Done.IMPOSSIBLE -> R.string.icon_own_no }))
    }

    Page(stringResource(R.string.icon_studio), onBack = nav::back, large = false, actions = { IconAction(R.drawable.ic_dice, R.string.icon_random) { if (symbols.isNotEmpty()) d = IconDesign.random(symbols) } }) { p ->
        Column(Modifier.fillMaxSize().padding(top = p.calculateTopPadding()).imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Art(d, version, Modifier.size(92.dp))
                Button({ add() }, Modifier.weight(1f).heightIn(min = 52.dp)) { Text(stringResource(R.string.icon_own_add), textAlign = TextAlign.Center) }
            }
            Pills(Bench.entries.map { it to stringResource(it.title) }, bench) { bench = it }
            val below = PaddingValues(top = 4.dp, bottom = p.calculateBottomPadding() + 12.dp)
            when (bench) {
                Bench.IDEAS -> LazyVerticalGrid(
                    GridCells.Adaptive(76.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = p.calculateBottomPadding() + 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
                ) { items(IconIdeas.all, key = { it.symbol }) { i -> Art(i, 0, Modifier.fillMaxWidth().aspectRatio(1f).clip(PersonShape(AvatarShape.SQUIRCLE)).selectable(i == d, role = Role.RadioButton) { d = i }.semantics { contentDescription = i.symbol }, 192) } }

                Bench.SYMBOLS -> SymbolGrid(symbols, d.symbol.takeIf { d.kind == IconDesign.Kind.SYMBOL }, below) { d = d.copy(kind = IconDesign.Kind.SYMBOL, symbol = it) }

                Bench.EMOJI -> Column(Modifier.fillMaxSize()) {
                    OutlinedTextField(
                        if (d.kind == IconDesign.Kind.EMOJI) d.emoji else "", { t -> d = d.copy(kind = IconDesign.Kind.EMOJI, emoji = t.take(24)) }, Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                        singleLine = true, label = { Text(stringResource(R.string.icon_emoji_hint)) },
                    )
                    LazyVerticalGrid(GridCells.Adaptive(54.dp), Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = p.calculateBottomPadding() + 16.dp)) {
                        items(IconIdeas.emoji) { e ->
                            val on = d.kind == IconDesign.Kind.EMOJI && d.emoji == e
                            Box(
                                Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(if (on) c.primaryContainer else Color.Transparent).selectable(on, role = Role.RadioButton) { d = d.copy(kind = IconDesign.Kind.EMOJI, emoji = e) },
                                contentAlignment = Alignment.Center,
                            ) { Text(e, fontSize = 29.sp) }
                        }
                    }
                }

                Bench.PICTURE -> GroupColumn(below) {
                    Group {
                        val has = remember(version) { OwnIcon.hasPicture(ctx) }
                        if (has && d.kind != IconDesign.Kind.PICTURE) NavRow(stringResource(R.string.scene_picture), null, R.drawable.ic_picture, chevron = false) { d = d.copy(kind = IconDesign.Kind.PICTURE, size = 1f) }
                        NavRow(stringResource(if (has) R.string.icon_picture_change else R.string.icon_picture_choose), null, R.drawable.ic_image, chevron = false) { asking = true }
                        if (d.kind == IconDesign.Kind.PICTURE) SizeRow(d) { d = d.copy(size = it) }
                    }
                }

                Bench.COLOURS -> GroupColumn(below) {
                    Group(stringResource(R.string.icon_palettes)) {
                        FlowRow(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            IconIdeas.palettes.forEach { x ->
                                val on = d.back == x[0] && d.back2 == x[1] && d.ink == x[2]
                                Box(
                                    Modifier.size(48.dp).clip(CircleShape).selectable(on, role = Role.RadioButton) { d = d.copy(back = x[0], back2 = x[1], ink = x[2]) }
                                        .border(if (on) 3.dp else 1.dp, if (on) c.primary else c.outlineVariant, CircleShape).padding(if (on) 6.dp else 0.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(x[0]), Color(x[1])))),
                                    contentAlignment = Alignment.Center,
                                ) { Box(Modifier.size(15.dp).background(Color(x[2]), CircleShape)) }
                            }
                        }
                    }
                    Group(stringResource(R.string.icon_colour)) {
                        ColourRow(R.string.icon_top, d.back) { d = d.copy(back = it) }
                        ColourRow(R.string.icon_bottom, d.back2) { d = d.copy(back2 = it) }
                        if (d.back != d.back2) NavRow(stringResource(R.string.icon_plain), null, R.drawable.ic_palette, chevron = false) { d = d.copy(back2 = d.back) }
                        if (d.kind != IconDesign.Kind.PICTURE) ColourRow(R.string.icon_ink, d.ink) { d = d.copy(ink = it) }
                    }
                    Group(stringResource(R.string.icon_motif)) {
                        Pictures(
                            listOf(IconDesign.Motif.NONE to R.string.motif_none, IconDesign.Motif.RINGS to R.string.motif_rings, IconDesign.Motif.STRIPES to R.string.motif_stripes, IconDesign.Motif.DOTS to R.string.motif_dots, IconDesign.Motif.RAYS to R.string.motif_rays, IconDesign.Motif.WAVES to R.string.logo_waves),
                            d.motif, { d = d.copy(motif = it) }, 84.dp,
                        ) { m -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Art(d.copy(motif = m), version, Modifier.size(66.dp), 192) } }
                    }
                    Group { SizeRow(d) { d = d.copy(size = it) } }
                    Group(stringResource(R.string.icon_own_name)) {
                        OutlinedTextField(name, { name = it.take(24) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), singleLine = true, placeholder = { Text(stringResource(R.string.app_name)) })
                        Text(stringResource(R.string.icon_own_text), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp))
                    }
                    Group {
                        NavRow(stringResource(R.string.icon_real), stringResource(R.string.icon_real_text), R.drawable.ic_key, chevron = false, enabled = RootIcon.possible && !busy) {
                            busy = true
                            scope.launch {
                                val done = withContext(Dispatchers.IO) { RootIcon.place(ctx, d) }
                                busy = false; messages.show(ctx.getString(if (done) R.string.icon_real_done else R.string.icon_real_no))
                            }
                        }
                    }
                }
            }
        }
    }
    if (asking) PhotoSheet(false, { asking = false }, clear = true) { png ->
        if (png != null) scope.launch { if (withContext(Dispatchers.IO) { OwnIcon.save(ctx, png) }) d = d.copy(kind = IconDesign.Kind.PICTURE, size = 1f) else messages.show(ctx.getString(R.string.save_failed)) }
    }
}

/** As the home screen will show it: the middle two thirds, in a rounded square. */
@Composable
private fun Art(d: IconDesign, version: Int, modifier: Modifier, px: Int = OwnIcon.PX) {
    val ctx = LocalContext.current
    val image by produceState<ImageBitmap?>(null, d, version) { value = withContext(Dispatchers.Default) { runCatching { OwnIcon.draw(ctx, d, px).asImageBitmap() }.getOrNull() } }
    Box(modifier.clip(PersonShape(AvatarShape.SQUIRCLE)).background(Color(d.back))) { image?.let { Image(it, null, Modifier.fillMaxSize().graphicsScale(1.5f)) } }
}

@Composable
private fun <T> Pills(options: List<Pair<T, String>>, value: T, onPick: (T) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, label) ->
            val on = v == value
            Box(Modifier.clip(CircleShape).background(if (on) c.primary else c.surfaceContainerHigh).selectable(on, role = Role.Tab) { onPick(v) }.heightIn(min = 42.dp).padding(horizontal = 17.dp), contentAlignment = Alignment.Center) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) c.onPrimary else c.onSurface, maxLines = 1)
            }
        }
    }
}

@Composable
private fun SymbolGrid(all: List<Symbols.Symbol>, chosen: String?, padding: PaddingValues, onPick: (String) -> Unit) {
    val c = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf("") }
    val shown by produceState(all, all, query, group) { value = withContext(Dispatchers.Default) { Symbols.find(if (group.isEmpty()) all else all.filter { it.group == group }, query) } }
    // The grid follows the drawing it was on: another search starts from the top.
    val grid = rememberLazyGridState()
    LaunchedEffect(shown) { grid.scrollToItem(0) }
    Column(Modifier.fillMaxSize()) {
        SearchField(query, { query = it; group = "" }, stringResource(R.string.icon_search), Modifier.padding(horizontal = 16.dp))
        Pills(groups.map { it.first to stringResource(it.second) }, group) { group = it }
        if (all.isNotEmpty() && shown.isEmpty()) Text(stringResource(R.string.icon_none_found), style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(32.dp))
        LazyVerticalGrid(GridCells.Adaptive(58.dp), Modifier.weight(1f).fillMaxWidth(), grid, contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = padding.calculateBottomPadding())) {
            items(shown, key = { it.name }) { s ->
                val on = s.name == chosen
                val ink = if (on) c.onPrimaryContainer else c.onSurface
                Box(
                    Modifier.aspectRatio(1f).padding(3.dp).clip(RoundedCornerShape(16.dp)).background(if (on) c.primaryContainer else Color.Transparent).selectable(on, role = Role.RadioButton) { onPick(s.name) }
                        .semantics { contentDescription = s.name.replace('-', ' ') }.padding(11.dp)
                        .drawBehind { val k = size.minDimension / 256; translate((size.width - 256 * k) / 2, (size.height - 256 * k) / 2) { scale(k, k, Offset.Zero) { drawPath(s.path, ink) } } },
                )
            }
        }
    }
}

@Composable
private fun SizeRow(d: IconDesign, onSize: (Float) -> Unit) = SliderRow(stringResource(R.string.icon_size), d.size, 0.5f..1.5f, 19, "${(d.size * 100).roundToInt()} %") { onSize(it) }

@Composable
private fun ColourRow(title: Int, argb: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().selectable(open, role = Role.Button) { open = true }.heightIn(min = 60.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(Color(argb)).border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape))
        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text("#%06X".format(java.util.Locale.ROOT, argb and 0xFFFFFF), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) ColourDialog(argb, { open = false }, darkest = 0f, onPick = onPick)
}
