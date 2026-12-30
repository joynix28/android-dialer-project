// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Sound of 16-bit mono samples. Pure code. */
internal object Pcm {
    fun rms(s: ShortArray): Float { var sum = 0.0; for (v in s) sum += v.toDouble() * v; return sqrt(sum / s.size.coerceAtLeast(1)).toFloat() }

    /** Linear interpolation: plenty for a telephone line. */
    fun resample(s: ShortArray, from: Int, to: Int): ShortArray {
        if (from == to || s.isEmpty()) return s
        val n = (s.size.toLong() * to / from).toInt()
        return ShortArray(n) { i ->
            val x = i.toDouble() * from / to
            val a = x.toInt().coerceAtMost(s.lastIndex)
            val b = (a + 1).coerceAtMost(s.lastIndex)
            (s[a] + (s[b] - s[a]) * (x - a)).roundToInt().toShort()
        }
    }

    /** What a speech engine hands over: 8-bit, 16-bit or decimal samples. @param format an AudioFormat.ENCODING_… */
    fun samples(b: ByteArray, format: Int, channels: Int): ShortArray {
        val all = when (format) {
            3 -> ShortArray(b.size) { (((b[it].toInt() and 0xFF) - 128) shl 8).toShort() }
            4 -> java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN).let { x -> ShortArray(b.size / 4) { (x.getFloat() * 32_767).coerceIn(-32_768f, 32_767f).toInt().toShort() } }
            else -> shorts(b, b.size / 2 * 2)
        }
        return if (channels <= 1) all else ShortArray(all.size / channels) { k -> var s = 0; for (c in 0 until channels) s += all[k * channels + c]; (s / channels).toShort() }
    }

    /** The two sides of a stereo sound. */
    fun split(s: ShortArray): Array<ShortArray> = Array(2) { side -> ShortArray(s.size / 2) { s[2 * it + side] } }

    fun bytes(s: ShortArray): ByteArray = ByteArray(s.size * 2).also { b -> for (i in s.indices) { b[2 * i] = s[i].toByte(); b[2 * i + 1] = (s[i].toInt() shr 8).toByte() } }
    fun shorts(b: ByteArray, n: Int = b.size): ShortArray = ShortArray(n / 2) { ((b[2 * it + 1].toInt() shl 8) or (b[2 * it].toInt() and 0xFF)).toShort() }

    fun wav(s: ShortArray, rate: Int): ByteArray {
        val o = ByteArrayOutputStream(44 + s.size * 2)
        fun int(v: Int) { for (i in 0..3) o.write(v shr (8 * i)) }
        fun short(v: Int) { o.write(v); o.write(v shr 8) }
        o.write("RIFF".toByteArray()); int(36 + s.size * 2); o.write("WAVEfmt ".toByteArray()); int(16); short(1); short(1); int(rate); int(rate * 2); short(2); short(16)
        o.write("data".toByteArray()); int(s.size * 2); o.write(bytes(s))
        return o.toByteArray()
    }

    /** Samples and rate of a 16-bit .wav, mixed down to one channel. Null when it is something else. */
    fun parseWav(b: ByteArray): Pair<ShortArray, Int>? {
        fun int(i: Int) = (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8) or ((b[i + 2].toInt() and 0xFF) shl 16) or (b[i + 3].toInt() shl 24)
        fun short(i: Int) = (b[i].toInt() and 0xFF) or ((b[i + 1].toInt() and 0xFF) shl 8)
        if (b.size < 44 || String(b, 0, 4) != "RIFF" || String(b, 8, 4) != "WAVE") return null
        var i = 12
        var rate = 0
        var channels = 1
        while (i + 8 <= b.size) {
            val id = String(b, i, 4)
            val n = int(i + 4)
            if (id == "fmt ") { if (short(i + 22) != 16) return null; channels = short(i + 10).coerceAtLeast(1); rate = int(i + 12) }
            if (id == "data") {
                // Some engines leave the size at zero while they write.
                val size = if (n <= 0 || i + 8 + n > b.size) b.size - i - 8 else n
                val all = shorts(b.copyOfRange(i + 8, i + 8 + size))
                return (if (channels == 1) all else ShortArray(all.size / channels) { k -> var s = 0; for (c in 0 until channels) s += all[k * channels + c]; (s / channels).toShort() }) to rate
            }
            if (n < 0) return null
            i += 8 + n + (n and 1)
        }
        return null
    }
}

/**
 * [Pcm.resample] for a sound that arrives in pieces: what comes out has no seam, and only whole frames. Pure code.
 * @param hold samples kept back at first, so that a piece that comes a little late leaves no hole.
 */
internal class Refit(private val from: Int, private val to: Int, private val frame: Int, private val hold: Int = 0) {
    private var seen = 0L
    private var given = 0L
    private var last: Short = 0
    private var rest = ShortArray(0)
    private var begun = false

    fun push(s: ShortArray): ShortArray {
        if (s.isEmpty()) return rest.copyOf(0)
        val out: ShortArray
        if (from == to) out = s else {
            val room = ShortArray(((s.size.toLong() + 1) * to / from + 2).toInt())
            var k = 0
            while (true) {
                val x = given * from
                // -1: between the last sample of the piece before and the first of this one.
                val j = (x / to - seen).toInt()
                if (j + 1 >= s.size) break
                val a = if (j < 0) last else s[j]
                room[k++] = (a + (s[j + 1] - a) * ((x % to).toDouble() / to)).roundToInt().toShort()
                given++
            }
            out = room.copyOf(k)
        }
        seen += s.size
        last = s[s.size - 1]
        rest += out
        if (!begun && rest.size < hold) return ShortArray(0)
        begun = true
        return whole(rest.size / frame * frame)
    }

    /** The end, filled up with silence. */
    fun end(): ShortArray { rest = rest.copyOf((rest.size + frame - 1) / frame * frame); return whole(rest.size) }

    private fun whole(n: Int): ShortArray { val o = rest.copyOf(n); rest = rest.copyOfRange(n, rest.size); return o }
}

/**
 * Finds sentences in a stream of 20 ms frames: loud enough above the background noise to start, silent
 * long enough to end. The noise is the quietest level of the last seconds: between two words a voice falls
 * back to it, while a street, a fan or music on hold never do, and are not taken for somebody who will
 * not stop talking. Pure code.
 */
internal class SpeechCutter(private val rate: Int, private val endMs: Int = 720, private val maxMs: Int = 25_000) {
    private val before = ArrayDeque<ShortArray>()
    private val now = ArrayList<ShortArray>()
    private val levels = FloatArray(125)
    private var seen = 0
    private val sorted = FloatArray(125)

    /** One frame in ten was quieter than this. */
    private fun noise(level: Float): Float {
        levels[seen++ % levels.size] = level
        val n = minOf(seen, levels.size)
        // Nothing to compare with yet; what is heard meanwhile is kept in [before].
        if (n < 12) return 1e6f
        levels.copyInto(sorted, 0, 0, n)
        sorted.sort(0, n)
        return sorted[n / 10]
    }
    private var loud = 0
    private var quiet = 0

    val speaking: Boolean get() = now.isNotEmpty()
    /** Voice so far in this sentence, pauses left out. */
    var voiceMs = 0
        private set

    /** @return a whole utterance when one just ended. */
    fun add(frame: ShortArray): ShortArray? {
        val level = Pcm.rms(frame)
        val voice = level > maxOf(noise(level) * 2.6f, 260f)
        val ms = frame.size * 1000 / rate
        if (!speaking) {
            loud = if (voice) loud + 1 else 0
            before += frame
            while (before.size > 300 / ms.coerceAtLeast(1)) before.removeFirst()
            // Three frames in a row: a click on the line is not a word.
            if (loud >= 3) { now += before; before.clear(); quiet = 0; voiceMs = 3 * ms }
            return null
        }
        now += frame
        if (voice) voiceMs += ms
        quiet = if (voice) 0 else quiet + ms
        if (quiet < endMs && now.size * ms < maxMs) return null
        val said = now.sumOf { it.size } * 1000 / rate - quiet
        val out = if (said < 260) null else join(now)
        reset()
        return out
    }

    /** The line was closed in the middle of a sentence. */
    fun flush(): ShortArray? { val out = if (voiceMs < 200) null else join(now); reset(); return out }

    fun reset() { now.clear(); before.clear(); loud = 0; quiet = 0; voiceMs = 0 }

    private fun join(l: List<ShortArray>): ShortArray { val o = ShortArray(l.sumOf { it.size }); var i = 0; for (f in l) { f.copyInto(o, i); i += f.size }; return o }
}
