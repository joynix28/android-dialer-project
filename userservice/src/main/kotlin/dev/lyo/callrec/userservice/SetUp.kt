// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.userservice

import java.util.concurrent.TimeUnit

/**
 * What the setup page of the app can grant in one press, instead of a walk through ten system pages.
 * A closed list, for this app alone: nothing here takes a command, a package or a permission from outside.
 */
internal object SetUp {
    private const val APP = BuildConfig.APP_PACKAGE_ID
    /** Where the code lives, whatever the app is called. */
    private const val CODE = "io.github.joynix28.dialer"

    private val permissions = listOf(
        "CALL_PHONE", "READ_PHONE_STATE", "READ_PHONE_NUMBERS", "READ_CALL_LOG", "WRITE_CALL_LOG", "READ_CONTACTS", "WRITE_CONTACTS", "RECORD_AUDIO", "POST_NOTIFICATIONS", "BLUETOOTH_CONNECT",
    )

    /** @return "" when done, else what the system answered. */
    fun grant(what: String): String = when (what) {
        // Android 13 and later: switches that apps installed by hand may not ask for.
        "restricted" -> op("ACCESS_RESTRICTED_SETTINGS")
        "fullscreen" -> op("USE_FULL_SCREEN_INTENT")
        "overlay" -> op("SYSTEM_ALERT_WINDOW")
        // Private switches of MIUI and HyperOS: windows from the background, show on the lock screen, icons and widgets placed on
        // the home screen, automatic start.
        "popups" -> op("10021") + op("10020") + op("10017")
        "autostart" -> op("10008")
        "battery" -> run("cmd", "deviceidle", "whitelist", "+$APP").let { if ("Added" in it) "" else it } + op("RUN_ANY_IN_BACKGROUND")
        // The data saver lets this app through.
        "data" -> uid()?.let { run("cmd", "netpolicy", "add", "restrict-background-whitelist", "$it") } ?: "no uid"
        // Lets the app put its own switches back after an update, even while Shizuku sleeps.
        "secure" -> run("pm", "grant", APP, "android.permission.WRITE_SECURE_SETTINGS")
        "accessibility" -> accessibility()
        "admin" -> run("dpm", "set-active-admin", "--user", "current", "$APP/$CODE.system.Admin").let { if ("Success" in it || "already" in it) "" else it.ifEmpty { "no answer" } }
        // What Shizuku needs to start again by itself after a reboot, and not to be put to sleep.
        "shizuku" -> shizuku()
        "permissions" -> permissions.map { run("pm", "grant", APP, "android.permission.$it") }.firstOrNull { it.isNotBlank() }.orEmpty()
        // What Android would do some night while the phone charges: a new version is as fast as the old one at once.
        "compile" -> compile()
        // Android 16 and later: while contacts are copied to the phone, new ones may go there.
        "contacts-phone" -> place("2")
        else -> if (what.startsWith("contacts-back:")) back(what.removePrefix("contacts-back:")) else "unknown"
    }

    /** Takes a minute and nobody waits for it. The app goes on meanwhile, and is not stopped. */
    private fun compile(): String {
        fun ask(vararg gently: String) = "Success" in run("cmd", "package", "compile", "-m", "speed-profile", *gently, "-f", APP)
        // Android 14 and later know how to do it without taking the phone from who is using it.
        Thread({ if (!ask("-p", "PRIORITY_BACKGROUND")) ask() }, "compile").apply { isDaemon = true; start() }
        return ""
    }

    private fun accessibility(): String {
        val me = "$APP/$CODE.system.MicAccessService"
        val on = run("settings", "get", "secure", "enabled_accessibility_services").takeIf { it != "null" }.orEmpty().split(':').filter { it.isNotBlank() }
        if (me !in on) run("settings", "put", "secure", "enabled_accessibility_services", (on + me).joinToString(":")).let { if (it.isNotBlank()) return it }
        return run("settings", "put", "secure", "accessibility_enabled", "1")
    }

    private fun shizuku(): String {
        val it = "moe.shizuku.privileged.api"
        val said = run("pm", "grant", it, "android.permission.WRITE_SECURE_SETTINGS") + run("cmd", "deviceidle", "whitelist", "+$it").let { s -> if ("Added" in s) "" else s }
        run("cmd", "appops", "set", it, "RUN_ANY_IN_BACKGROUND", "allow")
        // Automatic start of MIUI and HyperOS; elsewhere there is no such switch.
        run("cmd", "appops", "set", it, "10008", "allow")
        return said
    }

    /** The account that was there before: "3:somebody@gmail.com:com.google". */
    private fun back(was: String): String {
        val (state, name, type) = was.split(':').takeIf { it.size == 3 } ?: return "malformed"
        if (state !in listOf("1", "2", "3", "4")) return "malformed"
        return if (name.isEmpty()) place(state) else place(state, "--extra", "account_name:s:$name", "--extra", "account_type:s:$type")
    }

    private fun place(state: String, vararg account: String): String =
        run("content", "call", "--uri", "content://com.android.contacts", "--method", "setDefaultAccountForNewContacts", "--extra", "key_default_account_state:i:$state", *account)
            .let { if ("Error" in it || "Exception" in it) it else "" }

    /** "allow", "deny", "default"… or "" when this system has no such switch. */
    fun restricted(): String {
        val said = run("cmd", "appops", "get", APP, "ACCESS_RESTRICTED_SETTINGS")
        // Never touched by anybody: the system prints its default instead.
        return (Regex("ACCESS_RESTRICTED_SETTINGS: *([a-z]+)").find(said) ?: Regex("Default mode: *([a-z]+)").find(said))?.groupValues?.get(1).orEmpty()
    }

    private fun uid(): Int? = runCatching { ServiceContext.get().packageManager.getPackageUid(APP, 0) }.getOrNull()

    private fun op(name: String): String = run("cmd", "appops", "set", APP, name, "allow")

    private fun run(vararg command: String): String = runCatching {
        val p = ProcessBuilder(*command).redirectErrorStream(true).start()
        p.outputStream.close()
        val text = p.inputStream.bufferedReader().readText()
        if (!p.waitFor(6, TimeUnit.SECONDS)) p.destroy()
        text.trim().take(300)
    }.getOrElse { it.javaClass.simpleName + ": " + it.message }
}
