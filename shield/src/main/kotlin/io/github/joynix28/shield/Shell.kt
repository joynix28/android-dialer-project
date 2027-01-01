// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.shield

import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import dev.lyo.callrec.aidl.IRecorderService
import dev.lyo.callrec.userservice.RecorderService
import dev.lyo.callrec.userservice.RootMain
import io.github.joynix28.dialer.core.Journal
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

/** Who starts the privileged part: Shizuku, the phone app which can do it as well, or whichever answers. */
enum class Way { AUTO, SHIZUKU, PHONE }

/** The part that may touch the sound of calls. The very same service as that of the phone app, for this one alone. */
object Shell {
    enum class State { MISSING, STOPPED, NOT_ALLOWED, READY }

    const val PACKAGE = "moe.shizuku.privileged.api"
    private val PHONES = listOf("io.github.joynix28.phone", "io.github.joynix28.phone.beta")
    private const val PORT = 49_331
    private const val VERSION = dev.lyo.callrec.userservice.BuildConfig.VERSION_CODE_USERSERVICE
    private val service = MutableStateFlow<IRecorderService?>(null)
    /** Which one brought it, null for none. */
    val by = MutableStateFlow<Way?>(null)
    private val lock = Mutex()

    private fun took(s: IRecorderService, w: Way) {
        service.value = s; by.value = w
        runCatching { s.asBinder().linkToDeath({ if (service.value === s) { Journal.add("link", "gone"); service.value = null; by.value = null } }, 0) }
        Journal.add("link", "there, by $w")
    }

    /** An app that does not answer is no reason to say "getting ready" for ever. It may still come later. */
    suspend fun soon(ctx: Context): IRecorderService? {
        val app = ctx.applicationContext
        val d = Shield.scope.async(Dispatchers.IO) { get(app) }
        return withTimeoutOrNull(25_000) { d.await() } ?: run { if (!d.isCompleted) Journal.add("link", "no answer within 25 s", true); null }
    }

    /** @return null when it does not come. */
    suspend fun get(ctx: Context): IRecorderService? = lock.withLock {
        service.value?.takeIf { it.asBinder().pingBinder() }?.let { return@withLock it }
        service.value = null; by.value = null
        withContext(Dispatchers.IO) {
            val w = Shield.way.value
            (if (w != Way.PHONE) shizuku(ctx) else null) ?: if (w != Way.SHIZUKU) phone(ctx) else null
        }
    }

    // --- Shizuku

    private val link = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, b: IBinder?) { if (b?.pingBinder() == true) took(IRecorderService.Stub.asInterface(b), Way.SHIZUKU) }
        override fun onServiceDisconnected(name: ComponentName) { if (by.value == Way.SHIZUKU) { service.value = null; by.value = null } }
    }

    private fun args(ctx: Context) = Shizuku.UserServiceArgs(ComponentName(ctx.packageName, RecorderService::class.java.name)).daemon(false).processNameSuffix("link").debuggable(BuildConfig.DEBUG).version(VERSION).tag("protector")

    fun shizuku(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun state(ctx: Context): State = when {
        !shizuku() -> if (has(ctx, PACKAGE)) State.STOPPED else State.MISSING
        runCatching { Shizuku.checkSelfPermission() }.getOrNull() != PackageManager.PERMISSION_GRANTED -> State.NOT_ALLOWED
        else -> State.READY
    }

    fun ask() { runCatching { Shizuku.requestPermission(1) } }
    private fun has(ctx: Context, app: String) = runCatching { ctx.packageManager.getPackageInfo(app, 0) }.isSuccess

    private suspend fun shizuku(ctx: Context): IRecorderService? {
        // Shizuku introduces itself a moment after the app starts.
        for (i in 0 until 10) { if (state(ctx) != State.STOPPED) break; delay(150) }
        if (state(ctx) != State.READY) return null
        runCatching { Shizuku.bindUserService(args(ctx), link) }.onFailure { Journal.add("link", "Shizuku: ${it.javaClass.simpleName} ${it.message}", true); return null }
        return withTimeoutOrNull(10_000) { service.first { it != null } } ?: run { Journal.add("link", "Shizuku started nothing", true); null }
    }

    // --- The phone app in its place

    /** The phone app of the same hand, when it is there. */
    /** @param muted by the button of the phone app, null when it does not say. */
    class Told(val recording: Boolean, val muted: Boolean?)

    /**
     * For the phone apps here. @param began where our signal is in its pattern: what they find there is their own user.
     * @param speaks in an ordinary call, whether we speak in place of the microphone; null in the call of another app.
     * @param was the microphone was shut by the user before we came.
     */
    fun tell(ctx: Context, began: Long?, speaks: Boolean? = null, was: Boolean = false): Told {
        val said = PHONES.filter { has(ctx, it) }.mapNotNull { app ->
            runCatching {
                ctx.contentResolver.call(Uri.parse("content://$app.link"), "voice", null, android.os.Bundle().apply {
                    if (began != null) putLong("began", began)
                    if (speaks != null) { putBoolean("speaks", speaks); putBoolean("was", was) }
                })
            }.getOrNull()
        }
        return Told(said.any { it.getBoolean("recording") }, said.firstOrNull { it.containsKey("muted") }?.getBoolean("muted"))
    }

    fun phoneApp(ctx: Context): String? = PHONES.firstOrNull { has(ctx, it) }

    /** Our part goes on without the phone app once it is started: first the one that may still be there. */
    private suspend fun phone(ctx: Context): IRecorderService? {
        var made: Int? = null
        come(3_000) { t -> made = ring(ctx, "service", t)?.split(' ')?.takeIf { it[0] == "yes" }?.getOrNull(1)?.toIntOrNull(); made == VERSION }?.let { return it }
        if (made != null) come(9_000) { ring(ctx, "again", it)?.startsWith("yes") == true }?.let { return it }
        for (app in PHONES.filter { has(ctx, it) }) {
            val s = runCatching { ctx.contentResolver.call(Uri.parse("content://$app.link"), "link", null, null)?.getBinder("service") }.onFailure { Journal.add("link", "phone app: ${it.javaClass.simpleName} ${it.message}", true) }.getOrNull()?.let { IRecorderService.Stub.asInterface(it) }
            if (s == null) { Journal.add("link", "the phone app has no link itself, or is too old", true); continue }
            repeat(2) { come(9_000) { t -> runCatching { s.lend(ctx.packageName, t, PORT, Shield.word) }.onFailure { Journal.add("link", "phone app: ${it.javaClass.simpleName} ${it.message}", true) }.getOrDefault(false) }?.let { return it } }
        }
        return null
    }

    private suspend fun come(ms: Long, ask: (String) -> Boolean): IRecorderService? {
        val ticket = UUID.randomUUID().toString()
        val came = CompletableDeferred<IRecorderService>()
        Door.waiting[ticket] = { came.complete(IRecorderService.Stub.asInterface(it)) }
        try { if (!ask(ticket)) return null; return withTimeoutOrNull(ms) { came.await() }?.also { took(it, Way.PHONE) } } finally { Door.waiting.remove(ticket) }
    }

    private fun ring(ctx: Context, what: String, ticket: String): String? = runCatching {
        Socket().use { s -> s.connect(InetSocketAddress("127.0.0.1", PORT), 600); s.soTimeout = 6_000; s.getOutputStream().apply { write("$what ${Shield.word} $ticket\n".toByteArray()); flush() }; s.getInputStream().bufferedReader().readLine() }
    }.getOrNull()

    fun close(ctx: Context) {
        if (by.value == Way.SHIZUKU) runCatching { Shizuku.unbindUserService(args(ctx), link, true) }
        if (by.value == Way.PHONE) ring(ctx, "end", "end")
        service.value = null; by.value = null
    }
}

/** Where the part started by the phone app presents itself. Only the shell and root hold the permission of this door. */
class Door : ContentProvider() {
    companion object { internal val waiting = ConcurrentHashMap<String, (IBinder) -> Unit>(); private val life = Binder() }

    override fun onCreate() = true
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != RootMain.METHOD || Binder.getCallingUid().let { it != 0 && it != 2000 }) return null
        val b = extras?.getBinder(RootMain.KEY) ?: return Bundle()
        extras.getString(RootMain.TICKET)?.let { waiting.remove(it)?.invoke(b) }
        return Bundle().apply { putBinder(RootMain.LIFE, life) }
    }
    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0
}
