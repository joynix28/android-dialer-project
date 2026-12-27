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
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.FloatingMode
import io.github.joynix28.dialer.core.RecordMode
import io.github.joynix28.dialer.recording.Recorder

/** Everything the app needs from Android and from the manufacturer, checked live. */
object Health {
    enum class Item { DEFAULT_APP, PERMISSIONS, FULL_SCREEN, POPUPS, BATTERY, AUTOSTART, OVERLAY, ACCESSIBILITY, SHIZUKU, RECORDING }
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
        ctx.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_DIALER) == true

    /** Null on devices without telephony. */
    fun defaultAppIntent(ctx: Context): Intent? {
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

    suspend fun check(ctx: Context): List<Check> = buildList {
        fun put(i: Item, ok: Boolean, otherwise: Status = Status.MISSING) = add(Check(i, if (ok) Status.OK else otherwise))
        put(Item.DEFAULT_APP, isDefaultApp(ctx))
        put(Item.PERMISSIONS, missingPermissions(ctx).isEmpty())
        put(Item.FULL_SCREEN, canUseFullScreen(ctx))
        if (Device.isXiaomi) {
            val p = Device.xiaomiPopupsAllowed(ctx)
            add(Check(Item.POPUPS, when (p) { true -> Status.OK; false -> Status.MISSING; null -> Status.UNKNOWN }))
        }
        put(Item.BATTERY, Device.batteryUnrestricted(ctx), Status.OPTIONAL)
        if (Device.autostartIntent(ctx) != null) add(Check(Item.AUTOSTART, when (Device.xiaomiAutostart(ctx)) { true -> Status.OK; false -> Status.OPTIONAL; null -> Status.UNKNOWN }))
        if (Graph.settings.floating.value == FloatingMode.BUBBLE) put(Item.OVERLAY, Settings.canDrawOverlays(ctx))
        put(Item.ACCESSIBILITY, MicAccessService.isEnabled(ctx), Status.OPTIONAL)
        if (Graph.recorder.privilegedSupported) put(Item.SHIZUKU, ShizukuWatch.state(ctx) == ShizukuWatch.State.READY, Status.OPTIONAL)
        if (Graph.settings.recordMode.value != RecordMode.OFF) {
            put(Item.RECORDING, Graph.recorder.readiness() == Recorder.Readiness.BOTH_SIDES, Status.OPTIONAL)
        }
    }
}
