// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import java.net.URLDecoder
import java.net.URLEncoder

/** A whole look as one line of text: kept in the settings, sent to a friend, pasted from one. Pure code. */
object Styles {
    /** Everything that is a matter of taste. Neither the size of the text nor the contrast: those belong to the eyes of each one. */
    val KEYS = setOf(
        "theme", "dynamic_color", "accent", "accent_own", "font", "corners", "density", "avatar_shape", "avatar_ink", "list_photos", "backdrop", "backdrop_force", "backdrop_second", "bar_labels", "bar_size", "bar_shape",
        "glass_level", "pure_black", "calm", "cards", "icon_ink", "row_style", "filter_style", "menu_short", "level", "key_shape", "key_weight", "key_letters", "key_tint", "keypad_size", "call_scene", "call_avatar", "call_waves", "call_panel", "call_layout", "call_keys", "hang_up_shape",
    )
    private const val MARK = "telephone-style:"

    class Style(val name: String, val values: Map<String, String>)

    fun write(s: Style): String = MARK + enc(s.name) + s.values.filterKeys { it in KEYS }.entries.joinToString("") { (k, v) -> ";" + k + "=" + enc(v) }

    /** Out of a line, or of a whole message somebody sent. Null when there is none in it. */
    fun read(text: String): Style? {
        val at = text.indexOf(MARK)
        if (at < 0) return null
        val parts = text.substring(at + MARK.length).takeWhile { !it.isWhitespace() }.split(';')
        val name = dec(parts[0]).trim().take(40)
        val values = parts.drop(1).mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 && it[0] in KEYS }?.let { it[0] to dec(it[1]) } }.toMap()
            // A picture stays on the phone it was chosen on.
            .filterNot { (k, v) -> k == "call_scene" && v == "PICTURE" }
        return if (name.isEmpty() || values.isEmpty()) null else Style(name, values)
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault("")
}
