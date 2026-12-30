// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.desk

import java.nio.ShortBuffer

/**
 * Something said to the caller: its parts one after the other, with a breath between two, the whole of it several
 * times if need be.
 */
internal class Say(val parts: List<ShortArray>, val times: Int = 1, val gapMs: Int = 1_000, val breathMs: Int = BREATH_MS, val gain: Float = 1f) {
    constructor(one: ShortArray) : this(listOf(one))
    /** From the first to the last word. */
    val ms: Int get() = (parts.sumOf { it.size } / (DeskTalk.RATE / 1000) + breathMs * (parts.size - 1).coerceAtLeast(0)) * times + gapMs * (times - 1)

    companion object {
        const val BREATH_MS = 300
        fun of(parts: List<ShortArray>, times: Int = 1, gapMs: Int = 1_000): Say? = parts.filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() }?.let { Say(it, times.coerceAtLeast(1), gapMs.coerceAtLeast(0)) }
    }
}

/** Music: one piece after the other, and from the first one again. The pieces may stay in their files, see DeskSounds. */
internal class Bed(val parts: List<ShortBuffer>, val gain: Float = 1f) {
    constructor(one: ShortArray) : this(listOf(ShortBuffer.wrap(one)))
    val ms: Int get() = parts.sumOf { it.limit() } / (DeskTalk.RATE / 1000)

    companion object { fun of(parts: List<ShortBuffer>, gain: Float = 1f): Bed? = parts.filter { it.limit() > 0 }.takeIf { it.isNotEmpty() }?.let { Bed(it, gain) } }
}

/** The music, and a voice in front of it, twenty milliseconds at a time. @param behind how loud the music stays behind a voice, 0 to 1. Pure code. */
internal class Mixer(private val behind: Float = 0.24f) {
    private var bed: Bed? = null
    private var next: Bed? = null
    private var piece = 0
    private var bedAt = 0
    private var gain = 0f
    private var goal = 0f
    private var step = 0f
    private var voice: Say? = null
    private var part = 0
    private var time = 0
    private var voiceAt = 0
    /** Pieces of silence before the voice goes on. */
    private var wait = 0

    val talking: Boolean get() = voice != null
    val sounding: Boolean get() = bed != null && gain > 0.05f

    private fun turn(to: Float, ms: Int) { goal = to; step = 1f / (DeskTalk.RATE / 1000f * ms.coerceAtLeast(1)) }
    private fun front() = if (voice != null) behind else 1f
    private fun begin(b: Bed, ms: Int) { bed = b; next = null; piece = 0; bedAt = 0; gain = 0f; turn(front(), ms) }

    fun music(b: Bed?, ms: Int) {
        if (b == null) { hushMusic(ms); return }
        if ((next ?: bed) === b) { if (next == null) turn(front(), ms); return }
        // Another one: the first goes away before it.
        if (sounding) { next = b; turn(0f, 220) } else begin(b, ms)
    }

    fun hushMusic(ms: Int) { next = null; turn(0f, ms) }

    /** @param afterMs quiet, or only music, before the first word. */
    fun say(s: Say?, afterMs: Int) {
        val was = voice != null
        voice = s
        part = 0; time = 0; voiceAt = 0
        wait = if (s == null) 0 else afterMs / DeskTalk.MS
        // Broken off: the music does not stay in the background for nobody.
        if (was && s == null && goal == behind) turn(1f, 600)
    }

    fun stop() { bed = null; next = null; voice = null; gain = 0f; goal = 0f }

    fun next(): ShortArray? {
        // The music draws back a moment before the voice, and comes forward again after it.
        if (voice != null && wait == DUCK_AHEAD && goal > behind) turn(behind, 350)
        val v = voice?.takeIf { wait <= 0 }
        if (voice != null && wait > 0) wait--
        val b = bed
        val dead = b == null || gain <= 0f && goal <= 0f
        if (dead) { bed = null; next?.let { begin(it, 60) } }
        if (dead && v == null) return if (voice != null) ShortArray(DeskTalk.FRAME) else null
        val o = ShortArray(DeskTalk.FRAME)
        // Both may come to the end of a part in the middle of a piece: the next one follows without a hole.
        for (i in o.indices) {
            var x = 0.0
            if (!dead && b != null) {
                gain = if (gain < goal) minOf(goal, gain + step) else maxOf(goal, gain - step)
                val s = b.parts[piece]
                x += s.get(bedAt) * gain * b.gain
                if (++bedAt >= s.limit()) { bedAt = 0; piece = (piece + 1) % b.parts.size }
            }
            if (v != null && voice != null && wait <= 0) {
                val s = v.parts[part]
                if (voiceAt < s.size) x += s[voiceAt++] * v.gain
                if (voiceAt >= s.size) follow(v)
            }
            o[i] = Levels.soft(x)
        }
        return o
    }

    /** What comes after this part: another one, the first one again, or nothing. */
    private fun follow(v: Say) {
        voiceAt = 0
        val quiet = when {
            ++part < v.parts.size -> v.breathMs
            ++time < v.times -> { part = 0; v.gapMs }
            else -> { voice = null; if (goal == behind) turn(1f, 900); return }
        }
        wait = quiet / DeskTalk.MS
        // Long enough for the music to come forward and draw back again.
        if (quiet >= OPEN_MS && goal == behind) turn(1f, 700)
    }

    private companion object { const val DUCK_AHEAD = 12; const val OPEN_MS = 2_500 }
}
