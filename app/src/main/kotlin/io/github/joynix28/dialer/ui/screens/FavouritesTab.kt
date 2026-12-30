// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.FavouriteSize
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.data.Contact
import io.github.joynix28.dialer.system.Avatars
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.LocalCaller
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Avatar
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.OnToTop
import io.github.joynix28.dialer.ui.components.TabHeader
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberPhoto
import io.github.joynix28.dialer.ui.components.springy
import io.github.joynix28.dialer.ui.components.tabListPadding
import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.sendMessage
import io.github.joynix28.dialer.ui.theme.rememberTone
import kotlinx.coroutines.launch

private data class Frequent(val contactId: Long, val name: String, val photoUri: String?, val number: String)

/** One tile per favourite, in the person's colour. One tap calls. */
@Composable
fun FavouritesTab(nav: Navigator) {
    val caller = LocalCaller.current
    val all by Graph.contacts.all.collectAsStateWithLifecycle()
    val rows by Graph.recents.rows.collectAsStateWithLifecycle()
    val stars = remember(all) { all.orEmpty().filter { it.starred } }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val away by Graph.settings.oftenHidden.flow.collectAsStateWithLifecycle()
    val shown by Graph.settings.oftenShown.flow.collectAsStateWithLifecycle()
    val wide by Graph.settings.favouriteSize.flow.collectAsStateWithLifecycle()
    val iso = remember { Graph.sims.countryIso }
    val often = remember(rows, stars, away, shown) {
        if (!shown) return@remember emptyList()
        val since = System.currentTimeMillis() - 90L * 24 * 3600 * 1000
        val skip = stars.flatMapTo(HashSet()) { it.ids }
        rows.orEmpty().filter { it.contactId != null && it.contactId !in skip && it.name != null && away.none { n -> PhoneNumbers.same(n, it.entry.number, iso) } && it.entry.dateMillis > since }
            .groupBy { it.contactId }
            .map { (_, l) -> l.sumOf { it.group.count } to l.first() }
            .sortedByDescending { it.first }.take(10)
            .map { (_, r) -> Frequent(r.contactId!!, r.name!!, r.photoUri, r.entry.number) }
    }
    Column(Modifier.fillMaxSize()) {
        TabHeader(stringResource(R.string.tab_favourites)) {
            IconAction(R.drawable.ic_speed_dial, R.string.speed_dial) { nav.open(Dest.SPEED_DIAL) }
            IconAction(R.drawable.ic_add, R.string.add_favourite) { nav.open(Dest.PICK_CONTACT, PICK_STAR) }
            var more by remember { mutableStateOf(false) }
            Box {
                IconAction(R.drawable.ic_more_vert, R.string.more_options) { more = true }
                DropdownMenu(more, { more = false }, Modifier.taps()) {
                    FavouriteSize.entries.forEach { z ->
                        DropdownMenuItem({ Text(stringResource(when (z) { FavouriteSize.SMALL -> R.string.tiles_small; FavouriteSize.NORMAL -> R.string.tiles_normal; FavouriteSize.LARGE -> R.string.tiles_large })) }, { more = false; Graph.settings.favouriteSize.value = z },
                            leadingIcon = { if (z == wide) AppIcon(R.drawable.ic_check) })
                    }
                    DropdownMenuItem({ Text(stringResource(R.string.often_called)) }, { more = false; Graph.settings.oftenShown.value = !shown }, leadingIcon = { if (shown) AppIcon(R.drawable.ic_check) })
                }
            }
        }
        val grid = rememberLazyGridState()
        OnToTop { grid.animateScrollToItem(0) }
        val bottom = tabListPadding().calculateBottomPadding()
        LazyVerticalGrid(
            GridCells.Adaptive(wide.dp.dp), Modifier.fillMaxSize(), grid,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = bottom),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (all != null && stars.isEmpty()) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    R.drawable.ic_star, stringResource(R.string.favourites_empty_title), stringResource(R.string.favourites_empty_text),
                    actionLabel = stringResource(R.string.add_favourite), onAction = { nav.open(Dest.PICK_CONTACT, PICK_STAR) },
                )
            }
            items(stars, key = { it.id }) { c ->
                Tile(c, nav, Modifier.animateItem()) { c.mainNumber?.let { caller.call(it) } ?: nav.show(Dest.CONTACT, c.id) }
            }
            if (often.isNotEmpty()) item(key = "often", span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.often_called), style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f).padding(start = 4.dp),
                        )
                        var more by remember { mutableStateOf(false) }
                        Box {
                            IconAction(R.drawable.ic_more_vert, R.string.more_options) { more = true }
                            DropdownMenu(more, { more = false }, Modifier.taps()) {
                                DropdownMenuItem({ Text(stringResource(R.string.often_hide)) }, {
                                    more = false
                                    Graph.settings.oftenShown.value = false
                                    messages.show(ctx.getString(R.string.often_hidden), ctx.getString(R.string.undo)) { Graph.settings.oftenShown.value = true }
                                }, leadingIcon = { AppIcon(R.drawable.ic_visibility_off) })
                                if (away.isNotEmpty()) DropdownMenuItem({ Text(stringResource(R.string.often_reset)) }, { more = false; Graph.settings.oftenHidden.value = emptyList() }, leadingIcon = { AppIcon(R.drawable.ic_replay) })
                            }
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(often, key = { it.contactId }) { f ->
                            val label = stringResource(R.string.call_someone, f.name)
                            var menu by remember { mutableStateOf(false) }
                            Box(Modifier.animateItem()) {
                            Column(
                                Modifier.width(76.dp).springy().clip(MaterialTheme.shapes.large)
                                    .clickableRow(onClickLabel = label, onLongClick = { menu = true }, onLongClickLabel = stringResource(R.string.more_options)) { caller.call(f.number) }
                                    .padding(vertical = 8.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Avatar(f.name, f.photoUri, 60.dp)
                                Text(
                                    f.name, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                            DropdownMenu(menu, { menu = false }, Modifier.taps()) {
                                @Composable fun entry(icon: Int, label: Int, action: () -> Unit) = DropdownMenuItem({ Text(stringResource(label)) }, { menu = false; action() }, leadingIcon = { AppIcon(icon) })
                                entry(R.drawable.ic_call, R.string.call) { caller.call(f.number) }
                                entry(R.drawable.ic_message, R.string.message) { ctx.sendMessage(f.number) }
                                entry(R.drawable.ic_info, R.string.details) { nav.show(Dest.CONTACT, f.contactId) }
                                entry(R.drawable.ic_star, R.string.add_favourite) { scope.launch { Graph.contacts.star(f.contactId, true) } }
                                entry(R.drawable.ic_visibility_off, R.string.often_remove) {
                                    val before = away
                                    Graph.settings.oftenHidden.value = before + f.number
                                    messages.show(ctx.getString(R.string.often_removed, f.name), ctx.getString(R.string.undo)) { Graph.settings.oftenHidden.value = before }
                                }
                            }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tile(c: Contact, nav: Navigator, modifier: Modifier, onCall: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val tone = rememberTone(c.name)
    val photo = rememberPhoto(c.largePhotoUri ?: c.photoUri, 220.dp)
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        Box(
            Modifier.springy(0.04f).fillMaxWidth().aspectRatio(0.95f).clip(RoundedCornerShape(26.dp)).background(tone.base)
                .clickableRow(
                    onClickLabel = stringResource(R.string.call), onLongClick = { menu = true },
                    onLongClickLabel = stringResource(R.string.more_options), onClick = onCall,
                ),
        ) {
            if (photo != null) {
                Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                // Oversized initials cut by the corner: tells tiles apart before reading the names.
                Text(
                    remember(c.name) { Avatars.initials(c.name) }, color = Color.White.copy(alpha = 0.2f), fontSize = 104.sp, lineHeight = 104.sp,
                    letterSpacing = (-5).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
                    modifier = Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = (-18).dp).clearAndSetSemantics { },
                )
            }
            Text(
                c.name, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(if (photo != null) tone.deep.copy(alpha = 0.86f) else Color.Transparent)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        DropdownMenu(menu, { menu = false }, Modifier.taps()) {
            @Composable fun entry(icon: Int, label: Int, action: () -> Unit) = DropdownMenuItem(
                text = { Text(stringResource(label)) }, leadingIcon = { AppIcon(icon) }, onClick = { menu = false; action() },
            )
            entry(R.drawable.ic_call, R.string.call, onCall)
            c.mainNumber?.let { n -> entry(R.drawable.ic_message, R.string.message) { ctx.sendMessage(n) } }
            entry(R.drawable.ic_info, R.string.details) { nav.show(Dest.CONTACT, c.id) }
            entry(R.drawable.ic_star, R.string.remove_favourite) { scope.launch { Graph.contacts.star(c.id, false) } }
        }
    }
}
