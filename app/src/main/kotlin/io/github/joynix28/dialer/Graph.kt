// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import android.annotation.SuppressLint
import android.content.Context
import io.github.joynix28.dialer.core.Settings
import io.github.joynix28.dialer.ai.Keys
import io.github.joynix28.dialer.ai.Summaries
import io.github.joynix28.dialer.assistant.Assistant
import io.github.joynix28.dialer.assistant.TextCall
import io.github.joynix28.dialer.data.CallLogs
import io.github.joynix28.dialer.data.Contacts
import io.github.joynix28.dialer.data.Db
import io.github.joynix28.dialer.data.Recents
import io.github.joynix28.dialer.data.Sims
import io.github.joynix28.dialer.data.Transfer
import io.github.joynix28.dialer.desk.Desk
import io.github.joynix28.dialer.desk.HoldLine
import io.github.joynix28.dialer.recording.Recorder
import io.github.joynix28.dialer.spam.SpamGuard
import io.github.joynix28.dialer.spam.SpamPacks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Hand-written dependency graph: one instance per process, everything lazy. */
@SuppressLint("StaticFieldLeak") // holds the application context only
object Graph {
    lateinit var app: Context
        private set

    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings: Settings by lazy { Settings(app) }
    val db: Db by lazy { Db(app) }
    val sims: Sims by lazy { Sims(app) }
    val contacts: Contacts by lazy { Contacts(app, scope, sims) }
    val transfer: Transfer by lazy { Transfer(app, contacts, sims) }
    val callLogs: CallLogs by lazy { CallLogs(app, scope, settings, sims) }
    val recents: Recents by lazy { Recents(scope, callLogs, contacts, sims) }
    val keys: Keys by lazy { Keys(app) }
    val spam: SpamGuard by lazy { SpamGuard(app, settings, db, contacts, sims) }
    val summaries: Summaries by lazy { Summaries(app, settings, db) }
    val assistant: Assistant by lazy { Assistant(app, scope, settings) }
    val text: TextCall by lazy { TextCall(app, scope, settings) }
    val desk: Desk by lazy { Desk(app, scope, settings) }
    val holdLine: HoldLine by lazy { HoldLine(app, scope, settings) }
    val recorder: Recorder by lazy { Recorder(app, scope, settings, db) }

    fun init(context: Context) {
        app = context.applicationContext
        SpamPacks.fresh = settings.arcepPrefixes.value
    }
}
