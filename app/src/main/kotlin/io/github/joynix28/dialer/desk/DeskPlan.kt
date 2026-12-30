// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.desk

import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.spam.SpamEngine
import java.net.URLDecoder
import java.net.URLEncoder

/** Whose calls the switchboard takes. */
enum class DeskWho { EVERYONE, STRANGERS, CONTACTS, HIDDEN, LISTED }

/** What the caller hears while the phone rings. */
enum class DeskWait { MUSIC, TONE, SILENCE }

/** Outside of the days and hours: the phone rings as it always did, or the caller is told and may leave a message. */
enum class DeskOutside { RING, MESSAGE }

/** Everything the caller hears, piece by piece. @param words may be a sentence, in several languages. */
enum class DeskSlot(val words: Boolean) { WELCOME(true), MUSIC(false), HOLD(true), LEAVE(true), AWAY(true), BUSY(true), CLOSED(true), BEEP(false), AGAIN(true), BYE(true) }

/** How it is played: how many times, how long between two, louder or softer than usual. */
data class DeskPlay(val times: Int = 1, val gapMs: Int = 1_000, val db: Int = 0) {
    fun write(): String = "$times:$gapMs:$db"
    companion object {
        fun read(s: String): DeskPlay = s.split(':').map { it.toIntOrNull() }.let { p -> DeskPlay((p.getOrNull(0) ?: 1).coerceIn(1, MOST), (p.getOrNull(1) ?: 1_000).coerceIn(0, 60_000), (p.getOrNull(2) ?: 0).coerceIn(-18, 9)) }
        /** Times. */
        const val MOST = 20
    }
}

/** Where a sound comes from. */
sealed interface DeskSound {
    /** The app's own sentence, music or beep. */
    data object Own : DeskSound
    data object None : DeskSound
    /** Written by the user, said by a voice. */
    data class Words(val text: String) : DeskSound
    /** A file of the user, or their own voice, kept by the app. */
    data class Clip(val file: String, val ms: Long, val name: String) : DeskSound
    /** Another music of the app, see Tunes. */
    data class Tune(val id: String) : DeskSound

    fun write(): String = when (this) {
        Own -> "o"; None -> "n"; is Words -> "w:$text"; is Clip -> "c:$file:$ms:$name"; is Tune -> "t:$id"
    }

    companion object {
        fun read(s: String): DeskSound = when {
            s == "n" -> None
            s.startsWith("w:") -> Words(s.drop(2))
            s.startsWith("t:") -> Tune(s.drop(2))
            s.startsWith("c:") -> s.split(':', limit = 4).let { p -> if (p.size == 4 && p[1].isNotEmpty()) Clip(p[1], p[2].toLongOrNull() ?: 0, p[3]) else Own }
            else -> Own
        }
    }
}

/** One number, all those that begin alike, or all those between two. */
data class DeskNumber(val kind: Kind, val a: String, val b: String = "", val name: String = "") {
    enum class Kind { ONE, PREFIX, RANGE }

    fun matches(number: String, iso: String): Boolean = when (kind) {
        Kind.ONE -> PhoneNumbers.same(number, a, iso)
        Kind.PREFIX -> SpamEngine.begins(number, a, iso)
        Kind.RANGE -> {
            val (n, home) = whole(number, iso); val (x, xs) = whole(a, iso); val (y, ys) = whole(b, iso)
            // Of the same length, digits compare like the numbers they are.
            n.isNotEmpty() && home == xs && home == ys && n.length == x.length && n.length == y.length && n in minOf(x, y)..maxOf(x, y)
        }
    }

    /** Makes sense as it was typed? */
    fun valid(iso: String): Boolean = when (kind) {
        Kind.ONE -> a.count { it.isDigit() } >= 3
        Kind.PREFIX -> a.count { it.isDigit() } >= 2
        Kind.RANGE -> {
            val (x, xs) = whole(a, iso); val (y, ys) = whole(b, iso)
            // One digit too many in one of them, and half of the country would be in between.
            val alike = PhoneNumbers.isInternationalForm(a, iso) == PhoneNumbers.isInternationalForm(b, iso)
            PhoneNumbers.digits(a).length >= 3 && xs == ys && x.length == y.length && (!alike || PhoneNumbers.digits(a).length == PhoneNumbers.digits(b).length)
        }
    }

    /** In one piece, and whether it is a number of a country: a short code is not. */
    private fun whole(n: String, iso: String): Pair<String, Boolean> = PhoneNumbers.international(n, iso)?.let { it to true } ?: (PhoneNumbers.digits(n) to false)

    fun write(): String = listOf(kind.name, a, b, name).joinToString(";") { enc(it) }

    companion object {
        fun read(s: String): DeskNumber? {
            val p = s.split(';').map(::dec)
            return DeskNumber(Kind.entries.firstOrNull { it.name == p[0] } ?: return null, p.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null, p.getOrElse(2) { "" }, p.getOrElse(3) { "" })
        }
    }
}

/**
 * One way of receiving people: whose calls, when, and what they hear. Several can live side by side, the one that
 * fits a call most closely takes it, see [DeskRules]. Pure code.
 */
data class DeskPlan(
    val id: Int = 1,
    /** Empty: "Reception 1". */
    val name: String = "",
    val on: Boolean = true,
    val who: DeskWho = DeskWho.EVERYONE,
    /** For [DeskWho.LISTED]. */
    val only: List<DeskNumber> = emptyList(),
    /** Never taken, whatever [who] says. */
    val except: List<DeskNumber> = emptyList(),
    val sparesStars: Boolean = false,
    /** 0: any line, else the place of the SIM card. */
    val line: Int = 0,
    /** One bit for each day, Monday first. */
    val days: Int = ALL_DAYS,
    /** Minutes of the day; the end may be the next morning. The same twice: the whole day. */
    val from: Int = 0,
    val until: Int = 0,
    val outside: DeskOutside = DeskOutside.RING,
    /** "DRS Info", said in the app's own sentences. */
    val business: String = "",
    /** By slot, and by language for words: "WELCOME.fr". What follows it: "WELCOME.fr.2", "WELCOME.fr.3". */
    val sounds: Map<String, DeskSound> = emptyMap(),
    /** The music goes on softly behind the welcome. */
    val under: Boolean = true,
    /** Between the end of the welcome and the first ring. */
    val pauseMs: Int = 1_000,
    /** False: straight to the message, the phone stays quiet. */
    val rings: Boolean = true,
    val ringSec: Int = 25,
    val wait: DeskWait = DeskWait.MUSIC,
    val message: Boolean = true,
    val messageSec: Int = 120,
    /** One key ends the message, another begins it again, see [press]. */
    val keys: Boolean = true,
    val press: DeskKeys = DeskKeys(),
    val plays: Map<DeskSlot, DeskPlay> = emptyMap(),
    /** Several pieces of music in another order each time. */
    val shuffle: Boolean = false,
    /** How loud the music stays behind a voice, in percent. */
    val behind: Int = 24,
    /** "Please hold the line" comes back after so many seconds without a voice; 0: never. */
    val holdSec: Int = 0,
    /** The phone rings for so long, rests for so long, and rings again; 0: without a rest. */
    val burstSec: Int = 0,
    val restSec: Int = 0,
    /** So much silence ends the message; 0: only a key does, or hanging up. */
    val quietSec: Int = 6,
    /** The phone rings as usual first, and the switchboard only answers after so many seconds. */
    val afterSec: Int = 0,
) {
    fun has(day: Int): Boolean = days shr ((day + 7) % 7) and 1 == 1
    val allDay: Boolean get() = from == until
    val always: Boolean get() = allDay && days == ALL_DAYS

    /** @param day 0 for Monday. A night that began yesterday still belongs to yesterday. */
    fun open(day: Int, minute: Int): Boolean = when {
        allDay -> has(day)
        from < until -> has(day) && minute in from until until
        else -> has(day) && minute >= from || has(day - 1) && minute < until
    }

    fun play(slot: DeskSlot): DeskPlay = plays[slot] ?: DeskPlay()
    fun with(slot: DeskSlot, p: DeskPlay): DeskPlan = copy(plays = if (p == DeskPlay()) plays - slot else plays + (slot to p))

    private fun key(slot: DeskSlot, language: String) = if (slot.words) slot.name + "." + language else slot.name
    /** Null: nothing was ever chosen there. */
    private fun chosen(slot: DeskSlot, language: String): List<DeskSound>? {
        val k = key(slot, language)
        val more = generateSequence(2) { it + 1 }.map { sounds["$k.$it"] }.takeWhile { it != null }.filterNotNull().toList()
        return if (more.isEmpty()) sounds[k]?.let(::listOf) else listOf(sounds[k] ?: DeskSound.Own) + more
    }

    /**
     * What is played there, one after the other: never empty.
     * @param main the user's own language. A sentence is only said in its own language, and the app's own takes its
     * place in the others; a file is played to everybody, unless there is something else for that language.
     */
    fun list(slot: DeskSlot, language: String, main: String): List<DeskSound> {
        chosen(slot, language)?.let { return it }
        var said = false
        return (if (slot.words) chosen(slot, main) else null)?.mapNotNull { s -> if (s !is DeskSound.Words && s != DeskSound.Own) s else if (said) null else { said = true; DeskSound.Own } } ?: listOf(DeskSound.Own)
    }

    /** The first of them. */
    fun sound(slot: DeskSlot, language: String, main: String): DeskSound = list(slot, language, main)[0]

    /** Nothing at all is heard there. */
    fun silent(slot: DeskSlot, language: String, main: String): Boolean = list(slot, language, main).all { it == DeskSound.None }

    /** @param l in this order; empty, or only the app's own: as it was at the beginning. */
    fun with(slot: DeskSlot, language: String, main: String, l: List<DeskSound>): DeskPlan {
        val k = key(slot, language)
        val rest = sounds.filterKeys { it != k && !(it.startsWith("$k.") && it.drop(k.length + 1).toIntOrNull() != null) }
        // Silence has nothing before or after it.
        val all = l.filter { it != DeskSound.None }.ifEmpty { l.take(1) }.take(MOST_PARTS)
        val usual = all.isEmpty() || all == listOf<DeskSound>(DeskSound.Own)
        // In another language "the app's own" has to be said, or that of the user's language would be heard.
        if (usual && (!slot.words || language == main)) return copy(sounds = rest)
        return copy(sounds = rest + if (usual) mapOf(k to DeskSound.Own) else all.withIndex().associate { (i, s) -> (if (i == 0) k else "$k.${i + 1}") to s })
    }

    /** Files still in use. */
    val files: Set<String> get() = sounds.values.mapNotNull { (it as? DeskSound.Clip)?.file }.toSet()

    fun write(): String {
        val d = DeskPlan()
        val m = LinkedHashMap<String, String>()
        m["id"] = id.toString()
        fun put(k: String, v: Any, same: Any) { if (v != same) m[k] = v.toString() }
        put("name", name, d.name); put("on", on, d.on); put("who", who, d.who); put("stars", sparesStars, d.sparesStars); put("line", line, d.line); put("days", days, d.days)
        put("from", from, d.from); put("until", until, d.until); put("outside", outside, d.outside); put("business", business, d.business); put("under", under, d.under)
        put("pause", pauseMs, d.pauseMs); put("rings", rings, d.rings); put("ring", ringSec, d.ringSec); put("wait", wait, d.wait)
        put("message", message, d.message); put("max", messageSec, d.messageSec); put("keys", keys, d.keys); put("press", listOf(press.end, press.again, press.hear, press.skip).joinToString(""), "#1  ")
        put("shuffle", shuffle, d.shuffle); put("behind", behind, d.behind); put("hold", holdSec, d.holdSec); put("burst", burstSec, d.burstSec); put("rest", restSec, d.restSec); put("quiet", quietSec, d.quietSec); put("after", afterSec, d.afterSec)
        plays.forEach { (k, v) -> m["p.$k"] = v.write() }
        if (only.isNotEmpty()) m["only"] = only.joinToString(",") { it.write() }
        if (except.isNotEmpty()) m["except"] = except.joinToString(",") { it.write() }
        sounds.forEach { (k, s) -> m["s.$k"] = s.write() }
        return m.entries.joinToString("&") { it.key + "=" + enc(it.value) }
    }

    companion object {
        const val ALL_DAYS = 127
        /** Not a reception: what somebody hears who is put on hold in the middle of a call, see HoldLine. */
        const val HOLD = 0
        /** Ten minutes. */
        const val MOST_WAIT = 600
        /** One after the other. */
        const val MOST_PARTS = 12

        /** What this version does not know is left out, what is missing has its usual value. */
        fun read(line: String): DeskPlan? {
            val m = line.split('&').filter { '=' in it }.associate { it.substringBefore('=') to dec(it.substringAfter('=')) }
            val d = DeskPlan()
            fun int(k: String, v: Int) = m[k]?.toIntOrNull() ?: v
            fun yes(k: String, v: Boolean) = m[k]?.toBooleanStrictOrNull() ?: v
            fun key(i: Int, v: Char) = m["press"]?.getOrNull(i)?.takeIf { it == DeskKeys.NONE || it in DeskKeys.ALL } ?: v
            fun numbers(k: String) = m[k]?.split(',').orEmpty().filter { it.isNotEmpty() }.mapNotNull { DeskNumber.read(it) }
            return DeskPlan(
                id = m["id"]?.toIntOrNull() ?: return null, name = m["name"].orEmpty(), on = yes("on", true), who = DeskWho.entries.firstOrNull { it.name == m["who"] } ?: d.who,
                only = numbers("only"), except = numbers("except"), sparesStars = yes("stars", d.sparesStars), line = int("line", 0), days = int("days", ALL_DAYS) and ALL_DAYS,
                from = int("from", 0).coerceIn(0, 1439), until = int("until", 0).coerceIn(0, 1439), outside = DeskOutside.entries.firstOrNull { it.name == m["outside"] } ?: d.outside,
                business = m["business"].orEmpty(), sounds = m.filterKeys { it.startsWith("s.") }.entries.associate { it.key.drop(2) to DeskSound.read(it.value) },
                under = yes("under", d.under), pauseMs = int("pause", d.pauseMs).coerceIn(0, MOST_WAIT * 1_000), rings = yes("rings", d.rings), ringSec = int("ring", d.ringSec).coerceIn(5, MOST_WAIT),
                wait = DeskWait.entries.firstOrNull { it.name == m["wait"] } ?: d.wait, message = yes("message", d.message), messageSec = int("max", d.messageSec).coerceIn(10, MOST_WAIT), keys = yes("keys", d.keys),
                press = DeskKeys(key(0, '#'), key(1, '1'), key(2, DeskKeys.NONE), key(3, DeskKeys.NONE)),
                plays = m.filterKeys { it.startsWith("p.") }.entries.mapNotNull { (k, v) -> DeskSlot.entries.firstOrNull { it.name == k.drop(2) }?.let { it to DeskPlay.read(v) } }.toMap(),
                shuffle = yes("shuffle", d.shuffle), behind = int("behind", d.behind).coerceIn(0, 100), holdSec = int("hold", d.holdSec).coerceIn(0, MOST_WAIT), burstSec = int("burst", d.burstSec).coerceIn(0, 120), restSec = int("rest", d.restSec).coerceIn(0, 300),
                quietSec = int("quiet", d.quietSec).coerceIn(0, 60), afterSec = int("after", d.afterSec).coerceIn(0, 60),
            )
        }
    }
}

private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
private fun dec(s: String): String = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault("")
