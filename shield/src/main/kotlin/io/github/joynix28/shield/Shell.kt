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
import android.os.ParcelFileDescriptor
import android.telecom.TelecomManager
import dev.lyo.callrec.aidl.IRecorderService
import dev.lyo.callrec.userservice.RecorderService
import dev.lyo.callrec.userservice.RootMain
import io.github.joynix28.dialer.assistant.Pcm
import io.github.joynix28.dialer.core.Attempt
import io.github.joynix28.dialer.core.Journal
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.concurrent.thread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runInterruptible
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
    /** All the questions of one attempt together. Those who wait are answered sooner, see [soon]. */
    private const val LONGEST = 60_000L
    /**
     * One at a time, and each has an end. One that was caught in another app, Shizuku or the phone app, would hold back all those
     * after it, whatever the user touches: the phone app had that very fault.
     */
    private val attempts = Attempt(Shield.scope, LONGEST, { if (it !is CancellationException) Journal.add("link", "given up: ${it.javaClass.simpleName} ${it.message}", true); false })

    /** What is there right now, without asking for more. */
    val now: IRecorderService? get() = service.value

    private fun took(s: IRecorderService, w: Way) {
        service.value = s; by.value = w
        runCatching { s.asBinder().linkToDeath({ if (service.value === s) { Journal.add("link", "gone"); service.value = null; by.value = null } }, 0) }
        Journal.add("link", "there, by $w")
    }

    /** An app that does not answer is no reason to say "getting ready" for ever. It may still come later: what was begun goes on. */
    suspend fun soon(ctx: Context): IRecorderService? {
        val s = withTimeoutOrNull(25_000) { get(ctx) }
        if (s == null && attempts.active) Journal.add("link", "no answer within 25 s", true)
        return s
    }

    /** There, or brought there: who asks meanwhile gets the answer of the attempt under way. @return null when it does not come. */
    private suspend fun get(ctx: Context): IRecorderService? {
        val app = ctx.applicationContext
        service.value?.takeIf { alive(it) }?.let { return it }
        attempts.join { bring(app) }.await()
        return service.value
    }

    private suspend fun bring(ctx: Context): Boolean {
        service.value?.let { if (alive(it)) return true }
        service.value = null; by.value = null
        val w = Shield.way.value
        return w != Way.PHONE && shizuku(ctx) || w != Way.SHIZUKU && phone(ctx)
    }

    private suspend fun alive(s: IRecorderService) = within(2_000) { s.asBinder().pingBinder() }.getOrDefault(false)

    /** A question to another process may never come back: it is asked on a thread of its own, and left behind after [ms]. */
    suspend fun <T> within(ms: Long, ask: () -> T): Result<T> = runInterruptible(Dispatchers.IO) {
        val f = FutureTask(ask)
        thread(isDaemon = true, name = "ask") { f.run() }
        try { Result.success(f.get(ms, TimeUnit.MILLISECONDS)) } catch (e: ExecutionException) { Result.failure(e.cause ?: e) } catch (_: TimeoutException) { Result.failure(TimeoutException("nothing in $ms ms")) } finally { f.cancel(true) }
    }

    // --- Shizuku

    private val link = object : ServiceConnection {
        // It may come after the user chose the other way.
        override fun onServiceConnected(name: ComponentName, b: IBinder?) { if (b?.pingBinder() == true && Shield.way.value != Way.PHONE) took(IRecorderService.Stub.asInterface(b), Way.SHIZUKU) }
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

    private suspend fun shizuku(ctx: Context): Boolean {
        suspend fun now() = within(2_000) { state(ctx) }.getOrDefault(State.STOPPED)
        // Shizuku introduces itself a moment after the app starts.
        for (i in 0 until 10) { if (now() != State.STOPPED) break; delay(150) }
        if (now() != State.READY) return false
        within(5_000) { Shizuku.bindUserService(args(ctx), link) }.onFailure { Journal.add("link", "Shizuku: ${it.javaClass.simpleName} ${it.message}", true); return false }
        return (withTimeoutOrNull(10_000) { service.first { it != null } } != null).also { if (!it) Journal.add("link", "Shizuku started nothing", true) }
    }

    // --- The phone app in its place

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

    /** The phone app of the same hand, when it is there. */
    fun phoneApp(ctx: Context): String? = PHONES.firstOrNull { has(ctx, it) }
    fun phoneVersion(ctx: Context): Long = phoneApp(ctx)?.let { runCatching { ctx.packageManager.getPackageInfo(it, 0).longVersionCode }.getOrNull() } ?: 0
    /** It is the one that makes the ordinary calls of this phone. */
    fun inCharge(ctx: Context): Boolean = runCatching { ctx.getSystemService(TelecomManager::class.java).defaultDialerPackage }.getOrNull() in PHONES

    /** @param state what became of it, in the words of VoiceCall in the phone app. @param sure the signal was found on what leaves the phone. */
    class Signed(val state: String, val sure: Boolean, val recording: Boolean, val info: String)

    /**
     * In its own calls the phone app has the line, the microphone and the recording in hand: it writes the signal itself. Asked again every
     * few seconds for as long as it is wanted; without news it stops by itself.
     * @param what "ask", "off", "deaf", "sound". @param begin once more, another way. @param say a sentence in place of the user's voice, 16 kHz.
     * @return null when there is no such app, or one from before all this.
     */
    suspend fun sign(ctx: Context, what: String = "ask", begin: Boolean = false, say: ShortArray? = null): Signed? {
        var best: Signed? = null
        for (app in PHONES.filter { has(ctx, it) }) {
            val pipe = say?.let { ParcelFileDescriptor.createPipe() }
            if (say != null && pipe != null) thread(isDaemon = true, name = "say") { runCatching { ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]).use { it.write(Pcm.bytes(say)) } } }
            val b = within(5_000) {
                ctx.contentResolver.call(Uri.parse("content://$app.link"), "sign", null, Bundle().apply {
                    putString("what", what); putBoolean("strong", Shield.strong.value); putBoolean("begin", begin)
                    if (pipe != null) putParcelable("say", pipe[0])
                })
            }.onFailure { Journal.add("call", "the phone app does not answer: ${it.javaClass.simpleName} ${it.message}", true) }.getOrNull()
            runCatching { pipe?.get(0)?.close() }
            val s = b?.getString("state")?.let { Signed(it, b.getBoolean("sure"), b.getBoolean("recording"), b.getString("info").orEmpty()) } ?: continue
            if (best == null || best.state == "none") best = s
        }
        return best
    }

    /** Our part goes on without the phone app once it is started: first the one that may still be there. */
    private suspend fun phone(ctx: Context): Boolean {
        fun <T> Result<T>.said() = onFailure { Journal.add("link", "phone app: ${it.javaClass.simpleName} ${it.message}", true) }.getOrNull()
        var made: Int? = null
        if (come(3_000) { t -> made = within(7_000) { ring("service", t) }.getOrNull()?.split(' ')?.takeIf { it[0] == "yes" }?.getOrNull(1)?.toIntOrNull(); made == VERSION }) return true
        if (made != null && come(9_000) { within(7_000) { ring("again", it) }.getOrNull()?.startsWith("yes") == true }) return true
        for (app in PHONES.filter { has(ctx, it) }) {
            // It answers within nine seconds, and may have to be started first.
            val s = within(14_000) { ctx.contentResolver.call(Uri.parse("content://$app.link"), "link", null, null)?.getBinder("service") }.said()?.let { IRecorderService.Stub.asInterface(it) }
            if (s == null) { Journal.add("link", "the phone app has no link itself, or is too old", true); continue }
            // Asked a second time at once, it first ends what would still hold our door without answering.
            repeat(2) { if (come(9_000) { t -> within(4_000) { s.lend(ctx.packageName, t, PORT, Shield.word) }.said() == true }) return true }
        }
        return false
    }

    private suspend fun come(ms: Long, ask: suspend (String) -> Boolean): Boolean {
        val ticket = UUID.randomUUID().toString()
        val came = CompletableDeferred<IRecorderService>()
        Door.waiting[ticket] = { came.complete(IRecorderService.Stub.asInterface(it)) }
        try { if (!ask(ticket)) return false; took(withTimeoutOrNull(ms) { came.await() } ?: return false, Way.PHONE); return true } finally { Door.waiting.remove(ticket) }
    }

    private fun ring(what: String, ticket: String): String? = runCatching {
        Socket().use { s -> s.connect(InetSocketAddress("127.0.0.1", PORT), 600); s.soTimeout = 6_000; s.getOutputStream().apply { write("$what ${Shield.word} $ticket\n".toByteArray()); flush() }; s.getInputStream().bufferedReader().readLine() }
    }.getOrNull()

    fun close(ctx: Context) {
        // What was under way was meant for what is being left.
        attempts.drop(false)
        val was = by.value
        service.value = null; by.value = null
        if (was == Way.SHIZUKU) runCatching { Shizuku.unbindUserService(args(ctx), link, true) }
        if (was == Way.PHONE) ring("end", "end")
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
