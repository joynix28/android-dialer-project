// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import io.github.joynix28.dialer.Graph
import java.io.File

/** The picture behind every call, copied into the app: the original may be moved or deleted. */
object CallPicture {
    private const val MAX = 2000f
    private fun file(ctx: Context) = File(ctx.filesDir, "call_picture.jpg")

    /** Blocking. */
    fun save(ctx: Context, from: Uri): Boolean = runCatching {
        val b = decode(ImageDecoder.createSource(ctx.contentResolver, from))
        val part = File(ctx.filesDir, "call_picture.part")
        part.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        check(part.renameTo(file(ctx)))
        Graph.settings.callPicture.value += 1
    }.isSuccess

    /** Blocking. */
    fun read(ctx: Context): Bitmap? = runCatching { decode(ImageDecoder.createSource(file(ctx))) }.getOrNull()

    private fun decode(s: ImageDecoder.Source): Bitmap = ImageDecoder.decodeBitmap(s) { d, info, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val k = minOf(1f, MAX / maxOf(info.size.width, info.size.height))
        d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
    }
}
