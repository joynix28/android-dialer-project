// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import android.view.View
import android.text.TextUtils
import android.content.Context
import android.telephony.PhoneNumberUtils
import android.text.format.DateUtils
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.data.CallKind
import io.github.joynix28.dialer.desk.DeskUi
import io.github.joynix28.dialer.spam.SpamAction
import io.github.joynix28.dialer.spam.SpamPacks
import io.github.joynix28.dialer.spam.SpamReason
import io.github.joynix28.dialer.spam.SpamVerdict
import io.github.joynix28.dialer.telecom.CallPhase
import io.github.joynix28.dialer.telecom.UiCall
import java.util.Locale

/** Wording shared by the screens, the notifications and the widgets. */
object Labels {

    /** A number as people read it. In a right-to-left language it is marked so that its groups keep their order. */
    fun number(raw: String): String {
        val n = plainNumber(raw)
        return if (n.isNotBlank() && TextUtils.getLayoutDirectionFromLocale(Locale.getDefault()) == View.LAYOUT_DIRECTION_RTL) "\u2066$n\u2069" else n
    }

    /** Same, without marks: for a search, a file name or another app. */
    fun plainNumber(raw: String): String {
        if (raw.isBlank() || PhoneNumbers.isServiceCode(raw)) return raw
        val iso = Graph.sims.countryIso.ifBlank { Locale.getDefault().country }
        val intl = PhoneNumbers.international(raw, iso)
        val written = when (Graph.settings.numberStyle.value) {
            NumberStyle.AS_WRITTEN -> raw
            NumberStyle.INTERNATIONAL -> intl?.let { "+$it" } ?: raw
            NumberStyle.NATIONAL -> if (intl != null && !PhoneNumbers.isForeign(raw, iso)) PhoneNumbers.national(raw, iso) else intl?.let { "+$it" } ?: raw
        }
        PhoneNumbers.typed(written, iso).takeIf { it != written }?.let { return it }
        return PhoneNumberUtils.formatNumber(written, iso) ?: written
    }

    /** "🇬🇧 Royaume-Uni" for a foreign number, null for the others. */
    fun country(ctx: Context, raw: String): String? {
        val c = Countries.foreign(raw, Graph.sims.countryIso) ?: return null
        return Countries.flag(c) + " " + Countries.name(c, ctx.resources.configuration.locales[0])
    }

    /** What a French special number costs or who answers it; null when there is nothing to say. */
    fun special(ctx: Context, raw: String): String? {
        val iso = Graph.sims.countryIso
        if (SpamPacks.forCountry(iso).isEmpty()) return null
        FrenchNumbers.service(raw)?.let { return ctx.getString(service(it)) }
        val p = FrenchNumbers.price(PhoneNumbers.national(raw, iso)) ?: return null
        fun euros(cents: Int) = java.text.NumberFormat.getCurrencyInstance(ctx.resources.configuration.locales[0]).apply { currency = java.util.Currency.getInstance("EUR") }.format(cents / 100.0)
        return when (p.cost) {
            FrenchNumbers.Cost.FREE -> ctx.getString(R.string.price_free)
            FrenchNumbers.Cost.NORMAL -> ctx.getString(R.string.price_normal)
            FrenchNumbers.Cost.MAYBE -> ctx.getString(R.string.price_maybe, euros(p.perMinute))
            FrenchNumbers.Cost.SURCHARGED -> ctx.getString(R.string.price_surcharged, euros(p.perMinute), euros(p.perCall))
        }
    }

    private fun service(s: FrenchNumbers.Service): Int = when (s) {
        FrenchNumbers.Service.SAMU -> R.string.sv_samu
        FrenchNumbers.Service.POLICE -> R.string.sv_police
        FrenchNumbers.Service.FIRE -> R.string.sv_fire
        FrenchNumbers.Service.EUROPE -> R.string.sv_europe
        FrenchNumbers.Service.DEAF -> R.string.sv_deaf
        FrenchNumbers.Service.SAMU_SOCIAL -> R.string.sv_social
        FrenchNumbers.Service.CHILDREN -> R.string.sv_children
        FrenchNumbers.Service.MISSING_CHILDREN -> R.string.sv_missing
        FrenchNumbers.Service.DOCTOR -> R.string.sv_doctor
        FrenchNumbers.Service.SEA -> R.string.sv_sea
        FrenchNumbers.Service.AIR -> R.string.sv_air
        FrenchNumbers.Service.ATTACK -> R.string.sv_attack
        FrenchNumbers.Service.SUICIDE -> R.string.sv_suicide
        FrenchNumbers.Service.WOMEN -> R.string.sv_women
        FrenchNumbers.Service.CYBER -> R.string.sv_cyber
        FrenchNumbers.Service.ABUSE -> R.string.sv_abuse
        FrenchNumbers.Service.PHARMACY -> R.string.sv_pharmacy
        FrenchNumbers.Service.SPAM_REPORT -> R.string.sv_spam
    }

    fun callTitle(ctx: Context, c: UiCall): String = when {
        c.conference -> ctx.getString(R.string.conference_n, c.children.size)
        c.name != null -> c.name!!
        c.hidden -> ctx.getString(R.string.hidden_number)
        else -> number(c.number)
    }

    fun callStatus(ctx: Context, c: UiCall): String = when (c.phase) {
        CallPhase.PICK_SIM -> ctx.getString(R.string.choose_sim)
        CallPhase.RINGING -> c.verdict?.let { warning(ctx, it) } ?: ctx.getString(R.string.call_incoming)
        CallPhase.DIALING -> ctx.getString(R.string.call_dialing)
        CallPhase.ACTIVE -> ctx.getString(R.string.call_active)
        CallPhase.DESK -> desk(ctx, Graph.desk.ui.value)
        CallPhase.HOLDING -> ctx.getString(R.string.call_on_hold)
        CallPhase.ENDING -> ctx.getString(R.string.call_ending)
        CallPhase.ENDED -> c.endReason ?: ctx.getString(R.string.call_ended)
    }

    /** What the caller is doing while the switchboard has them. */
    fun desk(ctx: Context, u: DeskUi): String = ctx.getString(
        when (u.state) {
            null -> R.string.desk_now_taking
            DeskUi.State.WELCOME -> R.string.desk_now_welcome
            DeskUi.State.PAUSE, DeskUi.State.RINGING -> R.string.desk_now_waiting
            DeskUi.State.AWAY, DeskUi.State.BUSY, DeskUi.State.CLOSED, DeskUi.State.BEEP -> R.string.desk_now_told
            DeskUi.State.MESSAGE -> R.string.desk_now_message
            DeskUi.State.AGAIN -> R.string.desk_now_bye
            DeskUi.State.HEAR -> R.string.desk_now_hear
            DeskUi.State.BYE -> R.string.desk_now_end
        },
    )

    /** Null when the call looks fine. */
    fun warning(ctx: Context, v: SpamVerdict): String? = if (v.action == SpamAction.ALLOW) null else reason(ctx, v.reason, v.detail)

    fun reason(ctx: Context, r: SpamReason, detail: String): String = when (r) {
        SpamReason.NONE -> ""
        SpamReason.RULE -> ctx.getString(R.string.reason_rule, detail)
        SpamReason.LIST -> ctx.getString(R.string.reason_list, detail)
        SpamReason.PACK -> ctx.getString(packTitle(detail))
        SpamReason.HIDDEN -> ctx.getString(R.string.reason_hidden)
        SpamReason.UNKNOWN -> ctx.getString(R.string.reason_unknown)
        SpamReason.FOREIGN -> ctx.getString(R.string.reason_foreign)
        SpamReason.VERIFICATION_FAILED -> ctx.getString(R.string.reason_verification)
        SpamReason.NEIGHBOUR -> ctx.getString(R.string.reason_neighbour)
        SpamReason.QUIET_HOURS -> ctx.getString(R.string.reason_quiet)
        SpamReason.BUSY_MODE -> ctx.getString(R.string.reason_busy)
        SpamReason.DEAD_MODE -> ctx.getString(R.string.reason_dead)
    }

    fun packTitle(id: String): Int = when (id) {
        SpamPacks.FR_AUTOMATED -> R.string.pack_fr_automated
        SpamPacks.FR_GENERAL_INTEREST -> R.string.pack_fr_general
        else -> R.string.pack_fr_premium
    }

    fun packText(id: String): Int = when (id) {
        SpamPacks.FR_AUTOMATED -> R.string.pack_fr_automated_text
        SpamPacks.FR_GENERAL_INTEREST -> R.string.pack_fr_general_text
        else -> R.string.pack_fr_premium_text
    }

    /** One word for the call list. */
    fun packTag(id: String): Int = if (id == SpamPacks.FR_AUTOMATED) R.string.tag_cold_call else R.string.tag_premium

    fun action(a: SpamAction): Int = when (a) {
        SpamAction.ALLOW -> R.string.action_allow
        SpamAction.WARN -> R.string.action_warn
        SpamAction.SILENCE -> R.string.action_silence
        SpamAction.BLOCK -> R.string.action_block
    }

    fun kind(k: CallKind): Int = when (k) {
        CallKind.INCOMING -> R.string.kind_incoming
        CallKind.OUTGOING -> R.string.kind_outgoing
        CallKind.MISSED -> R.string.kind_missed
        CallKind.REJECTED -> R.string.kind_rejected
        CallKind.BLOCKED -> R.string.kind_blocked
        CallKind.VOICEMAIL -> R.string.kind_voicemail
        CallKind.ANSWERED_ELSEWHERE -> R.string.kind_elsewhere
    }

    /** 4:07, 1:02:15. */
    fun clock(seconds: Long): String = DateUtils.formatElapsedTime(seconds.coerceAtLeast(0))

    /** Today: 14:32. This week: Monday. Before: 3 Oct. */
    fun shortDate(ctx: Context, millis: Long): String {
        val now = System.currentTimeMillis()
        val flags = when {
            DateUtils.isToday(millis) -> DateUtils.FORMAT_SHOW_TIME
            now - millis < 6 * DateUtils.DAY_IN_MILLIS -> DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY or DateUtils.FORMAT_SHOW_TIME
            else -> DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH
        }
        return DateUtils.formatDateTime(ctx, millis, flags)
    }

    fun day(ctx: Context, millis: Long): String = when {
        DateUtils.isToday(millis) -> ctx.getString(R.string.today)
        DateUtils.isToday(millis + DateUtils.DAY_IN_MILLIS) -> ctx.getString(R.string.yesterday)
        else -> DateUtils.formatDateTime(ctx, millis, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE).replaceFirstChar { it.titlecase() }
    }

    /** "Aujourd'hui, 11:02", "Hier, 18:32", "mer. 08:10", "20 déc., 19:44". */
    fun dayAndTime(ctx: Context, millis: Long): String {
        val now = System.currentTimeMillis()
        val day = when {
            DateUtils.isToday(millis) -> ctx.getString(R.string.today)
            DateUtils.isToday(millis + DateUtils.DAY_IN_MILLIS) -> ctx.getString(R.string.yesterday)
            now - millis < 6 * DateUtils.DAY_IN_MILLIS -> DateUtils.formatDateTime(ctx, millis, DateUtils.FORMAT_SHOW_WEEKDAY)
            else -> DateUtils.formatDateTime(ctx, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)
        }
        return day.replaceFirstChar { it.titlecase() } + ", " + time(ctx, millis)
    }

    fun time(ctx: Context, millis: Long): String = DateUtils.formatDateTime(ctx, millis, DateUtils.FORMAT_SHOW_TIME)

    fun full(ctx: Context, millis: Long): String =
        DateUtils.formatDateTime(ctx, millis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH)

    /** Contact events: "1990-05-12", or "--05-12" when the year is unknown. Anything else is shown as is. */
    fun isoDate(ctx: Context, raw: String): String {
        val noYear = raw.startsWith("--")
        val d = runCatching { java.time.LocalDate.parse(if (noYear) "2000" + raw.drop(1) else raw) }.getOrNull() ?: return raw
        val ms = d.atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val flags = DateUtils.FORMAT_SHOW_DATE or if (noYear) DateUtils.FORMAT_NO_YEAR else DateUtils.FORMAT_SHOW_YEAR
        return DateUtils.formatDateTime(ctx, ms, flags)
    }

    /** "10 min", "1 h 30 min", "1 day", written the way the language does. */
    fun delay(ctx: Context, minutes: Int): String {
        val f = android.icu.text.MeasureFormat.getInstance(ctx.resources.configuration.locales[0], android.icu.text.MeasureFormat.FormatWidth.SHORT)
        fun m(n: Int, u: android.icu.util.MeasureUnit) = android.icu.util.Measure(n, u)
        if (minutes >= 1440 && minutes % 1440 == 0) return f.formatMeasures(m(minutes / 1440, android.icu.util.MeasureUnit.DAY))
        val h = minutes / 60
        val rest = minutes % 60
        return when {
            h == 0 -> f.formatMeasures(m(rest, android.icu.util.MeasureUnit.MINUTE))
            rest == 0 -> f.formatMeasures(m(h, android.icu.util.MeasureUnit.HOUR))
            else -> f.formatMeasures(m(h, android.icu.util.MeasureUnit.HOUR), m(rest, android.icu.util.MeasureUnit.MINUTE))
        }
    }

    fun seconds(ctx: Context, n: Int): String = android.icu.text.MeasureFormat.getInstance(ctx.resources.configuration.locales[0], android.icu.text.MeasureFormat.FormatWidth.SHORT).formatMeasures(android.icu.util.Measure(n, android.icu.util.MeasureUnit.SECOND))

    /** "0.8 s", "25 s", "1 min 30 s". */
    fun span(ctx: Context, ms: Int): String {
        val f = android.icu.text.MeasureFormat.getInstance(ctx.resources.configuration.locales[0], android.icu.text.MeasureFormat.FormatWidth.SHORT)
        fun m(n: Number, u: android.icu.util.MeasureUnit) = android.icu.util.Measure(n, u)
        if (ms % 1_000 != 0) return f.formatMeasures(m(ms / 1_000.0, android.icu.util.MeasureUnit.SECOND))
        val s = ms / 1_000
        if (s < 60) return f.formatMeasures(m(s, android.icu.util.MeasureUnit.SECOND))
        return if (s % 60 == 0) f.formatMeasures(m(s / 60, android.icu.util.MeasureUnit.MINUTE)) else f.formatMeasures(m(s / 60, android.icu.util.MeasureUnit.MINUTE), m(s % 60, android.icu.util.MeasureUnit.SECOND))
    }

    fun minuteOfDay(ctx: Context, m: Int): String {
        val t = java.time.LocalTime.of(m / 60 % 24, m % 60).atDate(java.time.LocalDate.now()).atZone(java.time.ZoneId.systemDefault())
        return time(ctx, t.toInstant().toEpochMilli())
    }

    fun percent(ctx: Context, part: Float): String = java.text.NumberFormat.getPercentInstance(ctx.resources.configuration.locales[0]).format(part)
    fun size(bytes: Long, ctx: Context): String = android.text.format.Formatter.formatShortFileSize(ctx, bytes)
}
