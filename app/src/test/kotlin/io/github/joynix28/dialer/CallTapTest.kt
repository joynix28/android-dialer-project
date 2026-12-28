// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.recording.CallTap
import io.github.joynix28.dialer.recording.Slip
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class CallTapTest {
    private fun samples(b: ByteArray) = IntArray(b.size / 2) { ((b[it * 2 + 1].toInt() shl 8) or (b[it * 2].toInt() and 0xFF)) }
    private fun frame(v: Int, n: Int = 320) = ShortArray(n) { v.toShort() }

    @After fun shut() = CallTap.close()

    @Test fun `a recording is left alone without a changed voice`() {
        CallTap.said(frame(500))
        val b = ByteArray(8) { 7 }
        CallTap.replace(b, 8, 0)
        assertArrayEquals(ByteArray(8) { 7 }, b)
    }

    @Test fun `each side gets its own voice, then silence`() {
        CallTap.open()
        CallTap.said(frame(500, 2)); CallTap.heard(frame(-900, 4))
        val me = ByteArray(8) { 1 }; val them = ByteArray(8) { 1 }
        CallTap.replace(me, 8, 0); CallTap.replace(them, 8, 1)
        assertArrayEquals(intArrayOf(500, 500, 0, 0), samples(me))
        assertArrayEquals(intArrayOf(-900, -900, -900, -900), samples(them))
    }

    @Test fun `a single capture holds both, without wrapping round`() {
        CallTap.open()
        CallTap.said(frame(30_000, 2)); CallTap.heard(frame(20_000, 2))
        val b = ByteArray(4)
        CallTap.replace(b, 4, CallTap.BOTH)
        assertArrayEquals(intArrayOf(32_767, 32_767), samples(b))
        CallTap.said(frame(400, 1)); CallTap.heard(frame(-400, 1))
        val s = ByteArray(4)
        CallTap.replace(s, 4, CallTap.BOTH, channels = 2)
        assertArrayEquals(intArrayOf(200, -200), samples(s))
    }

    @Test fun `an automatic recording stopped at once is taken back`() {
        assertEquals(true, Slip.drops(2_900, 3))
        assertEquals(false, Slip.drops(3_000, 3))
        assertEquals(true, Slip.drops(0, 1))
        assertEquals(false, Slip.drops(0, 0))
        assertEquals(true, 3 in Slip.choices)
    }

    @Test fun `nobody recording does not make the next one late`() {
        CallTap.open()
        repeat(200) { CallTap.said(frame(it)) }
        val b = ByteArray(2)
        CallTap.replace(b, 2, 0)
        // Half a second behind at most, out of four.
        assertEquals(175, samples(b)[0])
    }
}
