// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.recording

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.data.Recording
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A recording is either a file of the app, or a document in the folder the user chose. Its path in
 * the database is then the address of that document.
 */
object RecordingFiles {
    private fun outside(path: String) = path.startsWith("content:")

    fun uri(ctx: Context, path: String): Uri =
        if (outside(path)) Uri.parse(path) else FileProvider.getUriForFile(ctx, ctx.packageName + ".files", File(path))

    /** Blocking. 0 when it does not exist any more. */
    fun size(ctx: Context, path: String): Long =
        if (outside(path)) runCatching { ctx.contentResolver.openFileDescriptor(Uri.parse(path), "r")?.use { it.statSize } }.getOrNull() ?: 0L else File(path).length()

    fun open(ctx: Context, path: String): InputStream? = if (outside(path)) ctx.contentResolver.openInputStream(Uri.parse(path)) else File(path).inputStream()

    fun extension(path: String): String = if (path.endsWith(".wav", true) || Uri.decode(path).endsWith(".wav", true)) "wav" else "m4a"
    fun mime(path: String): String = if (extension(path) == "wav") "audio/wav" else "audio/mp4"

    /** "Inès Marchand 2026-12-27 18-05.m4a": readable in any file manager, sortable by person. */
    fun fileName(r: Recording): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH-mm", Locale.ROOT).format(Date(r.startedAt))
        val who = (r.name ?: Labels.plainNumber(r.number).ifBlank { "appel" }).replace(Regex("[^\\p{L}\\p{N} +._-]"), "").trim()
        return "$who $stamp." + extension(r.path)
    }

    /** Blocking. Moves a finished recording into the chosen folder. @return its new address, null when the folder refuses it: the file then stays where it was. */
    fun moveToFolder(ctx: Context, r: Recording, tree: String): String? = runCatching {
        val root = Uri.parse(tree)
        val dir = DocumentsContract.buildDocumentUriUsingTree(root, DocumentsContract.getTreeDocumentId(root))
        val doc = DocumentsContract.createDocument(ctx.contentResolver, dir, mime(r.path), fileName(r)) ?: return null
        val from = File(r.path)
        val copied = ctx.contentResolver.openOutputStream(doc, "w")?.use { o -> from.inputStream().use { it.copyTo(o) } } ?: 0
        if (copied != from.length()) { runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, doc) }; return null }
        from.delete()
        doc.toString()
    }.getOrNull()

    /** Name of the chosen folder, null when the app may no longer write there. */
    fun folderName(ctx: Context, tree: String): String? = runCatching {
        val u = Uri.parse(tree)
        if (ctx.contentResolver.persistedUriPermissions.none { it.uri == u && it.isWritePermission }) return null
        DocumentsContract.getTreeDocumentId(u).substringAfter(':').ifBlank { DocumentsContract.getTreeDocumentId(u) }
    }.getOrNull()

    fun shareIntent(ctx: Context, items: List<Recording>): Intent? {
        val files = items.filter { size(ctx, it.path) > 0 }
        if (files.isEmpty()) return null
        val uris = ArrayList(files.map { uri(ctx, it.path) })
        val i = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        i.type = if (files.size == 1) mime(files[0].path) else "audio/*"
        // Grants read access to the chosen app only, through the clip.
        i.clipData = ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(i, null)
    }

    /** Copies a recording to a place picked by the user. */
    suspend fun export(ctx: Context, item: Recording, target: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            ctx.contentResolver.openOutputStream(target)?.use { out -> open(ctx, item.path)?.use { it.copyTo(out) } ?: error("gone") } ?: error("no stream")
        }.isSuccess
    }

    /** Emptied before it is deleted: whoever still holds it open, or looks for deleted files, finds zeros. */
    fun wipe(f: File) {
        runCatching {
            java.io.RandomAccessFile(f, "rw").use { r ->
                val zeros = ByteArray(1 shl 16); var left = r.length()
                while (left > 0) { val n = minOf(left, zeros.size.toLong()).toInt(); r.write(zeros, 0, n); left -= n }
                r.fd.sync(); r.setLength(0)
            }
        }
        f.delete()
    }

    suspend fun delete(ctx: Context, items: List<Recording>) = withContext(Dispatchers.IO) {
        items.forEach { r ->
            if (outside(r.path)) runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, Uri.parse(r.path)) } else File(r.path).delete()
            r.secondPath?.let { File(it).delete() }
            Graph.db.deleteSummary(r.callId)
        }
        Graph.db.deleteRecordings(items.map { it.id })
    }
}

object RecordingCleanup {
    /** Deletes recordings older than the retention period; starred ones stay. */
    suspend fun run(ctx: Context) {
        val days = Graph.settings.recordKeepDays.value
        val all = withContext(Dispatchers.IO) { Graph.db.recordingsNow() }
        // A document may only be out of reach for now (memory card removed): it is never forgotten here.
        val gone = all.filter { !it.path.startsWith("content:") && !File(it.path).exists() }
        val limit = System.currentTimeMillis() - days * 24L * 3600 * 1000
        val old = if (days > 0) all.filter { !it.starred && it.startedAt < limit } else emptyList()
        val drop = (gone + old).distinctBy { it.id }
        if (drop.isNotEmpty()) RecordingFiles.delete(ctx, drop)
    }
}
