// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui

import androidx.compose.runtime.Composable
import io.github.joynix28.dialer.ui.screens.AboutPage
import io.github.joynix28.dialer.ui.screens.AppCallsPage
import io.github.joynix28.dialer.ui.screens.CopyPage
import io.github.joynix28.dialer.ui.screens.LocalEarPage
import io.github.joynix28.dialer.ui.screens.AiPage
import io.github.joynix28.dialer.ui.screens.AssistantPage
import io.github.joynix28.dialer.ui.screens.BackupPage
import io.github.joynix28.dialer.ui.screens.CallSettingsPage
import io.github.joynix28.dialer.ui.screens.CodesPage
import io.github.joynix28.dialer.ui.screens.ContactPage
import io.github.joynix28.dialer.ui.screens.DeadPage
import io.github.joynix28.dialer.ui.screens.DeskNumbersPage
import io.github.joynix28.dialer.ui.screens.DeskPage
import io.github.joynix28.dialer.ui.screens.DeskPlanPage
import io.github.joynix28.dialer.ui.screens.DeskSoundPage
import io.github.joynix28.dialer.ui.screens.DeskStepPage
import io.github.joynix28.dialer.ui.screens.DeskTryPage
import io.github.joynix28.dialer.ui.screens.DeskVoicePage
import io.github.joynix28.dialer.ui.screens.HoldPage
import io.github.joynix28.dialer.ui.screens.EasePage
import io.github.joynix28.dialer.ui.screens.EditContactPage
import io.github.joynix28.dialer.ui.screens.FilteredPage
import io.github.joynix28.dialer.ui.screens.HealthPage
import io.github.joynix28.dialer.ui.screens.HistoryPage
import io.github.joynix28.dialer.ui.screens.IconStudio
import io.github.joynix28.dialer.ui.screens.KeypadSettingsPage
import io.github.joynix28.dialer.ui.screens.LanguagesPage
import io.github.joynix28.dialer.ui.screens.ListsPage
import io.github.joynix28.dialer.ui.screens.LookPage
import io.github.joynix28.dialer.ui.screens.NetworkPage
import io.github.joynix28.dialer.ui.screens.NumberPage
import io.github.joynix28.dialer.ui.screens.OwnLinkPage
import io.github.joynix28.dialer.ui.screens.PLAY_NOW
import io.github.joynix28.dialer.ui.screens.PickContactPage
import io.github.joynix28.dialer.ui.screens.ProtectionPage
import io.github.joynix28.dialer.ui.screens.RecorderPage
import io.github.joynix28.dialer.ui.screens.RecordingsPage
import io.github.joynix28.dialer.ui.screens.RepliesPage
import io.github.joynix28.dialer.ui.screens.RingPage
import io.github.joynix28.dialer.ui.screens.RulesPage
import io.github.joynix28.dialer.ui.screens.ShizukuPage
import io.github.joynix28.dialer.ui.screens.SpeedDialPage
import io.github.joynix28.dialer.ui.screens.SummaryPage
import io.github.joynix28.dialer.ui.screens.TestsPage
import io.github.joynix28.dialer.ui.screens.TextPage
import io.github.joynix28.dialer.ui.screens.TransferPage
import io.github.joynix28.dialer.ui.screens.TwinsPage
import io.github.joynix28.dialer.ui.screens.UpdatePage
import io.github.joynix28.dialer.ui.screens.WidgetsPage

@Composable
fun Pages(route: Route, nav: Navigator) = when (route.dest) {
    Dest.CONTACT -> ContactPage(route.arg.toLongOrNull() ?: -1, nav)
    Dest.NUMBER -> NumberPage(route.arg, nav)
    Dest.HISTORY -> HistoryPage(route.arg, nav)
    Dest.EDIT_CONTACT -> EditContactPage(route.arg, nav)
    Dest.PICK_CONTACT -> PickContactPage(route.arg, nav)
    Dest.SPEED_DIAL -> SpeedDialPage(route.arg, nav)
    Dest.RECORDINGS -> RecordingsPage(nav)
    Dest.SET_APPS -> AppCallsPage(nav)
    Dest.SET_COPY -> CopyPage(nav)
    Dest.SET_EAR -> LocalEarPage(nav)
    Dest.MESSAGES -> RecordingsPage(nav, messages = true, first = route.arg.removePrefix(PLAY_NOW), at = route.arg.startsWith(PLAY_NOW))
    Dest.DESK -> DeskPage(nav)
    Dest.DESK_PLAN -> DeskPlanPage(route.arg.toIntOrNull() ?: -1, nav)
    Dest.DESK_NUMBERS -> DeskNumbersPage(route.arg, nav)
    Dest.DESK_STEP -> DeskStepPage(route.arg, nav)
    Dest.DESK_SOUND -> DeskSoundPage(route.arg, nav)
    Dest.DESK_VOICE -> DeskVoicePage(nav)
    Dest.SET_HOLD -> HoldPage(nav)
    Dest.DESK_TRY -> DeskTryPage(route.arg.toIntOrNull() ?: -1, nav)
    Dest.PROTECTION -> ProtectionPage(nav)
    Dest.RULES -> RulesPage(nav)
    Dest.LISTS -> ListsPage(nav)
    Dest.FILTERED -> FilteredPage(nav)
    Dest.HEALTH -> HealthPage(nav)
    Dest.NETWORK -> NetworkPage(nav)
    Dest.CODES -> CodesPage(nav)
    Dest.SET_LOOK -> LookPage(nav)
    Dest.SET_KEYPAD -> KeypadSettingsPage(nav)
    Dest.SET_CALLS -> CallSettingsPage(nav)
    Dest.SET_RECORDING -> RecorderPage(nav)
    Dest.SET_ADB -> OwnLinkPage(nav::back) { nav.open(Dest.CONSOLE) }
    Dest.SET_BACKUP -> BackupPage(nav)
    Dest.ABOUT -> AboutPage(nav)
    Dest.TRANSFER -> TransferPage(route.arg, nav)
    Dest.SET_RING -> RingPage(nav)
    Dest.SET_REPLIES -> RepliesPage(nav)
    Dest.SET_AI -> AiPage(nav)
    Dest.SET_ASSISTANT -> AssistantPage(nav)
    Dest.SET_TEXT -> TextPage(nav)
    Dest.LANGUAGES -> LanguagesPage(nav)
    Dest.DEMO -> io.github.joynix28.dialer.ui.call.AssistantDemo(nav::back)
    Dest.SUMMARY -> SummaryPage(route.arg, nav)
    Dest.TESTS -> TestsPage(nav)
    Dest.DEAD -> DeadPage(nav)
    Dest.UPDATES -> UpdatePage(nav)
    Dest.ICON_STUDIO -> IconStudio(nav)
    Dest.WIDGETS -> WidgetsPage(nav)
    Dest.TWINS -> TwinsPage(nav)
    Dest.SHIZUKU -> ShizukuPage(nav)
    Dest.CONSOLE -> io.github.joynix28.dialer.ui.screens.ConsolePage(nav)
    Dest.LOGS -> io.github.joynix28.dialer.ui.screens.LogPage(nav)
    Dest.EASE -> EasePage(nav)
    Dest.VOICE_LAB -> io.github.joynix28.dialer.voice.Lab.Page(nav)
}
