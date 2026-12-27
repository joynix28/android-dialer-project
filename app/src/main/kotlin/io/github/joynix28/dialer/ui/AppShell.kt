// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui

import io.github.joynix28.dialer.ui.theme.lift
import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.GlassLevel
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.StartTab
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.UiCall
import io.github.joynix28.dialer.ui.call.CallActivity
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.LightStatusBarIcons
import io.github.joynix28.dialer.ui.components.clickableRow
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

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

    val calls by CallManager.ui.collectAsStateWithLifecycle()
    var count by remember { mutableIntStateOf(calls.calls.size) }
    LaunchedEffect(calls.calls.size) {
        // The number was used: the next one starts from an empty keypad.
        if (calls.calls.size > count) keypad.clear()
        count = calls.calls.size
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val live = calls.primary?.takeIf { it.phase.live }
        androidx.compose.animation.AnimatedVisibility(live != null) { ReturnBar(live) }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().then(if (live != null) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier)) {
        val layout = ShellLayout(rail = maxWidth >= 600.dp, panes = maxWidth >= 840.dp && maxHeight >= 500.dp, short = maxHeight < 500.dp, barred = live != null)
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
}

/** A call goes on behind the app: always one tap away. */
@Composable
private fun ReturnBar(call: UiCall?) {
    var last by remember { mutableStateOf(call) }
    if (call != null) last = call
    val c = last ?: return
    val ctx = LocalContext.current
    LightStatusBarIcons()
    val now by produceState(System.currentTimeMillis(), c.connectedAt) { while (true) { value = System.currentTimeMillis(); delay(1000) } }
    Row(
        Modifier.fillMaxWidth().background(CallColors.answer).clickableRow { ctx.startActivity(CallActivity.intent(ctx)) }.windowInsetsPadding(WindowInsets.statusBars).heightIn(min = 44.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppIcon(R.drawable.ic_call, tint = CallColors.onCall, modifier = Modifier.size(20.dp))
        Text(Labels.callTitle(ctx, c), color = CallColors.onCall, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(
            if (c.connectedAt > 0) Labels.clock((now - c.connectedAt) / 1000) else Labels.callStatus(ctx, c), color = CallColors.onCall,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
        )
        Text(stringResource(R.string.return_short), color = CallColors.onCall, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

// --- Tabs

@Composable
private fun Home(
    tab: Tab, dialling: Boolean, keypad: KeypadState, nav: Navigator, layout: ShellLayout,
    missedOnly: Boolean, onMissedOnly: (Boolean) -> Unit, onTab: (Tab) -> Unit, onMain: () -> Unit,
) {
    val level by Graph.settings.glass.flow.collectAsStateWithLifecycle()
    val glass = rememberGlassState(if (layout.rail) GlassLevel.OFF else level)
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
            // The full-screen keypad has its own call button: the bar slides away as it opens.
            if (!layout.rail) BottomBar(
                tab, dialling, keypad.lineBadge, glass, onTab, onMain,
                Modifier.align(Alignment.BottomCenter).graphicsLayer { val f = if (dialling) keypad.rise.value.coerceIn(0f, 1f) else 0f; translationY = f * size.height * 1.3f; alpha = 1f - f },
            )
        }
    }
}

private val BAR_ROOM = 84.dp

/**
 * Floating bar. Its centre opens the keypad, then turns into the call button. The mark of the
 * current tab is a drop of glass: it travels over the bar and magnifies what it passes.
 */
@Composable
private fun BottomBar(
    tab: Tab, dialling: Boolean, badge: String?, glass: GlassState, onTab: (Tab) -> Unit, onMain: () -> Unit, modifier: Modifier,
) {
    val c = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val under = rememberGlassState(glass.level)
    // Same bound as Android's own navigation bars: labels must stay on one line.
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.25f))) {
        BoxWithConstraints(
            modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)).padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                .widthIn(max = 520.dp).fillMaxWidth().height(BAR_HEIGHT),
        ) {
            val slot = (maxWidth - 8.dp - 60.dp) / 4
            fun centre(t: Tab): Dp { val i = tabs.indexOfFirst { it.tab == t }; return 4.dp + slot * (i + 0.5f) + if (i >= 2) 60.dp else 0.dp }
            val target = centre(tab)
            val x by animateDpAsState(target, spring(dampingRatio = 0.72f, stiffness = 260f), label = "drop")
            val moving = (x - target).value.absoluteValue > 1.5f
            // Stretched while it runs, round when it arrives.
            val swell by animateFloatAsState(if (moving) 1f else 0f, tween(if (moving) 90 else 260), label = "swell")
            Row(
                Modifier.matchParentSize().lift(34.dp).glassSource(under).glass(glass, 34.dp, c.surfaceContainer, c.outlineVariant, veil = (glass.level.veil + 0.26f).coerceAtMost(0.88f)).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.take(2).forEach { BarItem(it, tab == it.tab, onTab) }
                MainButton(dialling, badge, onMain)
                tabs.drop(2).forEach { BarItem(it, tab == it.tab, onTab) }
            }
            val w = minOf(slot, 84.dp) + 18.dp * swell
            val h = 56.dp + 10.dp * swell
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val at = Modifier.absoluteOffset(x = (if (rtl) maxWidth - x else x) - w / 2, y = (BAR_HEIGHT - h) / 2).size(w, h)
            if (swell > 0f && under.enabled) {
                Box(at.alpha(swell).glass(under, 40.dp, c.primaryContainer, c.outlineVariant, veil = 0.12f, blur = 0.dp, press = { swell }))
            }
        }
    }
}

private val BAR_HEIGHT = 68.dp

@Composable
private fun RowScope.BarItem(item: TabItem, selected: Boolean, onTab: (Tab) -> Unit) {
    val c = MaterialTheme.colorScheme
    val pill by animateColorAsState(if (selected) c.primary.copy(alpha = 0.16f) else c.primary.copy(alpha = 0f), tween(260), label = "pill")
    val ink by animateColorAsState(if (selected) c.primary else c.onSurfaceVariant, label = "ink")
    Column(
        Modifier.weight(1f).fillMaxHeight().padding(vertical = 6.dp).clip(CircleShape).background(pill).selectable(selected, role = Role.Tab, onClick = { onTab(item.tab) }),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        AppIcon(if (selected && item.tab == Tab.FAVOURITES) R.drawable.ic_star_fill else item.icon, tint = ink)
        Text(
            stringResource(item.label), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (selected) c.primary else c.onSurfaceVariant, fontWeight = if (selected) FontWeight.SemiBold else null, modifier = Modifier.padding(top = 1.dp),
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
