// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.spam

import io.github.joynix28.dialer.core.PhoneNumbers

/**
 * Number ranges published by a national regulator, as prefixes in national format.
 *
 * France: numbering plan of the Arcep (decision 2018-0881 as amended by 2025-2215,
 * applicable since 1 January 2026), as shown on arcep.fr "La numérotation".
 */
data class SpamPack(
    val id: String,
    val countries: Set<String>,
    val prefixes: List<String>,
    val defaultAction: SpamAction,
)

object SpamPacks {
    const val FR_AUTOMATED = "fr_automated"
    const val FR_GENERAL_INTEREST = "fr_general_interest"
    const val FR_PREMIUM = "fr_premium"

    /** Newer list of [FR_AUTOMATED] downloaded by [Sources]; empty: the one below. */
    @Volatile var fresh: List<String> = emptyList()

    fun prefixes(p: SpamPack): List<String> = if (p.id == FR_AUTOMATED && fresh.isNotEmpty()) fresh else p.prefixes

    private val france = setOf("FR", "GP", "MQ", "GF", "RE", "YT", "BL", "MF")

    val all: List<SpamPack> = listOf(
        // "Numéros polyvalents vérifiés": caller IDs of automated calling systems, cold calls included.
        SpamPack(
            FR_AUTOMATED, france,
            listOf(
                "0162", "0163", "02688", "02689", "0270", "0271", "0377", "0378", "0424", "0425",
                "0568", "0569", "05987", "05988", "05989", "0948", "0949",
                "09475", "09476", "09477", "09478", "09479",
            ),
            SpamAction.SILENCE,
        ),
        // Surveys, statistics, debt collection, prevention.
        SpamPack(
            FR_GENERAL_INTEREST, france,
            listOf(
                "01510", "02687", "02810", "03410", "04410", "050860", "05410",
                "059855", "059856", "059857", "059858", "059859", "059860", "059861", "059862", "059863", "059864",
                "09410", "094702", "094703", "094704", "094705", "094706", "094707", "094708", "094709",
            ),
            SpamAction.ALLOW,
        ),
        // Surcharged numbers: calling back costs money.
        SpamPack(FR_PREMIUM, france, listOf("081", "082", "089"), SpamAction.WARN),
    )

    fun forCountry(iso: String?): List<SpamPack> = all.filter { iso?.uppercase() in it.countries }

    fun find(number: String?, iso: String?): SpamPack? {
        val packs = forCountry(iso)
        if (packs.isEmpty()) return null
        val n = PhoneNumbers.national(number, iso)
        if (n.length < 10) return null
        return packs.firstOrNull { p -> prefixes(p).any { n.startsWith(it) } }
    }
}
