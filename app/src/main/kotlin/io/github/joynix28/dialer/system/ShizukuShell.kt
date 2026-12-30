// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Parcel
import io.github.joynix28.dialer.core.Console
import kotlin.concurrent.thread
import rikka.shizuku.Shizuku

/**
 * Plain commands through Shizuku. Its server runs them itself: this goes on working on the phones where it
 * cannot start a service for us, and is how we find out why, and how we get in another way.
 */
internal object ShizukuShell {
    /** @throws Throwable what the server answered. */
    fun start(command: String): Process {
        // Not public any more in the library since version 13, still there in every server.
        val m = Shizuku::class.java.getDeclaredMethod("newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java)
        m.isAccessible = true
        return try { m.invoke(null, arrayOf("sh", "-c", command), null, null) as Process } catch (e: java.lang.reflect.InvocationTargetException) { throw e.cause ?: e }
    }

    /** Off the main thread. @return what it printed, errors included, or why it did not run. */
    fun run(command: String, ms: Long = 8_000): String {
        val p = runCatching { start("$command 2>&1") }.getOrElse { return "failed: ${it.javaClass.simpleName} ${it.message}" }
        val said = StringBuffer()
        val reader = thread(isDaemon = true, name = "shizuku-run") { runCatching { p.inputStream.bufferedReader().forEachLine { if (said.length < 200_000) said.append(it).append('\n') } } }
        runCatching { p.outputStream.close() }
        reader.join(ms)
        runCatching { p.destroy() }
        return said.toString().trim()
    }

    /** The log of the phone as it is written, until the process is destroyed. Without Shizuku, Android only shows an app its own lines. */
    fun follow(app: String, line: (String) -> Unit): Process? {
        val p = runCatching { start("exec logcat -v brief -T 1") }.recoverCatching { Runtime.getRuntime().exec(arrayOf("logcat", "-v", "brief", "-T", "1")) }.getOrElse { Console.add("app", "logcat: ${it.message}"); return null }
        thread(isDaemon = true, name = "shizuku-follow") { runCatching { p.inputStream.bufferedReader().forEachLine { if (Console.keep(it, app)) line(it) } } }
        return p
    }

    /** What the phone wrote about it in the last moments: the server's own words when a service dies at birth. */
    fun recent(app: String, max: Int = 60): List<String> = run("logcat -d -v time -t 3000", 6_000).lines().filter { Console.keep(it, app) }.takeLast(max)

    @Volatile private var askedAt = 0L

    /**
     * The server gives itself to an app when that app starts. Some phones stop this, and everything looks
     * switched off although it runs: its manager is asked directly then, as its own command line tool does.
     */
    @SuppressLint("RestrictedApi")
    fun ask(ctx: Context) {
        val now = System.currentTimeMillis()
        if (now - askedAt < 20_000) return
        askedAt = now
        val answer = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                if (code != 1) return super.onTransact(code, data, reply, flags)
                val b: IBinder? = data.readStrongBinder()
                Console.add("app", if (b == null) "the manager has no server either" else "server received from the manager")
                if (b != null && !Shizuku.pingBinder()) runCatching { Shizuku.onBinderReceived(b, ctx.packageName) }.onFailure { Console.add("app", "not taken: ${it.message}") }
                return true
            }
        }
        val i = Intent("rikka.shizuku.intent.action.REQUEST_BINDER").setPackage(ShizukuWatch.PACKAGE).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            .putExtra("data", Bundle().apply { putBinder("binder", answer) })
        Console.add("app", "no server yet, asking the manager")
        runCatching { ctx.sendBroadcast(i) }.onFailure { Console.add("app", "the manager was not asked: ${it.message}") }
    }
}
