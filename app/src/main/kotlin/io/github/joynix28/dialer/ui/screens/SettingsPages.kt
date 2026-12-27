// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as SystemSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.BuildConfig
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Accent
import io.github.joynix28.dialer.core.AnswerStyle
import io.github.joynix28.dialer.core.CallerIdMode
import io.github.joynix28.dialer.core.FloatingMode
import io.github.joynix28.dialer.core.IncomingStyle
import io.github.joynix28.dialer.core.KeypadScript
import io.github.joynix28.dialer.core.KeypadSize
import io.github.joynix28.dialer.core.Locales
import io.github.joynix28.dialer.core.StartTab
import io.github.joynix28.dialer.core.ThemeMode
import io.github.joynix28.dialer.data.Backup
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.KeypadGrid
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.SliderRow
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.TextDialog
import io.github.joynix28.dialer.ui.components.activity
import io.github.joynix28.dialer.ui.components.rememberKeyTones
import io.github.joynix28.dialer.ui.open
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun LookPage(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val dynamic by s.dynamicColor.flow.collectAsStateWithLifecycle()
    val theme by s.theme.flow.collectAsStateWithLifecycle()
    val accent by s.accent.flow.collectAsStateWithLifecycle()
    val zoom by s.textScale.flow.collectAsStateWithLifecycle()
    var sliding by remember(zoom) { mutableFloatStateOf(zoom) }
    val canDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Page(stringResource(R.string.set_look), onBack = nav::back) { p ->
        GroupColumn(p) {
            Group(stringResource(R.string.colours)) {
                ChoiceRow(
                    stringResource(R.string.theme), s.theme,
                    listOf(ThemeMode.SYSTEM to stringResource(R.string.theme_system), ThemeMode.LIGHT to stringResource(R.string.theme_light), ThemeMode.DARK to stringResource(R.string.theme_dark)),
                )
                if (canDynamic) SwitchRow(stringResource(R.string.dynamic_colour), s.dynamicColor, stringResource(R.string.dynamic_colour_text))
                if (!dynamic || !canDynamic) Accents(accent) { s.accent.value = it }
                SwitchRow(stringResource(R.string.pure_black), s.pureBlack, stringResource(R.string.pure_black_text), enabled = theme != ThemeMode.LIGHT)
                if (canDynamic) SwitchRow(stringResource(R.string.glass), s.glass, stringResource(R.string.glass_text))
            }
            Group(stringResource(R.string.reading)) {
                SliderRow(stringResource(R.string.text_size), sliding, 0.85f..1.6f, 14, "${(sliding * 100).roundToInt()} %", onDone = { s.textScale.value = (sliding * 20).roundToInt() / 20f }) { sliding = it }
                Text(
                    stringResource(R.string.text_size_sample), fontSize = MaterialTheme.typography.bodyLarge.fontSize * (sliding / zoom),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                )
                val current = remember { Locales.current(ctx) }
                ChoiceRow(stringResource(R.string.language), current, listOf("" to stringResource(R.string.language_system)) + Locales.available.map { it to Locales.displayName(it) }) {
                    if (Locales.set(ctx, s, it)) ctx.activity()?.recreate()
                }
            }
            Group(stringResource(R.string.start_page)) {
                ChoiceRow(
                    stringResource(R.string.open_on), s.startTab,
                    listOf(StartTab.PHONE to stringResource(R.string.tab_calls), StartTab.CONTACTS to stringResource(R.string.tab_contacts), StartTab.FAVOURITES to stringResource(R.string.tab_favourites)),
                )
            }
        }
    }
}

@Composable
private fun Accents(value: Accent, onPick: (Accent) -> Unit) {
    val names = mapOf(
        Accent.BLUE to R.string.accent_blue, Accent.GREEN to R.string.accent_green, Accent.ORANGE to R.string.accent_orange,
        Accent.PINK to R.string.accent_pink, Accent.VIOLET to R.string.accent_violet, Accent.GRAPHITE to R.string.accent_graphite,
    )
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Accent.entries.forEach { a ->
            val name = stringResource(names.getValue(a))
            val on = a == value
            Box(
                Modifier.size(48.dp).clip(CircleShape).selectable(on, role = Role.RadioButton) { onPick(a) }.semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(38.dp).then(if (on) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier).padding(5.dp)
                        .clip(CircleShape).background(Color(a.argb.toInt())),
                )
            }
        }
    }
}

@Composable
fun KeypadSettingsPage(nav: Navigator) {
    val s = Graph.settings
    val size by s.keypadSize.flow.collectAsStateWithLifecycle()
    val script by s.keypadScript.flow.collectAsStateWithLifecycle()
    val tones = rememberKeyTones()
    Page(stringResource(R.string.keypad), onBack = nav::back) { p ->
        GroupColumn(p) {
            Group { KeypadGrid(48.dp * size.scale, script, Modifier.padding(horizontal = 20.dp, vertical = 10.dp), onKey = { tones.play(it) }, onLong = { false }) }
            Group {
                ChoiceRow(
                    stringResource(R.string.key_size), s.keypadSize,
                    listOf(KeypadSize.COMPACT to stringResource(R.string.size_compact), KeypadSize.NORMAL to stringResource(R.string.size_normal), KeypadSize.LARGE to stringResource(R.string.size_large)),
                )
                ChoiceRow(
                    stringResource(R.string.second_alphabet), s.keypadScript,
                    listOf(
                        KeypadScript.AUTO to stringResource(R.string.script_auto), KeypadScript.LATIN to stringResource(R.string.none), KeypadScript.GREEK to "Ελληνικά",
                        KeypadScript.CYRILLIC to "Кириллица", KeypadScript.HEBREW to "עברית", KeypadScript.ARABIC to "العربية",
                    ),
                    stringResource(R.string.second_alphabet_text),
                )
                SwitchRow(stringResource(R.string.key_tones), s.keypadTones)
                SwitchRow(stringResource(R.string.key_haptics), s.keypadHaptics)
                SwitchRow(stringResource(R.string.keypad_at_start), s.keypadOpen, stringResource(R.string.keypad_at_start_text))
            }
            Group { NavRow(stringResource(R.string.speed_dial), stringResource(R.string.speed_dial_text), R.drawable.ic_speed_dial) { nav.open(Dest.SPEED_DIAL) } }
        }
    }
}

@Composable
fun CallSettingsPage(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val floating by s.floating.flow.collectAsStateWithLifecycle()
    var replies by rememberSaveable { mutableStateOf(false) }
    Page(stringResource(R.string.set_calls), onBack = nav::back) { p ->
        GroupColumn(p) {
            Group(stringResource(R.string.incoming_calls)) {
                ChoiceRow(
                    stringResource(R.string.while_using), s.incomingStyle,
                    listOf(IncomingStyle.FULL_SCREEN to stringResource(R.string.style_full), IncomingStyle.BANNER to stringResource(R.string.style_banner)), stringResource(R.string.while_using_text),
                )
                ChoiceRow(stringResource(R.string.answer_with), s.answerStyle, listOf(AnswerStyle.SLIDE to stringResource(R.string.answer_slide), AnswerStyle.BUTTONS to stringResource(R.string.answer_buttons)))
                NavRow(stringResource(R.string.quick_replies), stringResource(R.string.quick_replies_text), R.drawable.ic_message) { replies = true }
                SwitchRow(stringResource(R.string.flip_silence), s.flipToSilence, stringResource(R.string.flip_silence_text), R.drawable.ic_screen_rotation)
                SwitchRow(stringResource(R.string.pocket_mode), s.pocketMode, stringResource(R.string.pocket_mode_text), R.drawable.ic_lock)
                SwitchRow(stringResource(R.string.flash_ring), s.flashOnRing, null, R.drawable.ic_flash_on)
                SwitchRow(stringResource(R.string.speak_caller), s.speakCaller, stringResource(R.string.speak_caller_help), R.drawable.ic_voice)
                NavRow(stringResource(R.string.ringtone), stringResource(R.string.ringtone_text), R.drawable.ic_notifications) { ctx.open(Intent(SystemSettings.ACTION_SOUND_SETTINGS)) }
            }
            Group(stringResource(R.string.during_calls)) {
                ChoiceRow(
                    stringResource(R.string.floating), floating,
                    listOf(FloatingMode.PIP to stringResource(R.string.floating_pip), FloatingMode.BUBBLE to stringResource(R.string.floating_bubble), FloatingMode.OFF to stringResource(R.string.floating_off)),
                    stringResource(R.string.floating_text), R.drawable.ic_pip,
                ) { m ->
                    s.floating.value = m
                    if (m == FloatingMode.BUBBLE && !SystemSettings.canDrawOverlays(ctx)) ctx.open(Health.overlayIntent(ctx))
                }
                if (floating == FloatingMode.BUBBLE && !SystemSettings.canDrawOverlays(ctx)) {
                    NavRow(stringResource(R.string.overlay_missing), stringResource(R.string.overlay_missing_text), R.drawable.ic_layers, danger = true) { ctx.open(Health.overlayIntent(ctx)) }
                }
                SwitchRow(stringResource(R.string.proximity), s.proximity, stringResource(R.string.proximity_text), R.drawable.ic_earpiece)
                SwitchRow(stringResource(R.string.vibrate_answer), s.vibrateOnAnswer, null, R.drawable.ic_vibration)
                SwitchRow(stringResource(R.string.vibrate_end), s.vibrateOnEnd)
                SwitchRow(stringResource(R.string.after_call), s.afterCallCard, stringResource(R.string.after_call_text), R.drawable.ic_note)
            }
            Group(stringResource(R.string.outgoing_calls)) {
                ChoiceRow(
                    stringResource(R.string.caller_id), s.callerId,
                    listOf(CallerIdMode.NETWORK to stringResource(R.string.caller_id_network), CallerIdMode.SHOW to stringResource(R.string.caller_id_show), CallerIdMode.HIDE to stringResource(R.string.caller_id_hide)),
                    icon = R.drawable.ic_visibility_off,
                )
                SwitchRow(stringResource(R.string.confirm_calls), s.confirmCall, stringResource(R.string.confirm_calls_text), R.drawable.ic_touch_app)
            }
            Group(stringResource(R.string.call_list)) {
                SwitchRow(stringResource(R.string.tap_calls), s.tapToCall, stringResource(R.string.tap_calls_text), R.drawable.ic_call)
                SwitchRow(stringResource(R.string.group_calls), s.groupCalls, stringResource(R.string.group_calls_text), R.drawable.ic_sort)
            }
        }
    }
    if (replies) {
        val list by s.quickReplies.flow.collectAsStateWithLifecycle()
        TextDialog(
            stringResource(R.string.quick_replies), list.ifEmpty { defaultReplies() }.joinToString("\n"), stringResource(R.string.one_per_line), { replies = false }, multiline = true,
        ) { v -> s.quickReplies.value = v.lines().map { it.trim() }.filter { it.isNotEmpty() }.take(8) }
    }
}

@Composable
fun defaultReplies(): List<String> = listOf(R.string.reply_1, R.string.reply_2, R.string.reply_3, R.string.reply_4).map { stringResource(it) }

@Composable
fun BackupPage(nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u: Uri? ->
        if (u != null) scope.launch { messages.show(ctx.getString(if (Backup.write(ctx, u)) R.string.backup_done else R.string.save_failed)) }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? ->
        if (u != null) scope.launch { messages.show(ctx.getString(if (Backup.read(ctx, u)) R.string.restore_done else R.string.restore_failed)) }
    }
    Page(stringResource(R.string.set_backup), onBack = nav::back) { p ->
        GroupColumn(p) {
            Group {
                NavRow(stringResource(R.string.backup), stringResource(R.string.backup_text), R.drawable.ic_upload, chevron = false) { save.launch("joynix-phone-${LocalDate.now()}.json") }
                NavRow(stringResource(R.string.restore), stringResource(R.string.restore_text), R.drawable.ic_download, chevron = false) { load.launch(arrayOf("application/json", "application/octet-stream", "text/*")) }
            }
            Text(
                stringResource(R.string.backup_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

const val PROJECT_URL = "https://github.com/joynix28/android-dialer-project"

@Composable
fun AboutPage(nav: Navigator) {
    val ctx = LocalContext.current
    fun web(u: String) = ctx.open(Intent(Intent.ACTION_VIEW, Uri.parse(u)))
    Page(stringResource(R.string.about), onBack = nav::back) { p ->
        GroupColumn(p) {
            Group {
                InfoRow(stringResource(R.string.app_name), stringResource(R.string.version_n, BuildConfig.VERSION_NAME), R.drawable.ic_call)
                // Attribution required by the additional term in NOTICE: forks must keep this line.
                NavRow(stringResource(R.string.created_by), "github.com/joynix28", R.drawable.ic_favorite) { web("https://github.com/joynix28") }
                NavRow(stringResource(R.string.source_code), PROJECT_URL.removePrefix("https://"), R.drawable.ic_code) { web(PROJECT_URL) }
                NavRow(stringResource(R.string.report_bug), null, R.drawable.ic_bug_report) { web("$PROJECT_URL/issues") }
                InfoRow(stringResource(R.string.privacy), stringResource(R.string.privacy_text), R.drawable.ic_lock)
            }
            Group(stringResource(R.string.licence)) {
                InfoRow("GPL-3.0-or-later", stringResource(R.string.licence_text), R.drawable.ic_verified)
                NavRow(stringResource(R.string.licence_read), null, chevron = true) { web("https://www.gnu.org/licenses/gpl-3.0.html") }
            }
            Group(stringResource(R.string.thanks)) {
                NavRow("Joynix Androcord", stringResource(R.string.thanks_androcord)) { web("https://github.com/joynix28/joynix-androcord") }
                NavRow("Material Symbols", "Google, Apache-2.0") { web("https://github.com/google/material-design-icons") }
                NavRow("Shizuku", "RikkaApps, Apache-2.0") { web("https://github.com/RikkaApps/Shizuku-API") }
                NavRow("libadb-android", "Muntashir Al-Islam, GPL-3.0-or-later / Apache-2.0") { web("https://github.com/MuntashirAkon/libadb-android") }
                NavRow(stringResource(R.string.thanks_ideas), "One Dialer, NeonDialer, Dial, Diller, RPhone, Liquid-Glass-Android, NovaDial, Fossify Phone, Saracroche", chevron = false) { web("$PROJECT_URL#credits") }
            }
        }
    }
}
