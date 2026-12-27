// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.RecordMode

abstract class ToggleTile(private val title: Int) : TileService() {
    protected abstract fun isOn(): Boolean
    protected abstract fun toggle()

    override fun onStartListening() = render()

    override fun onClick() {
        toggle()
        render()
    }

    private fun render() {
        val t = qsTile ?: return
        val on = isOn()
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = getString(title)
        val state = getString(if (on) R.string.on else R.string.off)
        t.subtitle = state
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) t.stateDescription = state
        t.updateTile()
    }
}

/** Only contacts ring. */
class BusyTile : ToggleTile(R.string.busy_mode) {
    override fun isOn() = Graph.settings.busyMode.value
    override fun toggle() { Graph.settings.busyMode.value = !isOn() }
}

class SpamTile : ToggleTile(R.string.protection) {
    override fun isOn() = Graph.settings.spamEnabled.value
    override fun toggle() { Graph.settings.spamEnabled.value = !isOn() }
}

/** Needs the legal notice accepted in the app first. */
class RecordTile : ToggleTile(R.string.auto_record) {
    override fun isOn() = Graph.settings.recordConsentSeen.value &&
        Graph.settings.recordMode.value.let { it != RecordMode.OFF && it != RecordMode.MANUAL }
    override fun toggle() {
        if (!Graph.settings.recordConsentSeen.value) return
        Graph.settings.recordMode.value = if (isOn()) RecordMode.MANUAL else RecordMode.ALL
    }
}
