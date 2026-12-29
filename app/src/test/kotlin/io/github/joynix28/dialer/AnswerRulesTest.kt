// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.core.AnswerRules
import io.github.joynix28.dialer.core.AnswerRules.Facts
import io.github.joynix28.dialer.core.AssistantAuto
import io.github.joynix28.dialer.core.AssistantCount
import io.github.joynix28.dialer.core.AssistantMoment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerRulesTest {
    private val stranger = Facts(contact = false, favourite = false, hidden = false, suspicious = false, earlier = 0, silent = false, minute = 600)
    private val friend = stranger.copy(contact = true)
    private val hidden = stranger.copy(hidden = true)
    private val shady = stranger.copy(suspicious = true)

    @Test fun whose() {
        fun who(w: AssistantAuto) = listOf(stranger, friend, hidden, shady).map { AnswerRules(w).takes(it) }
        assertEquals(listOf(false, false, false, false), who(AssistantAuto.NEVER))
        assertEquals(listOf(false, false, false, true), who(AssistantAuto.SUSPICIOUS))
        assertEquals(listOf(true, false, true, true), who(AssistantAuto.UNKNOWN))
        assertEquals(listOf(false, true, false, false), who(AssistantAuto.CONTACTS))
        assertEquals(listOf(true, true, true, true), who(AssistantAuto.EVERYONE))
    }

    @Test fun favourites() {
        val fav = friend.copy(favourite = true)
        assertFalse(AnswerRules(AssistantAuto.EVERYONE).takes(fav)); assertTrue(AnswerRules(AssistantAuto.EVERYONE, sparesFavourites = false).takes(fav))
    }

    @Test fun whichCall() {
        fun calls(c: AssistantCount) = (0..3).map { AnswerRules(AssistantAuto.UNKNOWN, c).takes(stranger.copy(earlier = it)) }
        assertEquals(listOf(true, true, true, true), calls(AssistantCount.ALWAYS)); assertEquals(listOf(true, false, false, false), calls(AssistantCount.FIRST))
        assertEquals(listOf(false, true, true, true), calls(AssistantCount.SECOND)); assertEquals(listOf(false, false, true, true), calls(AssistantCount.THIRD))
        assertFalse(AnswerRules(AssistantAuto.UNKNOWN, AssistantCount.SECOND).takes(hidden))
    }

    @Test fun moments() {
        val quiet = AnswerRules(AssistantAuto.UNKNOWN, moment = AssistantMoment.SILENT)
        assertFalse(quiet.takes(stranger)); assertTrue(quiet.takes(stranger.copy(silent = true)))
        fun at(from: Int, until: Int, m: Int) = AnswerRules(AssistantAuto.UNKNOWN, moment = AssistantMoment.HOURS, from = from, until = until).takes(stranger.copy(minute = m))
        assertTrue(at(540, 1080, 540)); assertFalse(at(540, 1080, 1080)); assertFalse(at(540, 1080, 100))
        assertTrue(at(1320, 420, 1400)); assertTrue(at(1320, 420, 60)); assertFalse(at(1320, 420, 420)); assertTrue(at(0, 0, 700))
    }
}
