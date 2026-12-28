// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.recording

/** An automatic recording that its owner stops at once was not wanted. Pure code. */
internal object Slip {
    /** Offered in the settings, in seconds. 0: always kept. */
    val choices = listOf(0, 1, 2, 3, 5, 10, 15, 30)

    /** @param lasted in milliseconds, as shown on the call screen. @param window in seconds. */
    fun drops(lasted: Long, window: Int): Boolean = window > 0 && lasted < window * 1_000L
}
