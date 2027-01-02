// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Locales
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.core.RecordMode
import io.github.joynix28.dialer.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

abstract class ToggleTile(private val title: Int) : TileService() {
    protected abstract fun isOn(): Boolean
    protected abstract fun toggle()

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Locales.own(base))

    override fun onStartListening() = render()

    override fun onClick() {
        toggle()
        Logbook.add("widget", "tile ${javaClass.simpleName} touched: ${isOn()}")
        render()
    }

    private fun render() {
        val t = qsTile ?: return
        val on = isOn()
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = getString(title)
        val state = getString(if (on) R.string.on else R.string.off)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) t.subtitle = state
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) t.stateDescription = state
        t.updateTile()
    }
}

object Tiles {
    /** Asks the open panel to read the values again. */
    fun refresh(ctx: Context) {
        for (c in listOf(DeadTile::class.java, BusyTile::class.java, SpamTile::class.java, RecordTile::class.java, DeskTile::class.java, ShizukuTile::class.java))
            runCatching { TileService.requestListeningState(ctx, ComponentName(ctx, c)) }
    }
}

/** Every call is refused. */
class DeadTile : ToggleTile(R.string.dead_mode) {
    override fun isOn() = Graph.settings.deadNow
    override fun toggle() = DeadMode.toggle(this)
}

/** Says whether Shizuku answers; a touch asks again. */
class ShizukuTile : TileService() {
    private var scope: CoroutineScope? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Locales.own(base))

    override fun onStartListening() {
        scope?.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { it.launch { show(ShizukuWatch.state(this@ShizukuTile, 1_500)) } }
    }

    override fun onStopListening() { scope?.cancel(); scope = null }

    override fun onClick() {
        val s = scope ?: return
        s.launch {
            val state = ShizukuWatch.state(this@ShizukuTile, 2_000)
            show(state)
            if (state == ShizukuWatch.State.READY) return@launch
            if (ShizukuWatch.own) {
                // Tapped again and again while it starts: the attempt under way answers all of them. What takes longer is shown on its page.
                busy()
                if (withTimeoutOrNull(6_000) { ShizukuWatch.wake(applicationContext) } == true) show(ShizukuWatch.State.READY) else open(io.github.joynix28.dialer.ui.MainActivity.intent(this@ShizukuTile, io.github.joynix28.dialer.ui.MainActivity.TARGET_LINK))
            } else ShizukuWatch.openIntent(this@ShizukuTile)?.let { open(it) }
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open(i: Intent) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) startActivityAndCollapse(PendingIntent.getActivity(this, 95, i, PendingIntent.FLAG_IMMUTABLE)) else startActivityAndCollapse(i)
        }
    }

    private fun busy() {
        val t = qsTile ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) t.subtitle = getString(R.string.own_starting)
        t.updateTile()
    }

    private fun show(state: ShizukuWatch.State) {
        val t = qsTile ?: return
        t.state = if (state == ShizukuWatch.State.READY) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = getString(if (ShizukuWatch.own) R.string.own_short else R.string.shizuku)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) t.subtitle = getString(state.brief)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) t.stateDescription = getString(state.text)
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

/** The switchboard. What it does to every call is read and accepted in the app first. */
class DeskTile : ToggleTile(R.string.desk) {
    override fun isOn() = Graph.settings.desk.value

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun toggle() {
        val s = Graph.settings
        if (s.deskConsentSeen.value) { s.desk.value = !isOn(); if (isOn()) Graph.desk.prepare(); return }
        val i = MainActivity.intent(this, MainActivity.TARGET_DESK)
        runCatching { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) startActivityAndCollapse(PendingIntent.getActivity(this, 96, i, PendingIntent.FLAG_IMMUTABLE)) else startActivityAndCollapse(i) }
    }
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
