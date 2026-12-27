// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

/**
 * Number handling that has no Android dependency, so it can be unit-tested.
 *
 * Everything the app compares (rules, call log, contacts) goes through
 * [national] or [international]: `+33 6 12…`, `0033612…` and `06 12…` must be
 * the same caller.
 */
object PhoneNumbers {

    /** False for short codes and, in France, for landlines and special numbers: a text would be lost, or paid for nothing. */
    fun mayGetTexts(raw: String?, iso: String?): Boolean {
        val n = national(raw, iso)
        if (n.length < 7) return false
        return !iso.equals("FR", true) || isForeign(raw, iso) || n.startsWith("06") || n.startsWith("07")
    }

    /** @param trunk digit(s) dialled before a national number, dropped in international form. */
    data class Region(val iso: String, val dial: String, val trunk: String, val nationalLength: IntRange)

    private val regions: Map<String, Region> = listOf(
        Region("FR", "33", "0", 9..9), Region("GP", "590", "0", 9..9), Region("MQ", "596", "0", 9..9),
        Region("GF", "594", "0", 9..9), Region("RE", "262", "0", 9..9), Region("YT", "262", "0", 9..9),
        Region("BL", "590", "0", 9..9), Region("MF", "590", "0", 9..9),
        Region("BE", "32", "0", 8..9), Region("CH", "41", "0", 9..9), Region("LU", "352", "", 6..9),
        Region("DE", "49", "0", 6..11), Region("AT", "43", "0", 6..13), Region("NL", "31", "0", 9..9),
        Region("GB", "44", "0", 9..10), Region("IE", "353", "0", 7..9), Region("ES", "34", "", 9..9),
        Region("PT", "351", "", 9..9), Region("IT", "39", "", 6..11), Region("PL", "48", "", 9..9),
        Region("CZ", "420", "", 9..9), Region("SK", "421", "0", 9..9), Region("RO", "40", "0", 9..9),
        Region("BG", "359", "0", 8..9), Region("GR", "30", "", 10..10), Region("TR", "90", "0", 10..10),
        Region("SE", "46", "0", 7..10), Region("NO", "47", "", 8..8), Region("DK", "45", "", 8..8),
        Region("FI", "358", "0", 5..12), Region("HU", "36", "06", 8..9), Region("UA", "380", "0", 9..9),
        Region("RU", "7", "8", 10..10), Region("US", "1", "1", 10..10), Region("CA", "1", "1", 10..10),
        Region("MX", "52", "", 10..10), Region("BR", "55", "0", 10..11), Region("AR", "54", "0", 10..11),
        Region("CL", "56", "", 9..9), Region("CO", "57", "", 10..10), Region("MA", "212", "0", 9..9),
        Region("DZ", "213", "0", 8..9), Region("TN", "216", "", 8..8), Region("SN", "221", "", 9..9),
        Region("CI", "225", "", 10..10), Region("CM", "237", "", 9..9), Region("CD", "243", "0", 9..9),
        Region("EG", "20", "0", 8..10), Region("SA", "966", "0", 8..9), Region("AE", "971", "0", 8..9),
        Region("IL", "972", "0", 8..9), Region("LB", "961", "0", 7..8), Region("IN", "91", "0", 10..10),
        Region("ID", "62", "0", 7..12), Region("JP", "81", "0", 9..10), Region("CN", "86", "0", 7..11),
        Region("AU", "61", "0", 9..9),
    ).associateBy { it.iso }

    /** Territories sharing the French numbering plan: 0262…, 0590…, 0596… are dialled like 01…–09…. */
    private val frenchPlan = setOf("FR", "GP", "MQ", "GF", "RE", "YT", "BL", "MF")
    private val frenchDialCodes = listOf("590", "594", "596", "262", "33")

    fun region(iso: String?): Region? = regions[iso?.uppercase()]

    /** ASCII digits only; Arabic-Indic, Persian and other Unicode digits are converted. */
    fun digits(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        val sb = StringBuilder(raw.length)
        for (c in raw) {
            val d = Character.digit(c, 10)
            if (d >= 0) sb.append(('0'.code + d).toChar())
        }
        return sb.toString()
    }

    /** Keeps what a modem accepts: digits, leading +, * # and the pause/wait marks. */
    fun dialable(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        val sb = StringBuilder(raw.length)
        for (c in raw) {
            val d = Character.digit(c, 10)
            when {
                d >= 0 -> sb.append(('0'.code + d).toChar())
                c == '+' && sb.isEmpty() -> sb.append(c)
                c == '*' || c == '#' || c == ',' || c == ';' -> sb.append(c)
            }
        }
        return sb.toString()
    }

    /** `*#06#`, `#31#…`, `*21*…#`: handled by the network or the system, never by spam rules. */
    fun isServiceCode(raw: String?): Boolean = raw?.trim()?.firstOrNull().let { it == '*' || it == '#' }

    private fun isInternationalForm(raw: String, iso: String?): Boolean {
        val t = raw.trim()
        return t.startsWith("+") || digits(t).startsWith("00") ||
            ((iso == "US" || iso == "CA") && digits(t).startsWith("011"))
    }

    /** Digits with country code and without `+`, or null for short codes and unknown regions. */
    fun international(raw: String?, iso: String?): String? {
        if (raw.isNullOrBlank() || isServiceCode(raw)) return null
        val up = iso?.uppercase()
        val d = digits(raw)
        if (d.isEmpty()) return null
        if (isInternationalForm(raw, up)) {
            val full = when {
                raw.trim().startsWith("+") -> d
                (up == "US" || up == "CA") && d.startsWith("011") -> d.drop(3)
                else -> d.drop(2)
            }
            // "+33 (0)6 12…" written on many French business cards.
            val home = regions[up]
            if (home != null && home.trunk.isNotEmpty() && full.startsWith(home.dial + home.trunk)) {
                val rest = full.drop(home.dial.length + home.trunk.length)
                if (rest.length in home.nationalLength && full.length - home.dial.length !in home.nationalLength) {
                    return home.dial + rest
                }
            }
            return full.takeIf { it.length >= 7 }
        }
        val r = regions[up] ?: return null
        val rest = if (r.trunk.isNotEmpty() && d.startsWith(r.trunk) && d.length - r.trunk.length in r.nationalLength) {
            d.drop(r.trunk.length)
        } else {
            d
        }
        if (rest.length !in r.nationalLength) return null
        return r.dial + rest
    }

    /** Number as dialled inside [iso]; foreign numbers come back as `00` + international digits. */
    fun national(raw: String?, iso: String?): String {
        val d = digits(raw)
        val up = iso?.uppercase()
        val intl = international(raw, up) ?: return d
        if (up in frenchPlan) {
            for (code in frenchDialCodes) {
                if (intl.startsWith(code) && intl.length == code.length + 9) return "0" + intl.drop(code.length)
            }
            return "00$intl"
        }
        val r = regions[up] ?: return "00$intl"
        return if (intl.startsWith(r.dial) && intl.length - r.dial.length in r.nationalLength) {
            val trunk = if (up == "US" || up == "CA") "" else r.trunk
            trunk + intl.drop(r.dial.length)
        } else {
            "00$intl"
        }
    }

    /** Stable grouping key: two spellings of one number share it. */
    fun key(raw: String?, iso: String?): String {
        if (raw.isNullOrBlank()) return ""
        if (isServiceCode(raw)) return dialable(raw)
        return international(raw, iso) ?: digits(raw)
    }

    fun same(a: String?, b: String?, iso: String?): Boolean {
        val ka = key(a, iso)
        val kb = key(b, iso)
        if (ka.isEmpty() || kb.isEmpty()) return false
        if (ka == kb) return true
        // Unknown region or carrier-mangled prefix: compare the significant tail.
        val n = minOf(ka.length, kb.length)
        return n >= MIN_TAIL && ka.takeLast(minOf(n, TAIL)) == kb.takeLast(minOf(n, TAIL)) &&
            kotlin.math.abs(ka.length - kb.length) <= MAX_PREFIX_GAP
    }

    fun isForeign(raw: String?, iso: String?): Boolean {
        val up = iso?.uppercase()
        val intl = international(raw, up) ?: return false
        if (up in frenchPlan) return frenchDialCodes.none { intl.startsWith(it) }
        val r = regions[up] ?: return false
        return !intl.startsWith(r.dial)
    }

    private const val MIN_TAIL = 8
    private const val TAIL = 9
    private const val MAX_PREFIX_GAP = 4

    private val pairs = setOf("FR", "GP", "MQ", "GF", "RE", "YT", "BL", "MF")

    /** Groups the digits typed so far: "0639981" -> "06 39 98 1". Never adds or drops a character other than spaces. */
    fun typed(raw: String, iso: String?): String {
        if (iso?.uppercase() !in pairs || raw.any { it !in '0'..'9' && it != '+' }) return raw
        return when {
            raw.length > 2 && raw[0] == '0' && raw[1] in '1'..'9' -> raw.chunked(2).joinToString(" ")
            raw.startsWith("+33") && raw.length > 3 -> "+33 " + raw[3] + raw.drop(4).chunked(2).joinToString("") { " $it" }
            else -> raw
        }
    }
}
