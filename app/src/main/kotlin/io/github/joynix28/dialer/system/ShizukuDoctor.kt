// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import io.github.joynix28.dialer.BuildConfig
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Console
import io.github.joynix28.dialer.core.ShizukuWay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/** Every step between this app and Shizuku, one after the other, each written in the console with what the phone answered. */
object ShizukuDoctor {
    enum class Verdict { NOT_INSTALLED, STOPPED, NOT_ALLOWED, WORKS, WORKS_DIRECT, FAILS }

    /** The link is there, but the shell itself may not give anything: a switch of its own on Xiaomi phones. Null: not looked at. */
    @Volatile var mayGive: Boolean? = null
        private set

    private fun say(s: String) = Console.add("check", s)

    suspend fun run(ctx: Context): Verdict = withContext(Dispatchers.IO) {
        mayGive = null
        say("--- app ${BuildConfig.VERSION_NAME}, ${Device.model} (${Build.DEVICE}), ${Device.skin}, Android ${Build.VERSION.RELEASE} API ${Build.VERSION.SDK_INT}, patch ${Build.VERSION.SECURITY_PATCH}")
        say("chip: ${if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else "?"}, hardware ${Build.HARDWARE}, ${Build.SUPPORTED_ABIS.firstOrNull()}")
        val pm = ctx.packageManager
        runCatching { @Suppress("DEPRECATION") pm.getPackageInfo(ShizukuWatch.PACKAGE, 0) }.onSuccess { say("Shizuku app: ${it.versionName}, target ${it.applicationInfo?.targetSdkVersion}, stopped by the phone ${(it.applicationInfo?.flags ?: 0) and android.content.pm.ApplicationInfo.FLAG_STOPPED != 0}") }
            .onFailure { say("Shizuku app: not installed under its own name") }
        val power = ctx.getSystemService(PowerManager::class.java)
        say("battery: app free ${power?.isIgnoringBatteryOptimizations(ctx.packageName)}, Shizuku free ${power?.isIgnoringBatteryOptimizations(ShizukuWatch.PACKAGE)}, saver on ${power?.isPowerSaveMode}")
        fun global(k: String) = runCatching { Settings.Global.getString(ctx.contentResolver, k) }.getOrNull() ?: "?"
        say("developer options ${global("development_settings_enabled")}, USB debugging ${global("adb_enabled")}, wireless debugging ${global("adb_wifi_enabled")}")
        say("administrator ${Admin.active(ctx)}, accessibility ${MicAccessService.isEnabled(ctx)}, default phone app ${Health.isDefaultApp(ctx)}")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) runCatching {
            ctx.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 4).forEach { say("the app ended before: ${java.time.Instant.ofEpochMilli(it.timestamp)}, reason ${it.reason}, ${it.description.orEmpty()}") }
        }
        if (!Shizuku.pingBinder() && ShizukuWatch.installed(ctx)) { ShizukuShell.ask(ctx); var ms = 0; while (ms < 3_000 && !Shizuku.pingBinder()) { Thread.sleep(100); ms += 100 } }
        if (!Shizuku.pingBinder()) { say("1. server: no answer"); return@withContext if (ShizukuWatch.installed(ctx)) Verdict.STOPPED else Verdict.NOT_INSTALLED }
        say("1. server: there, " + runCatching { "version ${Shizuku.getVersion()}, uid ${Shizuku.getUid()}, ${Shizuku.getSELinuxContext()}" }.getOrElse { it.message.orEmpty() })
        val allowed = runCatching { Shizuku.checkSelfPermission() }.getOrDefault(-1) == PackageManager.PERMISSION_GRANTED
        say("2. permission of Shizuku: ${if (allowed) "given" else "not given"}")
        if (!allowed) return@withContext Verdict.NOT_ALLOWED
        say("3. plain command: ${ShizukuShell.run("id; getprop ro.mi.os.version.name; getprop persist.security.adbinput", 5_000)}")
        // One that the app already has: giving it again changes nothing, and shows whether giving is allowed.
        Health.permissions.firstOrNull { Health.granted(ctx, it) }?.let { p ->
            val said = ShizukuShell.run("pm grant ${ctx.packageName} $p", 6_000)
            mayGive = said.isBlank()
            say("3. may give permissions: ${if (said.isBlank()) "yes" else "refused, $said"}")
        }
        val link = Graph.recorder.shizuku
        say("4. our own part, from the beginning (${Graph.settings.shizukuWay.value})")
        // During a call the link may be carrying a recording or a voice: looked at, not started again.
        val s = if (io.github.joynix28.dialer.telecom.CallManager.ui.value.calls.isEmpty()) link.again() else link.link(16_000)
        if (s == null) { say("4. it does not come: ${link.trouble.value}"); ShizukuShell.recent(ctx.packageName).forEach { Console.add("android", it) }; return@withContext Verdict.FAILS }
        say("4. there, by ${link.way}, version ${runCatching { s.version }.getOrDefault(-1)}, sound access ${runCatching { s.bypassHealth }.getOrDefault(-1)}/2")
        say("5. restricted settings: ${runCatching { s.restrictedSettings() }.getOrElse { it.message }}")
        val left = Health.quick(Health.check(ctx))
        say(if (left.isEmpty()) "6. permissions: all there" else "6. permissions still missing: ${left.joinToString()}")
        repeat(5) { Thread.sleep(1_000); if (runCatching { s.version }.isFailure) { say("7. it died after ${it + 1} s"); ShizukuShell.recent(ctx.packageName).forEach { l -> Console.add("android", l) }; return@withContext Verdict.FAILS } }
        say("7. still there after 5 s")
        if (link.way == ShizukuWay.DIRECT) Verdict.WORKS_DIRECT else Verdict.WORKS
    }
}
