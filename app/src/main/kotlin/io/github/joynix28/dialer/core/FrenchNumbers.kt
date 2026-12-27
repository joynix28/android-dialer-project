// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

/**
 * What a French number costs, and who answers the short ones. Pure code.
 *
 * Prices: numbering plan of the Arcep ("Les numéros 08 et les numéros courts"), maximum price of the
 * service including 20 % VAT, on top of an ordinary call. Emergency and help lines: service-public.gouv.fr.
 * Both read in December 2026.
 */
object FrenchNumbers {

    enum class Cost { FREE, NORMAL, /** Free, ordinary or surcharged: nothing in the number tells. */ MAYBE, SURCHARGED }

    /** @param perMinute, @param perCall highest price in cents; 0 when nothing is added. */
    data class Price(val cost: Cost, val perMinute: Int = 0, val perCall: Int = 0) {
        /** Worth a question before calling. */
        val expensive: Boolean get() = cost == Cost.SURCHARGED && perCall >= 300
    }

    enum class Service { SAMU, POLICE, FIRE, EUROPE, DEAF, SAMU_SOCIAL, CHILDREN, MISSING_CHILDREN, DOCTOR, SEA, AIR, ATTACK, SUICIDE, WOMEN, CYBER, ABUSE, PHARMACY, SPAM_REPORT }

    private val services = mapOf(
        "15" to Service.SAMU, "17" to Service.POLICE, "18" to Service.FIRE, "112" to Service.EUROPE, "114" to Service.DEAF, "115" to Service.SAMU_SOCIAL,
        "119" to Service.CHILDREN, "116000" to Service.MISSING_CHILDREN, "116117" to Service.DOCTOR, "196" to Service.SEA, "191" to Service.AIR, "197" to Service.ATTACK,
        "3114" to Service.SUICIDE, "3919" to Service.WOMEN, "3018" to Service.CYBER, "3133" to Service.ABUSE, "3237" to Service.PHARMACY, "33700" to Service.SPAM_REPORT,
    )

    fun service(number: String?): Service? = services[PhoneNumbers.digits(number)]

    /** Null when the number has an ordinary price or is not French. [national] comes from [PhoneNumbers.national]. */
    fun price(national: String): Price? {
        val n = national
        return when {
            n.length == 10 && n.startsWith("080") -> if (n[3] <= '5') Price(Cost.FREE) else Price(Cost.NORMAL)
            n.length == 10 && n.startsWith("081") -> Price(Cost.SURCHARGED, 6, 15)
            n.length == 10 && n.startsWith("082") -> Price(Cost.SURCHARGED, 20, 50)
            n.length == 10 && n.startsWith("089") -> Price(Cost.SURCHARGED, 80, 300)
            services[n] == Service.SPAM_REPORT -> null
            services.containsKey(n) && services[n] != Service.PHARMACY -> Price(Cost.FREE)
            n.length == 4 && (n.startsWith("30") || n.startsWith("31")) -> Price(Cost.FREE)
            n.length == 4 && n[0] == '3' -> Price(Cost.MAYBE, 80, 300)
            n.length == 6 && n.startsWith("118") -> Price(Cost.SURCHARGED, 80, 300)
            else -> null
        }
    }
}
