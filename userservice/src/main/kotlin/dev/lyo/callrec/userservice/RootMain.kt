// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.userservice

import android.annotation.SuppressLint
import android.content.AttributionSource
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.util.Log
import kotlin.system.exitProcess

/**
 * The same service as with Shizuku, started by `su` on a rooted phone, or by a plain command of Shizuku on
 * the phones where its own way of starting a service crashes. It hands itself to the app through
 * the app's own provider, the way Shizuku does, and ends with it: the app holds the other end of its input.
 */
@SuppressLint("PrivateApi", "NewApi", "BlockedPrivateApi")
object RootMain {
    @JvmStatic
    fun main(args: Array<String>) {
        val app = args.firstOrNull().orEmpty()
        val own = BuildConfig.APP_PACKAGE_ID
        if (app != own && !app.startsWith("$own.")) { System.err.println("not for $app"); exitProcess(2) }
        runCatching { Looper.prepareMainLooper() }
        HiddenApiBootstrap.enable()
        val service = RecorderService()
        try { hand(app, service.asBinder(), args.getOrNull(1)) } catch (t: Throwable) {
            System.err.println("not handed over: ${t.cause ?: t}")
            Log.e("Callrec", "root link", t)
            exitProcess(3)
        }
        println("handed over as ${Process.myUid()}")
        Thread({
            runCatching { while (System.`in`.read() >= 0) Unit }
            // The app is gone: nothing of a call may stay changed behind it.
            service.onDestroy()
            exitProcess(0)
        }, "root-end").apply { isDaemon = true; start() }
        Looper.loop()
    }

    private fun hand(app: String, service: IBinder, ticket: String?) {
        val manager = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)!!
        val token = Binder()
        val name = "$app.root"
        val user = Process.myUid() / 100_000
        val holder = Class.forName("android.app.IActivityManager")
            .getMethod("getContentProviderExternal", String::class.java, Int::class.javaPrimitiveType, IBinder::class.java, String::class.java)
            .invoke(manager, name, user, token, "yad") ?: error("the app did not open")
        val provider = holder.javaClass.getField("provider").get(holder) ?: error("no provider")
        val from = AttributionSource.Builder(Process.myUid()).build()
        Class.forName("android.content.IContentProvider")
            .getMethod("call", AttributionSource::class.java, String::class.java, String::class.java, String::class.java, Bundle::class.java)
            .invoke(provider, from, name, METHOD, null, Bundle().apply { putBinder(KEY, service); if (ticket != null) putString(TICKET, ticket) })
        runCatching {
            Class.forName("android.app.IActivityManager").getMethod("removeContentProviderExternalAsUser", String::class.java, IBinder::class.java, Int::class.javaPrimitiveType).invoke(manager, name, token, user)
        }
    }

    const val METHOD = "here"
    const val KEY = "service"
    /** Which of its requests the app sees answered. */
    const val TICKET = "ticket"
}
