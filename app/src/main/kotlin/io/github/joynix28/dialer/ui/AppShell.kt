// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.StartTab
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.KeypadState
import io.github.joynix28.dialer.ui.components.LocalBarHeight
import io.github.joynix28.dialer.ui.components.LocalInPane
import io.github.joynix28.dialer.ui.components.LocalShell
import io.github.joynix28.dialer.ui.components.ShellLayout
import io.github.joynix28.dialer.ui.components.rememberKeypadState
import io.github.joynix28.dialer.ui.screens.CallsTab
import io.github.joynix28.dialer.ui.screens.ContactsTab
import io.github.joynix28.dialer.ui.screens.FavouritesTab
import io.github.joynix28.dialer.ui.screens.MoreTab
import io.github.joynix28.dialer.ui.theme.CallColors
import io.github.joynix28.dialer.ui.theme.GlassState
import io.github.joynix28.dialer.ui.theme.glass
import io.github.joynix28.dialer.ui.theme.glassSource
import io.github.joynix28.dialer.ui.theme.rememberGlassState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** What an intent from outside asks the shell to show. */
sealed interface ShellRequest {
    data class Dial(val number: String) : ShellRequest
    data class Open(val tab: Tab?, val dest: Dest? = null, val arg: String = "", val keypad: Boolean? = null, val missed: Boolean = false) : ShellRequest
}

private data class TabItem(val tab: Tab, @StringRes val label: Int, @DrawableRes val icon: Int)

private val tabs = listOf(
    TabItem(Tab.PHONE, R.string.tab_calls, R.drawable.ic_history),
    TabItem(Tab.CONTACTS, R.string.tab_contacts, R.drawable.ic_contacts),
    TabItem(Tab.FAVOURITES, R.string.tab_favourites, R.drawable.ic_star),
    TabItem(Tab.MORE, R.string.tab_more, R.drawable.ic_grid_view),
)

@Composable
fun AppShell(request: ShellRequest?, onHandled: () -> Unit) {
    var tab by rememberSaveable {
        mutableStateOf(
            when (Graph.settings.startTab.value) {
                StartTab.PHONE -> Tab.PHONE
                StartTab.CONTACTS -> Tab.CONTACTS
                StartTab.FAVOURITES -> Tab.FAVOURITES
            },
        )
    }
    val nav = rememberNavigator()
    val keypad = rememberKeypadState(Graph.settings.keypadOpen.value)
    val caller = LocalCaller.current
    val scope = rememberCoroutineScope()
    var missedOnly by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(request) {
        when (request) {
            null -> return@LaunchedEffect
            is ShellRequest.Dial -> {
                nav.home(); tab = Tab.PHONE
                keypad.set(request.number); keypad.open = true
            }
            is ShellRequest.Open -> {
                nav.home()
                request.tab?.let { tab = it }
                request.keypad?.let { keypad.open = it }
                missedOnly = request.missed
                request.dest?.let { nav.open(it, request.arg) }
            }
        }
        onHandled()
    }

    val dialling = tab == Tab.PHONE && keypad.open
    fun main() {
        when {
            !dialling -> { tab = Tab.PHONE; keypad.open = true }
            // Empty keypad: bring back the last number, a second tap calls it.
            keypad.empty -> scope.launch { Graph.callLogs.lastDialled()?.let { keypad.set(it) } }
            else -> caller.call(keypad.text, keypad.line)
        }
    }
    fun pick(t: Tab) {
        if (t == tab && t == Tab.PHONE) keypad.open = !keypad.open
        tab = t
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val layout = ShellLayout(rail = maxWidth >= 600.dp, panes = maxWidth >= 840.dp && maxHeight >= 500.dp, short = maxHeight < 500.dp)
        CompositionLocalProvider(LocalShell provides layout) {
            val home: @Composable () -> Unit = {
                Home(tab, dialling, keypad, nav, layout, missedOnly, { missedOnly = it }, ::pick, ::main)
            }
            if (layout.panes) {
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(500.dp).fillMaxHeight()) { home() }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    CompositionLocalProvider(LocalInPane provides (nav.depth <= 1)) {
                        PageHost(nav, Modifier.weight(1f)) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                EmptyState(R.drawable.ic_call, stringResource(R.string.pane_title), stringResource(R.string.pane_text))
                            }
                        }
                    }
                }
            } else {
                PageHost(nav, Modifier.fillMaxSize(), home)
            }
        }
    }
}

// --- Tabs

@Composable
private fun Home(
    tab: Tab, dialling: Boolean, keypad: KeypadState, nav: Navigator, layout: ShellLayout,
    missedOnly: Boolean, onMissedOnly: (Boolean) -> Unit, onTab: (Tab) -> Unit, onMain: () -> Unit,
) {
    val glassOn by Graph.settings.glass.flow.collectAsStateWithLifecycle()
    val glass = rememberGlassState(glassOn && !layout.rail)
    val holder = rememberSaveableStateHolder()
    Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        if (layout.rail) Rail(tab, layout.short, onTab, onMain)
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Box(Modifier.fillMaxSize().glassSource(glass).background(MaterialTheme.colorScheme.background)) {
                CompositionLocalProvider(LocalBarHeight provides if (layout.rail) 0.dp else BAR_ROOM) {
                    AnimatedContent(tab, label = "tab", transitionSpec = { fadeIn(tween(180, 60)) togetherWith fadeOut(tween(90)) }) { t ->
                        holder.SaveableStateProvider(t.name) {
                            when (t) {
                                Tab.PHONE -> CallsTab(nav, keypad, missedOnly, onMissedOnly, onMain)
                                Tab.CONTACTS -> ContactsTab(nav)
                                Tab.FAVOURITES -> FavouritesTab(nav)
                                Tab.MORE -> MoreTab(nav)
                            }
                        }
                    }
                }
            }
            if (!layout.rail) {
                BottomBar(tab, dialling, keypad.lineBadge, glass, onTab, onMain, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

private val BAR_ROOM = 84.dp

/** Floating bar. Its centre opens the keypad, then turns into the call button. */
@Composable
private fun BottomBar(
    tab: Tab, dialling: Boolean, badge: String?, glass: GlassState, onTab: (Tab) -> Unit, onMain: () -> Unit, modifier: Modifier,
) {
    val c = MaterialTheme.colorScheme
    val density = LocalDensity.current
    // Same bound as Android's own navigation bars: labels must stay on one line.
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.25f))) {
        Row(
            modifier
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .glass(glass, RoundedCornerShape(34.dp), c.surfaceContainer, c.outlineVariant)
                .height(68.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.take(2).forEach { BarItem(it, tab == it.tab, onTab) }
            MainButton(dialling, badge, onMain)
            tabs.drop(2).forEach { BarItem(it, tab == it.tab, onTab) }
        }
    }
}

@Composable
private fun RowScope.BarItem(item: TabItem, selected: Boolean, onTab: (Tab) -> Unit) {
    val c = MaterialTheme.colorScheme
    val pill by animateColorAsState(if (selected) c.primaryContainer else c.primaryContainer.copy(alpha = 0f), label = "pill")
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(selected, role = Role.Tab, onClick = { onTab(item.tab) }),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(width = 52.dp, height = 30.dp).clip(CircleShape).background(pill), contentAlignment = Alignment.Center) {
            AppIcon(
                if (selected && item.tab == Tab.FAVOURITES) R.drawable.ic_star_fill else item.icon,
                tint = if (selected) c.onPrimaryContainer else c.onSurfaceVariant,
            )
        }
        Text(
            stringResource(item.label), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (selected) c.onSurface else c.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
fun MainButton(dialling: Boolean, badge: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (dialling) CallColors.answer else c.primary, tween(220), label = "main")
    val ink by animateColorAsState(if (dialling) CallColors.onCall else c.onPrimary, tween(220), label = "ink")
    Surface(onClick = onClick, shape = CircleShape, color = fill, contentColor = ink, modifier = modifier.size(60.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Crossfade(dialling, label = "icon", animationSpec = tween(180)) { on ->
                if (on) AppIcon(R.drawable.ic_call, stringResource(R.string.call), Modifier.size(28.dp))
                else AppIcon(R.drawable.ic_dialpad, stringResource(R.string.keypad), Modifier.size(28.dp))
            }
            if (dialling && badge != null) {
                Text(badge, style = MaterialTheme.typography.labelMedium, modifier = Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 13.dp))
            }
        }
    }
}

@Composable
private fun Rail(tab: Tab, short: Boolean, onTab: (Tab) -> Unit, onMain: () -> Unit) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.background,
        header = {
            FloatingActionButton(onClick = onMain, containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                AppIcon(R.drawable.ic_dialpad, stringResource(R.string.keypad))
            }
        },
    ) {
        tabs.forEach { t ->
            NavigationRailItem(
                selected = tab == t.tab, onClick = { onTab(t.tab) },
                icon = { AppIcon(t.icon, if (short) stringResource(t.label) else null) },
                label = if (short) null else ({ Text(stringResource(t.label), maxLines = 1, overflow = TextOverflow.Ellipsis) }),
            )
        }
    }
}

// --- Pages

/** Shows the top of the back stack over [root], and follows the back gesture with the finger. */
@Composable
private fun PageHost(nav: Navigator, modifier: Modifier, root: @Composable () -> Unit) {
    val holder = rememberSaveableStateHolder()
    val target = nav.entry
    val state = remember { SeekableTransitionState(target) }
    val transition = rememberTransition(state, label = "pages")
    var dragging by remember { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }

    PredictiveBackHandler(enabled = nav.depth > 0) { events ->
        drag = 0f
        try {
            events.collect { dragging = true; drag = it.progress }
            dragging = false
            nav.back()
        } catch (e: CancellationException) {
            dragging = false
            throw e
        }
    }
    if (dragging) {
        LaunchedEffect(drag) { state.seekTo(drag, nav.previous) }
    } else {
        LaunchedEffect(target) {
            if (state.currentState != target) {
                state.animateTo(target)
            } else if (state.fraction > 0f) {
                // Gesture abandoned half-way: play it backwards from where the finger left it.
                val ms = (state.fraction * transition.totalDurationNanos / 1_000_000).toInt()
                animate(state.fraction, 0f, animationSpec = tween(ms)) { v, _ ->
                    this@LaunchedEffect.launch { if (v > 0f) state.seekTo(v) else state.snapTo(target) }
                }
            }
        }
    }

    val live = remember { HashSet<String>() }
    if (transition.currentState == transition.targetState) {
        LaunchedEffect(target) {
            // Pages that were closed for good forget their scroll position.
            live.filter { it != target?.key && !nav.holds(it) }.forEach { holder.removeState(it); live.remove(it) }
        }
    }

    transition.AnimatedContent(
        modifier = modifier,
        transitionSpec = {
            val forward = (targetState?.depth ?: 0) >= (initialState?.depth ?: 0)
            val spec = tween<androidx.compose.ui.unit.IntOffset>(300)
            if (forward) {
                (slideInHorizontally(spec) { it / 4 } + fadeIn(tween(200, 40))) togetherWith (slideOutHorizontally(spec) { -it / 8 } + fadeOut(tween(160)))
            } else {
                (slideInHorizontally(spec) { -it / 8 } + fadeIn(tween(200, 40))) togetherWith (slideOutHorizontally(spec) { it / 4 } + fadeOut(tween(160)))
            }
        },
        contentKey = { it?.key ?: ROOT },
    ) { e ->
        val key = e?.key ?: ROOT
        holder.SaveableStateProvider(key) {
            if (e == null) {
                root()
            } else {
                live += key
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { Pages(e.route, nav) }
            }
        }
    }
}

private const val ROOT = "root"
