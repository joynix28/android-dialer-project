// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.ContentProviderClient
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.recording.RecordingFiles
import io.github.joynix28.dialer.system.Net
import io.github.joynix28.dialer.telecom.CallManager
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * A second home for recordings and settings: any folder Android's own picker can show. That of Google Drive among them,
 * with the account and the folder the user takes there, as well as Nextcloud, OneDrive or a memory card. The app of that
 * service does the sending: no account, no key and no limit of ours, and nothing for this app to sign in to.
 *
 * What is copied stays in both places. The folder belongs to somebody else's app, which can die in the middle: it is only
 * ever held by an "unstable" client, or Android would end this one with it, and a call along the way.
 */
object Copies {
    enum class Trouble { FOLDER, OFFLINE, WRITE }
    /** @param at when everything was last there, 0 for never. */
    data class State(val busy: Boolean = false, val done: Int = 0, val total: Int = 0, val why: Trouble? = null, val at: Long = 0)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private val lock = Mutex()

    val on: Boolean get() = Graph.settings.copyFolder.value.isNotEmpty()

    /** Ids of the calls that went there to the end, one a line. */
    private fun ledger(ctx: Context) = File(ctx.filesDir, "copied.txt")

    /** The name the service gives to itself: "Drive", "Nextcloud"… */
    fun service(ctx: Context, tree: String): String? = runCatching { ctx.packageManager.run { resolveContentProvider(Uri.parse(tree).authority!!, 0)!!.applicationInfo.loadLabel(this).toString() } }.getOrNull()
    /** A folder of the phone itself needs no network, and no word about one. */
    fun faraway(tree: String): Boolean = Uri.parse(tree).authority.orEmpty().let { it.isNotEmpty() && !it.startsWith("com.android.") }

    fun name(ctx: Context, tree: String): String? = runCatching {
        val u = Uri.parse(tree)
        if (ctx.contentResolver.persistedUriPermissions.none { it.uri == u && it.isWritePermission }) return null
        client(ctx, u) { c -> c.query(DocumentsContract.buildDocumentUriUsingTree(u, DocumentsContract.getTreeDocumentId(u)), arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } }
    }.getOrNull()

    /** Another folder starts from nothing: what the first one holds says nothing about this one. */
    fun choose(ctx: Context, tree: String) {
        val old = Graph.settings.copyFolder.value
        if (tree != old) { ledger(ctx).delete(); _state.value = State() }
        if (old.isNotEmpty() && old != tree) runCatching { ctx.contentResolver.releasePersistableUriPermission(Uri.parse(old), android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        Graph.settings.copyFolder.value = tree
        schedule(ctx)
        if (tree.isNotEmpty()) soon(ctx, now = true)
    }

    /** @return true when nothing is left to do. */
    suspend fun run(ctx: Context): Boolean = lock.withLock {
        val s = Graph.settings
        val tree = s.copyFolder.value
        if (tree.isEmpty()) return@withLock true
        fun over(why: Trouble?): Boolean { _state.value = State(why = why, at = if (why == null) System.currentTimeMillis().also { s.copyAt.value = it.toString() } else 0); if (why != null) Logbook.bad("copies", why.name.lowercase()); return why == null }
        if (faraway(tree) && Net.closed) return@withLock over(Trouble.OFFLINE)
        withContext(Dispatchers.IO) {
            if (name(ctx, tree) == null) return@withContext over(Trouble.FOLDER)
            try {
                client(ctx, Uri.parse(tree)) { c -> copy(ctx, c, Uri.parse(tree)) }
                over(null)
            } catch (e: CancellationException) { _state.value = State(); throw e } catch (t: Throwable) { Logbook.bad("copies", "${t.javaClass.simpleName} ${t.message}"); over(Trouble.WRITE) }
        }
    }

    private suspend fun copy(ctx: Context, c: ContentProviderClient, tree: Uri) {
        val s = Graph.settings
        val there = list(c, tree)
        if (s.copySettings.value) {
            val text = Backup.text().toByteArray()
            val old = there.firstOrNull { it.name == SETTINGS }
            val print = text.contentHashCode().toString()
            val seen = File(ctx.filesDir, "copied-settings.txt")
            // Not sent every day when nobody changed anything.
            if (old == null || runCatching { seen.readText() }.getOrNull() != print) { put(c, tree, SETTINGS, "application/json", text.inputStream(), text.size.toLong(), old?.doc); seen.writeText(print) }
        }
        if (!s.copyRecordings.value) return
        val file = ledger(ctx)
        val done = runCatching { file.readLines().toHashSet() }.getOrDefault(hashSetOf())
        // Oldest first: a job that is stopped goes on from there. Those that already live in that very folder need no copy.
        val all = Graph.db.recordingsNow().filter { !it.path.startsWith(tree.toString()) }.asReversed()
        val plan = CopyPlan.of(all.map { CopyPlan.Local(it.callId, RecordingFiles.fileName(it), if (it.callId in done) 0 else RecordingFiles.size(ctx, it.path)) }, there, done)
        if (plan.known.isNotEmpty()) file.appendText(plan.known.joinToString("") { it + "\n" })
        plan.tasks.forEachIndexed { i, t ->
            currentCoroutineContext().ensureActive()
            // The network belongs to whoever is talking.
            if (CallManager.ui.value.calls.isNotEmpty() || ctx.getSystemService(android.media.AudioManager::class.java)?.mode == android.media.AudioManager.MODE_IN_COMMUNICATION) throw IOException("a call, later")
            _state.value = State(busy = true, done = i, total = plan.tasks.size)
            t.stale?.let { delete(c, tree, it) }
            val r = all.first { it.callId == t.item.id }
            (RecordingFiles.open(ctx, r.path) ?: return@forEachIndexed).use { put(c, tree, t.name, RecordingFiles.mime(r.path), it, t.item.size) }
            file.appendText(t.item.id + "\n")
        }
        if (plan.tasks.isNotEmpty()) Logbook.add("copies", "${plan.tasks.size} recordings copied")
    }

    /** The settings kept in the folder, read back on another phone. */
    suspend fun restore(ctx: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val tree = Uri.parse(Graph.settings.copyFolder.value)
            val text = client(ctx, tree) { c ->
                val f = list(c, tree).first { it.name == SETTINGS }
                c.openAssetFile(DocumentsContract.buildDocumentUriUsingTree(tree, f.doc), "r")!!.createInputStream().use { it.readBytes().decodeToString() }
            }
            Backup.take(text)
        }.getOrDefault(false)
    }

    // --- The folder, by the calls DocumentsContract makes, on a client that cannot take this app down with it

    private inline fun <T> client(ctx: Context, tree: Uri, block: (ContentProviderClient) -> T): T {
        val c = ctx.contentResolver.acquireUnstableContentProviderClient(tree) ?: throw IOException("the folder has no owner")
        try { return block(c) } finally { c.close() }
    }

    private fun list(c: ContentProviderClient, tree: Uri): List<CopyPlan.Remote> {
        val u = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        return c.query(u, arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE), null, null, null)?.use { q ->
            buildList { while (q.moveToNext()) add(CopyPlan.Remote(q.getString(0), q.getString(1).orEmpty(), if (q.isNull(2)) null else q.getLong(2))) }
        } ?: throw IOException("the folder does not answer")
    }

    /** @param over an older one, written again in its place. */
    private fun put(c: ContentProviderClient, tree: Uri, name: String, mime: String, from: InputStream, size: Long, over: String? = null) {
        val doc = if (over != null) DocumentsContract.buildDocumentUriUsingTree(tree, over) else {
            val dir = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val out = c.call("android:createDocument", null, Bundle().apply { putParcelable(URI, dir); putString(Document.COLUMN_MIME_TYPE, mime); putString(Document.COLUMN_DISPLAY_NAME, name) })
            @Suppress("DEPRECATION") out?.getParcelable<Uri>(URI) ?: throw IOException("not created")
        }
        try {
            val n = (c.openAssetFile(doc, if (over != null) "wt" else "w") ?: throw IOException("not opened")).createOutputStream().use { from.copyTo(it) }
            if (n != size) throw IOException("$n bytes instead of $size")
        } catch (t: Throwable) { if (over == null) runCatching { delete(c, tree, DocumentsContract.getDocumentId(doc)) }; throw t }
    }

    private fun delete(c: ContentProviderClient, tree: Uri, doc: String) { c.call("android:deleteDocument", null, Bundle().apply { putParcelable(URI, DocumentsContract.buildDocumentUriUsingTree(tree, doc)) }) }

    // --- When

    /** After a recording: a moment later, on the network the user allows. */
    fun soon(ctx: Context, now: Boolean = false) {
        if (!on) return
        ctx.getSystemService(JobScheduler::class.java)?.schedule(job(ctx, SOON).setMinimumLatency(if (now) 0 else 20_000).setBackoffCriteria(5 * 60_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL).build())
    }

    /** Once a day besides, for the settings and for what was missed. */
    fun schedule(ctx: Context) {
        val js = ctx.getSystemService(JobScheduler::class.java) ?: return
        if (!on) { js.cancel(DAILY); js.cancel(SOON); return }
        js.schedule(job(ctx, DAILY).setPeriodic(24 * 3600_000L).setPersisted(true).build())
    }

    private fun job(ctx: Context, id: Int): JobInfo.Builder {
        val far = faraway(Graph.settings.copyFolder.value)
        return JobInfo.Builder(id, ComponentName(ctx, CopyJob::class.java)).setRequiredNetworkType(if (!far) JobInfo.NETWORK_TYPE_NONE else if (Graph.settings.copyWifi.value) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY)
    }

    private const val URI = "uri"
    private const val SETTINGS = "telephone-settings.json"
    private const val SOON = 7305
    private const val DAILY = 7306
}

class CopyJob : JobService() {
    private var job: Job? = null
    override fun onStartJob(params: JobParameters): Boolean {
        job = Graph.scope.launch {
            val ok = runCatching { Copies.run(applicationContext) }.getOrDefault(false)
            // A folder that is gone comes back by the hand of the user only.
            jobFinished(params, !ok && Copies.state.value.why == Copies.Trouble.WRITE)
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean { job?.cancel(); return true }
}
