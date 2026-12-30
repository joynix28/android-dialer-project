// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.core.Rescue
import io.github.joynix28.dialer.spam.DeadPass
import io.github.joynix28.dialer.spam.IncomingInfo
import io.github.joynix28.dialer.spam.ListParser
import io.github.joynix28.dialer.spam.QuietHours
import io.github.joynix28.dialer.spam.RuleType
import io.github.joynix28.dialer.spam.SpamAction
import io.github.joynix28.dialer.spam.SpamConfig
import io.github.joynix28.dialer.spam.SpamEngine
import io.github.joynix28.dialer.spam.SpamPacks
import io.github.joynix28.dialer.spam.SpamReason
import io.github.joynix28.dialer.spam.SpamRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpamEngineTest {
    private val fr = SpamConfig(
        homeIso = "FR",
        packs = SpamPacks.forCountry("FR").associate { it.id to it.defaultAction },
    )

    private fun verdict(number: String?, cfg: SpamConfig = fr, rules: List<SpamRule> = emptyList(), info: IncomingInfo = IncomingInfo(null)) =
        SpamEngine.evaluate(info.copy(number = number), cfg, rules)

    @Test fun frenchAutomatedRangesAreSilencedInEverySpelling() {
        for (n in listOf("0162001122", "+33162001122", "0033948123456", "+590947512345", "02 70 11 22 33", "0568112233")) {
            val v = verdict(n)
            assertEquals(n, SpamAction.SILENCE, v.action)
            assertEquals(SpamPacks.FR_AUTOMATED, v.detail)
        }
    }

    @Test fun deadModeRefusesEverybodyExceptThoseItNames() {
        val nobody = fr.copy(dead = DeadPass.NOBODY)
        val contact = IncomingInfo(null, isContact = true)
        val favourite = contact.copy(isFavourite = true)
        fun action(cfg: SpamConfig, info: IncomingInfo) = verdict("0612345678", cfg, info = info).action
        for (i in listOf(IncomingInfo(null), contact, favourite)) assertEquals(SpamAction.BLOCK, action(nobody, i))
        assertEquals(SpamReason.DEAD_MODE, verdict("0612345678", nobody).reason)
        assertEquals(SpamAction.ALLOW, action(fr.copy(dead = DeadPass.FAVOURITES), favourite))
        assertEquals(SpamAction.BLOCK, action(fr.copy(dead = DeadPass.FAVOURITES), contact))
        assertEquals(SpamAction.ALLOW, action(fr.copy(dead = DeadPass.CONTACTS), contact))
        assertEquals(SpamAction.BLOCK, action(fr.copy(dead = DeadPass.CONTACTS), IncomingInfo(null)))
        // Even with the filter off, even against a rule that lets the number in.
        assertEquals(SpamAction.BLOCK, verdict("0612345678", nobody.copy(enabled = false), listOf(SpamRule(pattern = "0612345678", type = RuleType.EXACT, action = SpamAction.ALLOW))).action)
        // The one exception nobody can remove, and the one the user can add.
        assertEquals(SpamAction.ALLOW, action(nobody, IncomingInfo(null, isEmergency = true)))
        assertEquals(SpamAction.BLOCK, action(nobody, IncomingInfo(null, repeated = true)))
        assertEquals(SpamAction.ALLOW, action(nobody.copy(deadRepeatedPass = true), IncomingInfo(null, repeated = true)))
        assertEquals(SpamAction.BLOCK, verdict(null, nobody.copy(deadRepeatedPass = true), info = IncomingInfo(null, hidden = true, repeated = true)).action)
    }

    @Test fun helpThatWasCalledMayCallBackFromAnywhere() {
        val awaited = IncomingInfo(null, helpAwaited = true)
        val shut = fr.copy(dead = DeadPass.NOBODY, unknown = SpamAction.BLOCK, foreign = SpamAction.BLOCK, busyMode = true)
        for (n in listOf("0612345678", "0162001122", "+447911123456")) assertEquals(n, SpamAction.ALLOW, verdict(n, shut, info = awaited).action)
        assertEquals(SpamAction.ALLOW, verdict(null, shut, info = awaited.copy(hidden = true)).action)
        // Not the number they may have called the police about.
        val rule = listOf(SpamRule(pattern = "0612345678", type = RuleType.EXACT, action = SpamAction.BLOCK))
        assertEquals(SpamAction.BLOCK, verdict("0612345678", shut, rule, awaited).action)
        assertEquals(SpamAction.ALLOW, verdict("0612345679", shut, rule, awaited).action)

        assertTrue(Rescue.awaited(1_000, 1_000))
        assertTrue(Rescue.awaited(1_000, Rescue.MS))
        assertFalse(Rescue.awaited(1_000, 1_000 + Rescue.MS))
        assertFalse(Rescue.awaited(1_000, 999))
        assertFalse(Rescue.awaited(null, 5_000))
    }

    @Test fun ordinaryNumbersRing() {
        for (n in listOf("0612345678", "0142001122", "0268112233", "0547112233", "17", "3646", "+447911123456")) {
            assertEquals(n, SpamAction.ALLOW, verdict(n).action)
        }
    }

    @Test fun premiumNumbersWarn() {
        assertEquals(SpamAction.WARN, verdict("0899112233").action)
    }

    @Test fun packsOnlyApplyAtHome() {
        assertNull(SpamPacks.find("0162001122", "BE"))
        assertEquals(SpamAction.ALLOW, verdict("0162001122", fr.copy(homeIso = "BE")).action)
    }

    @Test fun contactsPassUnlessExplicitlyBlocked() {
        val contact = IncomingInfo(null, isContact = true)
        assertEquals(SpamAction.ALLOW, verdict("0162001122", info = contact).action)
        val rule = SpamRule(1, "0612345678", RuleType.EXACT, SpamAction.BLOCK)
        assertEquals(SpamAction.BLOCK, verdict("+33612345678", rules = listOf(rule), info = contact).action)
    }

    @Test fun mostSpecificRuleWins() {
        val rules = listOf(
            SpamRule(1, "0162", RuleType.PREFIX, SpamAction.BLOCK, "tout 0162"),
            SpamRule(2, "0162334455", RuleType.EXACT, SpamAction.ALLOW, "mon médecin"),
            SpamRule(3, "01623", RuleType.PREFIX, SpamAction.SILENCE),
        )
        assertEquals(SpamAction.ALLOW, verdict("+33162334455", rules = rules).action)
        assertEquals(SpamAction.SILENCE, verdict("0162300000", rules = rules).action)
        assertEquals("tout 0162", verdict("0162900000", rules = rules).detail)
    }

    @Test fun prefixWrittenInternationally() {
        val rules = listOf(SpamRule(1, "+33 9 48", RuleType.PREFIX, SpamAction.BLOCK), SpamRule(2, "+225", RuleType.PREFIX, SpamAction.BLOCK))
        assertEquals(SpamAction.BLOCK, verdict("0948123456", rules = rules).action)
        assertEquals(SpamAction.BLOCK, verdict("002250701020304", rules = rules).action)
        assertEquals(SpamAction.ALLOW, verdict("0225112233", rules = rules).action)
    }

    @Test fun wildcardAndRegex() {
        val w = SpamRule(1, "06*99", RuleType.WILDCARD, SpamAction.BLOCK)
        assertEquals(SpamAction.BLOCK, verdict("0612345699", rules = listOf(w)).action)
        assertEquals(SpamAction.ALLOW, verdict("0612345698", rules = listOf(w)).action)
        val broken = SpamRule(2, "([", RuleType.REGEX, SpamAction.BLOCK)
        assertEquals(SpamAction.ALLOW, verdict("0612345698", rules = listOf(broken)).action)
        val rx = SpamRule(3, "^07\\d{8}$", RuleType.REGEX, SpamAction.WARN)
        assertEquals(SpamAction.WARN, verdict("0712345678", rules = listOf(rx)).action)
    }

    @Test fun disabledRulesAndDisabledFilter() {
        val rule = SpamRule(1, "0612345678", RuleType.EXACT, SpamAction.BLOCK, enabled = false)
        assertEquals(SpamAction.ALLOW, verdict("0612345678", rules = listOf(rule)).action)
        assertEquals(SpamAction.ALLOW, verdict("0162001122", fr.copy(enabled = false)).action)
    }

    @Test fun hiddenForeignUnknownAndVerification() {
        val cfg = fr.copy(hidden = SpamAction.BLOCK, foreign = SpamAction.SILENCE, unknown = SpamAction.WARN)
        assertEquals(SpamReason.HIDDEN, verdict(null, cfg, info = IncomingInfo(null, hidden = true)).reason)
        assertEquals(SpamAction.SILENCE, verdict("+447911123456", cfg).action)
        assertEquals(SpamAction.WARN, verdict("0612345678", cfg).action)
        assertEquals(SpamReason.VERIFICATION_FAILED, verdict("0612345678", info = IncomingInfo(null, verificationFailed = true)).reason)
    }

    @Test fun strictestFilterWins() {
        val cfg = fr.copy(unknown = SpamAction.WARN, listed = SpamAction.BLOCK)
        assertEquals(SpamAction.BLOCK, verdict("0162001122", cfg, info = IncomingInfo(null, listedIn = "Ma liste")).action)
    }

    @Test fun repeatedCallRingsButBlockHolds() {
        val again = IncomingInfo(null, repeated = true)
        assertEquals(SpamAction.WARN, verdict("0162001122", info = again).action)
        val strict = fr.copy(packs = mapOf(SpamPacks.FR_AUTOMATED to SpamAction.BLOCK))
        assertEquals(SpamAction.BLOCK, verdict("0162001122", strict, info = again).action)
        assertEquals(SpamAction.SILENCE, verdict("0162001122", fr.copy(repeatedCallsRing = false), info = again).action)
    }

    @Test fun quietHoursCrossMidnight() {
        val q = QuietHours(22 * 60, 7 * 60)
        assertTrue(q.contains(23 * 60)); assertTrue(q.contains(0)); assertTrue(q.contains(6 * 60 + 59))
        assertFalse(q.contains(7 * 60)); assertFalse(q.contains(12 * 60))
        val cfg = SpamConfig(enabled = false, quietHours = q)
        val night = IncomingInfo(null, minuteOfDay = 60)
        assertEquals(SpamReason.QUIET_HOURS, verdict("0612345678", cfg, info = night).reason)
        assertEquals(SpamAction.ALLOW, verdict("0612345678", cfg, info = night.copy(isContact = true)).action)
    }

    @Test fun emergencyIsNeverFiltered() {
        val rule = SpamRule(1, "112", RuleType.PREFIX, SpamAction.BLOCK)
        assertEquals(SpamAction.ALLOW, verdict("112", fr.copy(busyMode = true), listOf(rule), IncomingInfo(null, isEmergency = true)).action)
    }

    @Test fun neighbourSpoofing() {
        val cfg = fr.copy(neighbour = SpamAction.WARN)
        val info = IncomingInfo(null, ownNumbers = listOf("+33612345678"))
        assertEquals(SpamReason.NEIGHBOUR, verdict("0612349999", cfg, info = info).reason)
        assertEquals(SpamAction.ALLOW, verdict("0698765432", cfg, info = info).action)
    }

    @Test fun parsesCommonListFormats() {
        val text = """
            # commentaire
            0162*;Démarchage
            +33 9 48 ; plateforme
            "0612345678","Arnaque colis"
            0270######
            06xx1234xx
            pas un numéro
        """.trimIndent()
        val r = ListParser.parse(text)
        assertEquals(1, r.skipped)
        assertEquals(listOf("0162", "+33948", "0612345678", "0270", "06xx1234xx"), r.entries.map { it.pattern })
        assertEquals(
            listOf(RuleType.PREFIX, RuleType.PREFIX, RuleType.EXACT, RuleType.PREFIX, RuleType.WILDCARD),
            r.entries.map { it.type },
        )
        assertEquals("Arnaque colis", r.entries[2].label)
    }

    @Test fun parsesJson() {
        val r = ListParser.parse("""{"items":[{"prefix":"0162","name":"a"},{"prefix":"0163"}]}""")
        assertEquals(listOf("0162", "0163"), r.entries.map { it.pattern })
        assertEquals(listOf("0948", "0612345678"), ListParser.parse("""["0948*", "06 12 34 56 78"]""").entries.map { it.pattern })
    }
}
