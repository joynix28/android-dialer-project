// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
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
            return false
        }
        return true
    }

    fun displayName(tag: String): String {
        val l = Locale.forLanguageTag(tag)
        return l.getDisplayLanguage(l).replaceFirstChar { it.titlecase(l) }
    }
}
