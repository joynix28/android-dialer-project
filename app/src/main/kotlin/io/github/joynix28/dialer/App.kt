// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.Locales
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.recording.RecordingCleanup
import io.github.joynix28.dialer.spam.ListUpdateJob
import io.github.joynix28.dialer.system.DeadMode
import io.github.joynix28.dialer.system.Notices
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.system.Shortcuts
import io.github.joynix28.dialer.system.Tiles
import io.github.joynix28.dialer.telecom.Hush
import io.github.joynix28.dialer.telecom.LouderVoice
import io.github.joynix28.dialer.widget.Widgets
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

class App : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(Locales.wrap(base))
        Locales.look(this)
    }

    override fun getResources(): Resources = Locales.own(baseContext, super.getResources())

    private var spoken: Locale? = null

    /** Android 13 and later change the language of an app without restarting it. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Locales.look(this)
        // What the app speaks: the configuration goes back to the language of the phone each time the last screen is closed.
        val now = resources.configuration.locales[0]
        if (now == spoken) return
        spoken = now
        Notices.createChannels(this)
        Graph.scope.launch(Dispatchers.IO) { runCatching { io.github.joynix28.dialer.system.Witness.words(this@App) } }
        Graph.contacts.languageChanged()
        Graph.scope.launch { Shortcuts.publish(this@App) }
    }

    override fun onTrimMemory(level: Int) { super.onTrimMemory(level); if (level != TRIM_MEMORY_UI_HIDDEN) Logbook.add("app", "Android asks for memory, level $level") }

    override fun onCreate() {
        super.onCreate()
        spoken = resources.configuration.locales[0]
        Graph.init(this)
        io.github.joynix28.dialer.system.Witness.open(this)
        Journal.open(filesDir)
        io.github.joynix28.dialer.core.Console.open(filesDir)
        io.github.joynix28.dialer.core.Console.add("app", "started, ${BuildConfig.VERSION_NAME}")
        runCatching { if (Graph.recorder.privilegedSupported) Graph.recorder.shizuku.listen() }
        // Its own process may be living since long before this one: it only has to be asked.
        if (io.github.joynix28.dialer.system.OwnLink.wanted) Graph.scope.launch { io.github.joynix28.dialer.system.OwnLink.within(this@App, 5_000) }
        Notices.createChannels(this)
        // Switches changed in the app are seen at once on the home screen and in the quick settings.
        val s = Graph.settings
        Graph.scope.launch {
            merge(
                s.busyMode.flow, s.spamEnabled.flow, s.recordMode.flow, s.recordConsentSeen.flow, s.widgetLook.flow, s.widgetVeil.flow, s.accent.flow, s.accentOwn.flow, s.avatarShape.flow, s.avatarInk.flow,
                s.desk.flow, s.deskAway.flow, s.deskNew.flow, s.deskConsentSeen.flow,
            ).drop(14).collectLatest { delay(250); Widgets.refresh(this@App); Tiles.refresh(this@App) }
        }
        // Shizuku starts and stops on its own: the home screen and the reminder say so at once.
        val shizuku = { Graph.scope.launch { delay(600); runCatching { ShizukuWatch.check(this@App) }; Widgets.refresh(this@App); Tiles.refresh(this@App) }; Unit }
        runCatching {
            rikka.shizuku.Shizuku.addBinderReceivedListener { shizuku() }
            rikka.shizuku.Shizuku.addBinderDeadListener { shizuku() }
        }
        // Telecom may have started this process for an incoming call: everything else can wait.
        Graph.scope.launch(Dispatchers.IO) {
            delay(5_000)
            Hush.recover(this@App)
            io.github.joynix28.dialer.data.Copies.schedule(this@App)
            if (io.github.joynix28.dialer.recording.AppCalls.on) io.github.joynix28.dialer.recording.AppCalls.follow(this@App)
            // The voices are ready before the first caller of the day.
            Graph.desk.prepare(10_000)
            runCatching { io.github.joynix28.dialer.system.Rights.look(this@App) }
            // Stopped by force, the app loses its alarms too.
            runCatching { io.github.joynix28.dialer.system.Reminders.restore(this@App) }
            runCatching { Graph.transfer.giveBack() }
            runCatching { LouderVoice.recover(this@App) }
            runCatching { io.github.joynix28.dialer.voice.Lab.recover(this@App) }
            ListUpdateJob.schedule(this@App)
            Shortcuts.publish(this@App)
            if (Graph.settings.deadMode.value) DeadMode.refresh(this@App)
            runCatching { RecordingCleanup.run(this@App) }
            runCatching { io.github.joynix28.dialer.system.Updates.daily(this@App) }
            merge(Graph.db.summaries, Graph.db.filtered).drop(2).collectLatest { delay(400); Widgets.refresh(this@App) }
        }
        Graph.scope.launch { runCatching { io.github.joynix28.dialer.system.Tune.look(this@App) } }
    }
}
