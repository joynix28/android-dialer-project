// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import android.app.Application
import android.content.Context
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

    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        Notices.createChannels(this)
        // Telecom may have started this process for an incoming call: everything else can wait.
        Graph.scope.launch(Dispatchers.IO) {
            delay(5_000)
            ListUpdateJob.schedule(this@App)
            Shortcuts.publish(this@App)
            runCatching { RecordingCleanup.run(this@App) }
        }
    }
}
