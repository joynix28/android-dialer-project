// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.codec

/**
 * Turns the two mono streams of a call into one stereo file while recording.
 *
 * Each voice leans to its own side (75/25), so both stay audible with a single
 * earbud. If a stream stalls, silence is inserted after [maxLagFrames] rather than
 * holding the other voice back; memory use is bounded by the same limit.
 *
 * Not in Androcord: replaces its two-file recording and offline mixer.
 */
class StereoMixSink(private val encoder: PcmEncoder, sampleRate: Int) {
    private val maxLagFrames = sampleRate
    private val sides = arrayOf(Fifo(), Fifo())
    private val open = booleanArrayOf(true, true)
    private var closed = false

    @Synchronized
    fun write(side: Int, data: ByteArray, len: Int) {
        if (closed || !open[side]) return
        sides[side].put(data, len)
        drain()
    }

    /** Call once per side; the file is finalised when both have ended. */
    @Synchronized
    fun finish(side: Int) {
        if (!open[side]) return
        open[side] = false
        if (closed) return
        drain()
        if (!open[0] && !open[1]) {
            closed = true
            encoder.close()
        }
    }

    private fun drain() {
        val a = sides[0].frames
        val b = sides[1].frames
        val frames = when {
            open[0] && open[1] -> maxOf(minOf(a, b), maxOf(a, b) - maxLagFrames)
            open[0] -> a
            open[1] -> b
            else -> maxOf(a, b)
        }
        if (frames <= 0) return
        val out = ByteArray(minOf(frames, CHUNK) * 4)
        var left = frames
        while (left > 0) {
            val n = minOf(left, CHUNK)
            var o = 0
            repeat(n) {
                val u = sides[0].pop()
                val d = sides[1].pop()
                val l = (u * 3 + d) / 4
                val r = (u + d * 3) / 4
                out[o++] = l.toByte(); out[o++] = (l shr 8).toByte()
                out[o++] = r.toByte(); out[o++] = (r shr 8).toByte()
            }
            encoder.writePcm(out, 0, o)
            left -= n
        }
    }

    /** Byte queue read as little-endian 16-bit samples; empty reads give silence. */
    private class Fifo {
        private var buf = ByteArray(64 * 1024)
        private var head = 0
        private var tail = 0
        val frames: Int get() = (tail - head) / 2

        fun put(data: ByteArray, len: Int) {
            if (tail + len > buf.size) {
                val used = tail - head
                val target = if (used + len > buf.size) ByteArray(maxOf(buf.size * 2, used + len)) else buf
                System.arraycopy(buf, head, target, 0, used)
                buf = target; head = 0; tail = used
            }
            System.arraycopy(data, 0, buf, tail, len)
            tail += len
        }

        fun pop(): Int {
            if (tail - head < 2) return 0
            val v = (buf[head].toInt() and 0xFF) or (buf[head + 1].toInt() shl 8)
            head += 2
            return v
        }
    }

    private companion object { const val CHUNK = 4096 }
}
