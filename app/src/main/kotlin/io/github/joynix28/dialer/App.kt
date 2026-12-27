// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import android.content.res.Configuration
import android.os.LocaleList
import android.app.Application
import android.content.Context
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.Locales
import io.github.joynix28.dialer.recording.RecordingCleanup
import io.github.joynix28.dialer.spam.ListUpdateJob
import io.github.joynix28.dialer.system.Notices
import io.github.joynix28.dialer.system.Shortcuts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class App : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(Locales.wrap(base))
    }

    private var spoken: LocaleList? = null

    /** Android 13 and later change the language of an app without restarting it. */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (newConfig.locales == spoken) return
        spoken = newConfig.locales
        Notices.createChannels(this)
        Graph.contacts.languageChanged()
        Graph.scope.launch { Shortcuts.publish(this@App) }
    }

    override fun onCreate() {
        super.onCreate()
        spoken = resources.configuration.locales
        Graph.init(this)
        Journal.open(filesDir)
        Notices.createChannels(this)
        // Telecom may have started this process for an incoming call: everything else can wait.
        Graph.scope.launch(Dispatchers.IO) {
            delay(5_000)
            Graph.assistant.recover()
            ListUpdateJob.schedule(this@App)
            Shortcuts.publish(this@App)
            runCatching { RecordingCleanup.run(this@App) }
        }
    }
}
