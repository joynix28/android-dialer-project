// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.recording

/**
 * While a changed voice speaks for the user, the microphone of the call is shut: a recording would hold
 * one side only, or the true voice. It gets here what really goes over the line instead, both ways, at
 * the pace of its own capture. Pure code, 16 kHz, 16-bit little endian, fed and read from several threads.
 */
internal object CallTap {
    private class Queue { val a = ShortArray(ROOM); var head = 0; var size = 0 }
    private val said = Queue()
    private val heard = Queue()
    @Volatile var on = false
        private set

    /** Hears what the phone captured of the user's side, before it is replaced: whether what is said gets as far as the modem. From the thread of the recording. */
    @Volatile var raw: ((ByteArray, Int) -> Unit)? = null

    @Synchronized fun open() { said.size = 0; heard.size = 0; on = true }
    @Synchronized fun close() { on = false }

    fun said(frame: ShortArray) = put(said, frame)
    fun heard(frame: ShortArray) = put(heard, frame)

    /** The oldest goes first: nobody was recording, or its capture fell behind. */
    @Synchronized private fun put(q: Queue, frame: ShortArray) {
        if (!on) return
        for (s in frame) { if (q.size == ROOM) { q.head = (q.head + 1) % ROOM; q.size-- }; q.a[(q.head + q.size) % ROOM] = s; q.size++ }
    }

    private fun take(q: Queue): Int { if (q.size == 0) return 0; val v = q.a[q.head].toInt(); q.head = (q.head + 1) % ROOM; q.size--; return v }

    /** Puts the voice of the user (0), the other one (1) or both in place of what was captured. Untouched when closed. */
    @Synchronized fun replace(buf: ByteArray, len: Int, side: Int, channels: Int = 1) {
        if (!on) return
        val frame = 2 * channels
        for (f in 0 until len / frame) {
            val me = if (side == 1) 0 else take(said)
            val them = if (side == 0) 0 else take(heard)
            for (c in 0 until channels) {
                // Like the file of two captures: each voice leans to its own side.
                val v = if (channels == 1) me + them else if (c == 0) (me * 3 + them) / 4 else (me + them * 3) / 4
                val s = v.coerceIn(-32_768, 32_767)
                buf[f * frame + c * 2] = s.toByte(); buf[f * frame + c * 2 + 1] = (s shr 8).toByte()
            }
        }
    }

    const val BOTH = 2
    /** Half a second: enough for a capture that delivers in bursts, too little to hear a delay. */
    private const val ROOM = 8_000
}
