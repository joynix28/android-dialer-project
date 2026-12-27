// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings

/** Manufacturer pages Android has no standard intent for. */
object Device {
    private val brand = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()
    val isXiaomi: Boolean = listOf("xiaomi", "redmi", "poco").any { it in brand }

    private val autostartPages = listOf(
        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
        "com.oplus.safecenter" to "com.oplus.safecenter.startupapp.view.StartupAppListActivity",
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.oneplus.security" to "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
        "com.asus.mobilemanager" to "com.asus.mobilemanager.autostart.AutoStartActivity",
        "com.transsion.phonemaster" to "com.cyin.himgr.autostart.AutoStartActivity",
        "com.samsung.android.lool" to "com.samsung.android.sm.ui.battery.BatteryActivity",
    )

    fun autostartIntent(ctx: Context): Intent? = autostartPages.firstNotNullOfOrNull { (pkg, cls) ->
        Intent().setComponent(ComponentName(pkg, cls)).takeIf { it.resolveActivity(ctx.packageManager) != null }
    }

    fun appInfo(ctx: Context): Intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))

    /** "Other permissions" on MIUI and HyperOS: pop-ups from the background, show on lock screen. */
    fun xiaomiPermissions(ctx: Context): Intent {
        val i = Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            .putExtra("extra_pkgname", ctx.packageName)
        return if (i.resolveActivity(ctx.packageManager) != null) i else appInfo(ctx)
    }

    /**
     * Null when the ROM does not say. MIUI stores these switches as private app-ops:
     * 10020 show on lock screen, 10021 open windows from the background.
     */
    fun xiaomiPopupsAllowed(ctx: Context): Boolean? {
        if (!isXiaomi) return null
        val a = privateOp(ctx, 10021) ?: return null
        val b = privateOp(ctx, 10020) ?: return null
        return a && b
    }

    @SuppressLint("DiscouragedPrivateApi")
    private fun privateOp(ctx: Context, op: Int): Boolean? = runCatching {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        val m = AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java)
        (m.invoke(ops, op, Process.myUid(), ctx.packageName) as Int) == AppOpsManager.MODE_ALLOWED
    }.getOrNull()

    fun batteryUnrestricted(ctx: Context): Boolean =
        ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) == true

    @SuppressLint("BatteryLife") // a phone app must be reachable while the device sleeps
    fun batteryIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", ctx.packageName, null))
}
