// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Process.ROOT_UID
import android.os.Process.SHELL_UID
import dev.lyo.callrec.aidl.IRecorderService
import dev.lyo.callrec.userservice.RootMain
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Journal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * On a rooted phone, what Shizuku does without Shizuku: the same privileged service, started by `su`.
 * It takes the identity of the shell, as Shizuku's does, so that everything behaves the same; root itself
 * only when that is refused. Asked for in the settings, never tried by itself.
 */
object RootLink {
    val possible: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    private val _service = MutableStateFlow<IRecorderService?>(null)
    val service: StateFlow<IRecorderService?> = _service
    val wanted: Boolean get() = possible && Graph.settings.useRoot.value
    /** The last attempt failed: not tried again before the user, or another minute, asks. */
    @Volatile private var failedAt = 0L
    private var su: Process? = null
    private val lock = Mutex()

    internal fun arrived(b: IBinder) {
        val s = IRecorderService.Stub.asInterface(b)
        runCatching { b.linkToDeath({ if (_service.value?.asBinder() === b) { _service.value = null; Journal.add("root", "the link ended") } }, 0) }
        _service.value = s
        failedAt = 0
        Journal.add("root", "linked")
    }

    /** Blocking work off the main thread. The first time, the root manager asks the user. @return true when it is there. */
    suspend fun open(ctx: Context, again: Boolean = false): Boolean {
        if (_service.value != null) return true
        if (!wanted) return false
        if (!again && failedAt != 0L && System.currentTimeMillis() - failedAt < 60_000) return false
        return lock.withLock {
            if (_service.value != null) return@withLock true
            withContext(Dispatchers.IO) {
                val run = "CLASSPATH=${ctx.applicationInfo.sourceDir} exec app_process /system/bin --nice-name=${ctx.packageName}:root ${RootMain::class.java.name} ${ctx.packageName}"
                for (how in listOf(listOf("su", "2000", "-c", run), listOf("su", "-c", run))) {
                    close()
                    val p = runCatching { ProcessBuilder(how).redirectErrorStream(true).start() }.getOrElse { Journal.add("root", "su: ${it.message}"); null } ?: break
                    su = p
                    val said = StringBuilder()
                    Thread({ runCatching { p.inputStream.bufferedReader().forEachLine { if (said.length < 400) said.append(it).append(' ') } } }, "root-says").apply { isDaemon = true; start() }
                    // Long enough for somebody to read the question of the root manager and answer it.
                    var ms = 0
                    while (ms < 30_000 && _service.value == null && p.isAlive) { delay(100); ms += 100 }
                    Journal.add("root", "${how[1]}: ${if (_service.value != null) "there" else "no"} after $ms ms, $said")
                    if (_service.value != null) return@withContext true
                }
                close(); failedAt = System.currentTimeMillis()
                false
            }
        }
    }

    fun close() { runCatching { su?.outputStream?.close() }; runCatching { su?.destroy() }; su = null; _service.value = null }
}

/** Where the service started by a command presents itself: by root, by Shizuku or by the app's own link. Nobody else is listened to. */
class RootDoor : ContentProvider() {
    companion object {
        /** Those that were asked for with a ticket. Without one it is root's. */
        internal val waiting = java.util.concurrent.ConcurrentHashMap<String, (IBinder) -> Unit>()
        /** Dies with this process: the service then puts back what it changed in a call. */
        private val life = Binder()
    }

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val who = Binder.getCallingUid()
        if (method != RootMain.METHOD || who != ROOT_UID && who != SHELL_UID) return null
        val b = extras?.getBinder(RootMain.KEY) ?: return Bundle()
        val ticket = extras.getString(RootMain.TICKET)
        if (ticket == null) RootLink.arrived(b) else waiting.remove(ticket)?.invoke(b)
        return Bundle().apply { putBinder(RootMain.LIFE, life) }
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0
}
