// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.util.LruCache

/** Round contact pictures, or initials on a colour derived from the name. */
object Avatars {
    const val NOTIFICATION_PX = 192
    const val WIDGET_PX = 120

    /** Mid-tones: white initials keep a contrast above 4.5:1 on each of them. */
    val palette = longArrayOf(
        0xFF3B63C9, 0xFF1C7C54, 0xFFB2541C, 0xFFA93C73, 0xFF6B4FC0, 0xFF147A8C, 0xFFA13D3D, 0xFF5C6B2E,
    )

    /** Numbers without a name share one neutral colour: a colour means "someone you know". */
    const val UNKNOWN = 0xFF59616E

    fun color(name: String): Long =
        if (initials(name).isEmpty()) UNKNOWN else palette[(name.trim().lowercase().hashCode() and 0x7FFFFFFF) % palette.size]

    /** "Jean Dupont" -> JD; numbers and symbols -> empty, callers show an icon instead. */
    fun initials(name: String): String {
        val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() && Character.isLetter(it.codePointAt(0)) }
        val picked = if (words.size <= 1) words.take(1) else listOf(words.first(), words.last())
        return picked.joinToString("") { w -> String(Character.toChars(Character.toUpperCase(w.codePointAt(0)))) }
    }

    private val photos = LruCache<String, Bitmap>(80)

    /** Blocking. */
    fun photo(ctx: Context, uri: String?, px: Int): Bitmap? {
        if (uri.isNullOrBlank()) return null
        val key = "$uri@$px"
        photos.get(key)?.let { return it }
        return runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, Uri.parse(uri))) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val side = minOf(info.size.width, info.size.height).coerceAtLeast(1)
                val k = minOf(1f, px.toFloat() / side)
                d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
            }
        }.getOrNull()?.also { photos.put(key, it) }
    }

    /** Memory only, safe on the main thread. */
    fun cached(uri: String, px: Int): Bitmap? = photos.get("$uri@$px")

    fun forget() = photos.evictAll()

    /** Blocking. Always returns a picture, for notifications, widgets and shortcuts. */
    fun bitmap(ctx: Context, name: String, photoUri: String?, px: Int): Bitmap {
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val r = px / 2f
        val photo = photo(ctx, photoUri, px)
        if (photo != null) {
            val k = px.toFloat() / minOf(photo.width, photo.height)
            p.shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(android.graphics.Matrix().apply {
                    setScale(k, k)
                    postTranslate((px - photo.width * k) / 2, (px - photo.height * k) / 2)
                })
            }
            c.drawCircle(r, r, r, p)
            return out
        }
        p.color = color(name).toInt()
        c.drawCircle(r, r, r, p)
        p.color = 0xFFFFFFFF.toInt()
        val text = initials(name)
        if (text.isEmpty()) {
            // Head and shoulders, clipped to the circle.
            c.drawCircle(r, px * 0.40f, px * 0.16f, p)
            c.save()
            c.clipPath(android.graphics.Path().apply { addCircle(r, r, r, android.graphics.Path.Direction.CW) })
            c.drawCircle(r, px * 0.90f, px * 0.30f, p)
            c.restore()
        } else {
            p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            p.textSize = px * 0.40f
            c.drawText(text, r, r - (p.descent() + p.ascent()) / 2, p)
        }
        return out
    }
}
