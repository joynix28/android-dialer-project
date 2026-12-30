// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.shield

import android.app.Application
import android.content.Context
import io.github.joynix28.dialer.core.Journal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Journal.open(filesDir)
        Shield.open(this)
    }
}

/** ALWAYS every call, NEXT the one that comes, then nothing. */
enum class Wish { NEVER, NEXT, ALWAYS }

enum class Step {
    /** Nothing asked for. */ OFF,
    /** Shizuku does not answer. */ NO_SHIZUKU,
    WAITING, OPENING,
    /** The voice that leaves is marked. */ ON,
    /** This phone, or this app, does not let the voice be marked: it leaves as it is. */ NO_WAY,
    /** An emergency call: left alone. */ LEFT_ALONE,
}

/** @param app of the call, "" for an ordinary one. @param sure confirmed by Android or by the user. */
data class Now(val step: Step = Step.OFF, val app: String = "", val sure: Boolean = false, val seconds: Int = 0)

/** What the user wants, what is happening, and the scope all of it runs in. */
object Shield {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val now = MutableStateFlow(Now())
    val wish = MutableStateFlow(Wish.NEVER)
    private lateinit var store: android.content.SharedPreferences

    fun open(ctx: Context) {
        store = ctx.getSharedPreferences("shield", Context.MODE_PRIVATE)
        wish.value = runCatching { Wish.valueOf(store.getString("wish", null) ?: "NEVER") }.getOrDefault(Wish.NEVER)
    }

    fun want(ctx: Context, w: Wish) {
        store.edit().putString("wish", w.name).apply()
        wish.value = w
        if (w == Wish.NEVER) Guard.stop(ctx) else Guard.start(ctx)
    }

    /** The way into an ordinary call that the user found good, and through which microphone. */
    var good: Pair<Int, String>?
        get() = store.getString("good", null)?.split('|')?.let { (it[0].toIntOrNull() ?: return null) to it.getOrElse(1) { "" } }
        set(v) { store.edit().putString("good", v?.let { "${it.first}|${it.second}" }).apply() }
}
