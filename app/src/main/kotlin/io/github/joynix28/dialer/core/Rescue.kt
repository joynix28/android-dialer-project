// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

/**
 * Whoever called for help may be called back, from any number and often from a hidden one. For an hour nobody answers
 * in the user's place and no filter refuses anybody, except the numbers the user has blocked one by one: somebody may
 * have called the police because of them.
 */
object Rescue {
    const val MS = 60 * 60_000L

    /** @param calledAt when help was last on the line, null: never. A clock that was put back ends it. */
    fun awaited(calledAt: Long?, now: Long): Boolean = calledAt != null && now - calledAt in 0 until MS
}
