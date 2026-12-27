// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import io.github.joynix28.dialer.R

/**
 * What changes from one manufacturer to the next: the pages Android has no standard name for,
 * and the words to find them. Every list is tried in order, and its last entry always exists.
 */
object Device {
    enum class Brand { XIAOMI, SAMSUNG, GOOGLE, OPPO, VIVO, HUAWEI, HONOR, MOTOROLA, SONY, ASUS, TRANSSION, NOTHING, OTHER }

    private val maker = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()

    val brand: Brand = listOf(
        Brand.XIAOMI to listOf("xiaomi", "redmi", "poco", "blackshark"), Brand.SAMSUNG to listOf("samsung"), Brand.GOOGLE to listOf("google"),
        Brand.OPPO to listOf("oppo", "realme", "oneplus"), Brand.VIVO to listOf("vivo", "iqoo"), Brand.HONOR to listOf("honor"), Brand.HUAWEI to listOf("huawei"),
        Brand.MOTOROLA to listOf("motorola", "lenovo"), Brand.SONY to listOf("sony"), Brand.ASUS to listOf("asus"), Brand.TRANSSION to listOf("tecno", "infinix", "itel"),
        Brand.NOTHING to listOf("nothing"),
    ).firstOrNull { (_, names) -> names.any { it in maker } }?.first ?: Brand.OTHER

    val isXiaomi: Boolean = brand == Brand.XIAOMI

    /** Name people know the system by. */
    val skin: String by lazy {
        when (brand) {
            Brand.XIAOMI -> prop("ro.mi.os.version.name").let { if (it.isNotBlank()) "HyperOS " + it.removePrefix("OS") else "MIUI " + prop("ro.miui.ui.version.name").removePrefix("V") }.trim()
            Brand.SAMSUNG -> "One UI"
            Brand.OPPO -> if ("oneplus" in maker) "OxygenOS" else if ("realme" in maker) "realme UI" else "ColorOS"
            Brand.VIVO -> "Funtouch OS / OriginOS"
            Brand.HUAWEI -> "EMUI"
            Brand.HONOR -> "MagicOS"
            Brand.TRANSSION -> "HiOS / XOS"
            Brand.NOTHING -> "Nothing OS"
            Brand.ASUS -> "ZenUI"
            else -> "Android"
        }
    }

    /** The name on the box when the maker wrote it down somewhere, else the code of the model. */
    val model: String by lazy {
        listOf("ro.product.marketname", "ro.vendor.oplus.market.name", "ro.oppo.market.name", "ro.vivo.market.name", "ro.config.marketing_name", "ro.product.vendor.marketname")
            .firstNotNullOfOrNull { prop(it).trim().takeIf { n -> n.isNotEmpty() } }
            ?: (if (Build.MODEL.startsWith(Build.MANUFACTURER, true)) Build.MODEL else Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL)
    }

    @SuppressLint("PrivateApi")
    private fun prop(name: String): String = runCatching {
        Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, name) as String
    }.getOrDefault("")

    // --- Opening pages

    private fun page(pkg: String, cls: String) = Intent().setComponent(ComponentName(pkg, cls))

    /**
     * Opens the first page that exists. Trying is the only reliable question: several systems
     * hide a page from the package manager, or list one that then refuses to open.
     * @return false when only the last, general page could be opened: the user has to be told what to look for there.
     */
    fun openFirst(ctx: Context, pages: List<Intent>): Boolean {
        pages.forEachIndexed { i, intent ->
            if (runCatching { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return i < pages.lastIndex
        }
        return false
    }

    private fun sub(i: Intent, subId: Int): Intent = if (subId < 0) i else i.putExtra(Settings.EXTRA_SUB_ID, subId).putExtra("subscription", subId).putExtra("com.android.phone.settings.SubscriptionInfoHelper.SubscriptionId", subId)

    /** SIM cards and mobile network. */
    fun simPages(subId: Int = -1): List<Intent> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isXiaomi) add(Intent(Settings.ACTION_MANAGE_ALL_SIM_PROFILES_SETTINGS))
        add(sub(Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS), subId))
        if (isXiaomi) add(page("com.android.phone", "com.android.phone.settings.MobileNetworkSettings"))
        add(Intent(Settings.ACTION_DATA_ROAMING_SETTINGS))
        add(Intent(Settings.ACTION_WIRELESS_SETTINGS))
    }

    /** Forwarding, call waiting, barring: what the operator keeps. */
    fun callPages(subId: Int = -1): List<Intent> = buildList {
        if (brand == Brand.SAMSUNG) add(page("com.samsung.android.app.telephonyui", "com.samsung.android.app.telephonyui.callsettings.ui.preference.CallSettingsActivity"))
        add(sub(Intent(TelecomManager.ACTION_SHOW_CALL_SETTINGS), subId))
        add(sub(page("com.android.phone", "com.android.phone.settings.MultiSimCallFeaturesSetting"), subId))
        add(sub(page("com.android.phone", "com.android.phone.CallFeaturesSetting"), subId))
        add(Intent(TelecomManager.ACTION_CHANGE_PHONE_ACCOUNTS))
        addAll(simPages(subId))
    }

    fun forwardingPages(subId: Int = -1): List<Intent> = listOf(
        sub(page("com.android.phone", "com.android.phone.GsmUmtsCallForwardOptions"), subId),
        sub(page("com.android.phone", "com.android.phone.settings.GsmUmtsCallForwardOptions"), subId),
    ) + callPages(subId)

    fun wifiCallingPages(subId: Int = -1): List<Intent> = buildList {
        if (brand == Brand.SAMSUNG) add(page("com.samsung.android.app.telephonyui", "com.samsung.android.app.telephonyui.wificalling.WifiCallingSettingsActivity"))
        add(sub(Intent("android.settings.WIFI_CALLING_SETTINGS"), subId))
        add(sub(page("com.android.settings", "com.android.settings.Settings\$WifiCallingSettingsActivity"), subId))
        addAll(simPages(subId))
    }

    fun voicemailPages(subId: Int = -1): List<Intent> = listOf(
        sub(Intent(TelephonyManager.ACTION_CONFIGURE_VOICEMAIL), subId), sub(page("com.android.phone", "com.android.phone.settings.VoicemailSettingsActivity"), subId),
    ) + callPages(subId)

    fun accountPages(): List<Intent> = listOf(
        Intent(TelecomManager.ACTION_CHANGE_PHONE_ACCOUNTS),
        page("com.android.server.telecom", "com.android.server.telecom.settings.EnableAccountPreferenceActivity"),
    ) + simPages()

    // --- Staying alive

    private val autostartPages = listOf(
        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
        "com.oplus.safecenter" to "com.oplus.safecenter.startupapp.view.StartupAppListActivity",
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.optimize.process.ProtectActivity",
        "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
        "com.oneplus.security" to "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
        "com.asus.mobilemanager" to "com.asus.mobilemanager.autostart.AutoStartActivity",
        "com.transsion.phonemaster" to "com.cyin.himgr.autostart.AutoStartActivity",
        "com.samsung.android.lool" to "com.samsung.android.sm.battery.ui.BatteryActivity",
        "com.samsung.android.lool" to "com.samsung.android.sm.ui.battery.BatteryActivity",
    )

    fun autostartIntent(ctx: Context): Intent? = autostartPages.firstNotNullOfOrNull { (pkg, cls) ->
        page(pkg, cls).takeIf { it.resolveActivity(ctx.packageManager) != null }
    }

    /** What to press on the page [autostartIntent] opens. */
    val autostartHint: Int get() = when (brand) {
        Brand.XIAOMI -> R.string.hint_xiaomi
        Brand.SAMSUNG -> R.string.hint_samsung
        Brand.HUAWEI, Brand.HONOR -> R.string.hint_huawei
        Brand.OPPO, Brand.VIVO, Brand.TRANSSION -> R.string.hint_oppo
        else -> R.string.h_autostart_text
    }

    /**
     * Android 13 and later hold back some switches ("restricted settings") from apps that did not come
     * from a store: display over other apps, accessibility, notifications, sometimes the phone app itself.
     */
    fun heldBack(ctx: Context): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runCatching {
        ctx.packageManager.getInstallSourceInfo(ctx.packageName).packageSource in listOf(PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE, PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)
    }.getOrDefault(false)

    /** Where the maker hides the permission for them, on the page [appInfo] opens. */
    val restrictedHint: Int get() = when (brand) {
        Brand.XIAOMI -> R.string.restricted_xiaomi
        Brand.SAMSUNG -> R.string.restricted_samsung
        else -> R.string.restricted_other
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

    /** 10008: automatic start. */
    fun xiaomiAutostart(ctx: Context): Boolean? = if (isXiaomi) privateOp(ctx, 10008) else null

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
