// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.AvatarShape
import io.github.joynix28.dialer.system.Avatars
import io.github.joynix28.dialer.ui.theme.PersonShape
import io.github.joynix28.dialer.ui.theme.rememberPersonShape
import io.github.joynix28.dialer.ui.theme.rememberTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** True when the screen is the right-hand pane of a wide window: it has no back arrow. */
val LocalInPane = compositionLocalOf { false }

/** Room the low back button takes under the last line of a page, so that it never hides anything. */
val LocalBackRoom = compositionLocalOf { 0.dp }

/** Shape of the window, decided once by the shell. */
@Immutable
data class ShellLayout(
    /** Navigation on the side instead of the floating bar. */
    val rail: Boolean = false,
    /** List and page side by side. */
    val panes: Boolean = false,
    /** Phone held sideways: no height to waste. */
    val short: Boolean = false,
    /** The "return to the call" bar already stands under the clock. */
    val barred: Boolean = false,
)

/** Room to leave for the clock and the camera. */
@Composable
fun topInset(): Dp = if (LocalShell.current.barred) 0.dp else WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()

val LocalShell = compositionLocalOf { ShellLayout() }

/** How far, in pixels, a page stands from its place: what must not move with it is drawn that much further. */
val LocalPageShift = staticCompositionLocalOf<() -> Float> { { 0f } }

/** False for a tab kept ready beside the one on screen: it must not take the back key, nor count as read. */
val LocalTabShown = compositionLocalOf { true }

/** Grows when the tab on screen is touched again: its list goes back to the top. */
val LocalToTop = compositionLocalOf { 0 }

/** Runs [go] at each new touch, not when the page is simply shown again. */
@Composable
fun OnToTop(go: suspend () -> Unit) {
    val n = LocalToTop.current
    var seen by remember { mutableStateOf(n) }
    LaunchedEffect(n) { if (n != seen) { seen = n; go() } }
}

/** Room taken by the floating bar, without the system inset under it. */
val LocalBarHeight = compositionLocalOf { 0.dp }

@Composable
fun AppIcon(@DrawableRes id: Int, label: String? = null, modifier: Modifier = Modifier, tint: Color = Color.Unspecified) {
    val c = if (tint == Color.Unspecified) androidx.compose.material3.LocalContentColor.current else tint
    Icon(painterResource(id), contentDescription = label, modifier = modifier, tint = c)
}

@Composable
fun IconAction(@DrawableRes id: Int, @StringRes label: Int, modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color = Color.Unspecified, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier.springy(0.14f, enabled), enabled = enabled) { if (tint == Color.Unspecified) AppIcon(id, stringResource(label)) else AppIcon(id, stringResource(label), tint = tint) }
}

/** Back, on its own round ground: a bare arrow is easy to miss. */
@Composable
fun BackAction(modifier: Modifier = Modifier, ground: Color = MaterialTheme.colorScheme.surfaceContainerHigh, onBack: () -> Unit) =
    IconButton(onClick = onBack, modifier = modifier.springy(0.14f)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(ground), contentAlignment = Alignment.Center) { AppIcon(R.drawable.ic_arrow_back, stringResource(R.string.back)) }
    }

/** Page with a large collapsing title. [content] scrolls by itself and receives the padding to apply. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    large: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    floating: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val behavior = if (large) TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState()) else TopAppBarDefaults.pinnedScrollBehavior()
    val back: @Composable () -> Unit = {
        if (onBack != null && !LocalInPane.current) BackAction(onBack = onBack)
    }
    val colors = TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.background,
    )
    Scaffold(
        modifier = modifier.nestedScroll(behavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            // Some languages need more room than others: a long title gets smaller before it is cut.
            val fit = (25f / title.length.coerceAtLeast(1)).coerceIn(0.7f, 1f)
            val text: @Composable () -> Unit = { val t = LocalTextStyle.current; Text(title, style = if (fit < 1f && t.fontSize.isSp) t.copy(fontSize = t.fontSize * fit) else t, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }) }
            if (large) LargeTopAppBar(expandedHeight = 116.dp, title = text, navigationIcon = back, actions = actions, scrollBehavior = behavior, colors = colors)
            else TopAppBar(title = text, navigationIcon = back, actions = actions, scrollBehavior = behavior, colors = colors)
        },
        floatingActionButton = floating,
    ) { p ->
        content(
            PaddingValues(
                start = 0.dp, end = 0.dp, top = p.calculateTopPadding(), bottom = p.calculateBottomPadding() + 24.dp + LocalBackRoom.current,
            ),
        )
    }
}

/** Title line of a tab. Scrolls with nothing: the list goes under it. */
@Composable
fun TabHeader(title: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .heightIn(min = 60.dp).padding(start = 20.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        actions()
    }
}

/** Bottom padding of a list in a tab: keyboard, system bar and floating bar. */
@Composable
fun tabListPadding(extra: Dp = 0.dp): PaddingValues {
    val inset = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    return PaddingValues(bottom = maxOf(inset + LocalBarHeight.current, extra) + 16.dp)
}

/** Scrolling column of groups, centred on wide windows so lines stay readable. */
@Composable
fun GroupColumn(padding: PaddingValues, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 16.dp, top = 6.dp, bottom = 2.dp).semantics { heading() },
    )
}

/** Decoded off the main thread; null while loading or without a picture. */
@Composable
fun rememberPhoto(photoUri: String?, size: Dp): ImageBitmap? {
    val ctx = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    var photo by remember(photoUri, px) { mutableStateOf(if (photoUri == null) null else Avatars.cached(photoUri, px)?.asImageBitmap()) }
    if (photoUri != null && photo == null) {
        LaunchedEffect(photoUri, px) { photo = withContext(Dispatchers.IO) { Avatars.photo(ctx, photoUri, px)?.asImageBitmap() } }
    }
    return photo
}

/** Decorative: the name is always written next to it. [inverse] is used on the person's own colour. */
@Composable
fun Avatar(name: String, photoUri: String?, size: Dp, modifier: Modifier = Modifier, inverse: Boolean = false) {
    val photo = rememberPhoto(photoUri, size)
    val tone = rememberTone(name)
    val ink = if (inverse) tone.deep else Color.White
    Box(modifier.size(size).clip(rememberPersonShape()).then(if (inverse) Modifier.background(Color.White) else Modifier.background(tone.fill)), contentAlignment = Alignment.Center) {
        if (photo != null) {
            Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            val initials = remember(name) { Avatars.initials(name) }
            if (initials.isEmpty()) {
                AppIcon(R.drawable.ic_person, tint = ink, modifier = Modifier.size(size * 0.55f))
            } else {
                // Sized from the circle, not from the font scale: it must fit.
                val sp = with(LocalDensity.current) { (size * 0.38f).toSp() }
                Text(initials, color = ink, fontSize = sp, lineHeight = sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
fun EmptyState(@DrawableRes icon: Int, title: String, text: String, modifier: Modifier = Modifier, actionLabel: String? = null, onAction: () -> Unit = {}) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.padding(bottom = 8.dp).size(88.dp).clip(PersonShape(AvatarShape.FLOWER)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
            AppIcon(icon, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(38.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 420.dp),
        )
        if (actionLabel != null) {
            Spacer(Modifier.height(4.dp))
            FilledTonalButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, autoFocus: Boolean = false) {
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { requester.requestFocus() }
    TextField(
        value = value, onValueChange = onChange, singleLine = true,
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { AppIcon(R.drawable.ic_search) },
        trailingIcon = { if (value.isNotEmpty()) IconAction(R.drawable.ic_close, R.string.clear) { onChange("") } },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, disabledIndicatorColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth().focusRequester(requester),
    )
}

/** Icon above a short label, used for the main actions of a page. */
@Composable
fun RoundAction(@DrawableRes icon: Int, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color = MaterialTheme.colorScheme.primary, onClick: () -> Unit) {
    val alpha = if (enabled) 1f else 0.38f
    Column(
        modifier.springy(0.08f, enabled).clip(MaterialTheme.shapes.large).clickableRow(enabled = enabled, onClick = onClick).heightIn(min = 64.dp).padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        AppIcon(icon, tint = tint.copy(alpha = alpha), modifier = Modifier.size(24.dp))
        Text(
            label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
        )
    }
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainerHigh, onColor: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, color = onColor, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.clip(MaterialTheme.shapes.extraSmall).background(color).padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
fun HSpace(w: Dp) = Spacer(Modifier.width(w))
