// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.Path as Outline
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Icon
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.PathParser
import androidx.core.graphics.ColorUtils
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ui.MainActivity
import org.json.JSONObject
import java.io.File
import kotlin.math.sin
import kotlin.random.Random

/** What an icon of one's own is made of. Colours are ARGB; [size] is 1 for a drawing of ordinary size. */
data class IconDesign(
    val kind: Kind = Kind.SYMBOL, val symbol: String = "phone-call", val emoji: String = "😎", val back: Int = 0xFF7A52E0.toInt(), val back2: Int = 0xFFD63E9C.toInt(),
    val ink: Int = Color.WHITE, val size: Float = 1f, val motif: Motif = Motif.NONE,
) {
    enum class Kind { SYMBOL, EMOJI, PICTURE }
    enum class Motif { NONE, RINGS, STRIPES, DOTS, RAYS, WAVES }

    fun write(): String = JSONObject().put("kind", kind.name).put("symbol", symbol).put("emoji", emoji).put("back", back).put("back2", back2).put("ink", ink).put("size", size.toDouble()).put("motif", motif.name).toString()

    companion object {
        fun read(s: String): IconDesign = runCatching {
            val o = JSONObject(s); val d = IconDesign()
            IconDesign(Kind.valueOf(o.getString("kind")), o.getString("symbol"), o.getString("emoji"), o.getInt("back"), o.getInt("back2"), o.getInt("ink"), o.getDouble("size").toFloat().coerceIn(0.4f, 1.6f), runCatching { Motif.valueOf(o.getString("motif")) }.getOrDefault(d.motif))
        }.getOrDefault(IconDesign())

        /** Two neighbouring hues, and a drawing that stands out against them. */
        fun random(symbols: List<Symbols.Symbol>): IconDesign {
            val h = Random.nextFloat() * 360
            val pale = Random.nextInt(5) == 0
            fun at(hue: Float, v: Float) = Color.HSVToColor(floatArrayOf((hue + 360) % 360, if (pale) 0.16f else 0.62f + Random.nextFloat() * 0.3f, if (pale) 0.98f else v))
            val fit = symbols.filter { it.group !in setOf("ARROWS", "SHAPES", "WORK") }.ifEmpty { symbols }
            return IconDesign(symbol = fit.randomOrNull()?.name ?: "phone-call", back = at(h, 0.95f), back2 = at(h + Random.nextInt(-70, 71), 0.62f), ink = if (pale) Color.HSVToColor(floatArrayOf(h, 0.7f, 0.4f)) else Color.WHITE, motif = Motif.entries.random())
        }
    }
}

/** Ready made ones, to start from. */
object IconIdeas {
    /** Two colours of the background, then the one of the drawing. */
    val palettes: List<IntArray> = listOf(
        "7A52E0 D63E9C FFFFFF", "FF9A3D C02468 FFFFFF", "2BC4C4 1B4FA0 FFFFFF", "18B26B 0B4B33 FFFFFF", "4A8DFF 1D3FAE FFFFFF", "FF5C8A 7A1FA2 FFFFFF", "FFC83D F0622B FFFFFF", "2A2E3A 08090D FFFFFF",
        "FFFFFF DDE3EC 178C52", "FFF1D6 FFD08A 8A3B00", "DDF7E9 9BE3C0 0B5A3B", "FFE0EC FFA9C8 A3124F", "DCE9FF A6C6FF 1B3F9E", "EFE3FF C9A8FF 4B1E9C", "0B1026 3B1D73 FFD75E", "101418 1C2A33 3DF0C2",
        "1A0B2E 5B0F5E FF7AD9", "0A1F1C 0F4A3F B8F55A", "8E1010 2B0505 FFC9A3", "C9F24B 4FB51F 12300A", "00B4DB 0083B0 FFFFFF", "F953C6 B91D73 FFFFFF", "654EA3 EAAFC8 FFFFFF", "11998E 38EF7D FFFFFF",
        "FF512F DD2476 FFFFFF", "434343 000000 FF9A3D", "D4AF37 7A5A10 FFFFFF", "F2F2F2 F2F2F2 111111", "111111 111111 FFFFFF", "FFE600 FFE600 111111", "E53935 E53935 FFFFFF", "3F51B5 3F51B5 FFFFFF",
    ).map { p -> p.split(' ').map { 0xFF000000.toInt() or it.toInt(16) }.toIntArray() }
    private const val SYMBOLS = "phone-call cat rocket heart ghost moon-stars planet flower-lotus lightning crown alien paw-print skull butterfly headphones game-controller fire-simple diamond robot dog " +
        "sun mountains coffee shooting-star music-notes tree-palm bird sword car-profile airplane-tilt snowflake pizza clover fish-simple umbrella-simple anchor camera cactus basketball soccer-ball " +
        "rabbit cookie boat hand-peace fingerprint waves guitar magic-wand leaf ice-cream horse smiley-wink piano-keys rainbow cherries trophy sparkle infinity yin-yang atom"
    val all: List<IconDesign> = SYMBOLS.split(' ').mapIndexed { i, s ->
        val p = palettes[(i * 5 + i / palettes.size) % palettes.size]
        IconDesign(symbol = s, back = p[0], back2 = p[1], ink = p[2], motif = IconDesign.Motif.entries[(i * 7 + i / 6) % IconDesign.Motif.entries.size])
    }
    val emoji: List<String> = ("😎 😀 😂 🥰 😍 🤩 😜 🤪 😇 🥳 🤠 🤖 👽 👻 💀 🎃 😈 🤡 💩 🙈 🐶 🐱 🦊 🐻 🐼 🐨 🐯 🦁 🐸 🐵 🐧 🦄 🐝 🦋 🐢 🐙 🦖 🐳 🐬 🦈 🌸 🌹 🌻 🌴 🌵 🍀 🍁 🌈 ⭐ 🌙 ☀️ ⚡ 🔥 ❄️ 🌊 🌍 " +
        "🍎 🍓 🍒 🍑 🥑 🍕 🍔 🍟 🌮 🍣 🍩 🍪 🎂 🍦 ☕ 🍺 ⚽ 🏀 🎾 🏆 🎮 🎲 🎸 🎹 🎧 🎤 🎬 📷 🚗 🏎️ 🏍️ 🚲 ✈️ 🚀 ⛵ 🏝️ 🏠 🗼 ❤️ 🧡 💛 💚 💙 💜 🖤 🤍 💯 💎 👑 🎁 🎈 💡 🔑 📞 ☎️ 📱 👋 👍 🤙 ✌️ 🤘 👊 💪 🙏").split(' ')
}

/** Drawings to choose from, from Phosphor Icons, see tools/icons/symbols.py. Read once, when somebody looks at them. */
object Symbols {
    class Symbol(val name: String, val group: String, val words: String, private val data: String) {
        /** On 256 units. */
        val path: Outline by lazy { PathParser().parsePathString(data).toPath() }
    }

    @Volatile private var kept: List<Symbol>? = null

    /** Blocking. */
    fun all(ctx: Context): List<Symbol> = kept ?: runCatching {
        ctx.assets.open("symbols.txt").bufferedReader().useLines { l -> l.mapNotNull { r -> r.split('|', limit = 4).takeIf { it.size == 4 }?.let { Symbol(it[0], it[1], it[2], it[3]) } }.toList() }
    }.getOrDefault(emptyList()).also { kept = it }

    fun find(list: List<Symbol>, query: String): List<Symbol> {
        val w = java.text.Normalizer.normalize(query.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").replace("œ", "oe").replace("ß", "ss").split(' ').filter { it.isNotBlank() }
        return if (w.isEmpty()) list else list.filter { s -> w.all { it in s.name || it in s.words } }.sortedWith(compareBy({ if (it.name.startsWith(w[0])) 0 else if (w[0] in it.name) 1 else 2 }, { it.name.length }))
    }
}

/**
 * Android keeps the icon of the app itself for the drawings that came with it: no picture, no free colour, and since
 * the end of 2021 not even through the shell (OverlayManagerService: "Non-root shell cannot fabricate overlays").
 * The app then puts a second icon on the home screen, which opens it just the same, and changes that one afterwards.
 */
object OwnIcon {
    private const val ID = "own_icon"
    /** 108 units, of which launchers show the middle 72. */
    const val PX = 432
    private fun file(ctx: Context) = File(ctx.filesDir, "own_icon.png")

    /** Blocking. */
    fun save(ctx: Context, picture: ByteArray): Boolean = runCatching {
        val part = File(ctx.filesDir, "own_icon.part")
        part.writeBytes(picture)
        check(part.renameTo(file(ctx)))
        Graph.settings.iconPicture.value += 1
    }.isSuccess

    /** Blocking. */
    private fun picture(ctx: Context): Bitmap? = file(ctx).takeIf { it.exists() }?.let { runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull() }
    fun hasPicture(ctx: Context) = file(ctx).exists()

    /** Blocking. The same drawing for the preview and for the home screen. */
    fun draw(ctx: Context, d: IconDesign, px: Int = PX): Bitmap {
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val all = px.toFloat(); val mid = all / 2; val unit = all / 108
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        p.shader = LinearGradient(all * 0.2f, all * 0.15f, all * 0.8f, all * 0.85f, d.back, d.back2, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, all, all, p)
        p.shader = null
        val pale = ColorUtils.calculateLuminance(ColorUtils.blendARGB(d.back or 0xFF000000.toInt(), d.back2 or 0xFF000000.toInt(), 0.5f)) > 0.55
        p.color = ColorUtils.setAlphaComponent(if (pale) Color.BLACK else Color.WHITE, if (pale) 20 else 30)
        when (d.motif) {
            IconDesign.Motif.NONE -> Unit
            IconDesign.Motif.RINGS -> for (r in listOf(60f, 47f, 35f, 23f)) c.drawCircle(mid, mid, r * unit, p.apply { alpha = if (pale) 12 else 20 })
            IconDesign.Motif.STRIPES -> { p.strokeWidth = 6 * unit; for (i in -9..18) c.drawLine(i * 12 * unit, 0f, i * 12 * unit - all, all, p) }
            IconDesign.Motif.DOTS -> for (x in 0..12) for (y in 0..12) c.drawCircle((x * 9 + if (y % 2 == 0) 0f else 4.5f) * unit, y * 9 * unit, 1.7f * unit, p)
            IconDesign.Motif.RAYS -> for (i in 0 until 12) c.drawArc(-all, -all, 2 * all, 2 * all, i * 30f, 15f, true, p)
            IconDesign.Motif.WAVES -> { p.style = Paint.Style.STROKE; p.strokeWidth = 3.4f * unit
                for (y in 0..11) { val w = Path(); for (x in 0..54) { val a = x * 2 * unit; val b = (y * 10 + 3.4f * sin(x * 0.42f)) * unit; if (x == 0) w.moveTo(a, b) else w.lineTo(a, b) }; c.drawPath(w, p) }
                p.style = Paint.Style.FILL }
        }
        p.color = d.ink; p.alpha = 255
        when (d.kind) {
            IconDesign.Kind.SYMBOL -> Symbols.all(ctx).firstOrNull { it.name == d.symbol }?.let { s ->
                val k = 46 * unit * d.size / 256
                c.save(); c.translate(mid - 128 * k, mid - 128 * k); c.scale(k, k); c.drawPath(s.path.asAndroidPath(), p); c.restore()
            }
            IconDesign.Kind.EMOJI -> {
                p.textAlign = Paint.Align.CENTER
                p.textSize = 40 * unit * d.size
                // Several emoji, or a word: it all has to fit.
                val wide = p.measureText(d.emoji); val most = 62 * unit * maxOf(1f, d.size)
                if (wide > most) p.textSize *= most / wide
                c.drawText(d.emoji, mid, mid - (p.ascent() + p.descent()) / 2, p)
            }
            IconDesign.Kind.PICTURE -> picture(ctx)?.let { b -> val h = 36 * unit * d.size; c.drawBitmap(b, null, RectF(mid - h, mid - h, mid + h, mid + h), p) }
        }
        return out
    }

    enum class Done { ASKED, CHANGED, IMPOSSIBLE }

    private fun placed(sm: ShortcutManager): Boolean = runCatching { sm.pinnedShortcuts.any { it.id == ID } }.getOrDefault(false)

    /** Blocking. The one already there changes by itself; else the launcher asks where to put it. */
    fun place(ctx: Context, d: IconDesign, name: String): Done {
        val sm = ctx.getSystemService(ShortcutManager::class.java) ?: return Done.IMPOSSIBLE
        val info = ShortcutInfo.Builder(ctx, ID)
            .setShortLabel(name.ifBlank { ctx.getString(R.string.app_name) })
            .setIcon(Icon.createWithAdaptiveBitmap(draw(ctx, d)))
            .setIntent(Intent(Intent.ACTION_MAIN).setClass(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            .build()
        return runCatching {
            if (placed(sm)) { sm.updateShortcuts(listOf(info)); Done.CHANGED }
            else if (sm.isRequestPinShortcutSupported && sm.requestPinShortcut(info, null)) Done.ASKED else Done.IMPOSSIBLE
        }.getOrDefault(Done.IMPOSSIBLE)
    }
}
