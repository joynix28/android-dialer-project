// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/** Language chosen in the app. Android 13+ keeps it itself; older versions need a wrapped context. */
object Locales {
    /** Tags with a complete translation; keep in step with res/xml/locales_config.xml. */
    val available = listOf("en", "fr", "es", "de", "it", "pt", "ar")

    private fun stored(ctx: Context): String =
        ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("language", "").orEmpty()

    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = stored(base).ifBlank { return base }
        val conf = Configuration(base.resources.configuration)
        conf.setLocales(LocaleList(Locale.forLanguageTag(tag)))
        return base.createConfigurationContext(conf)
    }

    // --- Without a screen. Android 13 and later forget the language chosen for an app as soon as its last screen is
    // closed: its notifications, its widgets and the welcome of the switchboard came in the language of the phone then.

    /** The language of this app, when it is not simply that of the phone. */
    @Volatile private var mine: LocaleList? = null
    @Volatile private var held: Pair<LocaleList, Resources>? = null

    private fun chosen(ctx: Context): LocaleList? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { ctx.getSystemService(LocaleManager::class.java)?.applicationLocales }.getOrNull()?.takeIf { !it.isEmpty }
        else stored(ctx).ifBlank { null }?.let { LocaleList.forLanguageTags(it) }

    /** Read again: at the start, and whenever something about the phone has changed. */
    fun look(ctx: Context) { mine = chosen(ctx) }

    /** For a service or a widget: it lives less long than the choice. */
    fun own(base: Context): Context {
        val l = chosen(base).also { mine = it } ?: return base
        if (base.resources.configuration.locales[0] == l[0]) return base
        return base.createConfigurationContext(Configuration(base.resources.configuration).apply { setLocales(l) })
    }

    /** For the app itself, which may see several: [r] unless it speaks another language than the one chosen. */
    fun own(base: Context, r: Resources): Resources {
        val l = mine ?: return r
        if (r.configuration.locales[0] == l[0]) return r
        held?.let { (of, made) -> if (of == l) return made }
        // Only the language is laid over: night, size and everything else still follow the phone.
        return base.createConfigurationContext(Configuration().apply { setLocales(l) }).resources.also { held = l to it }
    }

    fun current(ctx: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val l = ctx.getSystemService(LocaleManager::class.java)?.applicationLocales ?: return ""
            return if (l.isEmpty) "" else l[0].language
        }
        return stored(ctx)
    }

    /** @return true when the caller must recreate its activity. */
    fun set(ctx: Context, settings: Settings, tag: String): Boolean {
        settings.language.value = tag
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ctx.getSystemService(LocaleManager::class.java)?.applicationLocales =
                if (tag.isBlank()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        }
        mine = if (tag.isBlank()) null else LocaleList.forLanguageTags(tag)
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
    }

    fun displayName(tag: String): String {
        val l = Locale.forLanguageTag(tag)
        return l.getDisplayLanguage(l).replaceFirstChar { it.titlecase(l) }
    }
}
