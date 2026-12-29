// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.icu.util.ULocale
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Countries
import io.github.joynix28.dialer.core.Languages
import java.util.Locale

/** The languages expected on this phone, and how each is named, voiced and written. See core/Languages.kt. */
internal object Tongues {
    private fun app(ctx: Context): Locale = ctx.resources.configuration.locales[0]
    private fun phone(): List<Locale> = Resources.getSystem().configuration.locales.let { l -> List(l.size()) { l[it] } }

    /** The usual one first. */
    fun known(ctx: Context): List<String> = Graph.settings.let { s -> Languages.known(s.languages.value, s.languageFirst.value, app(ctx).language, phone().map { it.language }) }

    /** The user named them: no other one is believed. */
    val strict: Boolean get() = Graph.settings.languages.value.isNotEmpty()

    /** The one to greet this person in. */
    fun greet(ctx: Context, number: String, friend: Boolean): String = Languages.greet(known(ctx), if (number.isBlank()) null else Countries.foreign(number, Graph.sims.countryIso), friend)

    /** With the country the user speaks it in, when known: voices differ. */
    fun locale(ctx: Context, language: String): Locale = (listOf(app(ctx)) + phone()).firstOrNull { Languages.code(it.language) == language } ?: Locale.forLanguageTag(language)

    /** "fr-FR": speech recognisers want a country. */
    fun full(ctx: Context, language: String): String = locale(ctx, language).let { l ->
        if (l.country.isNotEmpty()) l.language + "-" + l.country else ULocale.addLikelySubtags(ULocale(l.language)).let { it.language + "-" + it.country }
    }

    fun name(ctx: Context, language: String): String = Locale.forLanguageTag(language).getDisplayLanguage(app(ctx)).replaceFirstChar { it.titlecase(app(ctx)) }

    /** The app's own sentences in this language, when they exist, with the language they really are in. */
    fun words(ctx: Context, language: String): Pair<Context, String> {
        val l = if (language in Languages.own) language else known(ctx).firstOrNull { it in Languages.own } ?: "en"
        if (l == Languages.code(app(ctx).language)) return ctx to l
        return ctx.createConfigurationContext(Configuration(ctx.resources.configuration).apply { setLocale(Locale.forLanguageTag(l)) }) to l
    }
}
