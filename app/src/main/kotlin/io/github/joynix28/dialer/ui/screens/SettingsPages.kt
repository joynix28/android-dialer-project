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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.joynix28.dialer.BuildConfig
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Accent
import io.github.joynix28.dialer.core.AnswerStyle
import io.github.joynix28.dialer.core.CallerIdMode
import io.github.joynix28.dialer.core.FloatingMode
import io.github.joynix28.dialer.core.GlassLevel
import io.github.joynix28.dialer.core.IncomingStyle
import io.github.joynix28.dialer.core.KeyBuzz
import io.github.joynix28.dialer.core.KeySound
import io.github.joynix28.dialer.core.KeypadScript
import io.github.joynix28.dialer.core.KeypadSize
import io.github.joynix28.dialer.core.Locales
import io.github.joynix28.dialer.core.LockInfo
import io.github.joynix28.dialer.core.Louder
import io.github.joynix28.dialer.core.NumberStyle
import io.github.joynix28.dialer.core.RowSwipe
import io.github.joynix28.dialer.core.StartTab
import io.github.joynix28.dialer.core.ThemeMode
import io.github.joynix28.dialer.data.Backup
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.InfoRow
import io.github.joynix28.dialer.ui.components.KeypadGrid
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.NoInternetRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.SliderRow
import io.github.joynix28.dialer.ui.components.SwitchRow
import io.github.joynix28.dialer.ui.components.activity
import io.github.joynix28.dialer.ui.components.rememberKeyTones
import io.github.joynix28.dialer.ui.components.rememberShizuku
import io.github.joynix28.dialer.ui.open
import io.github.joynix28.dialer.ui.theme.glass
import io.github.joynix28.dialer.ui.theme.glassSource
import io.github.joynix28.dialer.ui.theme.rememberGlassState
import io.github.joynix28.dialer.ui.theme.rememberPowerSaving
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun KeypadSettingsPage(nav: Navigator) {
    val s = Graph.settings
    val size by s.keypadSize.flow.collectAsStateWithLifecycle()
    val script by s.keypadScript.flow.collectAsStateWithLifecycle()
    val tones = rememberKeyTones()
    Page(stringResource(R.string.keypad), onBack = nav::back) { p ->
        GroupColumn(p) {
            Group { KeypadGrid(48.dp * size.scale, script, Modifier.padding(horizontal = 20.dp, vertical = 10.dp), keyColor = MaterialTheme.colorScheme.surfaceContainerHigh, onKey = { tones.play(it) }, onLong = { false }) }
            KeyLook()
            Group(stringResource(R.string.key_feel)) {
                ChoiceRow(
                    stringResource(R.string.second_alphabet), s.keypadScript,
                    listOf(
                        KeypadScript.AUTO to stringResource(R.string.script_auto), KeypadScript.LATIN to stringResource(R.string.none), KeypadScript.GREEK to "Ελληνικά",
                        KeypadScript.CYRILLIC to "Кириллица", KeypadScript.HEBREW to "עברית", KeypadScript.ARABIC to "العربية",
                    ),
                    stringResource(R.string.second_alphabet_text),
                )
                ChoiceRow(stringResource(R.string.key_tones), s.keySound, listOf(KeySound.TONES to stringResource(R.string.sound_tones), KeySound.CLICK to stringResource(R.string.sound_click), KeySound.NONE to stringResource(R.string.none)))
                ChoiceRow(
                    stringResource(R.string.key_haptics), s.keyBuzz,
                    listOf(KeyBuzz.OFF to stringResource(R.string.none_f), KeyBuzz.LIGHT to stringResource(R.string.buzz_light), KeyBuzz.NORMAL to stringResource(R.string.size_normal), KeyBuzz.STRONG to stringResource(R.string.buzz_strong)),
                )
                SwitchRow(stringResource(R.string.key_letters), s.keyLetters)
                SwitchRow(stringResource(R.string.key_tint), s.keyTint)
                SwitchRow(stringResource(R.string.keypad_at_start), s.keypadOpen, stringResource(R.string.keypad_at_start_text))
                SwitchRow(stringResource(R.string.keypad_full), s.keypadFull, stringResource(R.string.keypad_full_text))
            }
            Group { NavRow(stringResource(R.string.speed_dial), stringResource(R.string.speed_dial_text), R.drawable.ic_speed_dial) { nav.open(Dest.SPEED_DIAL) } }
        }
    }
}

@Composable
fun CallSettingsPage(nav: Navigator) {
    val ctx = LocalContext.current
    val s = Graph.settings
    val swipe by s.rowSwipe.flow.collectAsStateWithLifecycle()
    val floating by s.floating.flow.collectAsStateWithLifecycle()
    val shizuku = rememberShizuku()
    Page(stringResource(R.string.set_calls), onBack = nav::back) { p ->
        GroupColumn(p) {
            Group(stringResource(R.string.incoming_calls)) {
                ChoiceRow(stringResource(R.string.answer_with), s.answerStyle, listOf(AnswerStyle.SLIDE to stringResource(R.string.answer_slide), AnswerStyle.BUTTONS to stringResource(R.string.answer_buttons)), icon = R.drawable.ic_call)
                ChoiceRow(
                    stringResource(R.string.while_using), s.incomingStyle,
                    listOf(IncomingStyle.FULL_SCREEN to stringResource(R.string.style_full), IncomingStyle.BANNER to stringResource(R.string.style_banner)), stringResource(R.string.while_using_text), R.drawable.ic_notifications,
                )
                ChoiceRow(
                    stringResource(R.string.lock_info), s.lockInfo,
                    listOf(LockInfo.ALL to stringResource(R.string.lock_all), LockInfo.NAME to stringResource(R.string.lock_name), LockInfo.NOTHING to stringResource(R.string.lock_nothing)), stringResource(R.string.lock_info_text), R.drawable.ic_lock,
                )
                NavRow(stringResource(R.string.set_replies), stringResource(R.string.set_replies_text), R.drawable.ic_message) { nav.open(Dest.SET_REPLIES) }
                NavRow(stringResource(R.string.set_ring), stringResource(R.string.set_ring_text), R.drawable.ic_music) { nav.open(Dest.SET_RING) }
                NavRow(stringResource(R.string.hold_page), stringResource(R.string.hold_short), R.drawable.ic_pause) { nav.open(Dest.SET_HOLD) }
                SwitchRow(stringResource(R.string.flip_silence), s.flipToSilence, stringResource(R.string.flip_silence_text), R.drawable.ic_screen_rotation)
                SwitchRow(stringResource(R.string.pocket_mode), s.pocketMode, stringResource(R.string.pocket_mode_text), R.drawable.ic_touch_app)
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
                SwitchRow(stringResource(R.string.vibrate_end), s.vibrateOnEnd, null, R.drawable.ic_call_end)
                ChoiceRow(
                    stringResource(R.string.louder), s.louder, listOf(Louder.OFF to stringResource(R.string.louder_off), Louder.LITTLE to stringResource(R.string.louder_little), Louder.MORE to stringResource(R.string.louder_more)),
                    stringResource(if (shizuku == ShizukuWatch.State.READY) R.string.louder_text else R.string.louder_text_without), R.drawable.ic_volume_up,
                )
                io.github.joynix28.dialer.voice.Lab.Row(nav)
                SwitchRow(stringResource(R.string.after_call), s.afterCallCard, stringResource(R.string.after_call_text), R.drawable.ic_note)
                NavRow(stringResource(R.string.power_button), stringResource(R.string.power_button_text), R.drawable.ic_accessibility) { ctx.open(Intent(SystemSettings.ACTION_ACCESSIBILITY_SETTINGS)) }
            }
            Group(stringResource(R.string.outgoing_calls)) {
                ChoiceRow(
                    stringResource(R.string.caller_id), s.callerId,
                    listOf(CallerIdMode.NETWORK to stringResource(R.string.caller_id_network), CallerIdMode.SHOW to stringResource(R.string.caller_id_show), CallerIdMode.HIDE to stringResource(R.string.caller_id_hide)),
                    icon = R.drawable.ic_visibility_off,
                )
                SwitchRow(stringResource(R.string.confirm_calls), s.confirmCall, stringResource(R.string.confirm_calls_text), R.drawable.ic_check)
                if (Graph.sims.countryIso == "FR") SwitchRow(stringResource(R.string.warn_premium), s.warnPremium, stringResource(R.string.warn_premium_text), R.drawable.ic_euro)
            }
            Group(stringResource(R.string.call_list)) {
                SwitchRow(stringResource(R.string.tap_calls), s.tapToCall, stringResource(R.string.tap_calls_text), R.drawable.ic_bolt)
                SwitchRow(stringResource(R.string.swipe_actions), swipe == RowSwipe.ACTIONS, stringResource(R.string.swipe_actions_text), R.drawable.ic_swipe) { s.rowSwipe.value = if (it) RowSwipe.ACTIONS else RowSwipe.TABS }
                SwitchRow(stringResource(R.string.group_calls), s.groupCalls, stringResource(R.string.group_calls_text), R.drawable.ic_sort)
            }
        }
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
                NavRow(stringResource(R.string.backup), stringResource(R.string.backup_text), R.drawable.ic_upload, chevron = false) { save.launch("telephone-${LocalDate.now()}.json") }
                NavRow(stringResource(R.string.restore), stringResource(R.string.restore_text), R.drawable.ic_download, chevron = false) { load.launch(arrayOf("application/json", "application/octet-stream", "text/*")) }
            }
            Text(
                stringResource(R.string.backup_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

const val PROJECT_URL = "https://github.com/joynix28/yet-another-dialer"

@Composable
fun AboutPage(nav: Navigator) {
    val ctx = LocalContext.current
    fun web(u: String) = ctx.open(Intent(Intent.ACTION_VIEW, Uri.parse(u)))
    Page(stringResource(R.string.about), onBack = nav::back) { p ->
        GroupColumn(p) {
            Group {
                InfoRow(stringResource(R.string.app_name), stringResource(R.string.version_n, BuildConfig.VERSION_NAME), R.drawable.ic_call)
                NavRow(stringResource(R.string.updates), stringResource(R.string.updates_text), R.drawable.ic_download) { nav.open(Dest.UPDATES) }
                // Attribution required by the additional term in NOTICE: forks must keep this line.
                NavRow(stringResource(R.string.created_by), "github.com/joynix28", R.drawable.ic_favorite) { web("https://github.com/joynix28") }
                NavRow(stringResource(R.string.source_code), PROJECT_URL.removePrefix("https://"), R.drawable.ic_code) { web(PROJECT_URL) }
                NavRow(stringResource(R.string.report_bug), null, R.drawable.ic_bug_report) { web("$PROJECT_URL/issues") }
                NoInternetRow()
                InfoRow(stringResource(R.string.privacy), stringResource(R.string.privacy_text), R.drawable.ic_lock)
            }
            Group(stringResource(R.string.licence)) {
                InfoRow("GPL-3.0-or-later", stringResource(R.string.licence_text), R.drawable.ic_verified)
                NavRow(stringResource(R.string.licence_read), null, chevron = true) { web("https://www.gnu.org/licenses/gpl-3.0.html") }
            }
            Group(stringResource(R.string.thanks)) {
                NavRow("Joynix Androcord", stringResource(R.string.thanks_androcord)) { web("https://github.com/joynix28/joynix-androcord") }
                NavRow("VoiceMaude", stringResource(R.string.thanks_voicemaude)) { web("https://github.com/joynix28/VoiceMaude") }
                NavRow("Phosphor Icons", "MIT") { web("https://github.com/phosphor-icons/core") }
                NavRow("Shizuku", "RikkaApps, Apache-2.0") { web("https://github.com/RikkaApps/Shizuku-API") }
                NavRow("libadb-android", "Muntashir Al-Islam, GPL-3.0-or-later / Apache-2.0") { web("https://github.com/MuntashirAkon/libadb-android") }
                NavRow("Liquid-Glass-Android, liquid-glass", "QWEA0, nikdelvin, MIT") { web("https://github.com/QWEA0/Liquid-Glass-Android") }
                NavRow("PrismalAGSL", "Saurav Sajeev, MIT") { web("https://github.com/styropyr0/PrismalAGSL") }
                NavRow("numeros-fr", "pdg-yns, MIT. Arcep, Licence Ouverte") { web("https://github.com/pdg-yns/numeros-fr") }
                NavRow(stringResource(R.string.thanks_ideas), "One Dialer, NeonDialer, Dial, Diller, RPhone, NovaDial, Fossify Phone, Saracroche", chevron = false) { web("$PROJECT_URL#credits") }
            }
        }
    }
}
