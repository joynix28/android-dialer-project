// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.userservice

import java.util.concurrent.TimeUnit

/**
 * What the setup page of the app can grant in one press, instead of a walk through ten system pages.
 * A closed list, for this app alone: nothing here takes a command, a package or a permission from outside.
 */
internal object SetUp {
    private const val APP = BuildConfig.APP_PACKAGE_ID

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
        "permissions" -> permissions.map { run("pm", "grant", APP, "android.permission.$it") }.firstOrNull { it.isNotBlank() }.orEmpty()
        else -> "unknown"
    }

    /** "allow", "deny", "default"… or "" when this system has no such switch. */
    fun restricted(): String {
        val said = run("cmd", "appops", "get", APP, "ACCESS_RESTRICTED_SETTINGS")
        // Never touched by anybody: the system prints its default instead.
        return (Regex("ACCESS_RESTRICTED_SETTINGS: *([a-z]+)").find(said) ?: Regex("Default mode: *([a-z]+)").find(said))?.groupValues?.get(1).orEmpty()
    }

    private fun op(name: String): String = run("cmd", "appops", "set", APP, name, "allow")

    private fun run(vararg command: String): String = runCatching {
        val p = ProcessBuilder(*command).redirectErrorStream(true).start()
        p.outputStream.close()
        val text = p.inputStream.bufferedReader().readText()
        if (!p.waitFor(6, TimeUnit.SECONDS)) p.destroy()
        text.trim().take(300)
    }.getOrElse { it.javaClass.simpleName + ": " + it.message }
}
