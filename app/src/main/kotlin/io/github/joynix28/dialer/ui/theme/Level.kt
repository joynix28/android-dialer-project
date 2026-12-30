// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.theme

import io.github.joynix28.dialer.core.BarLabels
import io.github.joynix28.dialer.core.BarShape
import io.github.joynix28.dialer.core.CallPanel
import io.github.joynix28.dialer.core.CardStyle
import io.github.joynix28.dialer.core.FilterStyle
import io.github.joynix28.dialer.core.IconInk
import io.github.joynix28.dialer.core.KeyShape
import io.github.joynix28.dialer.core.Level
import io.github.joynix28.dialer.core.RowStyle
import io.github.joynix28.dialer.core.Settings

private val touched = setOf("cards", "icon_ink", "row_style", "filter_style", "menu_short", "bar_shape", "bar_labels", "call_panel", "backdrop_force", "key_shape")

/**
 * How much there is to see at once. Colours, glass and shapes stay those of the user: only what surrounds them goes.
 * The full display comes back as it was, details included; each detail can still be changed by itself.
 */
fun Settings.show(l: Level) {
    if (l == level.value) return
    if (level.value == Level.RICH) keep(levelBefore, touched) else reset(touched)
    level.value = l
    if (l == Level.RICH) { back(levelBefore); return }
    rowStyle.value = RowStyle.LIGHT; filterStyle.value = FilterStyle.BUTTON; menuShort.value = true; backdropForce.value = 70
    if (l != Level.LIGHT) return
    cards.value = CardStyle.BARE; iconInk.value = IconInk.ACCENT; barShape.value = BarShape.PILL; barLabels.value = BarLabels.NEVER; callPanel.value = CallPanel.BARE; backdropForce.value = 45; keyShape.value = KeyShape.NONE
}
