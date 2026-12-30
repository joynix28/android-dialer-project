// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.components.topInset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.Build
import android.view.textclassifier.TextClassifier
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.KeypadSearch
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.data.Sim
import io.github.joynix28.dialer.ui.MainButton
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Avatar
import io.github.joynix28.dialer.ui.components.Glide
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.KeypadGrid
import io.github.joynix28.dialer.ui.components.KeypadState
import io.github.joynix28.dialer.ui.components.LocalBarHeight
import io.github.joynix28.dialer.ui.components.NumberSpacing
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberKeyTones
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.sendMessage
import io.github.joynix28.dialer.ui.theme.CallColors
import io.github.joynix28.dialer.ui.theme.GlassState
import io.github.joynix28.dialer.ui.theme.glass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Keypad docked at the bottom of the call list, pulled up to the whole screen with a finger, or
 * beside the list when the phone is sideways.
 *
 * @param area height available, status bar included.
 * @param hit person or number that best fits what is typed.
 */
@Composable
fun KeypadPanel(
    keypad: KeypadState, side: Boolean, ownCallButton: Boolean, area: Dp, glass: GlassState, hit: KeypadSearch.Hit?, onCall: () -> Unit, onLong: (Char) -> Boolean, onHide: () -> Unit,
    onAddContact: () -> Unit, modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    val size by Graph.settings.keypadSize.flow.collectAsStateWithLifecycle()
    val script by Graph.settings.keypadScript.flow.collectAsStateWithLifecycle()
    val tones = rememberKeyTones()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val sink = remember { Glide() }
    val f = if (side) 0f else keypad.rise.value.coerceIn(0f, 1f)
    var docked by remember { mutableStateOf(0.dp) }
    val top = topInset()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // On a short screen the keys leave a line or two of the list visible.
    val small = (if (side) 46.dp else if (area < 700.dp) 49.dp else 56.dp) * size.scale
    // What the keys can use once the header, the number and the call button have their room.
    val large = minOf((area - top - bottom - 322.dp) / 4, 84.dp * size.scale).coerceAtLeast(small)
    val key = lerp(small, large, f)

    var wasFull by remember { mutableStateOf(false) }
    val drag = rememberDraggableState { d ->
        val range = with(density) { (area - docked).toPx() }.coerceAtLeast(1f)
        if (sink.value <= 0f && (keypad.rise.value > 0f || d < 0f)) keypad.rise.set((keypad.rise.value - d / range).coerceIn(0f, 1f))
        else sink.set((sink.value + d).coerceAtLeast(0f))
    }
    val pull = Modifier.draggable(
        drag, Orientation.Vertical, enabled = !side, onDragStarted = { wasFull = keypad.rise.value > 0.5f },
        onDragStopped = { v ->
            when {
                sink.value > 0f -> if (sink.value > with(density) { 90.dp.toPx() } || v > 1400f) onHide() else sink.to(0f, spring())
                v < -900f -> keypad.raise(true)
                v > 900f -> keypad.raise(false)
                else -> keypad.raise(keypad.rise.value > if (wasFull) 0.75f else 0.25f)
            }
        },
    )
    val corner = lerp(30.dp, 0.dp, f)
    // The panel is taller than the screen by its corners: only the top ones are seen.
    val sheet = if (side) Modifier.clip(RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp)).background(c.surfaceContainer)
    else Modifier.clipToBounds().overhang(corner).glass(
        glass, corner, c.surfaceContainer, c.outlineVariant, veil = lerp((glass.level.veil + 0.26f).coerceAtMost(0.94f), 1f, f), blur = 20.dp,
    )
    Box(
        modifier.offset { IntOffset(0, sink.value.roundToInt()) }.then(pull)
            .then(if (f > 0f && docked > 0.dp) Modifier.height(lerp(docked, area, f)) else Modifier.onSizeChanged { docked = with(density) { it.height.toDp() } }),
    ) {
        Box(Modifier.matchParentSize().then(sheet))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = if (side) Arrangement.Center else Arrangement.Top) {
            if (!side) Handle(f, top, { scope.launch { keypad.raise(!keypad.full) } }, onHide) { LineMenu(keypad, onAddContact) }
            if (f > 0f) {
                Spacer(Modifier.weight(1f))
                Box(Modifier.height(64.dp * f).alpha(f).fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) { Suggestion(keypad, hit, onAddContact) }
            }
            NumberLine(keypad, onAddContact, f)
            if (f > 0f) {
                val about = remember(keypad.text) { if (keypad.text.length < 2) null else Labels.special(ctx, keypad.text) ?: Labels.country(ctx, keypad.text) }
                Text(
                    about.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.height(24.dp * f).alpha(f).padding(horizontal = 24.dp),
                )
                Spacer(Modifier.weight(0.7f))
            }
            KeypadGrid(
                keyHeight = key, script = script, round = f, gap = lerp(5.dp, 14.dp, f), keyColor = c.surfaceContainerHigh.copy(alpha = 0.55f + 0.45f * f),
                modifier = Modifier.widthIn(max = lerp(420.dp, 340.dp, f)).padding(horizontal = lerp(16.dp, 12.dp, f)),
                onKey = { tones.play(it); keypad.type(it) }, onLong = onLong,
            )
            if (ownCallButton && f == 0f) {
                Spacer(Modifier.height(8.dp))
                MainButton(true, keypad.lineBadge, onCall)
            }
            if (f > 0f) CallRow(keypad, f, onCall)
            Spacer(Modifier.height(bottom + lerp(LocalBarHeight.current + 6.dp, 8.dp, f)))
        }
    }
}

/** Draws [by] beyond the bottom edge. */
private fun Modifier.overhang(by: Dp): Modifier = layout { m, c ->
    val p = m.measure(c.copy(minHeight = c.minHeight + by.roundToPx(), maxHeight = c.maxHeight + by.roundToPx()))
    layout(p.width, p.height - by.roundToPx()) { p.place(0, 0) }
}

/** Line to pull; on the full-screen keypad, the way back down and the SIM. */
@Composable
private fun Handle(f: Float, top: Dp, onToggle: () -> Unit, onHide: () -> Unit, menu: @Composable () -> Unit) {
    val open = stringResource(R.string.keypad_raise)
    val hide = stringResource(R.string.hide_keypad)
    Box(Modifier.padding(top = top * f).fillMaxWidth().height(lerp(24.dp, 56.dp, f))) {
        if (f < 1f) Box(
            Modifier.fillMaxSize().alpha(1f - f).clickableRow(onClick = onToggle)
                .semantics { contentDescription = open; customActions = listOf(CustomAccessibilityAction(hide) { onHide(); true }) },
            contentAlignment = Alignment.Center,
        ) { AppIcon(R.drawable.ic_expand_less, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(26.dp)) }
        if (f > 0f) Row(Modifier.fillMaxSize().alpha(f).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconAction(R.drawable.ic_expand_more, R.string.keypad_lower, onClick = onToggle)
            menu()
        }
    }
}

/** Who the number belongs to. One tap completes it. */
@Composable
private fun Suggestion(keypad: KeypadState, hit: KeypadSearch.Hit?, onAddContact: () -> Unit) {
    val c = MaterialTheme.colorScheme
    if (hit != null && !keypad.empty) {
        val shown = remember(hit.number) { Labels.number(hit.number) }
        Row(
            Modifier.clip(CircleShape).background(c.surfaceContainerHigh).clickableRow { keypad.set(hit.number) }.heightIn(min = 52.dp).padding(start = 6.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Avatar(hit.name.orEmpty(), hit.photoUri, 40.dp)
            Column {
                Text(if (hit.name != null) highlighted(hit.name, hit.nameRanges) else AnnotatedString(shown), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (hit.name != null) Text(shown, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1)
            }
        }
    } else if (keypad.text.length >= 6 && !PhoneNumbers.isServiceCode(keypad.text)) {
        Row(
            Modifier.clip(CircleShape).background(c.primaryContainer).clickableRow(onClick = onAddContact).heightIn(min = 48.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AppIcon(R.drawable.ic_person_add, tint = c.onPrimaryContainer, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.add_contact), style = MaterialTheme.typography.labelLarge, color = c.onPrimaryContainer)
        }
    }
}

/** Message, call, erase: under the thumb. */
@Composable
private fun CallRow(keypad: KeypadState, f: Float, onCall: () -> Unit) {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.height(112.dp * f).alpha(f).widthIn(max = 340.dp).fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceAround,
    ) {
        Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
            if (!keypad.empty) IconAction(R.drawable.ic_message, R.string.send_message, Modifier.size(56.dp)) { ctx.sendMessage(keypad.text) }
        }
        val label = stringResource(R.string.call)
        Surface(onClick = onCall, shape = CircleShape, color = CallColors.answer, contentColor = CallColors.onCall, shadowElevation = 6.dp, modifier = Modifier.size(80.dp)) {
            Box(contentAlignment = Alignment.Center) {
                AppIcon(R.drawable.ic_call, label, Modifier.size(38.dp))
                keypad.lineBadge?.let { Text(it, style = MaterialTheme.typography.labelLarge, modifier = Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 19.dp)) }
            }
        }
        Box(
            Modifier.size(60.dp).clip(CircleShape).clickableRow(
                enabled = !keypad.empty, onLongClick = { keypad.clear() }, onLongClickLabel = stringResource(R.string.clear), onClick = { keypad.erase() },
            ),
            contentAlignment = Alignment.Center,
        ) { if (!keypad.empty) AppIcon(R.drawable.ic_backspace, stringResource(R.string.backspace), tint = c.onSurfaceVariant) }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun NumberLine(keypad: KeypadState, onAddContact: () -> Unit, f: Float) {
    val focus = remember { FocusRequester() }
    val iso = remember { Graph.sims.countryIso }
    val c = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val sides = lerp(96.dp, 16.dp, f)
    // The number shrinks with its length, so its size cannot also follow a very large font setting.
    androidx.compose.runtime.CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.15f))) {
        Row(Modifier.fillMaxWidth().height(lerp(56.dp, 64.dp, f)).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(sides)) { if (f < 0.5f) Box(Modifier.alpha(1f - 2 * f)) { LineMenu(keypad, onAddContact) } }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val n = keypad.text.length
                val font = when { n <= 10 -> 30.sp; n <= 13 -> 25.sp; n <= 17 -> 20.sp; else -> 16.sp } * (1f + 0.36f * f)
                val copied = rememberCopiedNumber(keypad.empty)
                if (keypad.empty && copied == null) {
                    Text(
                        stringResource(R.string.keypad_hint), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                val spoken = stringResource(R.string.number)
                // Cursor, selection and paste work as in any field, but the system keyboard stays away.
                InterceptPlatformTextInput(interceptor = { _, _ -> awaitCancellation() }) {
                    BasicTextField(
                        value = keypad.value, onValueChange = keypad::edit, singleLine = true,
                        textStyle = TextStyle(color = c.onSurface, fontSize = font, textAlign = TextAlign.Center, textDirection = TextDirection.Ltr, fontFeatureSettings = "tnum"),
                        cursorBrush = SolidColor(c.primary),
                        visualTransformation = remember(iso) { NumberSpacing(iso) },
                        modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = spoken },
                    )
                }
                if (keypad.empty && copied != null) {
                    Row(
                        Modifier.clip(CircleShape).background(c.primaryContainer).clickableRow { copied()?.let { keypad.set(it) } }
                            .heightIn(min = 40.dp).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppIcon(R.drawable.ic_content_copy, tint = c.onPrimaryContainer, modifier = Modifier.size(18.dp))
                        Text(stringResource(R.string.paste_number), style = MaterialTheme.typography.labelLarge, color = c.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Box(Modifier.width(sides), contentAlignment = Alignment.CenterEnd) {
                if (!keypad.empty && f < 0.5f) {
                    Box(
                        Modifier.alpha(1f - 2 * f).size(48.dp).clip(CircleShape).clickableRow(
                            onLongClick = { keypad.clear() }, onLongClickLabel = stringResource(R.string.clear), onClick = { keypad.erase() },
                        ),
                        contentAlignment = Alignment.Center,
                    ) { AppIcon(R.drawable.ic_backspace, stringResource(R.string.backspace)) }
                }
            }
        }
    }
}

/**
 * Non-null when the clipboard holds a phone number; calling the result reads it. Android 12 and
 * later answer the question without the app reading anything, so no "pasted" notice appears.
 */
@Composable
private fun rememberCopiedNumber(wanted: Boolean): (() -> String?)? {
    val ctx = LocalContext.current
    // The clipboard can only be asked while the window has the focus.
    val focused = LocalWindowInfo.current.isWindowFocused
    return remember(ctx, focused, wanted) {
        if (!wanted || !focused) return@remember null
        val cm = ctx.getSystemService(ClipboardManager::class.java) ?: return@remember null
        fun read(): String? = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()
        val d = runCatching { cm.primaryClipDescription }.getOrNull() ?: return@remember null
        val found = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            d.classificationStatus == ClipDescription.CLASSIFICATION_COMPLETE && d.getConfidenceScore(TextClassifier.TYPE_PHONE) > 0.6f
        } else {
            read()?.trim()?.let { t -> t.length <= 24 && t.count { it.isDigit() } >= 6 && t.all { it.isDigit() || it in " +().-/" } } == true
        }
        if (found) ({ read() }) else null
    }
}

/** Which SIM will call, and the few things a keypad needs besides digits. */
@Composable
private fun LineMenu(keypad: KeypadState, onAddContact: () -> Unit) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val resumed = rememberResumeCount()
    val sims by produceState(emptyList<Sim>(), resumed) { value = withContext(Dispatchers.IO) { Graph.sims.list() } }
    val many = sims.size > 1
    // The line Android will use for this number if nothing is forced; null means it will ask.
    val auto by produceState<Sim?>(null, sims, keypad.text) {
        value = if (sims.size < 2) null else withContext(Dispatchers.IO) {
            val wanted = Graph.db.simChoice(PhoneNumbers.key(keypad.text, Graph.sims.countryIso))
            val fallback = Graph.sims.defaultAccount()
            sims.firstOrNull { it.id == wanted } ?: sims.firstOrNull { it.handle == fallback }
        }
    }
    val line = keypad.line ?: auto
    LaunchedEffect(line, many) { keypad.lineBadge = if (many) line?.position?.toString() else null }

    if (many) {
        val label = line?.let { "${it.position} ${it.label}" } ?: stringResource(R.string.sim_ask)
        val spoken = stringResource(R.string.choose_sim)
        Row(
            Modifier.clip(CircleShape).clickableRow { open = true }.semantics { contentDescription = "$spoken, $label" }
                .heightIn(min = 48.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AppIcon(R.drawable.ic_sim_card, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Text(
                label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        IconAction(R.drawable.ic_more_vert, R.string.more_options) { open = true }
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.taps()) {
        if (many) {
            sims.forEach { s ->
                DropdownMenuItem(
                    text = { Text("${s.position} ${s.label}") }, onClick = { open = false; keypad.line = s },
                    leadingIcon = { AppIcon(R.drawable.ic_sim_card) },
                    trailingIcon = { if (s.id == line?.id) AppIcon(R.drawable.ic_check, stringResource(R.string.selected_item)) },
                )
            }
            HorizontalDivider()
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.paste)) }, leadingIcon = { AppIcon(R.drawable.ic_content_copy) },
            onClick = {
                open = false
                val clip = ctx.getSystemService(ClipboardManager::class.java)?.primaryClip
                clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()?.let { keypad.set(it) }
            },
        )
        if (!keypad.empty) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_contact)) }, leadingIcon = { AppIcon(R.drawable.ic_person_add) },
                onClick = { open = false; onAddContact() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_pause)) }, leadingIcon = { AppIcon(R.drawable.ic_pause) },
                onClick = { open = false; keypad.type(',') },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_wait)) }, leadingIcon = { AppIcon(R.drawable.ic_schedule) },
                onClick = { open = false; keypad.type(';') },
            )
        }
    }
}
