// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ai

/** One key of one service. */
internal data class Door(val service: String, val key: Int) { override fun toString() = "$service#${key + 1}" }

/** What a failure says about the next attempt. */
internal enum class Trouble {
    /** The whole service is crowded: its other keys would meet the same crowd. */
    CROWDED,
    /** This key has used up what it was given; another one may not have. */
    QUOTA,
    /** Wrong or withdrawn. */
    KEY,
    /** Not served in this country. */
    REGION,
    /** This request only. */
    OTHER,
}

/**
 * Which key of which service to ask next. The order is the user's; whoever has just refused goes to the
 * end of the queue for a while, longer each time, and comes back by itself. Nobody is ever struck off:
 * when all of them rest, the one that has rested most is asked anyway. Pure code.
 */
internal class Rota(private val now: () -> Long) {
    private val until = HashMap<String, Long>()
    private val times = HashMap<String, Int>()

    @Synchronized fun order(doors: List<Door>): List<Door> = doors.sortedBy { rest(it) } // stable: those that are ready keep the user's order

    /** How long it still rests, 0 when it is ready. */
    @Synchronized fun rest(d: Door): Long = (maxOf(until[d.service] ?: 0, until["$d"] ?: 0) - now()).coerceAtLeast(0)

    @Synchronized fun trouble(d: Door, t: Trouble) {
        val (who, first, most) = when (t) {
            Trouble.CROWDED -> Triple(d.service, 30_000L, 5 * MINUTE)
            Trouble.QUOTA -> Triple("$d", MINUTE, 30 * MINUTE)
            Trouble.KEY -> Triple("$d", 60 * MINUTE, 60 * MINUTE)
            Trouble.REGION -> Triple(d.service, 60 * MINUTE, 60 * MINUTE)
            Trouble.OTHER -> return
        }
        val n = (times[who] ?: 0) + 1
        times[who] = n
        until[who] = now() + (first shl (n - 1).coerceAtMost(10)).coerceAtMost(most)
    }

    @Synchronized fun fine(d: Door) { for (k in listOf(d.service, "$d")) { until.remove(k); times.remove(k) } }

    /** Its keys were changed: whatever was known no longer holds. */
    @Synchronized fun forget(service: String) { for (m in listOf(until, times)) m.keys.removeAll { it == service || it.startsWith("$service#") } }

    private companion object { const val MINUTE = 60_000L }
}
