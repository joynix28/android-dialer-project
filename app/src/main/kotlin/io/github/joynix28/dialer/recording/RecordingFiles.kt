// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.recording

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.data.Recording
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object RecordingFiles {

    fun uri(ctx: Context, path: String): Uri =
        FileProvider.getUriForFile(ctx, ctx.packageName + ".files", File(path))

    fun mime(path: String): String = if (path.endsWith(".wav")) "audio/wav" else "audio/mp4"

    fun shareIntent(ctx: Context, items: List<Recording>): Intent? {
        val files = items.filter { File(it.path).exists() }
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
            ctx.contentResolver.openOutputStream(target)?.use { out -> File(item.path).inputStream().use { it.copyTo(out) } } ?: error("no stream")
        }.isSuccess
    }

    suspend fun delete(items: List<Recording>) = withContext(Dispatchers.IO) {
        items.forEach { r ->
            File(r.path).delete()
            r.secondPath?.let { File(it).delete() }
        }
        Graph.db.deleteRecordings(items.map { it.id })
    }
}

object RecordingCleanup {
    /** Deletes recordings older than the retention period; starred ones stay. */
    suspend fun run(ctx: Context) {
        val days = Graph.settings.recordKeepDays.value
        val all = withContext(Dispatchers.IO) { Graph.db.recordingsNow() }
        val gone = all.filter { !File(it.path).exists() }
        val limit = System.currentTimeMillis() - days * 24L * 3600 * 1000
        val old = if (days > 0) all.filter { !it.starred && it.startedAt < limit } else emptyList()
        val drop = (gone + old).distinctBy { it.id }
        if (drop.isNotEmpty()) RecordingFiles.delete(drop)
    }
}
