// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.Build
import android.view.textclassifier.TextClassifier
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.data.Sim
import io.github.joynix28.dialer.ui.MainButton
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.KeypadGrid
import io.github.joynix28.dialer.ui.components.KeypadState
import io.github.joynix28.dialer.ui.components.LocalBarHeight
import io.github.joynix28.dialer.ui.components.NumberSpacing
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberKeyTones
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Keypad docked at the bottom of the call list, or beside it when the phone is sideways. */
@Composable
fun KeypadPanel(
    keypad: KeypadState, side: Boolean, ownCallButton: Boolean, onCall: () -> Unit, onLong: (Char) -> Boolean, onHide: () -> Unit,
    onAddContact: () -> Unit, modifier: Modifier = Modifier,
) {
    val size by Graph.settings.keypadSize.flow.collectAsStateWithLifecycle()
    val script by Graph.settings.keypadScript.flow.collectAsStateWithLifecycle()
    val tones = rememberKeyTones()
    val scope = rememberCoroutineScope()
    val shift = remember { Animatable(0f) }
    val limit = with(LocalDensity.current) { 90.dp.toPx() }
    val drag = rememberDraggableState { d -> scope.launch { shift.snapTo((shift.value + d).coerceAtLeast(0f)) } }
    val handle = Modifier.draggable(
        drag, Orientation.Vertical, enabled = !side,
        onDragStopped = { v -> if (shift.value > limit || v > 1400f) onHide() else shift.animateTo(0f) },
    )
    Surface(
        modifier.offset { IntOffset(0, shift.value.roundToInt()) },
        shape = if (side) RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp) else RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = if (side) 0.dp else 10.dp,
    ) {
        Column(
            Modifier.navigationBarsPadding().padding(bottom = LocalBarHeight.current + 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = if (side) Arrangement.Center else Arrangement.Top,
        ) {
            if (!side) {
                val label = stringResource(R.string.hide_keypad)
                Box(
                    handle.fillMaxWidth().clickableRow(onClick = onHide).semantics { contentDescription = label }.height(20.dp),
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(36.dp, 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outlineVariant)) }
            }
            NumberLine(keypad, onAddContact, handle)
            KeypadGrid(
                keyHeight = (if (side) 46.dp else 56.dp) * size.scale, script = script,
                modifier = Modifier.widthIn(max = 420.dp).padding(horizontal = 20.dp),
                onKey = { tones.play(it); keypad.type(it) }, onLong = onLong,
            )
            if (ownCallButton) {
                Spacer(Modifier.height(6.dp))
                MainButton(true, keypad.lineBadge, onCall)
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun NumberLine(keypad: KeypadState, onAddContact: () -> Unit, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    val iso = remember { Graph.sims.countryIso }
    val c = MaterialTheme.colorScheme
    val density = LocalDensity.current
    // The number shrinks with its length, so its size cannot also follow a very large font setting.
    androidx.compose.runtime.CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.15f))) {
        Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(96.dp)) { LineMenu(keypad, onAddContact) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                val n = keypad.text.length
                val font = when { n <= 10 -> 30.sp; n <= 13 -> 25.sp; n <= 17 -> 20.sp; else -> 16.sp }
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
                        textStyle = TextStyle(color = c.onSurface, fontSize = font, textAlign = TextAlign.Center, textDirection = TextDirection.Ltr),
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
            Box(Modifier.width(96.dp), contentAlignment = Alignment.CenterEnd) {
                if (!keypad.empty) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickableRow(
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
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        if (many) {
            sims.forEach { s ->
                DropdownMenuItem(
                    text = { Text("${s.position} ${s.label}") }, onClick = { open = false; keypad.line = s },
                    leadingIcon = { AppIcon(R.drawable.ic_sim_card) },
                    trailingIcon = { if (s.id == line?.id) AppIcon(R.drawable.ic_check, stringResource(R.string.selected)) },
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
