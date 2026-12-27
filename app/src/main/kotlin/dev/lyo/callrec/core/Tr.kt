// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.core

import androidx.annotation.StringRes
import io.github.joynix28.dialer.Graph

/** Localised text for messages produced outside the UI. */
internal fun tr(@StringRes id: Int, vararg args: Any): String = Graph.app.getString(id, *args)
