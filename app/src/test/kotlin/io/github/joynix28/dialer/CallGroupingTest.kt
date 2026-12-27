// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.data.CallEntry
import io.github.joynix28.dialer.data.CallGrouping
import io.github.joynix28.dialer.data.CallKind
import org.junit.Assert.assertEquals
import org.junit.Test

class CallGroupingTest {
    private val day = 86_400_000L
    private fun e(id: Long, n: String, k: CallKind = CallKind.INCOMING, t: Long = 0, d: Long = 0, hidden: Boolean = false) =
        CallEntry(id, n, hidden, k, t, d)

    private fun group(vararg e: CallEntry) = CallGrouping.group(e.toList(), "FR", true) { it / day }

    @Test fun mergesSpellingsAndDirections() {
        val g = group(e(1, "0612345678"), e(2, "+33612345678", CallKind.OUTGOING), e(3, "0700000000"))
        assertEquals(listOf(2, 1), g.map { it.count })
    }

    @Test fun missedCallsStandApart() {
        val g = group(e(1, "0612345678", CallKind.MISSED), e(2, "0612345678", CallKind.MISSED), e(3, "0612345678"))
        assertEquals(listOf(2, 1), g.map { it.count })
    }

    @Test fun splitsByDayAndKeepsOrder() {
        val g = group(e(1, "0612345678", t = day + 5), e(2, "0612345678", t = 5))
        assertEquals(listOf(1L, 2L), g.map { it.key })
    }

    @Test fun hiddenCallersGroupTogetherOnly() {
        val g = group(e(1, "", hidden = true), e(2, "", hidden = true), e(3, "0612345678"))
        assertEquals(listOf(2, 1), g.map { it.count })
    }

    @Test fun ungrouped() {
        val l = listOf(e(1, "1"), e(2, "1"))
        assertEquals(2, CallGrouping.group(l, "FR", false) { 0 }.size)
        assertEquals(0, CallGrouping.group(emptyList(), "FR", true) { 0 }.size)
    }

    @Test fun stats() {
        val s = CallGrouping.stats(listOf(e(1, "1", d = 60), e(2, "1", CallKind.OUTGOING, d = 30), e(3, "1", CallKind.MISSED)))
        assertEquals(CallGrouping.Stats(3, 1, 1, 1, 90), s)
    }
}
