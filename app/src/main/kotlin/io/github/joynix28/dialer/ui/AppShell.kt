// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.BarLabels
import io.github.joynix28.dialer.core.BarShape
import io.github.joynix28.dialer.core.BarSize
import io.github.joynix28.dialer.core.GlassLevel
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.StartTab
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.UiCall
import io.github.joynix28.dialer.ui.call.CallActivity
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.EmptyState
import io.github.joynix28.dialer.ui.components.KeypadState
import io.github.joynix28.dialer.ui.components.LightStatusBarIcons
import io.github.joynix28.dialer.ui.components.LocalBackRoom
import io.github.joynix28.dialer.ui.components.LocalBarHeight
import io.github.joynix28.dialer.ui.components.LocalInPane
import io.github.joynix28.dialer.ui.components.LocalPageShift
import io.github.joynix28.dialer.ui.components.LocalShell
import io.github.joynix28.dialer.ui.components.LocalTabShown
import io.github.joynix28.dialer.ui.components.LocalToTop
import io.github.joynix28.dialer.ui.components.ShellLayout
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberKeypadState
import io.github.joynix28.dialer.ui.components.shine
import io.github.joynix28.dialer.ui.components.springy
import io.github.joynix28.dialer.ui.screens.CallsTab
import io.github.joynix28.dialer.ui.screens.ContactsTab
import io.github.joynix28.dialer.ui.screens.FavouritesTab
import io.github.joynix28.dialer.ui.screens.MoreTab
import io.github.joynix28.dialer.ui.theme.CallColors
import io.github.joynix28.dialer.ui.theme.GlassState
import io.github.joynix28.dialer.ui.theme.LocalLook
import io.github.joynix28.dialer.ui.theme.glass
import io.github.joynix28.dialer.ui.theme.glassDrop
import io.github.joynix28.dialer.ui.theme.glassSource
import io.github.joynix28.dialer.ui.theme.homeBackdrop
import io.github.joynix28.dialer.ui.theme.lift
import io.github.joynix28.dialer.ui.theme.rememberGlassState
import kotlin.math.absoluteValue
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** What an intent from outside asks the shell to show. */
sealed interface ShellRequest {
    data class Dial(val number: String) : ShellRequest
    data class Open(val tab: Tab?, val dest: Dest? = null, val arg: String = "", val keypad: Boolean? = null, val missed: Boolean = false) : ShellRequest
}

/** @param on the same picture, filled: shown inside the drop of glass. */
private data class TabItem(val tab: Tab, @StringRes val label: Int, @DrawableRes val icon: Int, @DrawableRes val on: Int)

private val known = listOf(
    TabItem(Tab.PHONE, R.string.tab_calls, R.drawable.ic_tab_calls, R.drawable.ic_tab_calls_on),
    TabItem(Tab.CONTACTS, R.string.tab_contacts, R.drawable.ic_tab_contacts, R.drawable.ic_tab_contacts_on),
    TabItem(Tab.FAVOURITES, R.string.tab_favourites, R.drawable.ic_tab_favourites, R.drawable.ic_tab_favourites_on),
    TabItem(Tab.MORE, R.string.settings, R.drawable.ic_tab_settings, R.drawable.ic_tab_settings_on),
)

/** The tabs in the user's order. Whatever the setting holds, each of them is there once, and the settings come last. */
@Composable
private fun rememberTabs(): List<TabItem> {
    val order by Graph.settings.barOrder.flow.collectAsStateWithLifecycle()
    return remember(order) { known.sortedBy { t -> if (t.tab == Tab.MORE) 99 else order.indexOf(t.tab.name).let { if (it < 0) 50 else it } } }
}

/** After a touch on a name. It has a real end: a spring's last, invisible moments would swallow the next scroll. */
private val travel = tween<Float>(340, easing = CubicBezierEasing(0.2f, 0.85f, 0.25f, 1f))
/** After the finger lets go, on a page or on the bar: goes on at the speed it was given. */
private val slide = spring<Float>(dampingRatio = 1f, stiffness = 360f)

@Composable
fun AppShell(request: ShellRequest?, onHandled: () -> Unit) {
    val tabs = rememberTabs()
    fun page(t: Tab) = tabs.indexOfFirst { it.tab == t }
    val calm = LocalLook.current.calm
    val start = remember(tabs) {
        page(when (Graph.settings.startTab.value) { StartTab.PHONE -> Tab.PHONE; StartTab.CONTACTS -> Tab.CONTACTS; StartTab.FAVOURITES -> Tab.FAVOURITES })
    }
    val pager = rememberPagerState(start) { tabs.size }
    val tab = tabs[pager.currentPage].tab
    val nav = rememberNavigator()
    suspend fun go(i: Int) = if (calm) pager.scrollToPage(i) else pager.animateScrollToPage(i, animationSpec = travel)
    val keypad = rememberKeypadState(Graph.settings.keypadOpen.value)
    val caller = LocalCaller.current
    val scope = rememberCoroutineScope()
    var missedOnly by rememberSaveable { mutableStateOf(false) }

    // A keyboard writes numbers too, from any page: tablets, foldables and desktops have one.
    LaunchedEffect(Unit) {
        MainActivity.keys.collect { k ->
            if (nav.depth > 0) return@collect
            when (k) {
                '\b' -> if (!keypad.empty) keypad.erase()
                '\n' -> if (!keypad.empty && keypad.open) caller.call(keypad.text, keypad.line)
                else -> { keypad.open = true; keypad.type(k); if (tabs[pager.currentPage].tab != Tab.PHONE) scope.launch { pager.scrollToPage(page(Tab.PHONE)) } }
            }
        }
    }
    LaunchedEffect(request) {
        when (request) {
            null -> return@LaunchedEffect
            is ShellRequest.Dial -> {
                nav.home(); pager.scrollToPage(page(Tab.PHONE))
                keypad.set(request.number); keypad.open = true
            }
            is ShellRequest.Open -> {
                nav.home()
                request.tab?.let { pager.scrollToPage(page(it)) }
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
            !dialling -> { keypad.open = true; scope.launch { go(page(Tab.PHONE)) } }
            // Empty keypad: bring back the last number, a second tap calls it.
            keypad.empty -> scope.launch { Graph.callLogs.lastDialled()?.let { keypad.set(it) } }
            else -> caller.call(keypad.text, keypad.line)
        }
    }
    val toTop = remember { mutableStateMapOf<Tab, Int>() }
    /** @param here this page was the one at rest when the finger landed. Read then: what was last drawn may already be a page behind. */
    fun pick(t: Tab, here: Boolean = tabs[pager.currentPage].tab == t && !pager.isScrollInProgress && pager.targetPage == pager.currentPage) {
        when {
            here && t == Tab.PHONE -> keypad.open = !keypad.open
            here -> toTop[t] = (toTop[t] ?: 0) + 1
            else -> scope.launch { go(page(t)) }
        }
    }
    // Back goes to the first tab before it leaves the app.
    BackHandler(enabled = nav.depth == 0 && pager.currentPage != start) { scope.launch { go(start) } }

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
                Home(tabs, pager, dialling, keypad, nav, layout, toTop, missedOnly, { missedOnly = it }, { pick(it) }, ::pick, ::main)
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
    val desk by Graph.desk.ui.collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth().background(CallColors.answer).clickableRow { ctx.startActivity(CallActivity.intent(ctx)) }.windowInsetsPadding(WindowInsets.statusBars).heightIn(min = 44.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppIcon(R.drawable.ic_call, tint = CallColors.onCall, modifier = Modifier.size(20.dp))
        Text(Labels.callTitle(ctx, c), color = CallColors.onCall, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(
            // Somebody who talks to the switchboard does not talk to the user: what they do says it better than a clock.
            if (c.phase == CallPhase.DESK) Labels.desk(ctx, desk) else if (c.connectedAt > 0) Labels.clock((now - c.connectedAt) / 1000) else Labels.callStatus(ctx, c), color = CallColors.onCall,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(stringResource(R.string.return_short), color = CallColors.onCall, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

// --- Tabs

@Composable
private fun Home(
    tabs: List<TabItem>, pager: PagerState, dialling: Boolean, keypad: KeypadState, nav: Navigator, layout: ShellLayout,
    toTop: Map<Tab, Int>, missedOnly: Boolean, onMissedOnly: (Boolean) -> Unit, onTab: (Tab) -> Unit, onTouch: (Tab, Boolean) -> Unit, onMain: () -> Unit,
) {
    val level by Graph.settings.glass.flow.collectAsStateWithLifecycle()
    val glass = rememberGlassState(if (layout.rail) GlassLevel.OFF else level)
    val bar by Graph.settings.barSize.flow.collectAsStateWithLifecycle()
    // And it comes to rest exactly on a page.
    LaunchedEffect(pager) {
        snapshotFlow { !pager.isScrollInProgress && pager.currentPageOffsetFraction.let { it != 0f && it.absoluteValue < 0.02f } }.collectLatest {
            // Asked again after the wait: a touch in between has already sent the pages somewhere else.
            if (it) { delay(160); if (!pager.isScrollInProgress && pager.currentPageOffsetFraction.absoluteValue < 0.02f) pager.scrollToPage(pager.currentPage) }
        }
    }
    // The neighbours are made ready once the first screen stands: a swipe then shows them at once.
    var ready by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(1_200); ready = true }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        if (layout.rail) Rail(tabs, tabs[pager.currentPage].tab, layout.short, onTab, onMain)
        Box(Modifier.weight(1f).fillMaxHeight()) {
            Box(Modifier.fillMaxSize().glassSource(glass).homeBackdrop()) {
                CompositionLocalProvider(LocalBarHeight provides if (layout.rail) 0.dp else bar.height.dp + 16.dp) {
                    HorizontalPager(
                        pager, Modifier.fillMaxSize(), beyondViewportPageCount = if (ready) tabs.lastIndex else 0, key = { tabs[it].tab.name },
                        // The full-screen keypad owns every movement of the finger.
                        userScrollEnabled = !(dialling && keypad.full), flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = slide),
                        pageNestedScrollConnection = Apart,
                    ) { i ->
                        val shift = remember(pager, i, rtl) { { (i - pager.currentPage - pager.currentPageOffsetFraction) * pager.layoutInfo.pageSize * if (rtl) 1f else -1f } }
                        CompositionLocalProvider(LocalTabShown provides (pager.currentPage == i && nav.depth == 0), LocalPageShift provides shift, LocalToTop provides (toTop[tabs[i].tab] ?: 0)) {
                            when (tabs[i].tab) {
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
                tabs, bar, pager, dialling, keypad.lineBadge, glass, onTab, onTouch, onMain,
                Modifier.align(Alignment.BottomCenter).graphicsLayer { val f = if (dialling) keypad.rise.value.coerceIn(0f, 1f) else 0f; translationY = f * size.height * 1.3f; alpha = 1f - f },
            )
        }
    }
}

/**
 * The pager and the lists inside it leave each other alone. Its own connection takes the whole movement
 * of a list whenever it stands a millionth of a page away from its place, which happens after an
 * animation: the list then no longer scrolls.
 */
private object Apart : NestedScrollConnection

private val EDGE = 4.dp

/**
 * Floating bar. Its centre opens the keypad, then turns into the call button.
 *
 * The mark of the current tab is a drop of glass bound to the pages: it goes where they go, at their
 * speed, whether a finger drags the pages, the drop itself, or touches a name. Its tail follows a
 * moment later, which stretches it. Names under it show in the accent colour, cut at its very edge.
 */
@Composable
private fun BottomBar(tabs: List<TabItem>, bar: BarSize, pager: PagerState, dialling: Boolean, badge: String?, glass: GlassState, onTab: (Tab) -> Unit, onTouch: (Tab, Boolean) -> Unit, onMain: () -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val calm = LocalLook.current.calm
    val names by Graph.settings.barLabels.flow.collectAsStateWithLifecycle()
    val form by Graph.settings.barShape.flow.collectAsStateWithLifecycle()
    val tall = bar.height.dp
    val main = tall - 8.dp
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val plate = rememberGlassState(glass.level)
    val bright = rememberGraphicsLayer()
    /** Page, with its fraction, the finger on the bar stands for. */
    var finger by remember { mutableStateOf<Float?>(null) }
    val touched by rememberUpdatedState(onTouch)
    val dragging = finger != null
    val tail = remember { Animatable(pager.currentPage.toFloat()) }
    fun position() = (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, tabs.lastIndex.toFloat())
    // The pages run after the finger, frame by frame: fast enough to feel held, smooth enough for a finger that lands far away.
    LaunchedEffect(pager, calm) {
        snapshotFlow { finger != null }.collectLatest { held ->
            if (!held || calm) return@collectLatest
            pager.scroll(MutatePriority.Default) {
                var before = withFrameNanos { it }
                while (true) {
                    val to = finger ?: break
                    val now = withFrameNanos { it }
                    val ms = ((now - before) / 1_000_000f).coerceIn(1f, 50f)
                    before = now
                    scrollBy((to - position()) * (1f - exp(-ms / 34f)) * (pager.layoutInfo.pageSize + pager.layoutInfo.pageSpacing))
                }
            }
        }
    }
    LaunchedEffect(pager) { snapshotFlow { position() }.collectLatest { if (calm) tail.snapTo(it) else tail.animateTo(it, spring(dampingRatio = 0.78f, stiffness = 300f)) } }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.drop(1).collect { if (pager.isScrollInProgress || dragging) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } }
    val moving by remember(calm) { derivedStateOf { !calm && (dragging || pager.isScrollInProgress || (position() - tail.value).absoluteValue > 0.02f) } }
    val swell by animateFloatAsState(if (moving) 1f else 0f, tween(if (moving) 90 else 320), label = "swell")

    // Same bound as Android's own navigation bars: labels must stay on one line.
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.25f))) {
        BoxWithConstraints(
            modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)).padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
                .widthIn(max = if (form == BarShape.PILL) tall * 5.1f else 520.dp).fillMaxWidth().height(tall),
        ) {
            val wide = constraints.maxWidth.toFloat()
            val high = constraints.maxHeight.toFloat()
            val one = density.density
            val gap = main.value * one
            val slot = (wide - 2 * EDGE.value * one - gap) / tabs.size
            fun centre(i: Int) = EDGE.value * one + slot * (i + 0.5f) + if (i >= tabs.size / 2) gap else 0f
            fun along(p: Float): Float { val i = p.toInt().coerceIn(0, tabs.lastIndex); val j = (i + 1).coerceAtMost(tabs.lastIndex); return centre(i) + (centre(j) - centre(i)) * (p - i) }
            /** The other way round: the page a place along the bar stands for. */
            fun place(x: Float): Float {
                for (i in 0 until tabs.lastIndex) if (x < centre(i + 1)) return i + ((x - centre(i)) / (centre(i + 1) - centre(i))).coerceIn(0f, 1f)
                return tabs.lastIndex.toFloat()
            }
            fun box(): Rect {
                val head = along(position())
                val pull = (along(tail.value.coerceIn(0f, tabs.lastIndex.toFloat())) - head).coerceIn(-slot * 1.3f, slot * 1.3f)
                val long = pull.absoluteValue
                val w = minOf(slot - 2 * one, 90 * one) + 16 * one * swell + long
                val h = (tall.value - 12 + 16 * swell) * one * (1f - 0.14f * (long / slot).coerceAtMost(1f))
                val x = (head + pull / 2).let { if (rtl) wide - it else it }
                return Rect(Offset(x - w / 2, (high - h) / 2), Size(w, h))
            }
            var origin by remember { mutableStateOf(Offset.Zero) }
            val hole = remember { Path() }
            val row = Modifier.matchParentSize().padding(horizontal = EDGE)

            Box(
                Modifier.matchParentSize().onGloballyPositioned { origin = it.positionInRoot() }
                    // The bar belongs to the finger from the moment it lands: the drop comes under it, and goes with it.
                    .pointerInput(rtl, slot, calm) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            fun along(x: Float) = place(if (rtl) wide - x else x)
                            val home = pager.settledPage.takeIf { !pager.isScrollInProgress }
                            // The keypad button is a button, until the finger starts to slide.
                            var mine = (down.position.x - wide / 2).absoluteValue > gap / 2
                            var moved = false
                            if (mine) { down.consume(); finger = along(down.position.x); view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                            var last = down.position.x
                            var up = false
                            try {
                                while (true) {
                                    val e = awaitPointerEvent(PointerEventPass.Initial)
                                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                                    last = c.position.x
                                    if ((last - down.position.x).absoluteValue > viewConfiguration.touchSlop) { moved = true; mine = true }
                                    if (!mine) { if (!c.pressed) break; continue }
                                    c.consume()
                                    if (!c.pressed) { up = true; break }
                                    finger = along(last)
                                }
                            } finally {
                                finger = null
                                if (mine) {
                                    val to = if (up) along(last).roundToInt() else home ?: pager.currentPage
                                    if (up && !moved) touched(tabs[to].tab, to == home) else scope.launch { pager.animateScrollToPage(to, animationSpec = slide) }
                                }
                            }
                        }
                    },
            ) {
                Box(Modifier.matchParentSize().lift(tall / 2).glassSource(plate).glass(glass, tall / 2, c.surfaceContainer, c.outlineVariant, veil = (glass.level.veil + 0.26f).coerceAtMost(0.88f)))
                Row(
                    row.drawWithContent {
                        hole.rewind()
                        val b = box().translate(-EDGE.value * one, 0f)
                        hole.addRoundRect(RoundRect(b, CornerRadius(b.height / 2)))
                        clipPath(hole, ClipOp.Difference) { this@drawWithContent.drawContent() }
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.take(2).forEach { BarItem(it, names, c.onSurfaceVariant, false, Modifier.weight(1f).focusRing(c.primary).selectable(tabs[pager.currentPage] == it, role = Role.Tab, interactionSource = null, indication = null) { onTab(it.tab) }) }
                    MainButton(dialling, badge, onMain, size = main)
                    tabs.drop(2).forEach { BarItem(it, names, c.onSurfaceVariant, false, Modifier.weight(1f).focusRing(c.primary).selectable(tabs[pager.currentPage] == it, role = Role.Tab, interactionSource = null, indication = null) { onTab(it.tab) }) }
                }
                // The same row in the accent colour, never drawn by itself: the drop shows a part of it.
                Row(row.clearAndSetSemantics {}.drawWithContent { bright.record { this@drawWithContent.drawContent() } }, verticalAlignment = Alignment.CenterVertically) {
                    tabs.take(2).forEach { BarItem(it, names, c.primary, true, Modifier.weight(1f)) }
                    MainFace(dialling, badge, main)
                    tabs.drop(2).forEach { BarItem(it, names, c.primary, true, Modifier.weight(1f)) }
                }
                Spacer(
                    Modifier.matchParentSize().glassDrop(glass, c.primary, rest = 0.15f, moving = 0.05f, box = ::box, force = { swell }, picture = {
                        if (glass.enabled) {
                            translate(glass.origin.x - origin.x, glass.origin.y - origin.y) { drawLayer(glass.layer) }
                            translate(plate.origin.x - origin.x, plate.origin.y - origin.y) { drawLayer(plate.layer) }
                        }
                    }, words = { translate(EDGE.value * one, 0f) { drawLayer(bright) } }),
                )
            }
        }
    }
}

/** The bar as it is now, for the previews: bound to no page, and it opens nothing. */
@Composable
internal fun BarSample(dialling: Boolean, glass: GlassState, modifier: Modifier = Modifier) {
    val tabs = rememberTabs()
    val bar by Graph.settings.barSize.flow.collectAsStateWithLifecycle()
    BottomBar(tabs, bar, rememberPagerState { tabs.size }, dialling, null, glass, {}, { _, _ -> }, {}, modifier)
}

/** Only seen when a keyboard, a remote or a switch moves from one name to the next. */
private fun Modifier.focusRing(color: Color): Modifier = composed {
    var on by remember { mutableStateOf(false) }
    onFocusChanged { on = it.isFocused }.then(if (on) Modifier.border(2.5.dp, color, CircleShape) else Modifier)
}

@Composable
private fun BarItem(item: TabItem, names: BarLabels, ink: Color, on: Boolean, modifier: Modifier) = Column(modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
    // Read aloud even when it is not written.
    AppIcon(if (on) item.on else item.icon, if (names == BarLabels.ALWAYS) null else stringResource(item.label), tint = ink, modifier = Modifier.size(if (names == BarLabels.NEVER) 29.dp else 26.dp))
    if (names == BarLabels.ALWAYS || names == BarLabels.SELECTED && on) Text(stringResource(item.label), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = ink, fontWeight = if (on) FontWeight.SemiBold else null, modifier = Modifier.padding(top = 1.dp))
}

@Composable
fun MainButton(dialling: Boolean, badge: String?, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 60.dp) =
    MainFace(dialling, badge, size, modifier.springy(0.09f).clip(CircleShape).clickable(onClickLabel = null, role = Role.Button, onClick = onClick))

@Composable
private fun MainFace(dialling: Boolean, badge: String?, size: Dp, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (dialling) CallColors.answer else c.primary, tween(220), label = "main")
    val ink by animateColorAsState(if (dialling) CallColors.onCall else c.onPrimary, tween(220), label = "ink")
    Box(modifier.size(size).clip(CircleShape).background(shine(fill)), contentAlignment = Alignment.Center) {
        Crossfade(dialling, label = "icon", animationSpec = tween(180)) { on ->
            if (on) AppIcon(R.drawable.ic_call, stringResource(R.string.call), Modifier.size(28.dp), ink)
            else AppIcon(R.drawable.ic_dialpad, stringResource(R.string.keypad), Modifier.size(30.dp), ink)
        }
        if (dialling && badge != null) Text(badge, style = MaterialTheme.typography.labelMedium, color = ink, modifier = Modifier.align(Alignment.TopEnd).padding(top = 9.dp, end = 13.dp))
    }
}

@Composable
private fun Rail(tabs: List<TabItem>, tab: Tab, short: Boolean, onTab: (Tab) -> Unit, onMain: () -> Unit) {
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
                icon = { AppIcon(if (tab == t.tab) t.on else t.icon, if (short) stringResource(t.label) else null) },
                label = if (short) null else ({ Text(stringResource(t.label), maxLines = 1, overflow = TextOverflow.Ellipsis) }),
            )
        }
    }
}

// --- Pages

/** Shows the top of the back stack over [root], and follows the back gesture with the finger. */
@OptIn(ExperimentalLayoutApi::class)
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

    val low by Graph.settings.backLow.flow.collectAsStateWithLifecycle()
    // The page beside the list on a wide window has the list to go back to, the calls that are only played their own way out.
    val back = low && nav.depth > 0 && !LocalInPane.current && target?.route?.dest != Dest.DEMO && target?.route?.dest != Dest.DESK_TRY
    var shown by remember(target?.key) { mutableStateOf(true) }
    val scroll = remember(target?.key) {
        object : NestedScrollConnection {
            // Reading down: out of the way. The least move up, or the end of the page: there again.
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (consumed.y < -6f) shown = false else if (consumed.y > 2f || available.y < -1f) shown = true
                return Offset.Zero
            }
        }
    }
    Box(modifier.nestedScroll(scroll)) {
        CompositionLocalProvider(LocalBackRoom provides if (back) 64.dp else 0.dp) {
            transition.AnimatedContent(
                modifier = Modifier.fillMaxSize(),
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
        val typing = WindowInsets.isImeVisible
        AnimatedVisibility(
            back && shown && !typing, Modifier.align(Alignment.BottomStart).windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 16.dp, bottom = 12.dp),
            enter = fadeIn(tween(140)) + scaleIn(tween(180), 0.7f), exit = fadeOut(tween(120)) + scaleOut(tween(140), 0.7f),
        ) {
            val c = MaterialTheme.colorScheme
            Surface(shape = CircleShape, color = c.secondaryContainer, contentColor = c.onSecondaryContainer, shadowElevation = 4.dp, modifier = Modifier.springy(0.12f)) {
                Box(Modifier.size(52.dp).clickable(role = Role.Button) { if (nav.depth > 0) nav.back() }, contentAlignment = Alignment.Center) { AppIcon(R.drawable.ic_arrow_back, stringResource(R.string.back)) }
            }
        }
    }
}

private const val ROOT = "root"
