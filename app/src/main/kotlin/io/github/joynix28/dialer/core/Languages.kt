// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

/** The languages people speak on the user's line, as two-letter codes. Pure code. */
object Languages {
    /** Those every service and most phones both write and speak. */
    val all: List<String> = (
        "ar bg bn ca cs da de el en es et fa fi fr he hi hr hu id it ja ko lt lv ms nl no pl pt ro ru sk sl sr sv sw ta th tr uk ur vi zh"
    ).split(' ')

    /** Those of the app itself: its own sentences exist in them. */
    val own: Set<String> = setOf("en", "fr", "es", "de", "it", "pt", "ar")

    /** Where a language is the one of most people. A country with several is named by each of them. */
    private val homes: Map<String, List<String>> = mapOf(
        "ar" to "AE BH DZ EG IQ JO KW LB LY MA OM QA SA SD SY TN YE", "bg" to "BG", "bn" to "BD", "cs" to "CZ", "da" to "DK", "de" to "DE AT CH LI LU", "el" to "GR CY", "en" to "GB US CA AU NZ IE NG GH KE ZA SG PH IN PK",
        "es" to "ES MX AR CO CL PE VE EC GT CU BO DO HN PY SV NI CR PA UY PR", "et" to "EE", "fa" to "IR AF", "fi" to "FI", "fr" to "FR BE CH LU MC CA SN CI CM ML BF NE TG BJ GA CG CD MG HT RE GP MQ GF DZ MA TN", "he" to "IL", "hi" to "IN",
        "hr" to "HR", "hu" to "HU", "id" to "ID", "it" to "IT CH SM VA", "ja" to "JP", "ko" to "KR", "lt" to "LT", "lv" to "LV", "ms" to "MY", "nl" to "NL BE SR", "no" to "NO", "pl" to "PL", "pt" to "PT BR AO MZ CV", "ro" to "RO MD",
        "ru" to "RU BY KZ", "sk" to "SK", "sl" to "SI", "sr" to "RS", "sv" to "SE FI", "sw" to "TZ KE", "ta" to "LK", "th" to "TH", "tr" to "TR CY", "uk" to "UA", "ur" to "PK", "vi" to "VN", "zh" to "CN TW HK SG",
    ).mapValues { it.value.split(' ') }

    /** Old codes that Java still uses, and the two names of Norwegian. */
    fun code(l: String): String = when (val c = l.lowercase().take(2)) { "iw" -> "he"; "in" -> "id"; "nb", "nn" -> "no"; else -> c }

    /**
     * What may be heard, the usual one first.
     * @param ticked by the user; empty: [app] and [phone] tell. @param first the usual one, "" for the app's.
     */
    fun known(ticked: List<String>, first: String, app: String, phone: List<String>): List<String> {
        val l = ticked.ifEmpty { listOf(app) + phone }.map(::code).distinct()
        val lead = listOf(code(first), code(app)).firstOrNull { it in l } ?: l.first()
        return listOf(lead) + (l - lead)
    }

    /**
     * How to greet somebody who has not spoken yet.
     * @param known the usual one first. @param abroad country of a foreign number, null at home. @param friend in the contacts: they know whom they call.
     */
    fun greet(known: List<String>, abroad: String?, friend: Boolean): String {
        val c = abroad?.uppercase()
        if (c == null || friend || known.size < 2 || homes[known[0]]?.contains(c) == true) return known[0]
        return known.firstOrNull { homes[it]?.contains(c) == true } ?: known[0]
    }
}
