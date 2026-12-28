// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.ai.Door
import io.github.joynix28.dialer.ai.Rota
import io.github.joynix28.dialer.ai.Trouble
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RotaTest {
    private var t = 1_000L
    private val rota = Rota { t }
    private val g1 = Door("GEMINI", 0)
    private val g2 = Door("GEMINI", 1)
    private val q = Door("GROQ", 0)
    private val all = listOf(g1, g2, q)

    @Test fun theUsersOrderFirst() = assertEquals(all, rota.order(all))

    /** A second key of a crowded service would meet the same crowd. */
    @Test fun aCrowdedServiceLeavesWithAllItsKeys() {
        rota.trouble(g1, Trouble.CROWDED)
        assertEquals(q, rota.order(all).first())
        assertTrue(rota.rest(g2) > 0)
        t += 30_000
        assertEquals(all, rota.order(all))
    }

    @Test fun aUsedUpKeyLeavesAlone() {
        rota.trouble(g1, Trouble.QUOTA)
        assertEquals(listOf(g2, q, g1), rota.order(all))
    }

    @Test fun restsGrowThenStop() {
        rota.trouble(g1, Trouble.QUOTA); val a = rota.rest(g1)
        rota.trouble(g1, Trouble.QUOTA); assertEquals(2 * a, rota.rest(g1))
        repeat(40) { rota.trouble(g1, Trouble.QUOTA) }
        assertEquals(30 * 60_000L, rota.rest(g1))
        rota.fine(g1); assertEquals(0L, rota.rest(g1))
        rota.trouble(g1, Trouble.QUOTA); assertEquals(a, rota.rest(g1))
    }

    /** Nobody is struck off: with everyone resting, there is still somebody to ask. */
    @Test fun neverEmpty() {
        rota.trouble(q, Trouble.KEY); rota.trouble(g1, Trouble.CROWDED)
        assertEquals(listOf(g1, g2, q), rota.order(all))
    }

    @Test fun oneBadRequestIsNobodysFault() { rota.trouble(g1, Trouble.OTHER); assertEquals(0L, rota.rest(g1)) }

    @Test fun newKeysStartAfresh() {
        rota.trouble(g1, Trouble.KEY); rota.trouble(q, Trouble.KEY); rota.forget("GEMINI")
        assertEquals(0L, rota.rest(g1)); assertTrue(rota.rest(q) > 0)
    }
}
