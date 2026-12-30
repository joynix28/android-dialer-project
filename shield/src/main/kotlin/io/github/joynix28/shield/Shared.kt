// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import android.util.Log

/** What the files taken from the phone app expect around them, see build.gradle.kts. The journal writes here too. */
internal object Logbook {
    fun add(subject: String, text: String) { Log.i("Shield", "$subject: ${Journal.clean(text)}") }
    fun bad(subject: String, text: String, t: Throwable? = null) { Log.w("Shield", "$subject: ${Journal.clean(text)}", t) }
}
