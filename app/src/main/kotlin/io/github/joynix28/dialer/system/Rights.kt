// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.Manifest
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import dev.lyo.callrec.aidl.IRecorderService
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Console
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Android takes some permissions back from an app installed by hand each time it is updated, some phones after a reboot, and
 * all of them switch its accessibility off when it is stopped by force. Those the user had given are put back, once each
 * time, never one they did not give, nor one they took back themselves ([left]).
 *
 * Neither the administrator of the device nor the default phone app is spared from this. What does it is the link, and for
 * the accessibility the app alone, see [alone].
 */
object Rights {
    /** What can be put back without a question, by the name the privileged service gives it. */
    private val kept = mapOf(
        Health.Item.RESTRICTED to "restricted", Health.Item.PERMISSIONS to "permissions", Health.Item.FULL_SCREEN to "fullscreen", Health.Item.POPUPS to "popups",
        Health.Item.BATTERY to "battery", Health.Item.AUTOSTART to "autostart", Health.Item.OVERLAY to "overlay", Health.Item.ACCESSIBILITY to "accessibility",
    )
    private const val ADMIN = "ADMIN"
    private val lock = Mutex()

    /** @return "" when done, else why not. */
    suspend fun keep(ctx: Context, on: Boolean): String = withContext(Dispatchers.IO) {
        val s = Graph.settings
        if (!on) { s.rightsKeep.value = false; s.rightsHeld.value = emptyList(); s.rightsDue.value = false; return@withContext "" }
        val helper = Health.helper(ctx) ?: return@withContext "no link"
        val said = runCatching { helper.setUp("secure") }.getOrElse { it.message.orEmpty() }
        Console.add("app", "secure settings for the app: ${said.ifEmpty { "granted" }}")
        s.rightsSeen.value = moment(ctx)
        s.rightsKeep.value = true
        note(ctx)
        ""
    }

    /** Looked at while the app is open: what is there now is what will be put back. */
    suspend fun note(ctx: Context) = withContext(Dispatchers.IO) { lock.withLock { write(ctx) } }

    private suspend fun write(ctx: Context) {
        val s = Graph.settings
        // Between an update, a restart or a forced stop and its repair, what is missing was not taken away by the user. Looked at again
        // after the check, which takes a moment: written down then, a permission that Android had just taken would be forgotten for good.
        fun calm() = s.rightsKeep.value && !s.rightsDue.value && s.rightsSeen.value == moment(ctx)
        if (!calm()) return
        val now = Health.check(ctx).filter { it.status == Health.Status.OK && it.item in kept }.map { it.item.name } + listOfNotNull(ADMIN.takeIf { Admin.active(ctx) })
        if (!calm()) return
        if (now.toSet() != s.rightsHeld.value.toSet()) s.rightsHeld.value = now
        // Only when somebody is there already: nobody is woken for it.
        Graph.recorder.shizuku.service.value?.let(::unlock)
    }

    /** What is put back when it goes missing, in the order of the page of permissions. Null for the administrator. */
    fun held(names: List<String>): List<Health.Item?> = Health.Item.entries.filter { it.name in names } + if (ADMIN in names) listOf(null) else emptyList()

    /** Switched off while the app was there to see it: that was its user. Android says nothing when it takes it away with the app. */
    fun left(i: Health.Item) {
        val s = Graph.settings
        if (!s.rightsKeep.value || i.name !in s.rightsHeld.value) return
        s.rightsHeld.value = s.rightsHeld.value - i.name
        Console.add("app", "$i was switched off by hand: not put back")
    }

    /**
     * Apps installed by hand have a lock on some of their switches, and each one that falls back closes it again. Who has been
     * through it once has opened it for good: the accessibility that is kept says so.
     */
    private fun unlock(helper: IRecorderService) {
        if (Health.Item.ACCESSIBILITY.name !in Graph.settings.rightsHeld.value) return
        val now = runCatching { helper.restrictedSettings() }.getOrDefault("")
        if (now.isEmpty() || now == "allow") return
        Console.add("app", "restricted settings were \"$now\", opened for good: " + runCatching { helper.setUp("restricted") }.getOrElse { it.message.orEmpty() }.ifEmpty { "done" })
    }

    /**
     * This installation, this start of the phone, and the last time the app was stopped by force: each of them takes something
     * back. The same version installed again does it just as well.
     */
    private fun moment(ctx: Context): String = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime }.getOrDefault(0L).toString() + "/" + Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, 0) + "/" + forced(ctx)

    /** Not when it is only wiped from the list of recent apps: nothing is lost then, and the same reason is given. */
    private fun forced(ctx: Context): Long = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) 0 else runCatching {
        ctx.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 12)
            .firstOrNull { it.reason == ApplicationExitInfo.REASON_USER_REQUESTED && byForce.containsMatchIn(it.description.orEmpty()) }?.timestamp ?: 0
    }.getOrDefault(0)
    /** "stop io.github… due to from pid 1", and since Android 12 "[FORCE STOP] stop io.github…". */
    private val byForce = Regex("^(\\[[^\\]]*\\] ?)?stop ")

    /**
     * At each start of the app: was it replaced, or the phone started again, since the last time? The news of it
     * do not reach the app on every phone. @param told Android has just said so.
     */
    suspend fun look(ctx: Context, told: Boolean = false) {
        val s = Graph.settings
        if (!s.rightsKeep.value) return
        lock.withLock {
            val now = moment(ctx)
            if (told || s.rightsSeen.value != now) {
                Console.add("app", "installed again, stopped by force, or the phone was restarted: looking for what was taken back")
                // In this order: whoever looks in between must find that something is due.
                s.rightsDue.value = true; s.rightsSeen.value = now
            }
        }
        if (s.rightsDue.value) restore(ctx) else note(ctx)
    }

    /** Called again when Shizuku comes back, until everything is there. */
    suspend fun restore(ctx: Context) = withContext(Dispatchers.IO) {
        val s = Graph.settings
        if (!s.rightsKeep.value || !s.rightsDue.value) return@withContext
        lock.withLock {
            suspend fun missing() = Health.check(ctx).filter { it.item in kept && it.status != Health.Status.OK && it.item.name in s.rightsHeld.value }.map { it.item }
            val helper = Health.helper(ctx)
            // First the lock that holds the others.
            helper?.let(::unlock)
            var left = missing().sortedBy { if (it == Health.Item.RESTRICTED) 0 else 1 }
            val admin = ADMIN in s.rightsHeld.value && !Admin.active(ctx)
            if (helper != null) {
                (left.map { kept.getValue(it) } + listOfNotNull("admin".takeIf { admin })).forEach { w -> Console.add("app", "put back $w: " + runCatching { helper.setUp(w) }.getOrElse { it.message.orEmpty() }.ifEmpty { "done" }) }
                left = missing()
            }
            if (Health.Item.ACCESSIBILITY in left && alone(ctx)) left = left - Health.Item.ACCESSIBILITY
            Console.add("app", if (left.isEmpty() && (!admin || Admin.active(ctx))) "permissions are all there" else "still missing: ${left.joinToString()}")
            // With Shizuku everything was tried. Without it, again when it comes.
            if (helper != null || left.isEmpty() && !admin) s.rightsDue.value = false
        }
    }

    /** While Shizuku sleeps: only the switch the app may turn by itself. */
    private fun alone(ctx: Context): Boolean {
        if (!Health.granted(ctx, Manifest.permission.WRITE_SECURE_SETTINGS)) return false
        return runCatching {
            val r = ctx.contentResolver
            val me = ComponentName(ctx, MicAccessService::class.java).flattenToString()
            val on = Settings.Secure.getString(r, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty().split(':').filter { it.isNotBlank() }
            Settings.Secure.putString(r, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, (on + me).distinct().joinToString(":"))
            Settings.Secure.putInt(r, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            Console.add("app", "accessibility put back by the app itself")
            true
        }.getOrElse { Console.add("app", "accessibility: ${it.message}"); false }
    }

    /** Shizuku itself: started again after a reboot, never put to sleep. @return "" when done. */
    suspend fun helpShizuku(ctx: Context): String = withContext(Dispatchers.IO) {
        val h = Health.helper(ctx) ?: return@withContext "no link"
        runCatching { h.setUp("shizuku") }.getOrElse { it.message.orEmpty() }.also { Console.add("app", "Shizuku kept awake: ${it.ifEmpty { "done" }}") }
    }
}
