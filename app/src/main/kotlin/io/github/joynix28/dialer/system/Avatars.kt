// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.util.LruCache
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.AvatarInk
import io.github.joynix28.dialer.core.AvatarShape
import io.github.joynix28.dialer.core.Palette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Round contact pictures, or initials on a colour derived from the name. */
object Avatars {
    const val NOTIFICATION_PX = 192
    const val WIDGET_PX = 120

    /** White initials keep a contrast above 5:1 on each of them. */
    val palette = longArrayOf(
        0xFF2563EB, 0xFF15803D, 0xFFC2410C, 0xFFBE185D, 0xFF7C3AED, 0xFF0F766E, 0xFFCF2A2A, 0xFF0E7490, 0xFF97600A, 0xFF4F46E5, 0xFFA21CAF, 0xFF5B7018,
    )

    /** Numbers without a name share one neutral colour: a colour means "someone you know". */
    const val UNKNOWN = 0xFF59616E

    /** In the way the user chose. */
    fun color(name: String): Long = when (Graph.settings.avatarInk.value) {
        AvatarInk.PERSON -> colorOf(name)
        AvatarInk.ACCENT -> Palette.readable(Graph.settings.accentColour, 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 4.6).toLong()
        AvatarInk.GREY -> UNKNOWN
    }

    fun colorOf(name: String): Long =
        if (initials(name).isEmpty()) UNKNOWN else palette[spread(name.trim().lowercase().hashCode()) % palette.size]

    /** String hashes of similar names are close to each other: mix the bits so that colours are not. */
    private fun spread(h: Int): Int {
        var x = h
        repeat(2) { x = (x xor (x ushr 16)) * 0x45D9F3B }
        return (x xor (x ushr 16)) and 0x7FFFFFFF
    }

    /** "Jean Dupont" -> JD, "🦊 Léa" -> 🦊; numbers and symbols -> empty, callers show an icon instead. */
    fun initials(name: String): String {
        leadingEmoji(name)?.let { return it }
        val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() && Character.isLetter(it.codePointAt(0)) }
        val picked = if (words.size <= 1) words.take(1) else listOf(words.first(), words.last())
        return picked.joinToString("") { w -> String(Character.toChars(Character.toUpperCase(w.codePointAt(0)))) }
    }

    /** First character as the eye sees it, when it is a picture. */
    private fun leadingEmoji(name: String): String? {
        val t = name.trim()
        if (t.isEmpty() || t.codePointAt(0) < 0x2190) return null
        val it = android.icu.text.BreakIterator.getCharacterInstance()
        it.setText(t)
        val end = it.next().takeIf { e -> e > 0 } ?: return null
        val first = t.codePointAt(0)
        val picture = android.icu.lang.UCharacter.hasBinaryProperty(first, android.icu.lang.UProperty.EMOJI_PRESENTATION) ||
            (end > Character.charCount(first) && android.icu.lang.UCharacter.hasBinaryProperty(first, android.icu.lang.UProperty.EMOJI))
        return if (picture) t.substring(0, end) else null
    }

    /** @param size side of the square it fills. */
    fun outline(kind: AvatarShape, size: Float): Path {
        val p = Path()
        val r = size / 2
        when (kind) {
            AvatarShape.CIRCLE -> p.addCircle(r, r, r, Path.Direction.CW)
            AvatarShape.SQUARE -> p.addRoundRect(0f, 0f, size, size, size * 0.14f, size * 0.14f, Path.Direction.CW)
            // One formula each, drawn as a chain of short lines: smooth at any size a screen has.
            AvatarShape.SQUIRCLE -> trace(p) { a -> val c = abs(cos(a)).toDouble(); val s = abs(sin(a)).toDouble(); r * (c.pow(4.0) + s.pow(4.0)).pow(-0.25).toFloat().coerceAtMost(1.19f) to r }
            AvatarShape.FLOWER -> trace(p) { a -> r * (0.935f + 0.065f * cos(8 * a)) to r }
            AvatarShape.HEXAGON -> trace(p) { a ->
                // A hexagon whose corners were rubbed down.
                val t = ((a + PI.toFloat() / 6) % (PI.toFloat() / 3) + PI.toFloat() / 3) % (PI.toFloat() / 3) - PI.toFloat() / 6
                minOf(r * 0.9f / cos(t), r * 0.985f) to r
            }
            AvatarShape.CLOVER -> trace(p) { a -> r * (1.02f - 0.17f * cos(4 * a) - 0.02f * cos(8 * a)) to r }
            // Twelve soft rays, narrower than the room between them.
            AvatarShape.SUN -> trace(p) { a -> r * (0.86f + 0.137f * (0.5f + 0.5f * cos(12 * a)).pow(1.35f)) to r }
            AvatarShape.LEAF -> p.addRoundRect(0f, 0f, size, size, corners(r, size * 0.14f, r, size * 0.14f), Path.Direction.CW)
            AvatarShape.BUBBLE -> p.addRoundRect(0f, 0f, size, size, corners(r, r, r, size * 0.1f), Path.Direction.CW)
        }
        return p
    }

    /** From the top left, in the direction of a clock. */
    private fun corners(a: Float, b: Float, c: Float, d: Float) = floatArrayOf(a, a, b, b, c, c, d, d)

    private inline fun trace(p: Path, at: (Float) -> Pair<Float, Float>) {
        for (i in 0 until 360) {
            val a = (i * 2 * PI / 360).toFloat()
            val (d, m) = at(a)
            if (i == 0) p.moveTo(m + d * cos(a), m + d * sin(a)) else p.lineTo(m + d * cos(a), m + d * sin(a))
        }
        p.close()
    }

    private val photos = object : LruCache<String, Bitmap>(28 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount / 1024 + 1 }

    /** Blocking. */
    fun photo(ctx: Context, uri: String?, px: Int): Bitmap? {
        if (uri.isNullOrBlank()) return null
        val key = "$uri@$px"
        photos.get(key)?.let { return it }
        fun read(s: ImageDecoder.Source) = ImageDecoder.decodeBitmap(s) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            // Cut short while it was copied from another phone: what is there is better than nothing.
            d.setOnPartialImageListener { true }
            val side = minOf(info.size.width, info.size.height).coerceAtLeast(1)
            val k = minOf(1f, px.toFloat() / side)
            d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
        }
        val main = uri.substringBefore('#')
        val b = (if ("/data/" in main) null else runCatching { read(ImageDecoder.createSource(ctx.contentResolver, Uri.parse(main))) }.getOrNull())
            // The large picture is announced but not there: the small one is kept in the row itself.
            ?: runCatching { small(ctx, uri.substringAfter('#', "").toLongOrNull())?.let { read(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(it))) } }.getOrNull()
        return b?.also { photos.put(key, it) }
    }

    private fun small(ctx: Context, row: Long?): ByteArray? = if (row == null || row <= 0) null else ctx.contentResolver.query(
        android.content.ContentUris.withAppendedId(android.provider.ContactsContract.Data.CONTENT_URI, row), arrayOf(android.provider.ContactsContract.CommonDataKinds.Photo.PHOTO), null, null, null,
    )?.use { if (it.moveToFirst()) it.getBlob(0) else null }

    /**
     * Blocking. The contact's picture at full size, null when it is too small to fill a screen
     * without looking blurred.
     */
    fun display(ctx: Context, contactId: Long): Bitmap? = runCatching {
        val uri = android.content.ContentUris.withAppendedId(android.provider.ContactsContract.Contacts.CONTENT_URI, contactId)
        val src = android.provider.ContactsContract.Contacts.openContactPhotoInputStream(ctx.contentResolver, uri, true)?.use { java.nio.ByteBuffer.wrap(it.readBytes()) } ?: return null
        var small = false
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(src)) { d, info, _ ->
            small = minOf(info.size.width, info.size.height) < 400
            val k = minOf(1f, 1600f / maxOf(info.size.width, info.size.height))
            d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
        }.takeIf { !small }
    }.getOrNull()

    /** Memory only, safe on the main thread. */
    fun cached(uri: String, px: Int): Bitmap? = photos.get("$uri@$px")

    fun forget() = photos.evictAll()

    /** Blocking. Always returns a picture, for notifications, widgets and shortcuts. */
    fun bitmap(ctx: Context, name: String, photoUri: String?, px: Int): Bitmap {
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val r = px / 2f
        val shape = outline(Graph.settings.avatarShape.value, px.toFloat())
        val photo = photo(ctx, photoUri, px)
        if (photo != null) {
            val k = px.toFloat() / minOf(photo.width, photo.height)
            p.shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(android.graphics.Matrix().apply {
                    setScale(k, k)
                    postTranslate((px - photo.width * k) / 2, (px - photo.height * k) / 2)
                })
            }
            c.drawPath(shape, p)
            return out
        }
        val base = color(name).toInt()
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, px.toFloat(), Palette.mix(base, 0xFFFFFFFF.toInt(), 0.16f), base, Shader.TileMode.CLAMP)
        c.drawPath(shape, p)
        p.shader = null
        p.color = 0xFFFFFFFF.toInt()
        val text = initials(name)
        if (text.isEmpty()) {
            // Head and shoulders, clipped to the circle.
            c.drawCircle(r, px * 0.40f, px * 0.16f, p)
            c.save()
            c.clipPath(shape)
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
