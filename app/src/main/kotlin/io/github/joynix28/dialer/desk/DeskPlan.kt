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
enum class DeskSlot(val words: Boolean) { WELCOME(true), MUSIC(false), AWAY(true), BUSY(true), CLOSED(true), BEEP(false), AGAIN(true), BYE(true) }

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
    /** By slot, and by language for words: "WELCOME.fr". */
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
    /** The # key ends the message, 1 begins it again. */
    val keys: Boolean = true,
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

    /**
     * @param main the user's own language. A sentence is only said in its own language; a file is played to
     * everybody, unless there is something else for that language.
     */
    fun sound(slot: DeskSlot, language: String, main: String): DeskSound {
        if (!slot.words) return sounds[slot.name] ?: DeskSound.Own
        return sounds[slot.name + "." + language] ?: sounds[slot.name + "." + main]?.takeIf { it !is DeskSound.Words } ?: DeskSound.Own
    }

    fun with(slot: DeskSlot, language: String, s: DeskSound): DeskPlan {
        val k = if (slot.words) slot.name + "." + language else slot.name
        return copy(sounds = if (s == DeskSound.Own) sounds - k else sounds + (k to s))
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
        put("message", message, d.message); put("max", messageSec, d.messageSec); put("keys", keys, d.keys)
        if (only.isNotEmpty()) m["only"] = only.joinToString(",") { it.write() }
        if (except.isNotEmpty()) m["except"] = except.joinToString(",") { it.write() }
        sounds.forEach { (k, s) -> m["s.$k"] = s.write() }
        return m.entries.joinToString("&") { it.key + "=" + enc(it.value) }
    }

    companion object {
        const val ALL_DAYS = 127

        /** What this version does not know is left out, what is missing has its usual value. */
        fun read(line: String): DeskPlan? {
            val m = line.split('&').filter { '=' in it }.associate { it.substringBefore('=') to dec(it.substringAfter('=')) }
            val d = DeskPlan()
            fun int(k: String, v: Int) = m[k]?.toIntOrNull() ?: v
            fun yes(k: String, v: Boolean) = m[k]?.toBooleanStrictOrNull() ?: v
            fun numbers(k: String) = m[k]?.split(',').orEmpty().filter { it.isNotEmpty() }.mapNotNull { DeskNumber.read(it) }
            return DeskPlan(
                id = m["id"]?.toIntOrNull() ?: return null, name = m["name"].orEmpty(), on = yes("on", true), who = DeskWho.entries.firstOrNull { it.name == m["who"] } ?: d.who,
                only = numbers("only"), except = numbers("except"), sparesStars = yes("stars", d.sparesStars), line = int("line", 0), days = int("days", ALL_DAYS) and ALL_DAYS,
                from = int("from", 0).coerceIn(0, 1439), until = int("until", 0).coerceIn(0, 1439), outside = DeskOutside.entries.firstOrNull { it.name == m["outside"] } ?: d.outside,
                business = m["business"].orEmpty(), sounds = m.filterKeys { it.startsWith("s.") }.entries.associate { it.key.drop(2) to DeskSound.read(it.value) },
                under = yes("under", d.under), pauseMs = int("pause", d.pauseMs).coerceIn(0, 20_000), rings = yes("rings", d.rings), ringSec = int("ring", d.ringSec).coerceIn(5, 120),
                wait = DeskWait.entries.firstOrNull { it.name == m["wait"] } ?: d.wait, message = yes("message", d.message), messageSec = int("max", d.messageSec).coerceIn(10, 600), keys = yes("keys", d.keys),
            )
        }
    }
}

private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
private fun dec(s: String): String = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault("")
