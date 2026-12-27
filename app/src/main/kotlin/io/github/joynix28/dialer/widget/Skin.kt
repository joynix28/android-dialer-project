// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.widget

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.widget.RemoteViews
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Palette
import io.github.joynix28.dialer.core.WidgetLook

/** One colour for a light home screen, one for a dark one. */
data class Ink(val day: Int, val night: Int) { constructor(one: Int) : this(one, one) }

/** The colours of every widget, from the user's choices. */
class Skin(private val ctx: Context) {
    private val s = Graph.settings
    private val accent = s.accentColour
    private val light = Palette.light(accent)
    private val dark = Palette.dark(accent, false)
    private val full = Palette.readable(accent, WHITE, BLACK, 4.8)
    private val look = s.widgetLook.value

    private fun of(pick: (Palette.Scheme) -> Int, onAccent: Int): Ink = when (look) {
        WidgetLook.AUTO -> Ink(pick(light), pick(dark))
        WidgetLook.LIGHT -> Ink(pick(light))
        WidgetLook.DARK -> Ink(pick(dark))
        WidgetLook.ACCENT -> Ink(onAccent)
    }

    val card = of({ it.surface }, full)
    val text = of({ it.onSurface }, WHITE)
    val text2 = of({ it.onSurfaceVariant }, 0xE6FFFFFF.toInt())
    val strong = of({ it.primary }, WHITE)
    /** Discs behind icons: quiet, then lit. */
    val disc = of({ it.primaryContainer }, 0x33FFFFFF)
    val lit = of({ it.primary }, WHITE)
    val onLit = of({ it.onPrimary }, full)

    private val night = ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    private fun RemoteViews.colour(id: Int, method: String, i: Ink) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setColorInt(id, method, i.day, i.night) else setInt(id, method, if (night) i.night else i.day)
    }

    fun ink(v: RemoteViews, id: Int, i: Ink = text) = v.colour(id, "setTextColor", i)
    fun tint(v: RemoteViews, id: Int, i: Ink = strong) = v.colour(id, "setColorFilter", i)

    /** The card itself, more or less see-through. */
    fun back(v: RemoteViews) {
        tint(v, R.id.w_back, card)
        v.setInt(R.id.w_back, "setImageAlpha", 255 * s.widgetVeil.value.coerceIn(0, 100) / 100)
    }

    /** @param hue colour when lit, for what must be seen at once. */
    fun round(v: RemoteViews, icon: Int, on: Boolean = false, hue: Int? = null) {
        v.setImageViewResource(R.id.w_icon, icon)
        tint(v, R.id.w_disc, if (on) hue?.let { Ink(it) } ?: lit else disc)
        tint(v, R.id.w_icon, if (on) (if (hue != null) Ink(WHITE) else onLit) else strong)
    }

    companion object {
        const val WHITE = 0xFFFFFFFF.toInt()
        const val BLACK = 0xFF000000.toInt()
        const val RED = 0xFFD32F2F.toInt()
        const val GREEN = 0xFF16A34A.toInt()
    }
}
