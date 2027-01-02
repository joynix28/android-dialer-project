// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import kotlin.math.sqrt

/**
 * Tells a voice from the return of another one. [reference] is what was just played or sent; what is
 * heard afterwards is an echo when its loudness follows the same curve a moment later, or when it is no
 * louder than that echo usually is. Works on loudness by fiftieths of a second: no need to line up two
 * clocks. Pure code, fed from two threads.
 *
 * @param reach how late an echo can be, in frames of 20 ms.
 * @param start what is believed of [coupling] before anything was learnt: more with a loudspeaker.
 */
internal class EchoGate(private val reach: Int, start: Float = 0.12f) {
    private val ref = FloatArray(SPAN + reach + 8)
    private val got = FloatArray(SPAN)
    private var refAt = 0L
    private var gotAt = 0L
    /** How loud the echo is beside what caused it. Learnt. */
    var coupling = start
        private set
    private var floor = 40f
    private var hold = 0
    private var lastLag = -9
    private var streak = 0
    private var known = -1
    /** The last frame was the return of another voice, not merely quiet. */
    @Volatile var echoing = false
        private set

    /** The loudspeaker was turned on: the echo is that loud at least, until it is heard. */
    @Synchronized fun expect(least: Float) { if (coupling < least) coupling = least }

    @Synchronized fun reference(frame: ShortArray) { ref[(refAt++ % ref.size).toInt()] = level(frame) }

    /** @return true when this frame of 20 ms is a voice of its own. */
    @Synchronized fun own(frame: ShortArray): Boolean {
        val v = level(frame)
        got[(gotAt++ % SPAN).toInt()] = v
        floor = if (v < floor) v * 0.2f + floor * 0.8f else (floor * 1.006f).coerceAtMost(500f)
        // The loudest thing that could still be coming back.
        var far = 0f
        // Once the delay is known, only what is due now, and the tail a room adds.
        for (k in if (known < 0) 0 until reach else (known - 3).coerceAtLeast(0)..known + 7) far = maxOf(far, past(k))
        if (v < maxOf(70f, floor * 2.2f)) { nothing(v); if (hold > 0) hold--; echoing = hold > 0; return false }
        if (far < 120f) { hold = 0; echoing = false; return true }
        // Two people talking look alike by chance, never twice at the same delay: an echo always comes back as late.
        val (like, lag) = likeness()
        streak = if (like > 0.8f && kotlin.math.abs(lag - lastLag) <= 1) streak + 1 else 0
        lastLag = lag
        val same = streak >= STEADY
        if (same) {
            known = lag
            // A little faster upwards: too much echo is worse than a word cut short.
            val k = (v / far).coerceIn(0.005f, 1.5f)
            coupling += (k - coupling) * if (k > coupling) 0.08f else 0.06f
        }
        val echo = v < far * coupling * 1.8f || same && v < far * coupling * 4f
        // Far louder than any echo: somebody speaks over the other, at once.
        if (!same && v > far * coupling * 2.6f) { hold = 0; echoing = false; return true }
        if (echo) hold = 4 else if (hold > 0) hold--
        // A gap between two syllables of an echo is not the start of a sentence.
        echoing = echo || hold > 0
        return !echoing
    }

    /**
     * The other voice has been loud for as long as an echo may take, and next to nothing came back: it is that small at most. The phone
     * takes it away by itself, or the ear keeps it in. Believed slowly: a soft word of ours must not be taken for it, nor lost.
     */
    private fun nothing(v: Float) {
        var loud = 0f; var n = 0
        for (k in 0 until reach) loud = maxOf(loud, past(k))
        if (loud < 800f) return
        var sum = 0f
        for (k in 0 until reach) { val p = past(k); if (p > loud * 0.25f) { n++; sum += p } }
        if (n * 3 < reach * 2) return
        val most = v / (sum / n)
        if (most < coupling) coupling += (most - coupling) * 0.05f
    }

    private fun past(k: Int): Float { val i = refAt - 1 - k; return if (i < 0 || k >= ref.size) 0f else ref[(i % ref.size).toInt()] }

    /** Best match, between 0 and 1, of the last half second heard with the reference at every possible delay. */
    private fun likeness(): Pair<Float, Int> {
        if (gotAt < SPAN) return 0f to -9
        var best = 0f
        var at = -9
        val g = FloatArray(SPAN) { got[((gotAt - 1 - it) % SPAN).toInt()] }
        val gm = g.average().toFloat()
        var gg = 0f
        for (x in g) gg += (x - gm) * (x - gm)
        if (gg < 1f) return 0f to -9
        for (lag in 0..reach) {
            var rm = 0f
            for (i in 0 until SPAN) rm += past(lag + i)
            rm /= SPAN
            var rr = 0f; var gr = 0f
            for (i in 0 until SPAN) { val r = past(lag + i) - rm; rr += r * r; gr += r * (g[i] - gm) }
            if (rr > 1f) { val c = gr / sqrt(rr * gg); if (c > best) { best = c; at = lag } }
        }
        return best to at
    }

    private fun level(f: ShortArray): Float { var s = 0.0; for (x in f) s += x.toDouble() * x; return sqrt(s / f.size.coerceAtLeast(1)).toFloat() }

    private companion object { const val SPAN = 26; const val STEADY = 6 }
}
