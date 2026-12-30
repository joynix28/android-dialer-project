// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import io.github.joynix28.dialer.BuildConfig
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Logbook
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** What happens to the app as a whole: started, shown, hidden, crashed, stopped by Android and why. */
object Witness {
    fun open(app: Application) {
        Logbook.on = Graph.settings.logs.value
        Logbook.open(app.filesDir)
        Logbook.add("app", "——— started, ${BuildConfig.VERSION_NAME}, ${Device.model} ${Build.MODEL}, ${Device.skin}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${app.resources.configuration.locales[0].toLanguageTag()}")
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            // The last thing this process does: what broke, and where.
            runCatching {
                var x: Throwable? = e
                while (x != null) { Logbook.bad("app", "CRASH in ${t.name}: ${x.javaClass.name} ${x.message.orEmpty()} | " + x.stackTrace.take(18).joinToString(" | ")); x = x.cause?.takeIf { it !== x } }
                Logbook.save()
            }
            before?.uncaughtException(t, e)
        }
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            private fun say(a: Activity, what: String) = Logbook.add("screen", "${a.javaClass.simpleName} $what")
            override fun onActivityCreated(a: Activity, b: Bundle?) = say(a, if (b == null) "opened" else "opened again")
            override fun onActivityStarted(a: Activity) = Unit
            override fun onActivityResumed(a: Activity) = say(a, "in front")
            override fun onActivityPaused(a: Activity) = Unit
            override fun onActivityStopped(a: Activity) = say(a, "hidden")
            override fun onActivitySaveInstanceState(a: Activity, b: Bundle) = Unit
            override fun onActivityDestroyed(a: Activity) = say(a, "closed")
        })
        Graph.scope.launch(Dispatchers.IO) { runCatching { ends(app) }; runCatching { words(app) } }
    }

    /** Android remembers how the app ended the last times, and says why. */
    private fun ends(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val sp = ctx.getSharedPreferences("witness", Context.MODE_PRIVATE)
        val seen = sp.getLong("end", 0)
        val all = ctx.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(ctx.packageName, 0, 8).filter { it.timestamp > seen }.sortedBy { it.timestamp }
        val time = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())
        for (e in all) {
            val why = listOf("unknown", "by itself", "killed by a signal", "little memory left", "crash", "crash in native code", "did not answer any more", "could not start", "a permission changed", "used too much", "closed by the user", "stopped by the user", "something it needed ended", "other", "frozen", "changed by Android", "updated", "memory limit").getOrElse(e.reason) { e.reason.toString() }
            val text = "ended at ${time.format(Instant.ofEpochMilli(e.timestamp))}: $why, ${e.description.orEmpty()}, status ${e.status}, importance ${e.importance}, ${e.pss / 1024} MB"
            if (e.reason in setOf(4, 5, 6, 7, 9, 17)) Logbook.bad("app", text) else Logbook.add("app", text)
        }
        all.lastOrNull()?.let { sp.edit().putLong("end", it.timestamp).apply() }
    }

    /** What the app itself writes on screen, in the language of the moment. Anything else belongs to the user, and stays out of the logbook. */
    @Volatile private var own: Set<String> = emptySet()

    fun words(ctx: Context) {
        val r = ctx.resources
        val base = R.string.app_name and 0xFFFF0000.toInt()
        val all = HashSet<String>()
        var i = 0
        var none = 0
        while (none < 300 && i < 0xFFFF) {
            val s = runCatching { r.getString(base + i) }.getOrNull()
            if (s == null) none++ else { none = 0; if (s.length in 1..160) all += s }
            i++
        }
        own = all
    }

    /** The words of the app among these, null when there is none. */
    fun ours(said: List<String>): String? = said.firstOrNull { it in own }

    /** The last lines Android wrote about this app: an app may read its own, and nobody else's. */
    fun android(): String = runCatching {
        val p = ProcessBuilder("logcat", "-d", "-v", "time", "-t", "600", "*:W").redirectErrorStream(true).start()
        p.inputStream.bufferedReader().use { r -> r.readLines() }.joinToString("\n") { Logbook.clean(it).take(400) }
    }.getOrDefault("")
}
