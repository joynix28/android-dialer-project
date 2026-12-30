// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.widget

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.widget.RemoteViews
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Palette
import io.github.joynix28.dialer.core.Corners
import io.github.joynix28.dialer.core.WidgetDisc
import io.github.joynix28.dialer.core.WidgetLook

/** One colour for a light home screen, one for a dark one. */
data class Ink(val day: Int, val night: Int) { constructor(one: Int) : this(one, one) }

/** The colours of every widget, from the user's choices. */
class Skin(private val ctx: Context) {
    private val s = Graph.settings
    private val accent = s.accentColour
    private val light = Palette.light(accent)
    private val dark = Palette.dark(accent, false)
    private val black = Palette.dark(accent, true)
    private val full = Palette.readable(accent, WHITE, BLACK, 4.8)
    private val look = s.widgetLook.value

    private fun of(pick: (Palette.Scheme) -> Int, onAccent: Int): Ink = when (look) {
        WidgetLook.AUTO -> Ink(pick(light), pick(dark))
        WidgetLook.LIGHT -> Ink(pick(light))
        WidgetLook.DARK -> Ink(pick(dark))
        WidgetLook.BLACK -> Ink(pick(black))
        WidgetLook.ACCENT -> Ink(onAccent)
        // White on a picture, or on the colours of the evening.
        WidgetLook.SUNSET, WidgetLook.CLEAR -> Ink(if (onAccent == full) BLACK else onAccent)
    }

    val card = of({ it.surface }, full)
    val text = of({ it.onSurface }, WHITE)
    val text2 = of({ it.onSurfaceVariant }, 0xE6FFFFFF.toInt())
    val strong = of({ it.primary }, WHITE)
    /** Discs behind icons: quiet, then lit. */
    val disc = of({ it.primaryContainer }, 0x33FFFFFF)
    val lit = of({ it.primary }, WHITE)
    val onLit = of({ it.onPrimary }, full)

    /** Red keeps its meaning on a plain card only. */
    val plain: Boolean get() = look != WidgetLook.ACCENT && look != WidgetLook.SUNSET && look != WidgetLook.CLEAR

    private val night = ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    private fun RemoteViews.colour(id: Int, method: String, i: Ink) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setColorInt(id, method, i.day, i.night) else setInt(id, method, if (night) i.night else i.day)
    }

    fun ink(v: RemoteViews, id: Int, i: Ink = text) = v.colour(id, "setTextColor", i)
    fun tint(v: RemoteViews, id: Int, i: Ink = strong) = v.colour(id, "setColorFilter", i)

    /** The card itself, more or less see-through. */
    fun back(v: RemoteViews) {
        val corners = s.widgetCorners.value
        val dusk = look == WidgetLook.SUNSET
        v.setImageViewResource(
            R.id.w_back,
            when (corners) {
                Corners.SHARP -> if (dusk) R.drawable.w_dusk_sharp else R.drawable.w_card_sharp
                Corners.SOFT -> if (dusk) R.drawable.w_dusk_soft else R.drawable.w_card_shape
                Corners.ROUND -> if (dusk) R.drawable.w_dusk_round else R.drawable.w_card_round
            },
        )
        if (!dusk) tint(v, R.id.w_back, card)
        // Clear: a breath of black, so that white is read on any wallpaper.
        v.setInt(R.id.w_back, "setImageAlpha", if (look == WidgetLook.CLEAR) 76 else 255 * s.widgetVeil.value.coerceIn(0, 100) / 100)
    }

    /** @param hue colour when lit, for what must be seen at once. */
    fun round(v: RemoteViews, icon: Int, on: Boolean = false, hue: Int? = null) {
        v.setImageViewResource(R.id.w_icon, icon)
        val form = s.widgetDisc.value
        if (form == WidgetDisc.NONE) {
            v.setInt(R.id.w_disc, "setImageAlpha", 0)
            // Without its ground the colour goes to the icon; red and green are lightened where the card is dark.
            tint(v, R.id.w_icon, if (on && hue != null) Ink(Palette.readable(hue, card.day, text.day, 3.0), Palette.readable(hue, card.night, text.night, 3.0)) else strong)
            return
        }
        v.setImageViewResource(R.id.w_disc, when (form) { WidgetDisc.SOFT -> R.drawable.w_disc_soft; WidgetDisc.FLOWER -> R.drawable.w_disc_flower; else -> R.drawable.w_disc })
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
