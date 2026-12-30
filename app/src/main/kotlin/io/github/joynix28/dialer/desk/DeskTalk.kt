// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.desk

import java.util.concurrent.ConcurrentHashMap

/** What the keys of the caller do. [NONE]: nothing does it. */
data class DeskKeys(val end: Char = '#', val again: Char = '1', val hear: Char = NONE, val skip: Char = NONE) {
    companion object { const val NONE = ' '; const val ALL = "#*0123456789" }
}

/**
 * What this caller will hear, ready to be played: one channel at [DeskTalk.RATE]. Null: nothing at that moment. What
 * is only needed later may be put in while the call goes on.
 */
internal class DeskScript(
    val start: DeskRules.Start, @Volatile var welcome: Say? = null, @Volatile var away: Say? = null, @Volatile var busy: Say? = null, @Volatile var closed: Say? = null,
    @Volatile var beep: Say? = null, @Volatile var again: Say? = null, @Volatile var bye: Say? = null,
    /** Goes round and round. */
    @Volatile var music: Bed? = null,
    /** In its place while the phone rings; null: the music goes on. */
    @Volatile var ringing: Bed? = null,
    val silentRing: Boolean = false,
    /** "Please hold the line", every [holdMs] without a voice; 0: never. */
    @Volatile var hold: Say? = null, val holdMs: Int = 0,
    /** For somebody who would rather leave a message than wait. */
    @Volatile var leave: Say? = null,
    val under: Boolean = true, val behind: Float = 0.24f, val pauseMs: Int = 1_000, val ringMs: Int = 25_000,
    /** The phone rings for so long, then rests for so long, and so on; 0: it rings without a rest. */
    val burstMs: Int = 0, val restMs: Int = 0,
    val message: Boolean = true, val messageMs: Int = 120_000,
    /** So much silence ends the message; 0: only a key does, or hanging up. */
    val quietMs: Int = 6_000,
    /** Null: keys are sounds like any other. */
    val keys: DeskKeys? = DeskKeys(),
) {
    /** Still being spoken: null does not mean silence there yet. */
    val making: MutableSet<DeskSlot> = ConcurrentHashMap.newKeySet()
}

/**
 * What happens to somebody the switchboard has answered, twenty milliseconds at a time: they are greeted, the phone
 * rings, and if nobody comes they may leave a message, end it with a key, hear it, begin it again.
 *
 * It knows neither the clock nor Android: [next] is asked for each piece of sound to send, [hear] is given each
 * piece that arrives. Safe from any thread. Pure code.
 */
internal class DeskTalk(private val s: DeskScript, private val note: (String) -> Unit = {}, private val tell: (Event) -> Unit = {}) {
    enum class State {
        WELCOME, PAUSE, RINGING, AWAY, BUSY, CLOSED, BEEP, MESSAGE, AGAIN, HEAR, BYE, TAKEN, OVER;
        /** The user may still come to the phone. */
        val open: Boolean get() = this != TAKEN && this != OVER
        val greets: Boolean get() = this == WELCOME || this == PAUSE || this == RINGING
    }

    /** MOVED: another state. RING, QUIET: from now on the phone rings, or does not any more; REST, MORE: a pause in the ringing. HANG_UP: all has been said. */
    enum class Event { MOVED, RING, REST, MORE, QUIET, HANG_UP }

    @Volatile var state = State.WELCOME
        private set
    /** Pieces since this state began. */
    private var ticks = 0
    private val mix = Mixer(s.behind)
    private val ear = KeyEar(RATE).apply {
        // Which figure somebody touched is nobody's business, unless it means something here.
        over = { h -> note((if (h.sure) "a key heard" else "something like a key, not taken") + ": ${if (h.key == '#' || h.key == '*' || s.keys?.run { h.key == end || h.key == again || h.key == hear || h.key == skip } == true) h.key else "a figure"}, ${h.ms} ms, ${h.share} % of the sound, ${h.db} dB") }
    }
    /** Pieces since the beginning, and when a key was last taken. */
    private var clock = 0
    private var pressed = 0 to ' '
    private var take = Take()
    private var kept: Take? = null
    private var after = 0
    private var skip = 0
    private var begun = false
    /** Since the last word while they wait. */
    private var idle = 0
    /** They did not want to wait. */
    private var chose = false
    /** The words of this state were not ready when it began. */
    private var late = false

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
        if (late) {
            // Said as soon as they are there. For ever would be too long: on without them.
            val w = words(state)
            if (w == null && making(state) && ms < LATE_MS) return
            late = false
            if (w != null) mix.say(w, 300)
        }
        when (state) {
            State.WELCOME -> if (!mix.talking) enter(State.PAUSE, told)
            State.PAUSE -> { patience(s.pauseMs - ms + s.ringMs); if (ms >= s.pauseMs) enter(State.RINGING, told) }
            State.RINGING -> { patience(s.ringMs - ms); if (ms >= s.ringMs) enter(State.AWAY, told) else beat(ms, told) }
            State.AWAY, State.BUSY, State.CLOSED -> if (!mix.talking) { after += MS; if (s.message) enter(State.BEEP, told) else if (after > 400) over(told) }
            State.BEEP -> if (!mix.talking) enter(State.MESSAGE, told)
            // Its end is decided by what is heard; this is for a line on which nothing arrives.
            State.MESSAGE -> if (ms >= s.messageMs + 1_500) done(told)
            State.AGAIN -> if (!mix.talking) { after += MS; if (after > CHOICE_MS) enter(State.BYE, told) }
            State.HEAR -> if (!mix.talking) enter(State.AGAIN, told)
            State.BYE -> if (!mix.talking) { after += MS; if (after > 300) over(told) }
            State.TAKEN, State.OVER -> Unit
        }
    }

    /** "Please hold" comes back after a while, unless there is no time left to say it. */
    private fun patience(leftMs: Int) {
        val h = s.hold
        if (s.holdMs <= 0 || h == null) return
        if (mix.talking) { idle = 0; return }
        idle += MS
        if (idle >= s.holdMs && leftMs > h.ms + 1_500) { idle = 0; mix.say(h, 400) }
    }

    /** Ten minutes of ringing without a rest would drive anybody out of the house. */
    private fun beat(ms: Int, told: MutableList<Event>) {
        if (s.burstMs <= 0 || s.restMs <= 0) return
        val at = ms % (s.burstMs + s.restMs)
        if (at == s.burstMs) told += Event.REST else if (at == 0) told += Event.MORE
    }

    private fun slot(st: State): DeskSlot? = when (st) {
        State.WELCOME -> DeskSlot.WELCOME; State.AWAY -> if (chose) DeskSlot.LEAVE else DeskSlot.AWAY; State.BUSY -> DeskSlot.BUSY; State.CLOSED -> DeskSlot.CLOSED; State.BEEP -> DeskSlot.BEEP; State.AGAIN -> DeskSlot.AGAIN; State.BYE -> DeskSlot.BYE
        else -> null
    }
    private fun making(st: State): Boolean = slot(st)?.let { it in s.making } == true
    private fun words(st: State): Say? = when (slot(st)) {
        DeskSlot.WELCOME -> s.welcome; DeskSlot.LEAVE -> s.leave; DeskSlot.AWAY -> s.away; DeskSlot.BUSY -> s.busy; DeskSlot.CLOSED -> s.closed; DeskSlot.BEEP -> s.beep; DeskSlot.AGAIN -> s.again; DeskSlot.BYE -> s.bye
        else -> null
    }

    private fun enter(to: State, told: MutableList<Event>) {
        if (state == State.RINGING) told += Event.QUIET
        state = to
        ticks = 0
        after = 0
        told += Event.MOVED
        late = words(to) == null && making(to)
        when (to) {
            State.WELCOME -> {
                val bed = s.under || s.welcome == null
                if (bed) mix.music(s.music, 500)
                // A second of music first: whoever calls has time to bring the phone back to the ear.
                mix.say(s.welcome, if (bed && s.music != null) 1_100 else 350)
            }
            State.PAUSE -> { idle = 0; if (s.music != null) mix.music(s.music, 500) }
            State.RINGING -> { if (s.silentRing) mix.hushMusic(300) else if (s.ringing != null) mix.music(s.ringing, 60); told += Event.RING }
            State.AWAY, State.BUSY, State.CLOSED -> { val was = mix.sounding; mix.hushMusic(500); mix.say(words(to), if (was) 700 else 350) }
            State.BEEP -> { mix.hushMusic(200); mix.say(s.beep, 250) }
            State.MESSAGE -> { take = Take(); skip = SKIP_MS / MS }
            State.AGAIN -> mix.say(s.again, 300)
            State.HEAR -> mix.say(kept?.raw(), 300)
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
            // Somebody who has not begun yet is given a little more time than somebody who has finished.
            if (state == State.MESSAGE && (s.quietMs > 0 && take.quietMs >= s.quietMs + (if (take.voiceMs > 0) 0 else NOBODY_MS) || take.ms >= s.messageMs)) done(told)
        }
        told.forEach(tell)
    }

    /** The phone was told the name of a key: its sound never came, or comes as well. */
    fun key(k: Char) { val told = ArrayList<Event>(2); synchronized(this) { press(k, told, 0) }; told.forEach(tell) }

    /** @param tail the pieces of the message that hold the sound of the key. */
    private fun press(k: Char, told: MutableList<Event>, tail: Int) {
        // One touch may come twice, by its sound and by its name, or with a hole in the middle.
        val keys = s.keys ?: return
        if (pressed.second == k && clock - pressed.first < TWICE_MS / MS) return
        pressed = clock to k
        when (state) {
            State.WELCOME, State.PAUSE, State.RINGING -> if (k == keys.skip && s.message) { chose = true; enter(State.AWAY, told) }
            // They know the rest of the announcement: straight to the beep.
            State.AWAY, State.BUSY, State.CLOSED -> if ((k == keys.end || k == keys.skip) && s.message) enter(State.BEEP, told)
            State.MESSAGE -> if (k == keys.end && skip == 0) { take.cut(tail); done(told) }
            State.AGAIN, State.HEAR -> if (k == keys.again) enter(State.BEEP, told) else if (k == keys.hear) enter(State.HEAR, told) else if (k == keys.end) enter(State.BYE, told)
            else -> Unit
        }
    }

    /** The message is complete, or there is none. */
    private fun done(told: MutableList<Event>) {
        keep()
        level = 0f
        // The keys were announced before the beep: said again only to somebody who did leave something.
        enter(if (kept != null && s.keys?.run { again != DeskKeys.NONE || hear != DeskKeys.NONE } == true) State.AGAIN else State.BYE, told)
    }

    /** One that was begun again only takes the place of the first once there is something in it. */
    private fun keep() { if (take.worth) kept = take; take = Take() }

    // --- Commands

    /** The user picks up. */
    fun answer() { val told = ArrayList<Event>(2); synchronized(this) { if (state.open) enter(State.TAKEN, told) }; told.forEach(tell) }

    /** The user has no time: the caller is told, and may leave a message. */
    fun refuse() { val told = ArrayList<Event>(2); synchronized(this) { if (state.greets) enter(State.BUSY, told) }; told.forEach(tell) }

    /** A rehearsal does not wait for ten minutes: on to what comes next. */
    fun pass() {
        val told = ArrayList<Event>(2)
        synchronized(this) {
            when (state) {
                State.WELCOME -> { mix.say(null, 0); enter(State.PAUSE, told) }
                State.PAUSE -> { mix.say(null, 0); enter(State.RINGING, told) }
                State.RINGING -> enter(State.AWAY, told)
                State.AWAY, State.BUSY, State.CLOSED -> if (s.message) enter(State.BEEP, told) else over(told)
                State.AGAIN, State.HEAR -> enter(State.BYE, told)
                State.BYE -> over(told)
                State.BEEP, State.MESSAGE, State.TAKEN, State.OVER -> Unit
            }
        }
        told.forEach(tell)
    }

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
        /** Where a voice is heard first, and last. */
        private var first = -1
        private var last = -1
        private var power = 0.0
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
            if (voice) { voiceMs += MS; quietMs = 0; power += r.toDouble() * r; if (first < 0) first = frames.size - 1; last = frames.size - 1 } else quietMs += MS
        }

        /** As it came, for the caller who wants to hear it: at once, whatever its length. */
        fun raw(): Say? {
            if (first < 0) return null
            val loud = kotlin.math.sqrt(power / (voiceMs / MS).coerceAtLeast(1)).toFloat().coerceAtLeast(1f)
            return Say(ArrayList(frames.subList((first - 12).coerceAtLeast(0), minOf(frames.size, last + 20))), breathMs = 0, gain = (3_500f / loud).coerceIn(0.4f, 5f))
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
        /** Nobody speaks at all: so much more. */
        const val NOBODY_MS = 3_000
        const val TWICE_MS = 1_200
        /** Words that are not ready yet are waited for, with the music on. */
        const val LATE_MS = 9_000
        /** To press a key. */
        const val CHOICE_MS = 7_000
    }
}
