// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.Manifest
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telecom.TelecomManager
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.FloatingMode
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.RecordMode
import io.github.joynix28.dialer.recording.Recorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Everything the app needs from Android and from the manufacturer, checked live. */
object Health {
    enum class Item { DEFAULT_APP, PERMISSIONS, RESTRICTED, FULL_SCREEN, POPUPS, BATTERY, DATA, AUTOSTART, OVERLAY, ACCESSIBILITY, SHIZUKU, RECORDING }
    enum class Status { OK, MISSING, OPTIONAL, UNKNOWN }
    data class Check(val item: Item, val status: Status)

    /** Asked together at first launch. */
    val permissions: List<String> = buildList {
        add(Manifest.permission.CALL_PHONE)
        add(Manifest.permission.READ_PHONE_STATE)
        add(Manifest.permission.READ_CALL_LOG)
        add(Manifest.permission.WRITE_CALL_LOG)
        add(Manifest.permission.READ_CONTACTS)
        add(Manifest.permission.WRITE_CONTACTS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.READ_PHONE_NUMBERS)
        }
    }

    fun granted(ctx: Context, p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    fun missingPermissions(ctx: Context): List<String> = permissions.filterNot { granted(ctx, it) }

    fun isDefaultApp(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ctx.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        else ctx.getSystemService(TelecomManager::class.java)?.defaultDialerPackage == ctx.packageName

    /** Null on devices without telephony. */
    fun defaultAppIntent(ctx: Context): Intent? {
        // Roles came with Android 10; before, the question was put to Telecom.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return if (!ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) null
        else Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, ctx.packageName)
        val rm = ctx.getSystemService(RoleManager::class.java) ?: return null
        return if (rm.isRoleAvailable(RoleManager.ROLE_DIALER)) rm.createRequestRoleIntent(RoleManager.ROLE_DIALER) else null
    }

    private fun canUseFullScreen(ctx: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
        ctx.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() == true

    fun fullScreenIntent(ctx: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.fromParts("package", ctx.packageName, null))
        } else {
            Device.appInfo(ctx)
        }

    fun overlayIntent(ctx: Context): Intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", ctx.packageName, null))

    /** Android tells nobody but the shell. Without it, a switch that would be held back and is on proves it. */
    private fun restricted(ctx: Context): Status {
        val said = runCatching { Graph.recorder.shizuku.service.value?.restrictedSettings() }.getOrNull().orEmpty()
        return when {
            said == "allow" || MicAccessService.isEnabled(ctx) || Graph.settings.restrictedDone.value == Build.FINGERPRINT -> Status.OK
            said.isNotEmpty() -> Status.MISSING
            else -> Status.UNKNOWN
        }
    }

    /** What Shizuku can grant by itself, and the name of each in the privileged service. */
    private val grants = mapOf(
        Item.PERMISSIONS to "permissions", Item.RESTRICTED to "restricted", Item.FULL_SCREEN to "fullscreen", Item.POPUPS to "popups", Item.BATTERY to "battery",
        Item.AUTOSTART to "autostart", Item.OVERLAY to "overlay", Item.DATA to "data",
    )

    /** Items of [checks] that one press can settle. */
    fun quick(checks: List<Check>): List<Item> = checks.filter { it.status != Status.OK && it.item in grants && (it.item != Item.AUTOSTART || Device.isXiaomi) }.map { it.item }

    /** The part of the app that Shizuku runs, null when it does not. */
    suspend fun helper(ctx: Context): dev.lyo.callrec.aidl.IRecorderService? {
        if (ShizukuWatch.state(ctx, 1_500) != ShizukuWatch.State.READY) return null
        Graph.recorder.shizuku.recompute()
        return withTimeoutOrNull(6_000) { Graph.recorder.shizuku.service.first { it != null } }
    }

    /** Grants [items] one after the other through Shizuku. @return those the system refused. */
    suspend fun grant(ctx: Context, items: List<Item>): List<Item> = withContext(Dispatchers.IO) {
        val s = helper(ctx) ?: return@withContext items
        items.filter { i ->
            val said = runCatching { s.setUp(grants.getValue(i)) }.getOrElse { it.javaClass.simpleName + " " + it.message }
            Journal.add("setup", "$i: " + said.ifEmpty { "granted" })
            said.isNotEmpty()
        }
    }

    suspend fun check(ctx: Context): List<Check> = buildList {
        fun put(i: Item, ok: Boolean, otherwise: Status = Status.MISSING) = add(Check(i, if (ok) Status.OK else otherwise))
        put(Item.DEFAULT_APP, isDefaultApp(ctx))
        put(Item.PERMISSIONS, missingPermissions(ctx).isEmpty())
        if (Device.heldBack(ctx)) add(Check(Item.RESTRICTED, restricted(ctx)))
        put(Item.FULL_SCREEN, canUseFullScreen(ctx))
        if (Device.isXiaomi) {
            val p = Device.xiaomiPopupsAllowed(ctx)
            add(Check(Item.POPUPS, when (p) { true -> Status.OK; false -> Status.MISSING; null -> Status.UNKNOWN }))
        }
        put(Item.BATTERY, Device.batteryUnrestricted(ctx), Status.OPTIONAL)
        // Said only when it is a problem.
        if (!Net.closed && MobileData.heldBack(ctx)) add(Check(Item.DATA, Status.MISSING))
        if (Device.autostartIntent(ctx) != null) add(Check(Item.AUTOSTART, when (Device.xiaomiAutostart(ctx)) { true -> Status.OK; false -> Status.OPTIONAL; null -> Status.UNKNOWN }))
        if (Graph.settings.floating.value == FloatingMode.BUBBLE) put(Item.OVERLAY, Settings.canDrawOverlays(ctx))
        put(Item.ACCESSIBILITY, MicAccessService.isEnabled(ctx), Status.OPTIONAL)
        if (Graph.recorder.privilegedSupported) put(Item.SHIZUKU, ShizukuWatch.state(ctx) == ShizukuWatch.State.READY, Status.OPTIONAL)
        if (Graph.settings.recordMode.value != RecordMode.OFF) {
            put(Item.RECORDING, Graph.recorder.readiness() == Recorder.Readiness.BOTH_SIDES, Status.OPTIONAL)
        }
    }
}
