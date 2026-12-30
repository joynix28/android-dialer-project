// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.data.CopyPlan
import io.github.joynix28.dialer.data.CopyPlan.Local
import io.github.joynix28.dialer.data.CopyPlan.Remote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CopyPlanTest {
    private val a = Local("a", "Inès 2026-12-30 14-05.m4a", 1_000)
    private val b = Local("b", "Papa 2026-12-30 15-00.m4a", 2_000)

    @Test fun onlyWhatIsNew() {
        val p = CopyPlan.of(listOf(a, b), emptyList(), setOf("a"))
        assertEquals(listOf("b"), p.tasks.map { it.item.id })
        assertTrue(CopyPlan.of(listOf(a, b), emptyList(), setOf("a", "b")).tasks.isEmpty())
    }

    @Test fun theSameFileIsNotSentTwice() {
        val p = CopyPlan.of(listOf(a), listOf(Remote("1", a.name, 1_000)), emptySet())
        assertTrue(p.tasks.isEmpty())
        assertEquals(listOf("a"), p.known)
    }

    @Test fun aCopyCutShortIsReplaced() {
        for (size in listOf(400L, 0L, null)) assertEquals("7", CopyPlan.of(listOf(a), listOf(Remote("7", a.name, size)), emptySet()).tasks.single().stale)
    }

    @Test fun twoCallsOfOneMinuteKeepTwoNames() {
        val p = CopyPlan.of(listOf(a, a.copy(id = "c"), a.copy(id = "d")), emptyList(), emptySet())
        assertEquals(listOf(a.name, "Inès 2026-12-30 14-05 (2).m4a", "Inès 2026-12-30 14-05 (3).m4a"), p.tasks.map { it.name })
        assertEquals(listOf("x", "x (2)"), CopyPlan.of(listOf(Local("1", "x", 1), Local("2", "x", 1)), emptyList(), emptySet()).tasks.map { it.name })
    }

    @Test fun nothingIsMadeOfAMissingFile() = assertTrue(CopyPlan.of(listOf(a.copy(size = 0)), emptyList(), emptySet()).tasks.isEmpty())
}
