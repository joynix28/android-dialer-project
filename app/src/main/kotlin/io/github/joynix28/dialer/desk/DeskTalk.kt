// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.desk

/**
 * What this caller will hear, ready to be played: one channel at [DeskTalk.RATE]. Null: nothing at that moment. What
 * is only needed later may be put in while the call goes on.
 */
internal class DeskScript(
    val start: DeskRules.Start, @Volatile var welcome: ShortArray? = null, @Volatile var away: ShortArray? = null, @Volatile var busy: ShortArray? = null, @Volatile var closed: ShortArray? = null,
    @Volatile var beep: ShortArray? = null, @Volatile var again: ShortArray? = null, @Volatile var bye: ShortArray? = null,
    /** Goes round and round. */
    @Volatile var music: ShortArray? = null,
    /** In its place while the phone rings; null: the music goes on. */
    @Volatile var ringing: ShortArray? = null,
    val silentRing: Boolean = false,
    val under: Boolean = true, val pauseMs: Int = 1_000, val ringMs: Int = 25_000, val message: Boolean = true, val messageMs: Int = 120_000, val keys: Boolean = true,
)

/**
 * What happens to somebody the switchboard has answered, twenty milliseconds at a time: they are greeted, the phone
 * rings, and if nobody comes they may leave a message, end it with #, begin it again with 1.
 *
 * It knows neither the clock nor Android: [next] is asked for each piece of sound to send, [hear] is given each
 * piece that arrives. Safe from any thread. Pure code.
 */
internal class DeskTalk(private val s: DeskScript, private val note: (String) -> Unit = {}, private val tell: (Event) -> Unit = {}) {
    enum class State {
        WELCOME, PAUSE, RINGING, AWAY, BUSY, CLOSED, BEEP, MESSAGE, AGAIN, BYE, TAKEN, OVER;
        /** The user may still come to the phone. */
        val open: Boolean get() = this != TAKEN && this != OVER
        val greets: Boolean get() = this == WELCOME || this == PAUSE || this == RINGING
    }

    /** MOVED: another state. HANG_UP: all has been said. */
    enum class Event { MOVED, RING, QUIET, HANG_UP }

    @Volatile var state = State.WELCOME
        private set
    /** Pieces since this state began. */
    private var ticks = 0
    private val mix = Mixer()
    private val ear = KeyEar(RATE).apply {
        over = { h -> note((if (h.sure) "a key heard" else "something like a key, not taken") + ": ${if (h.key == '#' || h.key == '1' || h.key == '*') h.key else "a figure"}, ${h.ms} ms, ${h.share} % of the sound, ${h.db} dB") }
    }
    /** Pieces since the beginning, and when a key was last taken. */
    private var clock = 0
    private var pressed = 0 to ' '
    private var take = Take()
    private var kept: Take? = null
    private var after = 0
    private var skip = 0
    private var begun = false

    /** Of the message being left, for the screen. */
    val spokenMs: Int get() = if (state == State.MESSAGE) take.ms else kept?.ms ?: 0
    /** 0 to 1. */
    @Volatile var level = 0f
        private set

    // --- Sound

    /** The next 20 ms for the caller; null: silence. */
    fun next(): ShortArray? {
        val told = ArrayList<Event>(2)
        val f = synchronized(this) {
            if (!begun) { begun = true; enter(when (s.start) { DeskRules.Start.WELCOME -> State.WELCOME; DeskRules.Start.AWAY -> State.AWAY; DeskRules.Start.CLOSED -> State.CLOSED }, told) }
            if (!state.open) null else { ticks++; clock++; move(told); mix.next() }
        }
        told.forEach(tell)
        return f
    }

    private fun move(told: MutableList<Event>) {
        val ms = ticks * MS
        when (state) {
            State.WELCOME -> if (!mix.talking) enter(State.PAUSE, told)
            State.PAUSE -> if (ms >= s.pauseMs) enter(State.RINGING, told)
            State.RINGING -> if (ms >= s.ringMs) enter(State.AWAY, told)
            State.AWAY, State.BUSY, State.CLOSED -> if (!mix.talking) { after += MS; if (s.message) enter(State.BEEP, told) else if (after > 400) over(told) }
            State.BEEP -> if (!mix.talking) enter(State.MESSAGE, told)
            // Its end is decided by what is heard; this is for a line on which nothing arrives.
            State.MESSAGE -> if (ms >= s.messageMs + 1_500) done(told)
            State.AGAIN -> if (!mix.talking) { after += MS; if (after > CHOICE_MS) enter(State.BYE, told) }
            State.BYE -> if (!mix.talking) { after += MS; if (after > 300) over(told) }
            State.TAKEN, State.OVER -> Unit
        }
    }

    private fun enter(to: State, told: MutableList<Event>) {
        if (state == State.RINGING) told += Event.QUIET
        state = to
        ticks = 0
        after = 0
        told += Event.MOVED
        when (to) {
            State.WELCOME -> {
                val bed = s.under || s.welcome == null
                if (bed) mix.music(s.music, 500)
                // A second of music first: whoever calls has time to bring the phone back to the ear.
                mix.say(s.welcome, if (bed && s.music != null) 1_100 else 350)
            }
            State.PAUSE -> if (s.music != null) mix.music(s.music, 500)
            State.RINGING -> { if (s.silentRing) mix.hushMusic(300) else if (s.ringing != null) mix.music(s.ringing, 60); told += Event.RING }
            State.AWAY, State.BUSY, State.CLOSED -> { val was = mix.sounding; mix.hushMusic(500); mix.say(when (to) { State.AWAY -> s.away; State.BUSY -> s.busy; else -> s.closed }, if (was) 700 else 350) }
            State.BEEP -> { mix.hushMusic(200); mix.say(s.beep, 250) }
            State.MESSAGE -> { take = Take(); skip = SKIP_MS / MS }
            State.AGAIN -> mix.say(s.again, 300)
            State.BYE -> mix.say(s.bye, 200)
            State.TAKEN, State.OVER -> mix.stop()
        }
    }

    private fun over(told: MutableList<Event>) { state = State.OVER; mix.stop(); told += Event.MOVED; told += Event.HANG_UP }

    /** 20 ms of the caller. */
    fun hear(f: ShortArray) {
        val told = ArrayList<Event>(2)
        synchronized(this) {
            val key = ear.add(f)
            // The echo of the beep, not a word of the caller: nobody answers that fast.
            if (state == State.MESSAGE) if (skip > 0) skip-- else { take.add(f); level = take.level }
            if (key != null) press(key, told, ear.lasting + 2)
            if (state == State.MESSAGE && (take.voiceMs > 0 && take.quietMs >= QUIET_MS || take.voiceMs == 0 && take.ms >= NOBODY_MS || take.ms >= s.messageMs)) done(told)
        }
        told.forEach(tell)
    }

    /** The phone was told the name of a key: its sound never came, or comes as well. */
    fun key(k: Char) { val told = ArrayList<Event>(2); synchronized(this) { press(k, told, 0) }; told.forEach(tell) }

    /** @param tail the pieces of the message that hold the sound of the key. */
    private fun press(k: Char, told: MutableList<Event>, tail: Int) {
        // One touch may come twice, by its sound and by its name, or with a hole in the middle.
        if (!s.keys || pressed.second == k && clock - pressed.first < TWICE_MS / MS) return
        pressed = clock to k
        when (state) {
            State.MESSAGE -> if (k == '#' && skip == 0) { take.cut(tail); done(told) }
            State.AGAIN -> if (k == '1') enter(State.BEEP, told) else if (k == '#') enter(State.BYE, told)
            // They know the rest of the announcement: straight to the beep.
            State.AWAY, State.BUSY, State.CLOSED -> if (k == '#' && s.message) enter(State.BEEP, told)
            else -> Unit
        }
    }

    /** The message is complete, or there is none. */
    private fun done(told: MutableList<Event>) {
        keep()
        level = 0f
        // The keys were announced before the beep: said again only to somebody who did leave something.
        enter(if (kept != null && s.keys) State.AGAIN else State.BYE, told)
    }

    /** One that was begun again only takes the place of the first once there is something in it. */
    private fun keep() { if (take.worth) kept = take; take = Take() }

    // --- Commands

    /** The user picks up. */
    fun answer() { val told = ArrayList<Event>(2); synchronized(this) { if (state.open) enter(State.TAKEN, told) }; told.forEach(tell) }

    /** The user has no time: the caller is told, and may leave a message. */
    fun refuse() { val told = ArrayList<Event>(2); synchronized(this) { if (state.greets) enter(State.BUSY, told) }; told.forEach(tell) }

    /** What was left after the beep. [sound] takes a moment: not on the main thread. */
    inner class Message(private val take: Any) { val ms: Int get() = (take as Take).ms; fun sound(): ShortArray = (take as Take).sound() }

    /** The line is closed. @return the message, null when there is none. */
    fun finish(): Message? {
        val told = ArrayList<Event>(2)
        val m = synchronized(this) {
            if (state == State.MESSAGE) keep()
            if (state.open) enter(State.OVER, told)
            kept
        }
        told.forEach(tell)
        return m?.let(::Message)
    }

    /** The music, and a voice in front of it. */
    private class Mixer {
        private var bed: ShortArray? = null
        private var next: ShortArray? = null
        private var bedAt = 0
        private var gain = 0f
        private var goal = 0f
        private var step = 0f
        private var voice: ShortArray? = null
        private var voiceAt = 0
        private var wait = 0

        val talking: Boolean get() = voice != null
        val sounding: Boolean get() = bed != null && gain > 0.05f

        private fun turn(to: Float, ms: Int) { goal = to; step = 1f / (RATE / 1000f * ms.coerceAtLeast(1)) }

        fun music(s: ShortArray?, ms: Int) {
            val now = next ?: bed
            if (s == null || s.isEmpty()) { hushMusic(ms); return }
            if (now === s) { next = null; turn(if (voice != null) DUCK else 1f, ms); return }
            // Another one: the first goes away before it.
            if (sounding) { next = s; turn(0f, 220) } else { bed = s; next = null; bedAt = 0; gain = 0f; turn(1f, ms) }
        }

        fun hushMusic(ms: Int) { next = null; turn(0f, ms) }

        fun say(s: ShortArray?, afterMs: Int) {
            voice = s?.takeIf { it.isNotEmpty() }
            voiceAt = 0
            wait = if (voice == null) 0 else afterMs / MS
        }

        fun stop() { bed = null; next = null; voice = null; gain = 0f; goal = 0f }

        fun next(): ShortArray? {
            // The music draws back a moment before the voice, and comes forward again after it.
            if (voice != null && wait == DUCK_AHEAD && goal > DUCK) turn(DUCK, 350)
            val v = voice?.takeIf { wait <= 0 }
            if (voice != null && wait > 0) wait--
            val b = bed
            val dead = b == null || gain <= 0f && goal <= 0f
            if (dead) { bed = null; next?.let { bed = it; next = null; bedAt = 0; turn(1f, 60) } }
            if (dead && v == null) return if (voice != null) ShortArray(FRAME) else null
            val o = ShortArray(FRAME)
            for (i in 0 until FRAME) {
                var x = 0.0
                if (!dead && b != null) {
                    gain = if (gain < goal) minOf(goal, gain + step) else maxOf(goal, gain - step)
                    x += b[bedAt] * gain
                    if (++bedAt >= b.size) bedAt = 0
                }
                if (v != null && voiceAt < v.size) x += v[voiceAt++].toInt()
                o[i] = Levels.soft(x)
            }
            if (v != null && voiceAt >= v.size) { voice = null; if (goal == DUCK) turn(1f, 900) }
            return o
        }

        private companion object { const val DUCK = 0.24f; const val DUCK_AHEAD = 12 }
    }

    /** What the caller leaves after the beep. */
    private class Take {
        private val frames = ArrayList<ShortArray>()
        private val levels = FloatArray(125)
        private val sorted = FloatArray(125)
        private var seen = 0
        var voiceMs = 0
            private set
        var quietMs = 0
            private set
        var level = 0f
            private set
        val ms: Int get() = frames.size * MS
        /** A breath or a click is not a message. */
        val worth: Boolean get() = voiceMs >= 400

        fun add(f: ShortArray) {
            frames += f
            var e = 0.0
            for (v in f) e += v.toDouble() * v
            val r = kotlin.math.sqrt(e / f.size).toFloat()
            level = level * 0.6f + (kotlin.math.sqrt(r / 6_000f)).coerceIn(0f, 1f) * 0.4f
            levels[seen++ % levels.size] = r
            val n = minOf(seen, levels.size)
            levels.copyInto(sorted, 0, 0, n)
            sorted.sort(0, n)
            // Between two words a voice falls back to the noise of the place: the quietest tenth tells how loud that is.
            val voice = r > maxOf((if (n < 12) 0f else sorted[n / 10]) * 2.6f, 260f)
            if (voice) { voiceMs += MS; quietMs = 0 } else quietMs += MS
        }

        /** The last pieces were a key, not the message. */
        fun cut(n: Int) { repeat(minOf(n, frames.size)) { frames.removeAt(frames.size - 1) } }

        /** Without the silence around it, and loud enough to be understood in the street. */
        fun sound(): ShortArray {
            val all = ShortArray(frames.sumOf { it.size })
            var i = 0
            for (f in frames) { f.copyInto(all, i); i += f.size }
            return Levels.fade(Levels.even(Levels.trim(all, RATE, 350), RATE, Levels.VOICE, 20.0), RATE)
        }
    }

    companion object {
        const val RATE = 16_000
        const val FRAME = RATE / 50
        const val MS = 20
        const val SKIP_MS = 300
        /** After the last word, the message is over. */
        const val QUIET_MS = 6_000
        /** Nobody speaks at all. */
        const val NOBODY_MS = 9_000
        const val TWICE_MS = 1_200
        /** To press 1. */
        const val CHOICE_MS = 7_000
    }
}
