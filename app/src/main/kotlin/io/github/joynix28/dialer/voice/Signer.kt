// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.voice

import io.github.joynix28.mark.Marker
import io.github.joynix28.mark.Mine
import kotlin.math.abs
import kotlin.math.sqrt

/** What is done to a voice on its way out, at 16 kHz. Not from two threads at once. */
internal interface Turner : AutoCloseable {
    /** @param x a multiple of 160 samples. @return about as many. */
    fun push(x: ShortArray): ShortArray
    override fun close() = Unit
}

/**
 * The user refuses to be recorded by the other person: the pattern that says so is written in their voice as it leaves, see Mark.
 * Nothing is added to it and nothing stands in its place, it is the same voice thirty milliseconds later.
 *
 * Protector asks for it. In the calls of other apps it does it alone; here the line, the microphone and our own recording are in
 * the hands of this app already, and of two apps that hold one line at the same time, one hears nothing.
 *
 * @param inner the voice may be changed as well. @param strong more plainly, for bad lines. @param records our own recording goes on
 * meanwhile: it is told where the pattern is, or it would take our user for somebody who refuses.
 */
internal class Signer(private val inner: Turner?, strong: Boolean, private val records: () -> Boolean, private val clock: () -> Long = Mine::clock) : Turner {
    private val marker = Marker(if (strong) 5f else 3f, if (strong) 12f else 0f).apply { open(); repeat(3) { move() } }
    private val level = Level()
    private var told = Long.MIN_VALUE
    // Each move makes the other phone begin again: not before it had the time to find the first place.
    private var next = clock() + 25_000 + (0..5_000).random()
    private var words: ShortArray? = null
    private var at = 0

    /** The same sound before the pattern was written in it: what our own recording keeps. */
    var clean = ShortArray(0)
        private set

    /** How many times louder than it came. */
    val raised: Float get() = level.gain

    /** A sentence in place of what the user says, whole and loud. They speak right after it. Any thread. */
    @Synchronized fun say(pcm: ShortArray) { words = pcm; at = 0 }

    @Synchronized private fun spoken(y: ShortArray) {
        val w = words ?: return
        for (i in y.indices) y[i] = if (at + i < w.size) w[at + i] else 0
        at += y.size
        if (at >= w.size) words = null
    }

    override fun push(x: ShortArray): ShortArray {
        val y = inner?.push(x) ?: x.copyOf().also(level::even)
        spoken(y)
        clean = y.copyOf()
        marker.write(y)
        val now = clock()
        // Two people who both refuse may be at the same place by chance: not for long, while this phone records.
        if (now >= next) { if (records()) { marker.move(); told = Long.MIN_VALUE }; next = now + 30_000 + (0..10_000).random() }
        if (told == Long.MIN_VALUE || now - told > 3_000) { told = now; Mine.say(marker.began(now)) }
        return y
    }

    override fun close() { inner?.close() }
}

/**
 * The bare microphone is softer than the one Android prepares for a call. Brought to the usual loudness of a telephone, slowly, going
 * by what is spoken alone. It leaves room above the loudest moments: the signal raises some bands of the voice, and what goes over
 * the top crackles.
 */
internal class Level {
    private var floor = 200f
    /** Believed to be right until it was heard to be soft. */
    private var loud = USUAL
    var gain = 1f
        private set

    fun even(x: ShortArray) {
        if (x.isEmpty()) return
        var e = 0.0; var top = 1
        for (s in x) { e += s.toDouble() * s; top = maxOf(top, abs(s.toInt())) }
        val v = sqrt(e / x.size).toFloat()
        floor = if (v < floor) v * 0.2f + floor * 0.8f else (floor * 1.004f).coerceAtMost(600f)
        if (v > maxOf(150f, floor * 3)) loud += (v - loud) * if (v > loud) 0.1f else 0.01f
        val want = (USUAL / loud).coerceIn(1f, MOST)
        val to = minOf(gain + (want - gain) * 0.03f, ROOM / top)
        // From one to the other bit by bit: a step would be heard. Downwards in three milliseconds: the loud moment is already here.
        val over = if (to < gain) minOf(QUICK, x.size) else x.size
        for (i in x.indices) x[i] = (x[i] * (if (i >= over) to else gain + (to - gain) * i / over)).toInt().coerceIn(-32_768, 32_767).toShort()
        gain = to
    }

    private companion object { const val USUAL = 3_200f; const val MOST = 4f; const val ROOM = 20_000f; const val QUICK = 48 }
}

/** Late speech is caught up in the pauses: a block in which nobody speaks is left out while too much is waiting to be heard. */
internal class Pause {
    private var floor = 200f

    fun here(x: ShortArray): Boolean {
        var e = 0.0
        for (s in x) e += s.toDouble() * s
        val v = sqrt(e / x.size.coerceAtLeast(1)).toFloat()
        floor = if (v < floor) v * 0.2f + floor * 0.8f else (floor * 1.01f).coerceAtMost(600f)
        return v < floor * 1.8f + 20
    }
}
