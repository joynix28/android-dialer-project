// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import java.util.Locale

/** Country behind an international number. Pure code. */
object Countries {

    /** Calling code to ISO country. Shared codes are settled in [of]. */
    private val codes: Map<String, String> = (
        "7 RU,20 EG,27 ZA,30 GR,31 NL,32 BE,33 FR,34 ES,36 HU,39 IT,40 RO,41 CH,43 AT,44 GB,45 DK,46 SE,47 NO,48 PL,49 DE," +
            "51 PE,52 MX,53 CU,54 AR,55 BR,56 CL,57 CO,58 VE,60 MY,61 AU,62 ID,63 PH,64 NZ,65 SG,66 TH,81 JP,82 KR,84 VN,86 CN," +
            "90 TR,91 IN,92 PK,93 AF,94 LK,95 MM,98 IR,211 SS,212 MA,213 DZ,216 TN,218 LY,220 GM,221 SN,222 MR,223 ML,224 GN,225 CI," +
            "226 BF,227 NE,228 TG,229 BJ,230 MU,231 LR,232 SL,233 GH,234 NG,235 TD,236 CF,237 CM,238 CV,239 ST,240 GQ,241 GA,242 CG," +
            "243 CD,244 AO,245 GW,246 IO,247 AC,248 SC,249 SD,250 RW,251 ET,252 SO,253 DJ,254 KE,255 TZ,256 UG,257 BI,258 MZ,260 ZM," +
            "261 MG,262 RE,263 ZW,264 NA,265 MW,266 LS,267 BW,268 SZ,269 KM,290 SH,291 ER,297 AW,298 FO,299 GL,350 GI,351 PT,352 LU," +
            "353 IE,354 IS,355 AL,356 MT,357 CY,358 FI,359 BG,370 LT,371 LV,372 EE,373 MD,374 AM,375 BY,376 AD,377 MC,378 SM,380 UA," +
            "381 RS,382 ME,383 XK,385 HR,386 SI,387 BA,389 MK,420 CZ,421 SK,423 LI,500 FK,501 BZ,502 GT,503 SV,504 HN,505 NI,506 CR," +
            "507 PA,508 PM,509 HT,590 GP,591 BO,592 GY,593 EC,594 GF,595 PY,596 MQ,597 SR,598 UY,599 CW,670 TL,672 NF,673 BN,674 NR," +
            "675 PG,676 TO,677 SB,678 VU,679 FJ,680 PW,681 WF,682 CK,683 NU,685 WS,686 KI,687 NC,688 TV,689 PF,690 TK,691 FM,692 MH," +
            "850 KP,852 HK,853 MO,855 KH,856 LA,880 BD,886 TW,960 MV,961 LB,962 JO,963 SY,964 IQ,965 KW,966 SA,967 YE,968 OM,970 PS," +
            "971 AE,972 IL,973 BH,974 QA,975 BT,976 MN,977 NP,992 TJ,993 TM,994 AZ,995 GE,996 KG,998 UZ"
        ).split(',').associate { it.substringBefore(' ') to it.substringAfter(' ') }

    /** Area codes of Canada and of the islands inside "+1"; every other one is in the United States. */
    private val canada = setOf(
        "204", "226", "236", "249", "250", "257", "263", "289", "306", "343", "354", "365", "367", "368", "382", "403", "416", "418", "428", "431", "437", "438",
        "450", "468", "474", "506", "514", "519", "548", "579", "581", "584", "587", "604", "613", "639", "647", "672", "683", "705", "709", "742", "753", "778",
        "780", "782", "807", "819", "825", "867", "873", "879", "902", "905",
    )
    private val islands = mapOf(
        "242" to "BS", "246" to "BB", "264" to "AI", "268" to "AG", "284" to "VG", "340" to "VI", "345" to "KY", "441" to "BM", "473" to "GD", "649" to "TC",
        "658" to "JM", "664" to "MS", "670" to "MP", "671" to "GU", "684" to "AS", "721" to "SX", "758" to "LC", "767" to "DM", "784" to "VC", "787" to "PR",
        "809" to "DO", "829" to "DO", "849" to "DO", "868" to "TT", "869" to "KN", "876" to "JM", "939" to "PR",
    )

    /** ISO country of an international number without its "+", or null. */
    fun of(international: String?): String? {
        val n = international ?: return null
        if (n.startsWith("1")) {
            val area = n.drop(1).take(3)
            return if (area.length < 3) "US" else islands[area] ?: if (area in canada) "CA" else "US"
        }
        if (n.startsWith("76") || n.startsWith("77")) return "KZ"
        if (n.startsWith("262269") || n.startsWith("262639")) return "YT"
        for (len in 3 downTo 1) codes[n.take(len)]?.let { return it }
        return null
    }

    /** Country of a foreign number; null for a number of the home country, a short code or nonsense. */
    fun foreign(number: String?, homeIso: String): String? =
        if (PhoneNumbers.isForeign(number, homeIso)) of(PhoneNumbers.international(number, homeIso)) else null

    fun name(iso: String, locale: Locale): String = Locale.Builder().setRegion(iso).build().getDisplayCountry(locale).ifBlank { iso }

    /** Two regional-indicator letters, drawn as a flag by the emoji font. */
    fun flag(iso: String): String =
        if (iso.length != 2 || iso.any { it !in 'A'..'Z' }) "" else iso.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
}
