// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

/**
 * What was said on the line, in order. The caller's words arrive twice: at once from the service that
 * talks, a guess that is often wrong and late, then written again from the sound itself. The second
 * takes the place of the first. Pure code; times in milliseconds of any clock.
 *
 * @param apart a silence of this length begins another line, even if nobody answered.
 */
internal class Transcript(private val apart: Long = Long.MAX_VALUE) {
    class Entry(val id: Int, val assistant: Boolean, val from: Long) {
        var exact = ""
        /** Guessed since the last exact text. */
        var guess = ""
        var done = false
        /** Its sound was caught: exact words will come. */
        var sound = false
        /** Those exact words came, or will not. */
        var settled = false
        val text: String get() = if (exact.isEmpty()) guess else if (guess.isBlank()) exact else exact + " " + guess.trim()
    }

    private val list = ArrayList<Entry>()
    private var ids = 0
    /** End of the caller's last sound, and where it went. */
    private var heardAt = Long.MIN_VALUE / 2
    private var heardIn = -1

    @Synchronized fun entries(): List<Entry> = list.filter { it.text.isNotBlank() }

    /** @return true when the assistant begins to speak. */
    @Synchronized fun told(text: String, done: Boolean, now: Long): Boolean {
        val last = list.lastOrNull()
        if (last != null && last.assistant && !last.done) { last.guess += text; last.done = done; return false }
        if (text.isBlank()) return false
        if (last != null) last.done = true
        list += Entry(ids++, true, now).also { it.guess = text.trimStart(); it.done = done }
        return true
    }

    /** A sentence typed by the user, spoken in their place. @return its number. */
    @Synchronized fun typed(text: String, now: Long): Int {
        list.lastOrNull()?.done = true
        val e = Entry(ids++, true, now).also { it.exact = text; it.done = true; it.settled = true }
        list += e
        return e.id
    }

    /** Only the beginning was said in the end. */
    @Synchronized fun became(id: Int, text: String) { list.firstOrNull { it.id == id }?.exact = text }

    /** The other person begins a sentence that will be written while it is said. @return its number. */
    @Synchronized fun opened(now: Long): Int {
        list.lastOrNull()?.done = true
        val e = Entry(ids++, false, now)
        // Answered before it was written: it still came first.
        val before = list.indexOfFirst { it.from > now }
        if (before < 0) list += e else list.add(before, e)
        return e.id
    }

    /** What is understood so far of a sentence that goes on. */
    @Synchronized fun partly(id: Int, text: String) { list.firstOrNull { it.id == id && !it.settled }?.guess = text.trim() }

    /** Words that need no second look: they come from a service that writes from the sound. */
    @Synchronized fun said(text: String, now: Long) {
        if (text.isBlank()) return
        list.lastOrNull()?.done = true
        list += Entry(ids++, false, now).also { it.exact = text.trim(); it.done = true; it.settled = true }
    }

    /** @param speaking the caller's voice is on the line right now. */
    @Synchronized fun guessed(text: String, done: Boolean, now: Long, speaking: Boolean) {
        // Late words of a sentence that ended a moment ago, and that may be answered already.
        val past = if (!speaking && now - heardAt < LATE_MS) list.firstOrNull { it.id == heardIn } else null
        val last = past ?: list.lastOrNull()?.takeIf { !it.assistant && !it.done }
        if (last != null) {
            if (!(past != null && last.settled)) last.guess += if (last.guess.isEmpty()) text.trimStart() else text
            last.done = done
            return
        }
        if (text.isBlank()) return
        list.lastOrNull()?.done = true
        list += Entry(ids++, false, now).also { it.guess = text.trimStart(); it.done = done }
    }

    /** The caller has just finished a sentence. @return the entry it belongs to: the same as before unless the assistant spoke in between. */
    @Synchronized fun spoken(start: Long, end: Long): Int {
        val i = list.indexOfLast { !it.assistant }
        val answered = i >= 0 && list.subList(i + 1, list.size).any { it.assistant && it.from <= start }
        val e = if (i >= 0 && !answered && !(apart != Long.MAX_VALUE && (start - heardAt > apart || start - list[i].from > LONG_MS))) list[i] else Entry(ids++, false, start).also { n ->
            // An answer that began meanwhile comes after what it answers.
            val before = list.indexOfFirst { it.assistant && it.from > start }
            if (before < 0) { list.lastOrNull()?.done = true; list += n } else list.add(before, n)
        }
        e.sound = true; e.settled = false
        heardAt = end; heardIn = e.id
        return e.id
    }

    /** @param text null when no service could write it: the guess stays. Empty when nobody spoke. @param ms length of the voice. */
    @Synchronized fun written(id: Int, text: String?, ms: Int) {
        val e = list.firstOrNull { it.id == id } ?: return
        e.settled = true
        if (text == null) return
        // A recogniser that heard nothing in a long sound is less to be trusted than the one that did.
        if (text.isBlank()) { if (ms < 1_500) { e.exact = ""; e.guess = "" }; return }
        e.exact = text.trim(); e.guess = ""; e.done = true
    }

    private companion object { const val LATE_MS = 3_500L; const val LONG_MS = 20_000L }
}
