// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Accent
import io.github.joynix28.dialer.core.AnswerStyle
import io.github.joynix28.dialer.core.AppFont
import io.github.joynix28.dialer.core.AvatarInk
import io.github.joynix28.dialer.core.AvatarShape
import io.github.joynix28.dialer.core.Backdrop
import io.github.joynix28.dialer.core.BarLabels
import io.github.joynix28.dialer.core.BarShape
import io.github.joynix28.dialer.core.BarSize
import io.github.joynix28.dialer.core.CallAvatar
import io.github.joynix28.dialer.core.CallPanel
import io.github.joynix28.dialer.core.CallScene
import io.github.joynix28.dialer.core.CardStyle
import io.github.joynix28.dialer.core.Corners
import io.github.joynix28.dialer.core.Density
import io.github.joynix28.dialer.core.FilterStyle
import io.github.joynix28.dialer.core.GlassLevel
import io.github.joynix28.dialer.core.IconInk
import io.github.joynix28.dialer.core.KeyShape
import io.github.joynix28.dialer.core.KeyWeight
import io.github.joynix28.dialer.core.KeypadSize
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.LauncherIcon
import io.github.joynix28.dialer.core.LauncherLogo
import io.github.joynix28.dialer.core.Level
import io.github.joynix28.dialer.core.Locales
import io.github.joynix28.dialer.core.NumberStyle
import io.github.joynix28.dialer.core.RingButton
import io.github.joynix28.dialer.core.RowStyle
import io.github.joynix28.dialer.core.RowSwipe
import io.github.joynix28.dialer.core.Setting
import io.github.joynix28.dialer.core.StartTab
import io.github.joynix28.dialer.core.Styles
import io.github.joynix28.dialer.core.ThemeMode
import io.github.joynix28.dialer.system.CallPicture
import io.github.joynix28.dialer.system.Launcher
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.call.CallPreview
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Avatar
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.KeypadGrid
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.Plate
import io.github.joynix28.dialer.ui.components.SectionTitle
import io.github.joynix28.dialer.ui.components.Segments
import io.github.joynix28.dialer.ui.components.SliderRow
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.components.activity
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.shine
import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.open
import io.github.joynix28.dialer.ui.theme.LocalDark
import io.github.joynix28.dialer.ui.theme.LocalLook
import io.github.joynix28.dialer.ui.theme.PersonShape
import io.github.joynix28.dialer.ui.theme.Persons
import io.github.joynix28.dialer.ui.theme.glass
import io.github.joynix28.dialer.ui.theme.glassSource
import io.github.joynix28.dialer.ui.theme.graphicsScale
import io.github.joynix28.dialer.ui.theme.homeBackdrop
import io.github.joynix28.dialer.ui.theme.rememberGlassState
import io.github.joynix28.dialer.ui.theme.rememberPowerSaving
import io.github.joynix28.dialer.ui.theme.show
import io.github.joynix28.dialer.ui.theme.turned
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Part(val title: Int) {
    STYLE(R.string.st_styles), COLOURS(R.string.colours), GLASS(R.string.st_glass), TEXT(R.string.st_text), LISTS(R.string.st_lists), KEYS(R.string.keypad), CALL(R.string.st_call), ICON(R.string.st_icon)
}

/** Everything that changes how the app looks. The picture on top is the app itself, in small. */
@Composable
fun LookPage(nav: Navigator) {
    var part by rememberSaveable { mutableStateOf(Part.STYLE) }
    val c = MaterialTheme.colorScheme
    Page(stringResource(R.string.set_look), onBack = nav::back, large = false) { p ->
        Column(Modifier.fillMaxSize().padding(top = p.calculateTopPadding())) {
            if (part != Part.ICON) Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(232.dp).clip(RoundedCornerShape(26.dp)).border(1.dp, c.outlineVariant, RoundedCornerShape(26.dp)).clearAndSetSemantics { }) {
                when (part) { Part.CALL -> CallPreview(); Part.KEYS -> Keys(); else -> HomePreview() }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Part.entries.forEach { t ->
                    val on = t == part
                    Box(
                        Modifier.clip(CircleShape).background(if (on) c.primary else c.surfaceContainerHigh).selectable(on, role = Role.Tab) { part = t }.heightIn(min = 42.dp).padding(horizontal = 17.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(stringResource(t.title), style = MaterialTheme.typography.labelLarge, color = if (on) c.onPrimary else c.onSurface, maxLines = 1) }
                }
            }
            // One scroll position per subject.
            androidx.compose.runtime.key(part) {
                GroupColumn(PaddingValues(top = 4.dp, bottom = p.calculateBottomPadding())) {
                    if (part == Part.STYLE || part == Part.GLASS) GlassCard(null)
                    when (part) {
                        Part.STYLE -> Styles()
                        Part.COLOURS -> Colours()
                        Part.GLASS -> GlassAndBar()
                        Part.TEXT -> Texts()
                        Part.LISTS -> Lists()
                        Part.KEYS -> KeysPart(nav)
                        Part.CALL -> CallPart(nav)
                        Part.ICON -> IconPart(nav)
                    }
                }
            }
        }
    }
}

/**
 * Glass, moves and pages that follow the finger: any of them can have been switched off long ago, by a
 * style or by the simple display. Says which one, and brings everything back in one touch.
 */
@Composable
internal fun GlassCard(onDismiss: (() -> Unit)?) {
    val s = Graph.settings
    val level by s.glass.flow.collectAsStateWithLifecycle()
    val calm by s.calm.flow.collectAsStateWithLifecycle()
    val contrast by s.strongContrast.flow.collectAsStateWithLifecycle()
    val swipe by s.rowSwipe.flow.collectAsStateWithLifecycle()
    val simple by s.simpleBefore.flow.collectAsStateWithLifecycle()
    val saving = rememberPowerSaving()
    val still = remember { !android.animation.ValueAnimator.areAnimatorsEnabled() }
    val strong = io.github.joynix28.dialer.ui.theme.rememberSystemContrast()
    val ours = listOfNotNull(
        R.string.ease_simple.takeIf { simple.isNotEmpty() }, R.string.glass.takeIf { level == GlassLevel.OFF }, R.string.strong_contrast.takeIf { contrast }, R.string.st_calm.takeIf { calm }, R.string.swipe_actions.takeIf { swipe == RowSwipe.ACTIONS },
    )
    val theirs = listOfNotNull(R.string.glass_by_saver.takeIf { saving }, R.string.glass_by_moves.takeIf { still }, R.string.glass_by_contrast.takeIf { strong })
    if (ours.isEmpty() && theirs.isEmpty()) return
    val c = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.extraLarge, color = c.primaryContainer, contentColor = c.onPrimaryContainer) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.glass_card), style = MaterialTheme.typography.titleMedium)
            Text((ours + theirs).map { stringResource(it) }.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
            if (ours.isNotEmpty()) Button({
                if (simple.isNotEmpty()) simple(false)
                if (s.glass.value == GlassLevel.OFF) s.glass.value = GlassLevel.MEDIUM
                s.strongContrast.value = false; s.calm.value = false; s.rowSwipe.value = RowSwipe.TABS
            }, Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text(stringResource(R.string.glass_card_go)) }
            if (onDismiss != null) TextButton(onDismiss, Modifier.fillMaxWidth()) { Text(stringResource(R.string.glass_card_no)) }
        }
    }
}

// --- The app in small

@Composable
private fun HomePreview() {
    val c = MaterialTheme.colorScheme
    val level by Graph.settings.glass.flow.collectAsStateWithLifecycle()
    val names by Graph.settings.barLabels.flow.collectAsStateWithLifecycle()
    val filters by Graph.settings.filterStyle.flow.collectAsStateWithLifecycle()
    val form by Graph.settings.barShape.flow.collectAsStateWithLifecycle()
    val look = LocalLook.current
    val glass = rememberGlassState(level)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().glassSource(glass).homeBackdrop().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(stringResource(R.string.tab_calls), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
            if (filters == FilterStyle.WORDS) Row(Modifier.padding(bottom = 7.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf(R.string.filter_all, R.string.filter_missed, R.string.filter_incoming).forEachIndexed { i, t ->
                    Text(stringResource(t), fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, color = if (i == 0) c.onPrimary else c.onSurface, modifier = Modifier.clip(CircleShape).background(if (i == 0) c.primary else c.surfaceContainer).padding(horizontal = 9.dp, vertical = 4.dp))
                }
            }
            Plate(Modifier.fillMaxWidth()) { Column {
                listOf("Léa Martin" to R.drawable.ic_call_received, "Hugo Bernard" to R.drawable.ic_call_made).forEach { (n, i) ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp + look.room / 2), verticalAlignment = Alignment.CenterVertically) {
                        if (look.photos) { Avatar(n, null, 38.dp); HSpace(12.dp) }
                        Column(Modifier.weight(1f)) {
                            Text(n, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Row(verticalAlignment = Alignment.CenterVertically) { AppIcon(i, tint = c.onSurfaceVariant, modifier = Modifier.size(13.dp)); Text(if (look.rows == RowStyle.LIGHT) " 06 12 34 56 78" else " 14:32", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
                        }
                        if (look.rows == RowStyle.LIGHT) Text("14:32", style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
                        else AppIcon(R.drawable.ic_call, tint = c.primary, modifier = Modifier.size(20.dp))
                    }
                }
            } }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(horizontal = 26.dp, vertical = 8.dp).widthIn(max = if (form == BarShape.PILL) 226.dp else 520.dp).fillMaxWidth().height(48.dp).glass(glass, 24.dp, c.surfaceContainer, c.outlineVariant, veil = (level.veil + 0.26f).coerceAtMost(0.88f)), verticalAlignment = Alignment.CenterVertically,
        ) {
            @Composable fun tab(icon: Int, label: Int, on: Boolean) = Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                AppIcon(icon, tint = if (on) c.primary else c.onSurfaceVariant, modifier = Modifier.size(19.dp))
                if (names == BarLabels.ALWAYS || names == BarLabels.SELECTED && on) Text(stringResource(label), fontSize = 9.sp, lineHeight = 11.sp, maxLines = 1, color = if (on) c.primary else c.onSurfaceVariant)
            }
            tab(R.drawable.ic_tab_calls_on, R.string.tab_calls, true)
            tab(R.drawable.ic_tab_contacts, R.string.tab_contacts, false)
            Box(Modifier.size(42.dp).clip(CircleShape).background(shine(c.primary)), contentAlignment = Alignment.Center) { AppIcon(R.drawable.ic_dialpad, tint = c.onPrimary, modifier = Modifier.size(21.dp)) }
            tab(R.drawable.ic_tab_favourites, R.string.tab_favourites, false)
            tab(R.drawable.ic_tab_settings, R.string.settings, false)
        }
    }
}

@Composable
private fun Keys() {
    val s = Graph.settings
    val size by s.keypadSize.flow.collectAsStateWithLifecycle()
    val script by s.keypadScript.flow.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().homeBackdrop(), contentAlignment = Alignment.Center) {
        KeypadGrid(43.dp * size.scale.coerceAtMost(1.06f), script, Modifier.padding(horizontal = 26.dp), keyColor = MaterialTheme.colorScheme.surfaceContainerHigh, onKey = {}, onLong = { true })
    }
}

// --- Parts

/** A whole look in one touch. Each only sets what the other parts can change afterwards. */
private class Preset(
    val name: Int, val accent: Accent, val theme: ThemeMode = ThemeMode.SYSTEM, val backdrop: Backdrop = Backdrop.GLOW, val glass: GlassLevel = GlassLevel.MEDIUM, val font: AppFont = AppFont.SYSTEM, val corners: Corners = Corners.SOFT,
    val shape: AvatarShape = AvatarShape.CIRCLE, val ink: AvatarInk = AvatarInk.PERSON, val scene: CallScene = CallScene.PERSON, val keys: KeyShape = KeyShape.PILL, val weight: KeyWeight = KeyWeight.NORMAL, val tint: Boolean = false,
    val black: Boolean = false, val density: Density = Density.NORMAL, val labels: BarLabels = BarLabels.ALWAYS,
) {
    fun apply() = Graph.settings.run {
        keep(lookBefore, Styles.KEYS)
        accentOwn.value = 0; dynamicColor.value = false
        this.accent.value = this@Preset.accent; this.theme.value = this@Preset.theme; this.backdrop.value = this@Preset.backdrop; this.glass.value = this@Preset.glass; this.font.value = this@Preset.font
        this.corners.value = this@Preset.corners; avatarShape.value = shape; avatarInk.value = ink; callScene.value = scene; keyShape.value = keys; keyWeight.value = weight; keyTint.value = tint
        pureBlack.value = black; this.density.value = this@Preset.density; barLabels.value = labels
    }
}

private val presets = listOf(
    Preset(R.string.ps_fresh, Accent.GREEN),
    Preset(R.string.ps_ocean, Accent.SKY, backdrop = Backdrop.AURORA, glass = GlassLevel.LIGHT, scene = CallScene.OCEAN, shape = AvatarShape.SQUIRCLE, keys = KeyShape.ROUND),
    Preset(R.string.ps_sunset, Accent.ORANGE, backdrop = Backdrop.MESH, glass = GlassLevel.LIGHT, scene = CallScene.SUNSET, corners = Corners.ROUND, tint = true),
    Preset(R.string.ps_candy, Accent.PINK, backdrop = Backdrop.AURORA, corners = Corners.ROUND, shape = AvatarShape.FLOWER, keys = KeyShape.ROUND, tint = true, density = Density.AIRY),
    Preset(R.string.ps_night, Accent.INDIGO, theme = ThemeMode.DARK, black = true, scene = CallScene.NIGHT, glass = GlassLevel.STRONG, weight = KeyWeight.THIN, keys = KeyShape.NONE),
    Preset(R.string.ps_paper, Accent.GRAPHITE, theme = ThemeMode.LIGHT, backdrop = Backdrop.PLAIN, glass = GlassLevel.STRONG, font = AppFont.SERIF, corners = Corners.SHARP, shape = AvatarShape.SQUARE, ink = AvatarInk.GREY, keys = KeyShape.SQUARE),
    Preset(R.string.ps_forest, Accent.MINT, backdrop = Backdrop.GLOW, scene = CallScene.FOREST, shape = AvatarShape.HEXAGON, ink = AvatarInk.ACCENT, keys = KeyShape.SQUARE),
    Preset(R.string.ps_minimal, Accent.GRAPHITE, backdrop = Backdrop.PLAIN, glass = GlassLevel.OFF, ink = AvatarInk.GREY, scene = CallScene.NIGHT, keys = KeyShape.NONE, weight = KeyWeight.THIN, density = Density.COMPACT, labels = BarLabels.NEVER),
)

@Composable
private fun ColumnScope.Styles() {
    val dark = LocalDark.current
    val c = MaterialTheme.colorScheme
    val messages = LocalMessages.current
    val ctx = LocalContext.current
    Levels()
    OwnStyles()
    SectionTitle(stringResource(R.string.st_ready))
    presets.chunked(2).forEach { l ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            l.forEach { p ->
                val a = p.accent.argb.toInt()
                val base = when { p.black -> Color.Black; p.theme == ThemeMode.DARK || p.theme == ThemeMode.SYSTEM && dark -> Color(0xFF16181D); else -> Color(0xFFF6F7F9) }
                val ink = if (base.toArgb() == 0xFFF6F7F9.toInt()) Color(0xFF14161B) else Color.White
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(22.dp * p.corners.scale.coerceAtMost(1.2f))).homeBackdrop(p.backdrop, a, base, ink == Color.White)
                        .border(1.dp, c.outlineVariant, RoundedCornerShape(22.dp * p.corners.scale.coerceAtMost(1.2f)))
                        .selectable(false, role = Role.Button) { p.apply(); messages.show(ctx.getString(R.string.st_applied, ctx.getString(p.name))) }.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy((-9).dp)) {
                        listOf("Léa Martin", "Hugo Bernard", "Inès Petit").forEach { n ->
                            Box(Modifier.size(34.dp).clip(PersonShape(p.shape)).background(base).padding(1.5.dp).clip(PersonShape(p.shape)).background(Persons.tone(n, LocalLook.current.copy(accent = a, ink = p.ink)).base))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(p.name), color = ink, style = MaterialTheme.typography.titleMedium.copy(fontFamily = familyOf(p.font)), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.size(20.dp).clip(CircleShape).background(shine(Color(a))))
                    }
                }
            }
        }
    }
    Text(stringResource(R.string.st_styles_text), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp))
}

/** How much there is to see at once: the question that comes before colours. */
@Composable
private fun Levels() {
    val s = Graph.settings
    val now by s.level.flow.collectAsStateWithLifecycle()
    Group(stringResource(R.string.lv_title)) {
        Pictures(listOf(Level.RICH to R.string.lv_rich, Level.CALM to R.string.lv_calm, Level.LIGHT to R.string.lv_light), now, { s.show(it) }, 104.dp, fill = true) { LevelPicture(it) }
        Text(
            stringResource(when (now) { Level.RICH -> R.string.lv_rich_text; Level.CALM -> R.string.lv_calm_text; Level.LIGHT -> R.string.lv_light_text }), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        )
    }
}

/** The list of calls reduced to its shapes. */
@Composable
private fun LevelPicture(l: Level) {
    val c = MaterialTheme.colorScheme
    val dark = LocalDark.current
    @Composable fun line(w: Dp, h: Dp, ink: Color) = Box(Modifier.size(w, h).clip(CircleShape).background(ink))
    Column(Modifier.fillMaxSize().homeBackdrop(Backdrop.GLOW, LocalLook.current.accent, c.background, dark, force = if (l == Level.LIGHT) 0.45f else 1f).padding(9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (l == Level.RICH) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { line(20.dp, 8.dp, c.primary); line(17.dp, 8.dp, c.surfaceContainerHighest); line(17.dp, 8.dp, c.surfaceContainerHighest) }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(if (l == Level.LIGHT) Color.Transparent else c.surfaceContainer).padding(6.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            repeat(2) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(c.primary.copy(alpha = 0.55f)))
                    Column(Modifier.weight(1f).padding(start = 5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) { line(30.dp, 4.dp, c.onSurface.copy(alpha = 0.7f)); line(18.dp, 3.dp, c.onSurfaceVariant.copy(alpha = 0.5f)) }
                    if (l == Level.RICH) Box(Modifier.size(9.dp).clip(CircleShape).background(c.primary)) else line(9.dp, 3.dp, c.onSurfaceVariant.copy(alpha = 0.6f))
                }
            }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        Box(Modifier.align(Alignment.CenterHorizontally).then(if (l == Level.LIGHT) Modifier.width(40.dp) else Modifier.fillMaxWidth()).height(11.dp).clip(CircleShape).background(c.surfaceContainerHighest), contentAlignment = Alignment.Center) { Box(Modifier.size(9.dp).clip(CircleShape).background(c.primary)) }
    }
}

/** Looks the user made: kept under a name, taken again in one touch, sent as a line of text. */
@Composable
private fun OwnStyles() {
    val ctx = LocalContext.current
    val s = Graph.settings
    val messages = LocalMessages.current
    val lines by s.ownStyles.flow.collectAsStateWithLifecycle()
    val before by s.lookBefore.flow.collectAsStateWithLifecycle()
    val mine = remember(lines) { lines.mapNotNull { l -> Styles.read(l)?.let { l to it } } }
    // 1: a name for this look, 2: one received, 3: back to the first day.
    var ask by rememberSaveable { mutableStateOf(0) }
    fun take(x: Styles.Style) { s.keep(s.lookBefore, Styles.KEYS); s.import(x.values); messages.show(ctx.getString(R.string.st_applied, x.name)) }
    fun add(x: Styles.Style) { s.ownStyles.value = (listOf(Styles.write(x)) + lines.filter { Styles.read(it)?.name != x.name }).take(30) }
    Group(stringResource(R.string.st_mine)) {
        mine.forEach { (l, x) ->
            Row(Modifier.fillMaxWidth().clickableRow { take(x) }.heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val own = x.values["accent_own"]?.toIntOrNull() ?: 0
                Box(Modifier.size(26.dp).clip(CircleShape).background(shine(Color(if (own != 0) own else (Accent.entries.firstOrNull { it.name == x.values["accent"] } ?: Accent.GREEN).argb.toInt()))))
                Text(x.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 14.dp))
                IconAction(R.drawable.ic_share, R.string.share) { ctx.open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, l), null)) }
                IconAction(R.drawable.ic_delete, R.string.delete) { s.ownStyles.value = lines - l }
            }
        }
        NavRow(stringResource(R.string.st_keep), if (mine.isEmpty()) stringResource(R.string.st_keep_text) else null, R.drawable.ic_add, chevron = false) { ask = 1 }
        NavRow(stringResource(R.string.st_paste), null, R.drawable.ic_download, chevron = false) { ask = 2 }
        if (before.isNotEmpty()) NavRow(stringResource(R.string.st_undo), null, R.drawable.ic_replay, chevron = false) { s.back(s.lookBefore) }
        NavRow(stringResource(R.string.st_reset), null, R.drawable.ic_restart, chevron = false) { ask = 3 }
    }
    when (ask) {
        1 -> TextDialog(stringResource(R.string.st_keep), "", stringResource(R.string.st_name), onDismiss = { ask = 0 }) { n ->
            ask = 0
            if (n.isNotBlank()) { add(Styles.Style(n.trim().take(40), s.export().filterKeys { it in Styles.KEYS })); messages.show(ctx.getString(R.string.st_kept, n.trim())) }
        }
        2 -> TextDialog(stringResource(R.string.st_paste), "", stringResource(R.string.st_paste_text), onDismiss = { ask = 0 }) { t ->
            ask = 0
            Styles.read(t)?.let { add(it); take(it) } ?: messages.show(ctx.getString(R.string.st_paste_bad))
        }
        3 -> ConfirmDialog(stringResource(R.string.st_reset), stringResource(R.string.st_reset_text), stringResource(R.string.st_reset_go), onDismiss = { ask = 0 }) { ask = 0; s.keep(s.lookBefore, Styles.KEYS); s.reset(Styles.KEYS) }
    }
}

private fun familyOf(f: AppFont): FontFamily = f.family?.let { FontFamily(Font(DeviceFontFamilyName(it), FontWeight.Medium)) } ?: FontFamily.Default

@Composable
private fun ColumnScope.Colours() {
    val s = Graph.settings
    val dynamic by s.dynamicColor.flow.collectAsStateWithLifecycle()
    val theme by s.theme.flow.collectAsStateWithLifecycle()
    val backdrop by s.backdrop.flow.collectAsStateWithLifecycle()
    val force by s.backdropForce.flow.collectAsStateWithLifecycle()
    val second by s.backdropSecond.flow.collectAsStateWithLifecycle()
    var free by remember { mutableStateOf(false) }
    val canDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Group(stringResource(R.string.theme)) {
        Segs(s.theme, ThemeMode.SYSTEM to R.string.theme_system, ThemeMode.LIGHT to R.string.theme_light, ThemeMode.DARK to R.string.theme_dark)
        SwitchRow(stringResource(R.string.pure_black), s.pureBlack, stringResource(R.string.pure_black_text), R.drawable.ic_bedtime, enabled = theme != ThemeMode.LIGHT)
        SwitchRow(stringResource(R.string.strong_contrast), s.strongContrast, stringResource(R.string.strong_contrast_text), R.drawable.ic_visibility)
    }
    Group(stringResource(R.string.accent_title)) {
        if (canDynamic) SwitchRow(stringResource(R.string.dynamic_colour), s.dynamicColor, stringResource(R.string.dynamic_colour_text), R.drawable.ic_swatches)
        if (!dynamic || !canDynamic) Accents()
    }
    Group(stringResource(R.string.st_background)) {
        val base = MaterialTheme.colorScheme.background
        val dark = LocalDark.current
        val accent = LocalLook.current.accent
        Pictures(listOf(Backdrop.PLAIN to R.string.st_plain, Backdrop.GLOW to R.string.st_glow, Backdrop.AURORA to R.string.st_aurora, Backdrop.MESH to R.string.st_mesh), backdrop, { s.backdrop.value = it }, 92.dp) { b ->
            Box(Modifier.fillMaxSize().homeBackdrop(b, accent, base, dark, force = force / 100f, second = second))
        }
        if (backdrop != Backdrop.PLAIN) {
            SliderRow(stringResource(R.string.st_force), force.toFloat(), 20f..180f, 15, Labels.percent(LocalContext.current, force / 100f)) { s.backdropForce.value = (it / 10).roundToInt() * 10 }
            NavRow(stringResource(R.string.st_second), stringResource(if (second == 0) R.string.st_second_auto else R.string.accent_own), R.drawable.ic_drop, chevron = false) { free = true }
            if (second != 0) NavRow(stringResource(R.string.st_second_drop), null, R.drawable.ic_replay, chevron = false) { s.backdropSecond.value = 0 }
        }
    }
    if (free) ColourDialog(if (second != 0) second else Color(LocalLook.current.accent).turned(60f).toArgb(), { free = false }) { s.backdropSecond.value = it }
}

/** Twelve colours, and any other. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Accents() {
    val s = Graph.settings
    val value by s.accent.flow.collectAsStateWithLifecycle()
    val own by s.accentOwn.flow.collectAsStateWithLifecycle()
    var free by remember { mutableStateOf(false) }
    val names = mapOf(
        Accent.GREEN to R.string.accent_green, Accent.MINT to R.string.accent_mint, Accent.SKY to R.string.accent_sky, Accent.BLUE to R.string.accent_blue, Accent.INDIGO to R.string.accent_indigo, Accent.VIOLET to R.string.accent_violet,
        Accent.PLUM to R.string.accent_plum, Accent.PINK to R.string.accent_pink, Accent.RED to R.string.accent_red, Accent.ORANGE to R.string.accent_orange, Accent.GOLD to R.string.accent_gold, Accent.GRAPHITE to R.string.accent_graphite,
    )
    val ink = MaterialTheme.colorScheme.onSurface
    @Composable fun dot(on: Boolean, name: String, fill: Brush, icon: Int? = null, onClick: () -> Unit) = Box(
        Modifier.size(45.dp).clip(CircleShape).selectable(on, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = name }, contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(41.dp).then(if (on) Modifier.border(2.5.dp, ink, CircleShape) else Modifier).padding(5.dp).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) {
            if (icon != null) AppIcon(icon, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, maxItemsInEachRow = 7) {
        Accent.entries.forEach { a -> dot(own == 0 && a == value, stringResource(names.getValue(a)), shine(Color(a.argb.toInt()))) { s.accentOwn.value = 0; s.accent.value = a } }
        dot(own != 0, stringResource(R.string.accent_own), if (own != 0) shine(Color(own)) else rainbow, R.drawable.ic_brush) { free = true }
        // Keeps the last line aligned with the first.
        androidx.compose.foundation.layout.Spacer(Modifier.size(45.dp))
    }
    if (free) ColourDialog(if (own != 0) own else value.argb.toInt(), { free = false }) { s.accentOwn.value = it }
}

private val rainbow = Brush.sweepGradient(listOf(0xFFE5484D, 0xFFE2A21D, 0xFF3FA34D, 0xFF1D8FE0, 0xFF7A52E0, 0xFFD63E9C, 0xFFE5484D).map { Color(it) })

@Composable
internal fun ColourDialog(initial: Int, onDismiss: () -> Unit, darkest: Float = 0.35f, onPick: (Int) -> Unit) {
    val first = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var hue by remember { mutableFloatStateOf(first[0]) }
    var full by remember { mutableFloatStateOf(first[1]) }
    var bright by remember { mutableFloatStateOf(first[2].coerceIn(darkest, 1f)) }
    val argb = android.graphics.Color.HSVToColor(floatArrayOf(hue, full, bright))
    // What is being typed; the sliders write it otherwise.
    var typed by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        modifier = Modifier.taps(), onDismissRequest = onDismiss, title = { Text(stringResource(R.string.accent_own)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth().height(76.dp).clip(MaterialTheme.shapes.large).background(shine(Color(argb))), contentAlignment = Alignment.Center) { AppIcon(R.drawable.ic_call, tint = Color.White, modifier = Modifier.size(34.dp)) }
                @Composable fun bar(label: Int, value: Float, range: ClosedFloatingPointRange<Float>, colours: List<Color>, onChange: (Float) -> Unit) {
                    Text(stringResource(label), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
                    Box(contentAlignment = Alignment.Center) {
                        Box(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(Brush.horizontalGradient(colours)))
                        Slider(value, { typed = null; onChange(it) }, valueRange = range, colors = androidx.compose.material3.SliderDefaults.colors(activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent, thumbColor = Color(argb)))
                    }
                }
                fun at(h: Float, s: Float, v: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)))
                bar(R.string.colour_hue, hue, 0f..359f, (0..6).map { at(it * 60f % 360f, 0.8f, 0.9f) }) { hue = it }
                bar(R.string.colour_strength, full, 0f..1f, listOf(at(hue, 0f, bright), at(hue, 1f, bright))) { full = it }
                bar(R.string.colour_light, bright, darkest..1f, listOf(at(hue, full, darkest), at(hue, full, 1f))) { bright = it }
                androidx.compose.material3.OutlinedTextField(
                    typed ?: "#%06X".format(java.util.Locale.ROOT, argb and 0xFFFFFF), { t ->
                        val hex = t.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                        typed = "#$hex"
                        if (hex.length == 6) { val v = FloatArray(3).also { android.graphics.Color.colorToHSV(0xFF000000.toInt() or hex.toInt(16), it) }; hue = v[0].coerceAtMost(359f); full = v[1]; bright = v[2].coerceIn(darkest, 1f) }
                    }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, label = { Text(stringResource(R.string.colour_code)) },
                )
            }
        },
        confirmButton = { TextButton(onClick = { onDismiss(); onPick(argb) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ColumnScope.GlassAndBar() {
    val s = Graph.settings
    Group(stringResource(R.string.glass)) {
        Segs(s.glass, GlassLevel.OFF to R.string.glass_off, GlassLevel.LIGHT to R.string.glass_light, GlassLevel.MEDIUM to R.string.glass_medium, GlassLevel.STRONG to R.string.glass_strong)
        Text(
            listOfNotNull(stringResource(R.string.glass_text), if (rememberPowerSaving()) stringResource(R.string.glass_saver) else null).joinToString("\n"),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
        )
    }
    Group(stringResource(R.string.st_bar_names)) { Segs(s.barLabels, BarLabels.ALWAYS to R.string.st_always, BarLabels.SELECTED to R.string.st_current, BarLabels.NEVER to R.string.st_never) }
    Group(stringResource(R.string.st_bar_shape)) { Segs(s.barShape, BarShape.WIDE to R.string.st_bar_wide, BarShape.PILL to R.string.st_bar_pill) }
    Group(stringResource(R.string.st_bar_size)) { Segs(s.barSize, BarSize.COMPACT to R.string.size_compact, BarSize.NORMAL to R.string.size_normal, BarSize.LARGE to R.string.size_large) }
    Group(stringResource(R.string.st_order)) { Order() }
    Group(stringResource(R.string.st_moves)) {
        SwitchRow(stringResource(R.string.back_low), s.backLow, stringResource(R.string.back_low_text), R.drawable.ic_arrow_back)
        SwitchRow(stringResource(R.string.st_calm), s.calm, stringResource(R.string.st_calm_text), R.drawable.ic_waves)
        ChoiceRow(
            stringResource(R.string.open_on), s.startTab,
            listOf(StartTab.PHONE to stringResource(R.string.tab_calls), StartTab.CONTACTS to stringResource(R.string.tab_contacts), StartTab.FAVOURITES to stringResource(R.string.tab_favourites)), icon = R.drawable.ic_bubble,
        )
    }
}

/** The three tabs that can change places. */
@Composable
private fun Order() {
    val s = Graph.settings
    val raw by s.barOrder.flow.collectAsStateWithLifecycle()
    val all = listOf("PHONE" to (R.string.tab_calls to R.drawable.ic_tab_calls), "CONTACTS" to (R.string.tab_contacts to R.drawable.ic_tab_contacts), "FAVOURITES" to (R.string.tab_favourites to R.drawable.ic_tab_favourites))
    val order = all.sortedBy { (k, _) -> raw.indexOf(k).let { if (it < 0) 9 else it } }
    fun move(i: Int, by: Int) { val l = order.map { it.first }.toMutableList(); val x = l.removeAt(i); l.add(i + by, x); s.barOrder.value = l }
    order.forEachIndexed { i, (_, what) ->
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(what.second, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(what.first), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 16.dp))
            IconAction(R.drawable.ic_expand_less, R.string.move_up, enabled = i > 0) { move(i, -1) }
            IconAction(R.drawable.ic_expand_more, R.string.move_down, enabled = i < order.lastIndex) { move(i, 1) }
        }
    }
}

@Composable
private fun ColumnScope.Texts() {
    val ctx = LocalContext.current
    val s = Graph.settings
    val font by s.font.flow.collectAsStateWithLifecycle()
    val zoom by s.textScale.flow.collectAsStateWithLifecycle()
    var sliding by remember(zoom) { mutableFloatStateOf(zoom) }
    Group(stringResource(R.string.st_font)) {
        Pictures(
            listOf(AppFont.SYSTEM to R.string.font_system, AppFont.CONDENSED to R.string.font_condensed, AppFont.LIGHT to R.string.font_light, AppFont.SERIF to R.string.font_serif, AppFont.MONO to R.string.font_mono, AppFont.HAND to R.string.font_hand),
            font, { s.font.value = it }, 62.dp,
        ) { f -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) { Text("Aa", fontSize = 26.sp, fontFamily = familyOf(f)) } }
    }
    Group(stringResource(R.string.reading)) {
        SliderRow(stringResource(R.string.text_size), sliding, 0.85f..1.6f, 14, "${(sliding * 100).roundToInt()} %", onDone = { s.textScale.value = (sliding * 20).roundToInt() / 20f }) { sliding = it }
        Text(stringResource(R.string.text_size_sample), fontSize = MaterialTheme.typography.bodyLarge.fontSize * (sliding / zoom), modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp))
        val current = remember { Locales.current(ctx) }
        ChoiceRow(stringResource(R.string.language), current, listOf("" to stringResource(R.string.language_system)) + Locales.available.map { it to Locales.displayName(it) }, icon = R.drawable.ic_globe) { if (Locales.set(ctx, s, it)) ctx.activity()?.recreate() }
        ChoiceRow(
            stringResource(R.string.number_style), s.numberStyle,
            listOf(NumberStyle.NATIONAL to stringResource(R.string.number_national), NumberStyle.INTERNATIONAL to stringResource(R.string.number_international), NumberStyle.AS_WRITTEN to stringResource(R.string.number_as_written)), icon = R.drawable.ic_dialpad,
        )
    }
}

@Composable
private fun ColumnScope.Lists() {
    val s = Graph.settings
    val shape by s.avatarShape.flow.collectAsStateWithLifecycle()
    val ink by s.avatarInk.flow.collectAsStateWithLifecycle()
    val filters by s.filterStyle.flow.collectAsStateWithLifecycle()
    val look = LocalLook.current
    Group(stringResource(R.string.st_pictures)) {
        SwitchRow(stringResource(R.string.st_photos), s.listPhotos, null, R.drawable.ic_account_circle)
        Pictures(
            listOf(AvatarShape.CIRCLE to R.string.shape_circle, AvatarShape.SQUIRCLE to R.string.shape_squircle, AvatarShape.SQUARE to R.string.shape_square, AvatarShape.FLOWER to R.string.shape_flower, AvatarShape.HEXAGON to R.string.shape_hexagon),
            shape, { s.avatarShape.value = it }, 64.dp,
        ) { k -> Centred { Face("Léa Martin", 46.dp, PersonShape(k), look.ink) } }
        Pictures(listOf(AvatarInk.PERSON to R.string.ink_person, AvatarInk.ACCENT to R.string.ink_accent, AvatarInk.GREY to R.string.ink_grey), ink, { s.avatarInk.value = it }, 64.dp) { k ->
            Centred { Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) { listOf("Léa Martin", "Hugo Bernard", "Inès Petit").forEach { Face(it, 34.dp, PersonShape(shape), k) } } }
        }
    }
    Group(stringResource(R.string.st_cards)) { Segs(s.cards, CardStyle.FILLED to R.string.st_cards_full, CardStyle.OUTLINED to R.string.st_cards_line, CardStyle.BARE to R.string.none_f) }
    Group(stringResource(R.string.st_rows)) {
        Segs(s.rowStyle, RowStyle.FULL to R.string.st_rows_full, RowStyle.LIGHT to R.string.st_rows_light)
        SwitchRow(stringResource(R.string.st_filters), filters == FilterStyle.BUTTON, stringResource(R.string.st_filters_text), R.drawable.ic_tune) { s.filterStyle.value = if (it) FilterStyle.BUTTON else FilterStyle.WORDS }
    }
    Group(stringResource(R.string.st_icons)) {
        Segs(s.iconInk, IconInk.COLOUR to R.string.st_icons_colour, IconInk.ACCENT to R.string.st_icons_accent, IconInk.PLAIN to R.string.st_icons_plain)
        SwitchRow(stringResource(R.string.st_menu), s.menuShort, stringResource(R.string.st_menu_text), R.drawable.ic_sort)
    }
    Group(stringResource(R.string.st_density)) { Segs(s.density, Density.COMPACT to R.string.st_tight, Density.NORMAL to R.string.size_normal, Density.AIRY to R.string.st_airy) }
    Group(stringResource(R.string.st_corners)) { Segs(s.corners, Corners.SHARP to R.string.st_sharp, Corners.SOFT to R.string.st_soft, Corners.ROUND to R.string.st_round) }
    Group(stringResource(R.string.st_swipe)) {
        Segs(s.rowSwipe, RowSwipe.TABS to R.string.st_swipe_tabs, RowSwipe.ACTIONS to R.string.st_swipe_actions)
        SwitchRow(stringResource(R.string.group_calls), s.groupCalls, stringResource(R.string.group_calls_text), R.drawable.ic_sort)
        SwitchRow(stringResource(R.string.tap_calls), s.tapToCall, stringResource(R.string.tap_calls_text), R.drawable.ic_bolt)
    }
}

@Composable
private fun Face(name: String, size: Dp, shape: Shape, ink: AvatarInk) =
    Box(Modifier.size(size).clip(shape).background(Persons.tone(name, LocalLook.current.copy(ink = ink)).fill), contentAlignment = Alignment.Center) { Text(name.take(1), color = Color.White, fontWeight = FontWeight.SemiBold) }

@Composable
private fun Centred(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) { content() }

@Composable
private fun ColumnScope.KeysPart(nav: Navigator) {
    val s = Graph.settings
    KeyLook()
    Group {
        SwitchRow(stringResource(R.string.key_letters), s.keyLetters, null, R.drawable.ic_font)
        SwitchRow(stringResource(R.string.key_tint), s.keyTint, null, R.drawable.ic_drop)
        NavRow(stringResource(R.string.key_more), stringResource(R.string.key_more_text), R.drawable.ic_dialpad) { nav.open(Dest.SET_KEYPAD) }
    }
}

/** Also at the top of the keypad's own page. */
@Composable
fun KeyLook() {
    val s = Graph.settings
    val shape by s.keyShape.flow.collectAsStateWithLifecycle()
    Group(stringResource(R.string.key_shape)) {
        Pictures(listOf(KeyShape.PILL to R.string.shape_pill, KeyShape.ROUND to R.string.shape_circle, KeyShape.SQUARE to R.string.shape_square, KeyShape.NONE to R.string.shape_none), shape, { s.keyShape.value = it }, 62.dp) { k ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val f = MaterialTheme.colorScheme.surfaceContainerHighest
                Box(
                    when (k) { KeyShape.PILL -> Modifier.size(62.dp, 40.dp).clip(CircleShape).background(f); KeyShape.ROUND -> Modifier.size(46.dp).clip(CircleShape).background(f); KeyShape.SQUARE -> Modifier.size(50.dp, 46.dp).clip(RoundedCornerShape(34)).background(f); KeyShape.NONE -> Modifier },
                    contentAlignment = Alignment.Center,
                ) { Text("5", fontSize = 22.sp) }
            }
        }
    }
    Group(stringResource(R.string.key_size)) { Segs(s.keypadSize, KeypadSize.COMPACT to R.string.size_compact, KeypadSize.NORMAL to R.string.size_normal, KeypadSize.LARGE to R.string.size_large) }
    Group(stringResource(R.string.key_weight)) { Segs(s.keyWeight, KeyWeight.THIN to R.string.weight_thin, KeyWeight.NORMAL to R.string.size_normal, KeyWeight.BOLD to R.string.weight_bold) }
}

@Composable
private fun ColumnScope.CallPart(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val scene by s.callScene.flow.collectAsStateWithLifecycle()
    val picture by s.callPicture.flow.collectAsStateWithLifecycle()
    val shown by s.ringButtons.flow.collectAsStateWithLifecycle()
    val look = LocalLook.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u: Uri? ->
        if (u != null) scope.launch { if (withContext(Dispatchers.IO) { CallPicture.save(ctx, u) }) s.callScene.value = CallScene.PICTURE else messages.show(ctx.getString(R.string.save_failed)) }
    }
    fun choose() = pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    Group(stringResource(R.string.st_background)) {
        Pictures(
            listOf(
                CallScene.PERSON to R.string.scene_person, CallScene.ACCENT to R.string.ink_accent, CallScene.SUNSET to R.string.ps_sunset, CallScene.OCEAN to R.string.ps_ocean, CallScene.FOREST to R.string.ps_forest, CallScene.NIGHT to R.string.ps_night,
                CallScene.PICTURE to R.string.scene_picture,
            ),
            scene, { if (it == CallScene.PICTURE && picture == 0) choose() else s.callScene.value = it }, 96.dp,
        ) { k ->
            val t = remember(k, look) { Persons.scene(k, "Léa Martin", look) }
            Box(Modifier.fillMaxSize().background(t.deep).background(Brush.linearGradient(listOf(t.left.copy(alpha = 0.7f), t.base, t.low.copy(alpha = 0.6f)))), contentAlignment = Alignment.Center) { if (k == CallScene.PICTURE) AppIcon(R.drawable.ic_picture, tint = Color.White) }
        }
        if (scene == CallScene.PICTURE) NavRow(stringResource(R.string.scene_change), null, R.drawable.ic_picture, chevron = false) { choose() }
        SwitchRow(stringResource(R.string.call_photo), s.callPhoto, stringResource(R.string.call_photo_text), R.drawable.ic_account_circle)
        SwitchRow(stringResource(R.string.call_waves), s.callWaves, stringResource(R.string.call_waves_text), R.drawable.ic_waves)
    }
    Group(stringResource(R.string.call_face)) { Segs(s.callAvatar, CallAvatar.NONE to R.string.none_f, CallAvatar.SMALL to R.string.size_small, CallAvatar.NORMAL to R.string.size_normal, CallAvatar.LARGE to R.string.size_large) }
    Group(stringResource(R.string.st_panel)) { Segs(s.callPanel, CallPanel.GLASS to R.string.st_panel_glass, CallPanel.BARE to R.string.st_panel_bare) }
    Group(stringResource(R.string.answer_with)) {
        Segs(s.answerStyle, AnswerStyle.SLIDE to R.string.answer_slide, AnswerStyle.BUTTONS to R.string.answer_buttons)
        SwitchRow(stringResource(R.string.answer_left), s.answerLeft, stringResource(R.string.answer_left_text), R.drawable.ic_swipe)
    }
    Group(stringResource(R.string.ring_buttons)) {
        listOf(RingButton.MESSAGE to (R.string.message to R.drawable.ic_message), RingButton.TEXT to (R.string.text_call to R.drawable.ic_keyboard), RingButton.REMIND to (R.string.remind_me to R.drawable.ic_schedule), RingButton.ASSISTANT to (R.string.assistant to R.drawable.ic_assistant), RingButton.SILENCE to (R.string.silence to R.drawable.ic_volume_off))
            .forEach { (b, t) -> SwitchRow(stringResource(t.first), b.name in shown, null, t.second) { on -> s.ringButtons.value = RingButton.entries.map { it.name }.filter { n -> if (n == b.name) on else n in shown } } }
    }
    Group { NavRow(stringResource(R.string.set_calls), stringResource(R.string.set_calls_text), R.drawable.ic_call) { nav.open(Dest.SET_CALLS) } }
}

/** A logo and a colour: those made for it become the icon of the app. Anything else is made in the studio. */
@Composable
private fun ColumnScope.IconPart(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val messages = LocalMessages.current
    val nowLogo by s.launcherLogo.flow.collectAsStateWithLifecycle()
    val nowColour by s.launcherIcon.flow.collectAsStateWithLifecycle()
    var logo by remember { mutableStateOf(nowLogo) }
    var colour by remember { mutableStateOf(nowColour) }

    @Composable
    fun art(l: LauncherLogo, c: LauncherIcon, side: Dp) = Box(Modifier.size(side).clip(PersonShape(AvatarShape.SQUIRCLE)), contentAlignment = Alignment.Center) {
        // An adaptive icon shows the middle two thirds of its art.
        Image(painterResource(Launcher.back(c)), null, Modifier.fillMaxSize().graphicsScale(1.5f))
        Image(painterResource(Launcher.logo(l, c == LauncherIcon.SNOW)), null, Modifier.fillMaxSize().graphicsScale(1.5f))
    }

    Group { NavRow(stringResource(R.string.icon_studio), stringResource(R.string.icon_studio_text), R.drawable.ic_palette) { nav.open(Dest.ICON_STUDIO) } }
    Group(stringResource(R.string.st_icon)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            art(logo, colour, 84.dp)
            Button(
                enabled = logo != nowLogo || colour != nowColour, modifier = Modifier.weight(1f).heightIn(min = 50.dp),
                onClick = { if (Launcher.set(ctx, logo, colour)) messages.show(ctx.getString(R.string.icon_changed)) },
            ) { Text(stringResource(R.string.icon_use), textAlign = TextAlign.Center) }
        }
        Text(stringResource(R.string.icon_text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp))
    }
    Group(stringResource(R.string.icon_logo)) {
        Pictures(
            listOf(LauncherLogo.DISC to R.string.logo_disc, LauncherLogo.HANDSET to R.string.logo_handset, LauncherLogo.WAVES to R.string.logo_waves, LauncherLogo.BUBBLE to R.string.logo_bubble, LauncherLogo.KEYPAD to R.string.keypad, LauncherLogo.DIAL to R.string.logo_dial,
                LauncherLogo.HEART to R.string.logo_heart, LauncherLogo.STAR to R.string.logo_star, LauncherLogo.CAT to R.string.logo_cat, LauncherLogo.GHOST to R.string.logo_ghost, LauncherLogo.ROCKET to R.string.logo_rocket, LauncherLogo.CROWN to R.string.logo_crown),
            logo, { logo = it }, 84.dp,
        ) { l -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { art(l, colour, 66.dp) } }
    }
    Group(stringResource(R.string.icon_colour)) {
        Pictures(
            listOf(LauncherIcon.GREEN to R.string.accent_green, LauncherIcon.BLUE to R.string.accent_blue, LauncherIcon.TEAL to R.string.ps_ocean, LauncherIcon.VIOLET to R.string.accent_violet, LauncherIcon.PINK to R.string.accent_pink,
                LauncherIcon.RED to R.string.accent_red, LauncherIcon.SUNSET to R.string.ps_sunset, LauncherIcon.GOLD to R.string.accent_gold, LauncherIcon.NIGHT to R.string.ps_night, LauncherIcon.SNOW to R.string.icon_snow),
            colour, { colour = it }, 84.dp,
        ) { c -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { art(logo, c, 66.dp) } }
    }
}

// --- Choosing

@Composable
private fun <T> Segs(setting: Setting<T>, vararg options: Pair<T, Int>) {
    val v by setting.flow.collectAsStateWithLifecycle()
    Segments(options.map { it.first to stringResource(it.second) }, v, Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) { setting.value = it }
}

/** Choices one has to see: a line of small pictures with their names. */
@Composable
internal fun <T> Pictures(options: List<Pair<T, Int>>, value: T, onPick: (T) -> Unit, height: Dp, /** They share the whole width: few of them, seen together. */ fill: Boolean = false, picture: @Composable (T) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().then(if (fill) Modifier else Modifier.horizontalScroll(rememberScrollState())).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (v, label) ->
            val on = v == value
            Column((if (fill) Modifier.weight(1f) else Modifier.width(88.dp)).clip(RoundedCornerShape(20.dp)).selectable(on, role = Role.RadioButton) { onPick(v) }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(height).border(if (on) 2.5.dp else 1.dp, if (on) c.primary else c.outlineVariant, RoundedCornerShape(18.dp)).padding(if (on) 4.dp else 0.dp).clip(RoundedCornerShape(if (on) 14.dp else 18.dp))) { picture(v) }
                Text(
                    stringResource(label), style = MaterialTheme.typography.labelMedium, color = if (on) c.primary else c.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                )
            }
        }
    }
}
