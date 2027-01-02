// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.userservice

import android.annotation.SuppressLint
import android.content.AttributionSource
import android.os.IBinder
import android.os.Binder
import android.os.Bundle
import android.os.Looper
import android.os.Process
import android.util.Log
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import kotlin.system.exitProcess

/**
 * The same service as with Shizuku, started by a command: by `su` on a rooted phone, by Shizuku on the phones where
 * its own way of starting a service crashes, or by the app itself through the wireless debugging of the phone. It
 * hands itself to the app through the app's own provider, the way Shizuku does.
 *
 * Usually it ends with the app, which holds the other end of its input. Started with a [STAY] it goes on without it:
 * nobody could start it again before the next Wi-Fi. A [Doorbell] then lets the app ask for it.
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
        val stay = args.getOrNull(2) == STAY
        // First of all: when the bell cannot be hung another one of us is there already.
        val bell = if (stay) try { Doorbell(app, args[3].toInt(), args[4]) { hand(app, service, it) } } catch (t: Throwable) { System.err.println("not $HANDED: the door is taken, ${t.message}"); exitProcess(4) } else null
        try { hand(app, service, args.getOrNull(1)) } catch (t: Throwable) {
            System.err.println("not $HANDED: ${t.cause ?: t}")
            Log.e("Callrec", "root link", t)
            // One that stays can be asked again.
            if (!stay) exitProcess(3)
        }
        println("$HANDED as ${Process.myUid()}")
        if (bell != null) { bell.start(); Looper.loop(); return }
        Thread({
            runCatching { while (System.`in`.read() >= 0) Unit }
            // The app is gone: nothing of a call may stay changed behind it.
            service.onDestroy()
            exitProcess(0)
        }, "root-end").apply { isDaemon = true; start() }
        Looper.loop()
    }

    private fun hand(app: String, service: RecorderService, ticket: String?) {
        val manager = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)!!
        val token = Binder()
        val name = "$app.root"
        val user = Process.myUid() / 100_000
        val holder = Class.forName("android.app.IActivityManager")
            .getMethod("getContentProviderExternal", String::class.java, Int::class.javaPrimitiveType, IBinder::class.java, String::class.java)
            .invoke(manager, name, user, token, "yad") ?: error("the app did not open")
        val provider = holder.javaClass.getField("provider").get(holder) ?: error("no provider")
        val from = AttributionSource.Builder(Process.myUid()).build()
        val answer = Class.forName("android.content.IContentProvider")
            .getMethod("call", AttributionSource::class.java, String::class.java, String::class.java, String::class.java, Bundle::class.java)
            .invoke(provider, from, name, METHOD, null, Bundle().apply { putBinder(KEY, service.asBinder()); if (ticket != null) putString(TICKET, ticket) }) as? Bundle
        // The app is gone: nothing of a call may stay changed behind it.
        runCatching { answer?.getBinder(LIFE)?.linkToDeath({ service.onDestroy() }, 0) }
        runCatching {
            Class.forName("android.app.IActivityManager").getMethod("removeContentProviderExternalAsUser", String::class.java, IBinder::class.java, Int::class.javaPrimitiveType).invoke(manager, name, token, user)
        }
    }

    const val METHOD = "here"
    const val KEY = "service"
    /** Which of its requests the app sees answered. */
    const val TICKET = "ticket"
    /** In the answer of the app: dies with its process. */
    const val LIFE = "life"
    const val STAY = "stay"
    /** Its first words, when all is well; after a "not" when it is not. */
    const val HANDED = "handed over"

    /**
     * What starts one that stays: away from the shell that gave the command and, where the phone allows it, out of the
     * group of processes that ends with its debugging. Nothing here comes from outside: names, a number and random words.
     * @param replace one of the same name that is still there goes first: it did not answer when it was asked, and holds the door.
     */
    fun command(app: String, ticket: String, port: Int, word: String, replace: Boolean = false): String {
        require(listOf(app, ticket, word).all { plain.matches(it) })
        val gone = if (replace) "for p in \$(pidof $app:link); do kill -9 \$p; done 2>/dev/null; " else ""
        // The shell that starts it waits for its first words: gone too soon, it would take it along on some phones, and nobody would know why.
        val log = "/data/local/tmp/$app.link.log"
        return gone + "rm -f $log; for g in /acct /dev/cg2_bpf /sys/fs/cgroup; do echo \$\$ > \$g/cgroup.procs; done 2>/dev/null; " +
            "export CLASSPATH=\$(pm path $app | head -n 1 | cut -d: -f2); " +
            "setsid nohup app_process /system/bin --nice-name=$app:link ${RootMain::class.java.name} $app $ticket $STAY $port $word </dev/null >$log 2>&1 & " +
            "for i in 1 2 3 4 5 6 7 8 9 10 11 12; do sleep 0.4; grep -q '$HANDED' $log 2>/dev/null && break; done; sleep 0.1; tail -c 600 $log"
    }

    private val plain = Regex("[A-Za-z0-9._-]+")
}

/**
 * On the phone itself only, and to nobody without the word that the app chose: it asks for the service, for a new one
 * after an update, or for its end. One line each way. No sound and no command goes through here.
 */
internal class Doorbell(private val app: String, private val port: Int, private val word: String, private val hand: (String) -> Unit) {
    private val server = ServerSocket(port, 4, InetAddress.getByName("127.0.0.1"))

    fun start() { Thread({ while (true) runCatching { server.accept().use(::answer) }.onFailure { Log.w("Callrec", "doorbell: ${it.message}"); Thread.sleep(200) } }, "doorbell").apply { isDaemon = true; start() } }

    private fun answer(s: Socket) {
        s.soTimeout = 3_000
        val said = s.getInputStream().bufferedReader().readLine().orEmpty().split(' ')
        val out = s.getOutputStream()
        fun say(t: String) { out.write((t + "\n").toByteArray()); out.flush() }
        if (said.size < 2 || word.length < 32 || !MessageDigest.isEqual(said[1].toByteArray(), word.toByteArray())) { say("no"); return }
        when (said[0]) {
            "service" -> runCatching { hand(said[2]) }.fold({ say("yes ${BuildConfig.VERSION_CODE_USERSERVICE}") }, { say("no ${it.cause ?: it}") })
            // The app was updated: the one that starts now is made of the new code, and hangs its own bell once this one is down.
            "again" -> { say("yes"); server.close(); ProcessBuilder("sh", "-c", RootMain.command(app, said[2], port, word)).start().waitFor(); exitProcess(0) }
            "end" -> { say("yes"); exitProcess(0) }
            else -> say("no")
        }
    }
}
