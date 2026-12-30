// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.core

import android.util.Log
import io.github.joynix28.dialer.BuildConfig

/**
 * Centralised logging shim. All callsites use a single tag `Callrec` so the
 * developer can `adb logcat -s Callrec` to see only our chatter without
 * grepping. In release builds verbose/debug levels are no-ops via R8 inlining.
 */
object L {
    private const val TAG = "Callrec"

    /** All of it can be read, copied and shared from the app; what concerns Shizuku has a page of its own as well. */
    private fun note(component: String, msg: String, t: Throwable?, bad: Boolean = false) {
        val text = msg + if (t == null) "" else ": ${t.javaClass.simpleName} ${t.message}"
        if (component == "Shizuku") io.github.joynix28.dialer.core.Console.add("app", text)
        else if (bad) io.github.joynix28.dialer.core.Logbook.bad("recording", "$component: $text")
        else io.github.joynix28.dialer.core.Logbook.add("recording", "$component: $text")
    }

    fun v(component: String, msg: String) {
        if (BuildConfig.DEBUG) Log.v(TAG, "[$component] $msg")
    }

    fun d(component: String, msg: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, "[$component] $msg")
    }

    fun i(component: String, msg: String) {
        Log.i(TAG, "[$component] $msg")
        note(component, msg, null)
    }

    fun w(component: String, msg: String, t: Throwable? = null) {
        if (t != null) Log.w(TAG, "[$component] $msg", t)
        else Log.w(TAG, "[$component] $msg")
        note(component, msg, t, true)
    }

    fun e(component: String, msg: String, t: Throwable? = null) {
        if (t != null) Log.e(TAG, "[$component] $msg", t)
        else Log.e(TAG, "[$component] $msg")
        note(component, msg, t, true)
    }
}
