// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

import io.github.joynix28.dialer.core.PhoneNumbers

enum class CallKind { INCOMING, OUTGOING, MISSED, REJECTED, BLOCKED, VOICEMAIL, ANSWERED_ELSEWHERE }

data class CallEntry(
    val id: Long,
    val number: String,
    val hidden: Boolean,
    val kind: CallKind,
    val dateMillis: Long,
    val durationSec: Long,
    val cachedName: String? = null,
    val location: String? = null,
    val accountId: String? = null,
    val video: Boolean = false,
    val wifi: Boolean = false,
    val hd: Boolean = false,
    val isNew: Boolean = false,
)

/** Consecutive calls with the same person, shown as one row. */
data class CallGroup(val entries: List<CallEntry>) {
    val first: CallEntry get() = entries.first()
    val count: Int get() = entries.size
    val key: Long get() = first.id
}

object CallGrouping {

    /** @param dayOf maps a timestamp to a day number in the user's time zone. */
    fun group(entries: List<CallEntry>, iso: String, enabled: Boolean, dayOf: (Long) -> Long): List<CallGroup> {
        if (!enabled) return entries.map { CallGroup(listOf(it)) }
        val out = ArrayList<CallGroup>()
        var run = ArrayList<CallEntry>()
        for (e in entries) {
            val head = run.firstOrNull()
            if (head != null && sameRow(head, e, iso) && dayOf(head.dateMillis) == dayOf(e.dateMillis)) {
                run.add(e)
            } else {
                if (run.isNotEmpty()) out += CallGroup(run)
                run = arrayListOf(e)
            }
        }
        if (run.isNotEmpty()) out += CallGroup(run)
        return out
    }

    private fun sameRow(a: CallEntry, b: CallEntry, iso: String): Boolean {
        if (a.hidden || b.hidden) return a.hidden && b.hidden && isMissedLike(a) == isMissedLike(b)
        return isMissedLike(a) == isMissedLike(b) && PhoneNumbers.key(a.number, iso) == PhoneNumbers.key(b.number, iso)
    }

    private fun isMissedLike(e: CallEntry) = e.kind == CallKind.MISSED

    data class Stats(val total: Int, val incoming: Int, val outgoing: Int, val missed: Int, val talkSec: Long)

    fun stats(entries: List<CallEntry>): Stats = Stats(
        total = entries.size,
        incoming = entries.count { it.kind == CallKind.INCOMING || it.kind == CallKind.ANSWERED_ELSEWHERE },
        outgoing = entries.count { it.kind == CallKind.OUTGOING },
        missed = entries.count { it.kind == CallKind.MISSED || it.kind == CallKind.REJECTED },
        talkSec = entries.sumOf { it.durationSec },
    )
}
