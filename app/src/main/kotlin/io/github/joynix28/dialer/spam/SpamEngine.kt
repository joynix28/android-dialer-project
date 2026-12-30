// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.spam

import io.github.joynix28.dialer.core.PhoneNumbers

/**
 * Decides what to do with an incoming call. Pure code: no I/O, no clock, no Android.
 *
 * Priorities: emergency > help expected to call back > dead mode > personal rules > contacts > everything else,
 * where the strictest applicable filter wins.
 */
object SpamEngine {

    fun evaluate(info: IncomingInfo, cfg: SpamConfig, rules: List<SpamRule>): SpamVerdict {
        if (info.isEmergency) return SpamVerdict.Allowed
        if (PhoneNumbers.isServiceCode(info.number)) return SpamVerdict.Allowed

        if (info.helpAwaited) return ownRule(info, cfg, rules)?.takeIf { it.action == SpamAction.BLOCK } ?: SpamVerdict.Allowed

        cfg.dead?.let { pass ->
            val through = info.isFavourite && pass != DeadPass.NOBODY || info.isContact && pass == DeadPass.CONTACTS ||
                cfg.deadRepeatedPass && info.repeated && !info.hidden
            // Whoever gets through is not a stranger to be filtered again: the user named them.
            return if (through) SpamVerdict.Allowed else SpamVerdict(SpamAction.BLOCK, SpamReason.DEAD_MODE)
        }

        // Busy mode and quiet hours work even with the spam filter off: they are not about spam.
        val restricted = when {
            info.isFavourite -> null
            cfg.busyMode && !info.isContact -> SpamVerdict(SpamAction.SILENCE, SpamReason.BUSY_MODE)
            cfg.quietHours?.contains(info.minuteOfDay) == true && !info.isContact ->
                SpamVerdict(SpamAction.SILENCE, SpamReason.QUIET_HOURS)
            else -> null
        }
        if (!cfg.enabled) return bypassIfRepeated(restricted ?: SpamVerdict.Allowed, info, cfg)

        ownRule(info, cfg, rules)?.let { return it }
        if (info.isContact || info.isFavourite) return SpamVerdict.Allowed

        val candidates = ArrayList<SpamVerdict>(6)
        restricted?.let { candidates += it }
        if (info.hidden || info.number.isNullOrBlank()) {
            candidates += SpamVerdict(cfg.hidden, SpamReason.HIDDEN)
        } else {
            info.listedIn?.let { candidates += SpamVerdict(cfg.listed, SpamReason.LIST, it) }
            SpamPacks.find(info.number, cfg.homeIso)?.let { p ->
                cfg.packs[p.id]?.let { candidates += SpamVerdict(it, SpamReason.PACK, p.id) }
            }
            if (info.verificationFailed) candidates += SpamVerdict(cfg.verificationFailed, SpamReason.VERIFICATION_FAILED)
            if (PhoneNumbers.isForeign(info.number, cfg.homeIso)) candidates += SpamVerdict(cfg.foreign, SpamReason.FOREIGN)
            if (looksLikeNeighbour(info.number, info.ownNumbers, cfg.homeIso)) {
                candidates += SpamVerdict(cfg.neighbour, SpamReason.NEIGHBOUR)
            }
            candidates += SpamVerdict(cfg.unknown, SpamReason.UNKNOWN)
        }
        val worst = candidates.filter { it.action != SpamAction.ALLOW }.maxByOrNull { it.action.ordinal }
            ?: return SpamVerdict.Allowed
        return bypassIfRepeated(worst, info, cfg)
    }

    /** What the user decided about this very number, null: nothing. */
    private fun ownRule(info: IncomingInfo, cfg: SpamConfig, rules: List<SpamRule>): SpamVerdict? =
        if (!cfg.enabled || info.hidden || info.number.isNullOrBlank()) null
        else bestRule(info.number, cfg.homeIso, rules)?.let { r -> SpamVerdict(r.action, SpamReason.RULE, r.label.ifBlank { r.pattern }) }

    /** Someone who insists may have an emergency. Never softens a block. */
    private fun bypassIfRepeated(v: SpamVerdict, info: IncomingInfo, cfg: SpamConfig): SpamVerdict =
        if (v.action == SpamAction.SILENCE && cfg.repeatedCallsRing && info.repeated && !info.hidden) {
            v.copy(action = SpamAction.WARN)
        } else {
            v
        }

    /** Most specific enabled rule; on a tie, "allow" wins. */
    fun bestRule(number: String, iso: String, rules: List<SpamRule>): SpamRule? =
        rules.asSequence()
            .filter { it.enabled }
            .mapNotNull { r -> specificity(number, iso, r).takeIf { it > 0 }?.let { r to it } }
            .maxWithOrNull(compareBy<Pair<SpamRule, Int>> { it.second }.thenBy { if (it.first.action == SpamAction.ALLOW) 1 else 0 })
            ?.first

    /** 0 = no match, otherwise higher is more precise. */
    fun specificity(number: String, iso: String, rule: SpamRule): Int {
        val pattern = rule.pattern.trim()
        if (pattern.isEmpty()) return 0
        return when (rule.type) {
            RuleType.EXACT -> if (PhoneNumbers.same(number, pattern, iso)) 1000 else 0
            RuleType.PREFIX -> if (begins(number, pattern, iso)) 100 + canonicalPrefix(pattern, iso).length else 0
            RuleType.WILDCARD -> {
                val rx = wildcard(pattern) ?: return 0
                if (forms(number, iso).any { rx.matches(it) }) 50 + pattern.count { it.isDigit() } else 0
            }
            RuleType.REGEX -> {
                val rx = runCatching { Regex(pattern) }.getOrNull() ?: return 0
                if (forms(number, iso).any { rx.containsMatchIn(it) }) 10 else 0
            }
        }
    }

    /** However both are written: "+33162" and "0162" are the same beginning. */
    fun begins(number: String, prefix: String, iso: String): Boolean = canonicalPrefix(prefix.trim(), iso).let { p -> p.length >= 2 && forms(number, iso).any { it.startsWith(p) } }

    /** Spellings a rule may target: 0162…, 00331 62…, +33162…. */
    private fun forms(number: String, iso: String): List<String> {
        val intl = PhoneNumbers.international(number, iso)
        return buildList {
            add(PhoneNumbers.national(number, iso))
            if (intl != null) { add("+$intl"); add("00$intl") }
            add(PhoneNumbers.digits(number))
        }.distinct()
    }

    /** Prefix in the national form used for comparisons. */
    fun canonicalPrefix(p: String, iso: String): String {
        val r = PhoneNumbers.region(iso)
        val plus = p.startsWith("+")
        val d = PhoneNumbers.digits(p)
        // "+33162" on a French phone means "0162".
        if (r != null && r.trunk.isNotEmpty()) {
            val body = if (plus) d else if (d.startsWith("00")) d.drop(2) else null
            if (body != null && body.startsWith(r.dial) && body.length > r.dial.length) return r.trunk + body.drop(r.dial.length)
        }
        return if (plus) "+$d" else d
    }

    /** `*` = any digits, `?` or `x` = one digit. */
    private fun wildcard(p: String): Regex? {
        val sb = StringBuilder()
        for (c in p) when {
            c == '*' -> sb.append("\\d*")
            c == '#' || c == '?' || c == 'x' || c == 'X' -> sb.append("\\d")
            c == '+' && sb.isEmpty() -> sb.append("\\+")
            c.isDigit() -> sb.append(Character.digit(c, 10))
            c == ' ' || c == '.' || c == '-' || c == '(' || c == ')' -> Unit
            else -> return null
        }
        return if (sb.isEmpty()) null else Regex(sb.toString())
    }

    /** "Neighbour spoofing": a stranger whose number shares our first digits. */
    private fun looksLikeNeighbour(number: String, own: List<String>, iso: String): Boolean {
        val n = PhoneNumbers.national(number, iso)
        if (n.length < 9) return false
        return own.any { o ->
            val m = PhoneNumbers.national(o, iso)
            m.length == n.length && m != n && m.take(n.length - 4) == n.take(n.length - 4)
        }
    }
}
