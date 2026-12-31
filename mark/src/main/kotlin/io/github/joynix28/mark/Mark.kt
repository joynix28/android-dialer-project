// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.mark

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * A pattern written in a voice, not beside it: twelve bands of the voice take turns at being a little louder or a
 * little softer, six times a second. No sound is added, and the ear takes it for the voice itself. What a telephone
 * keeps of a voice is how loud each band is: so the pattern goes through its codecs, its noise reduction and a poor
 * microphone, where a sound too high to be heard would be cut off.
 *
 * Pure code, 16 000 samples a second, one channel. Both sides must agree on everything here: nothing may change
 * without a new pattern beside the old one.
 */
object Mark {
    const val RATE = 16_000
    /** Hz. Within what the oldest telephones let through. */
    internal val EDGES = intArrayOf(320, 560, 800, 1040, 1280, 1520, 1760, 2000, 2240, 2480, 2720, 2960, 3280)
    internal const val BANDS = 12
    /** One look every 20 ms, eight of them for each step of the pattern, 48 steps before it begins again. */
    internal const val HOP = 320
    internal const val LOOKS = 8
    internal const val STEPS = 48
    internal const val PERIOD = STEPS * LOOKS
    internal const val N = 512

    /** One line for each step: which bands are louder. Neighbours mostly lean against each other: a voice alone does not do that for long. */
    private const val PATTERN =
        "eaec7122a755d55a12475578ea22ac3155174557412aaba95152a6545a9ed55e8250daea1f55145d5b2e117aa8cebdd4151a54aa259523f5575d45c5a8b94e715b385772aaceba28"

    internal val signs: Array<FloatArray> = Array(STEPS) { s -> PATTERN.substring(s * 3, s * 3 + 3).toInt(16).let { v -> FloatArray(BANDS) { b -> if (v shr b and 1 == 1) 1f else -1f } } }
}

/**
 * The voice that leaves this very phone may carry the pattern too: its owner refuses to be recorded by others, not by
 * themselves. Whoever writes it says when the pattern began, on the clock both apps share, and that place alone is
 * passed over. The same pattern from anybody else is at another place, and counts as ever.
 */
object Mine {
    /** Milliseconds, the same for every app of the phone. */
    fun clock(): Long = System.nanoTime() / 1_000_000
    @Volatile private var began = 0L
    @Volatile private var said = Long.MIN_VALUE

    fun say(began: Long) { this.began = began; said = clock() }
    /** Said again every few seconds: null once that has stopped. */
    fun began(): Long? = if (said != Long.MIN_VALUE && clock() - said < 15_000) began else null
}

/** Fast Fourier transform of [Mark.N] points, in place. */
internal class Fourier(private val n: Int = Mark.N) {
    private val c = FloatArray(n / 2) { cos(2 * PI * it / n).toFloat() }
    private val s = FloatArray(n / 2) { sin(2 * PI * it / n).toFloat() }

    fun run(re: FloatArray, im: FloatArray, back: Boolean = false) {
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { val a = re[i]; re[i] = re[j]; re[j] = a; val b = im[i]; im[i] = im[j]; im[j] = b }
        }
        var size = 2
        while (size <= n) {
            val half = size / 2; val step = n / size
            for (at in 0 until n step size) for (k in 0 until half) {
                val wr = c[k * step]; val wi = if (back) s[k * step] else -s[k * step]
                val p = at + k; val q = p + half
                val xr = re[q] * wr - im[q] * wi; val xi = re[q] * wi + im[q] * wr
                re[q] = re[p] - xr; im[q] = im[p] - xi; re[p] += xr; im[p] += xi
            }
            size *= 2
        }
        if (back) for (i in 0 until n) { re[i] /= n; im[i] /= n }
    }
}

/**
 * Writes the pattern in a voice as it goes by. 32 ms late.
 * @param strength in decibels, how far a band is moved either way.
 * @param breath how loud the breath of the line is, which carries the pattern while nobody speaks: a call begins before the first word.
 */
class Marker(private val strength: Float = 2.5f, private val breath: Float = 0f) {
    /** While a call begins, everything is said more plainly: the other side has to know before anything is worth keeping.
     * Only what is said counts: nobody speaks while it rings. In samples. */
    private var opening = 0L
    /** After that a little more than usual, for a whole minute from the first word on. */
    private var minute = 0L
    private var quiet = false; private var turn = 0L
    private var plainly = 0L; private var again = 8L * Mark.RATE
    fun open(seconds: Float = 4f) { opening = (seconds * Mark.RATE).toLong(); minute = 60L * Mark.RATE }

    private val chance = java.util.Random()
    /** The breath is nobody's voice: it may be moved much further. */
    private val deep = 9f
    /** Less where the ear is keenest: a breath, not a hiss. */
    private val soft = FloatArray(Mark.N / 2 + 1) { i -> (800f / (i * Mark.RATE / Mark.N.toFloat()).coerceAtLeast(320f)).pow(0.75f) }
    private val hop = Mark.N / 4
    private val window = FloatArray(Mark.N) { sqrt(0.5f - 0.5f * cos(2 * PI * it / Mark.N).toFloat()) }
    private val fourier = Fourier()
    private val past = FloatArray(Mark.N)
    private val out = FloatArray(Mark.N)
    private val re = FloatArray(Mark.N); private val im = FloatArray(Mark.N)
    private var waiting = ShortArray(hop); private var filled = 0
    private var at = 0L

    /** How much each band has to say about each frequency: flat, with short slopes. */
    private val weight = Array(Mark.N / 2 + 1) { i -> val f = i * Mark.RATE / Mark.N.toFloat(); FloatArray(Mark.BANDS) { b -> minOf((f - Mark.EDGES[b]) / 60f + 0.5f, (Mark.EDGES[b + 1] - f) / 60f + 0.5f).coerceIn(0f, 1f) } }

    /** As many samples as were given, those of 32 ms ago. Any number, in place. */
    fun write(s: ShortArray, count: Int = s.size) {
        for (i in 0 until count) {
            waiting[filled] = s[i]
            // What was finished at the last step.
            s[i] = out[filled].toInt().coerceIn(-32_768, 32_767).toShort()
            if (++filled == hop) { filled = 0; step() }
        }
    }

    /** Sound was lost on the way: the pattern goes on where the clock is, or the other side would lose its place. */
    fun skip(samples: Int) { at += samples / hop * hop }

    /** Where in the pattern it began. Two people who both write it must not be at the same place. */
    private var shift = 0L
    /** To another place, far from this one. */
    fun move() { shift += (Mark.PERIOD / 4 + chance.nextInt(Mark.PERIOD / 2)) * Mark.HOP.toLong() }
    /** When the pattern began, if the next sample is said now. In milliseconds of [Mine.clock]. */
    fun began(now: Long): Long = now - (at + shift) * 1000 / Mark.RATE

    private fun step() {
        System.arraycopy(past, hop, past, 0, Mark.N - hop)
        for (i in 0 until hop) past[Mark.N - hop + i] = waiting[i].toFloat()
        for (i in 0 until Mark.N) { re[i] = past[i] * window[i]; im[i] = 0f }
        // Now and then during the first minute, everything is said plainly again for three seconds.
        if (minute > 0 && at >= again) { plainly = at + 3L * Mark.RATE; again = at + (Mark.RATE * (8f + 7f * chance.nextFloat())).toLong() }
        val plain = minute > 0 && at < plainly
        val early = opening > 0 || plain
        val strength = if (early) max(strength, EARLY) else if (minute > 0) max(strength, FIRST) else strength
        // Under a voice it may rise with it: the voice hides it.
        var breath = breath
        if (minute > 0) {
            var e = 0f; for (v in past) e += v * v
            val loud = sqrt(e / Mark.N)
            if (loud > SPOKEN && opening > 0) opening -= hop
            if (loud > SPOKEN || minute < 60L * Mark.RATE) minute -= hop
            if (breath > 0f) breath = max(breath * 1.6f, loud * UNDER)
        }
        // After the first seconds, hardly there half of the time: on a good line that is enough. When, is left to chance.
        if (at > FULLY) {
            if (at >= turn) { quiet = !quiet; turn = at + (Mark.RATE * (2f + 1.5f * chance.nextFloat())).toLong() }
            if (quiet && !plain) breath *= STEALTH
        }
        fourier.run(re, im)
        val place = (at + shift).toDouble() / (Mark.LOOKS * Mark.HOP)
        val now = Mark.signs[(place.toLong() % Mark.STEPS).toInt()]; val next = Mark.signs[((place.toLong() + 1) % Mark.STEPS).toInt()]
        // From one step to the next in 32 ms: a jump would be heard.
        val turn = (((place - place.toLong()).toFloat() - 0.8f) / 0.2f).coerceIn(0f, 1f)
        for (i in 0..Mark.N / 2) {
            var db = 0f
            val w = weight[i]
            for (b in 0 until Mark.BANDS) if (w[b] > 0f) db += w[b] * (now[b] * (1 - turn) + next[b] * turn)
            if (db != 0f) {
                val g = 10f.pow(strength * db / 20)
                re[i] *= g; im[i] *= g
                if (breath > 0f) { val h = breath * AIR * soft[i] * 10f.pow(deep * db / 20); re[i] += h * chance.nextGaussian().toFloat(); im[i] += h * chance.nextGaussian().toFloat() }
                if (i in 1 until Mark.N / 2) { re[Mark.N - i] = re[i]; im[Mark.N - i] = -im[i] }
            }
        }
        fourier.run(re, im, back = true)
        System.arraycopy(out, hop, out, 0, Mark.N - hop)
        java.util.Arrays.fill(out, Mark.N - hop, Mark.N, 0f)
        for (i in 0 until Mark.N) out[i] += re[i] * window[i] / 2
        at += hop
    }

    /** From a loudness, as 16-bit samples have it, to that of one frequency. */
    private companion object { const val AIR = 17f; const val EARLY = 6f; const val FIRST = 4f; const val UNDER = 0.12f; const val SPOKEN = 300f
        const val FULLY = 5L * Mark.RATE; const val STEALTH = 0.4f }
}

/**
 * Looks for the pattern in what it is given. Its beginning is not known: every place is tried at once, and the right one
 * has to stand far above all the others, in one half of the bands as in the other.
 * @param own when the pattern written by this phone itself began, see [Mine]; null for none.
 */
class Finder(private val own: () -> Long? = { null }, private val clock: () -> Long = Mine::clock) {
    private var began: Long? = null
    /** Looks to let go by: what was on its way when our own pattern moved. */
    private var hush = 0
    private val passed = BooleanArray(Mark.PERIOD)

    private fun ours() {
        val b = own() ?: return
        val was = began
        began = b
        if (was == null) return
        val moved = Math.floorMod(b - was, WHOLE)
        if (min(moved, WHOLE - moved) < 300) return
        // What was written at the old place would now pass for somebody else's.
        for (x in sums) java.util.Arrays.fill(x, 0f)
        for (x in fresh) java.util.Arrays.fill(x, 0f)
        twice = 0; alike = 0; briefly = 0; hush = HUSH
    }

    /** Our own voice comes back a little late from the microphone, later from the other end. */
    private fun pass() {
        val b = began ?: return
        val here = Math.floorDiv(clock() - b, 20L)
        for (j in passed.indices) { val late = Math.floorMod(here - (seen - 1 - j), Mark.PERIOD.toLong()); passed[j] = late <= LATE || late >= Mark.PERIOD - SOONER }
    }

    /** How far the best place stands above the others, in standard deviations. For the logs and the tests. */
    var score = 0f
        private set
    var best = 0f
        private set
    /** How much it looks like the pattern, 1 being the pattern itself. */
    private var like = 0f
    var most = 0f
        private set
    /** The same in the very first second, when chance is more generous. */
    var first = 0f
        private set
    private var alike = 0
    @Volatile var found = false
        private set

    private val fourier = Fourier()
    private val window = FloatArray(Mark.N) { 0.5f - 0.5f * cos(2 * PI * it / Mark.N).toFloat() }
    private val past = FloatArray(Mark.N); private var filled = 0
    private val re = FloatArray(Mark.N); private val im = FloatArray(Mark.N)
    private val low = IntArray(Mark.BANDS) { b -> bin(Mark.EDGES[b]) }
    private val high = IntArray(Mark.BANDS) { b -> bin(Mark.EDGES[b + 1]) }
    private fun bin(hz: Int) = (hz * Mark.N + Mark.RATE - 1) / Mark.RATE

    private val pairs = Mark.BANDS - 1
    /** The last looks, two steps of the pattern long: a step is compared with the one before it. */
    private val looks = Array(2 * Mark.LOOKS) { FloatArray(Mark.BANDS + 1) }
    private var seen = 0L
    private var loud = 0f
    /** What is usual for each pair of bands: a voice moves the low ones more. */
    private val usual = FloatArray(pairs) { 5f }
    private val sums = Array(Mark.PERIOD) { FloatArray(pairs) }
    private var twice = 0
    /** The last two and a half seconds alone: a line that stumbled moved the pattern, and what came before would only blur it. */
    private val fresh = Array(FRESH) { FloatArray(pairs) }
    var brief = 0f
        private set
    private var briefly = 0

    /** What the pattern alone would give, look by look. */
    private val wanted: Array<FloatArray> = run {
        fun tone(look: Int, b: Int) = Mark.signs[(look + 2 * Mark.PERIOD) % Mark.PERIOD / Mark.LOOKS][b]
        fun mean(end: Int, b: Int): Float { var v = 0f; for (k in 0 until Mark.LOOKS) v += tone(end - k, b); return v / Mark.LOOKS }
        Array(Mark.PERIOD) { t -> FloatArray(pairs) { b -> (mean(t, b) - mean(t, b + 1)) - (mean(t - Mark.LOOKS, b) - mean(t - Mark.LOOKS, b + 1)) } }
    }

    /** 16-bit little endian, as recorded. @param channels both voices may be mixed. @return true from the moment it is found. */
    fun hear(data: ByteArray, count: Int, channels: Int = 1): Boolean {
        val frame = 2 * channels
        for (f in 0 until count / frame) {
            var v = 0
            for (c in 0 until channels) v += (data[f * frame + 2 * c + 1].toInt() shl 8) or (data[f * frame + 2 * c].toInt() and 0xFF)
            past[Mark.N - Mark.HOP + filled] = v.toFloat() / channels
            if (++filled == Mark.HOP) { filled = 0; look(); System.arraycopy(past, Mark.HOP, past, 0, Mark.N - Mark.HOP) }
        }
        return found
    }

    /** Nothing more will come: what was heard so far decides. */
    fun end(): Boolean {
        if (!found && seen > 2 * Mark.LOOKS) { twice = 4; judge() }
        return found
    }

    private fun look() {
        for (i in 0 until Mark.N) { re[i] = past[i] * window[i]; im[i] = 0f }
        fourier.run(re, im)
        val slot = (seen % looks.size).toInt()
        val l = looks[slot]
        var all = 0f
        for (b in 0 until Mark.BANDS) { var e = 0f; for (i in low[b] until high[b]) e += re[i] * re[i] + im[i] * im[i]; all += e; l[b] = 10 * log10(e + 100f) }
        l[Mark.BANDS] = 10 * log10(all + 100f)
        seen++
        if (seen < looks.size) return
        fun mean(b: Int, back: Int): Float { var v = 0f; for (k in 0 until Mark.LOOKS) v += looks[((seen - 1 - back - k) % looks.size).toInt()][b]; return v / Mark.LOOKS }
        val now = mean(Mark.BANDS, 0)
        loud = max(loud - 0.01f, now)
        // Only while somebody speaks: what lies under it is the noise of the line.
        val last = fresh[((seen - 1) % FRESH).toInt()]
        java.util.Arrays.fill(last, 0f)
        ours()
        if (hush > 0) { hush--; return }
        val worth = ((now - loud + 30f) / 15f).coerceIn(0f, 1f)
        if (now > 25f && worth > 0f) {
            val row = sums[((seen - 1) % Mark.PERIOD).toInt()]
            var a0 = mean(0, 0); var z0 = mean(0, Mark.LOOKS)
            for (b in 0 until pairs) {
                val a1 = mean(b + 1, 0); val z1 = mean(b + 1, Mark.LOOKS)
                val move = (a0 - a1) - (z0 - z1)
                usual[b] = (usual[b] + (if (abs(move) > usual[b]) 0.02f else -0.02f) * worth).coerceIn(1f, 30f)
                val v = tanh(move / (usual[b] * 2.2f)) * worth
                row[b] += v; last[b] = v
                a0 = a1; z0 = z1
            }
        }
        if (seen % EVERY == 0L) judge()
    }

    private val whole = FloatArray(Mark.PERIOD); private val even = FloatArray(Mark.PERIOD)

    private fun judge() {
        pass()
        for (j in 0 until Mark.PERIOD) {
            var e = 0f; var o = 0f
            for (t in 0 until Mark.PERIOD) {
                val a = sums[t]; val w = wanted[(t - j + Mark.PERIOD) % Mark.PERIOD]
                var b = 0
                while (b < pairs) { e += a[b] * w[b]; if (b + 1 < pairs) o += a[b + 1] * w[b + 1]; b += 2 }
            }
            whole[j] = e + o; even[j] = e
        }
        var top = passed.indexOf(false)
        for (j in whole.indices) if (!passed[j] && whole[j] > whole[top]) top = j
        score = above(top) { whole[it] }
        best = max(best, score)
        // Early on, the places are too few to compare: but nothing else looks so much like the pattern for so long.
        var mine = 0f; var its = 0f; var rows = 0
        for (t in 0 until Mark.PERIOD) {
            val a = sums[t]; var q = 0f
            for (v in a) q += v * v
            if (q > 0f) { rows++; mine += q; for (v in wanted[(t - top + Mark.PERIOD) % Mark.PERIOD]) its += v * v }
        }
        val near = if (rows >= TINY && mine > 0f) whole[top] / sqrt(mine * its) else 0f
        like = if (rows >= SHORT) near else 0f
        most = max(most, like)
        if (rows < SHORT) first = max(first, near)
        // Each half of the bands has to say it for itself: a horn or a siren fills a few of them, never both in this way.
        val both = near > PART && halves(Mark.PERIOD) { t, f -> f(sums[t], wanted[(t - top + Mark.PERIOD) % Mark.PERIOD]) } > PART
        val soon = lately()
        brief = max(brief, soon)
        briefly = if (soon > BRIEF) briefly + 1 else 0
        // A chance meeting does not stay, and is seldom seen by both halves.
        twice = if (score > ENOUGH && above(top) { even[it] } > HALF && above(top) { whole[it] - even[it] } > HALF) twice + 1 else 0
        alike = if (both && (like > ALIKE || near > PLAIN)) alike + 1 else 0
        if (twice >= 5 || twice >= 1 && score > SURE || alike >= 2 || briefly >= 2) found = true
        // Lines slip and clocks drift: what is half a minute old counts for half.
        for (r in sums) for (b in r.indices) r[b] *= 0.9977f
    }

    /** The likeness of the half of the bands that shows least of it. */
    private inline fun halves(count: Int, row: (Int, (FloatArray, FloatArray) -> Unit) -> Unit): Float {
        val c = FloatArray(2); val q = FloatArray(2); val z = FloatArray(2)
        for (i in 0 until count) row(i) { a, w ->
            var any = false
            for (v in a) if (v != 0f) { any = true; break }
            if (any) for (b in 0 until pairs) { val h = b and 1; c[h] += a[b] * w[b]; q[h] += a[b] * a[b]; z[h] += w[b] * w[b] }
        }
        return min(if (q[0] > 0f) c[0] / sqrt(q[0] * z[0]) else 0f, if (q[1] > 0f) c[1] / sqrt(q[1] * z[1]) else 0f)
    }

    /** Like [like], for [fresh] alone. */
    private fun lately(): Float {
        var top = 0f; var place = 0
        val from = max(0L, seen - FRESH)
        for (j in 0 until Mark.PERIOD) {
            if (passed[j]) continue
            var both = 0f; var mine = 0f; var its = 0f; var rows = 0
            for (k in from until seen) {
                val a = fresh[(k % FRESH).toInt()]; val w = wanted[((k - j) % Mark.PERIOD + Mark.PERIOD).toInt() % Mark.PERIOD]
                var q = 0f; var c = 0f; var z = 0f
                for (b in 0 until pairs) { q += a[b] * a[b]; c += a[b] * w[b]; z += w[b] * w[b] }
                if (q > 0f) { rows++; mine += q; its += z; both += c }
            }
            if (rows >= FULL && mine > 0f) { val v = both / sqrt(mine * its); if (v > top) { top = v; place = j } }
        }
        if (top > BRIEF && halves((seen - from).toInt()) { i, f -> val k = from + i; f(fresh[(k % FRESH).toInt()], wanted[((k - place) % Mark.PERIOD + Mark.PERIOD).toInt() % Mark.PERIOD]) } <= PART) return 0f
        return top
    }

    private inline fun above(at: Int, v: (Int) -> Float): Float {
        var sum = 0.0; var square = 0.0; var n = 0
        for (j in 0 until Mark.PERIOD) {
            val d = abs(j - at).let { minOf(it, Mark.PERIOD - it) }
            if (d > 12 && !passed[j]) { val x = v(j).toDouble(); sum += x; square += x * x; n++ }
        }
        val mean = sum / n; val dev = sqrt(square / n - mean * mean)
        return if (dev > 1e-6) ((v(at) - mean) / dev).toFloat() else 0f
    }

    private companion object {
        const val EVERY = 5
        const val WHOLE = Mark.PERIOD * 20L
        const val HUSH = 100
        const val LATE = 75L
        const val SOONER = 6L
        const val ENOUGH = 6.7f
        const val SURE = 7.5f
        const val SHORT = 6 * Mark.LOOKS
        const val ALIKE = 0.74f
        const val PART = 0.35f
        const val TINY = 4 * Mark.LOOKS
        const val PLAIN = 0.8f
        const val FRESH = 120
        const val FULL = 90
        const val BRIEF = 0.64f
        const val HALF = 3f
    }
}
