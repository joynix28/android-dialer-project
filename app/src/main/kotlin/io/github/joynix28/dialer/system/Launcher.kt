// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Icon
import androidx.core.graphics.ColorUtils
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.LauncherIcon
import io.github.joynix28.dialer.core.LauncherLogo
import io.github.joynix28.dialer.ui.MainActivity
import kotlinx.coroutines.launch
import java.io.File

/** The icon on the home screen: one entry point per logo and colour in the manifest, a single one of them open. */
object Launcher {
    private fun word(e: Enum<*>) = e.name.lowercase().replaceFirstChar { it.uppercase() }
    private fun entry(ctx: Context, l: LauncherLogo, c: LauncherIcon) = ComponentName(ctx.packageName, "io.github.joynix28.dialer.Icon" + (if (l == LauncherLogo.DISC) "" else word(l)) + word(c))

    /** Blocking for a moment. @return false when it is already this one, or refused. */
    fun set(ctx: Context, l: LauncherLogo, c: LauncherIcon): Boolean = runCatching {
        val s = Graph.settings
        if (s.launcherLogo.value == l && s.launcherIcon.value == c) return false
        val pm = ctx.packageManager
        val new = entry(ctx, l, c)
        // The new one first: there is always a way in.
        pm.setComponentEnabledSetting(new, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        for (x in LauncherLogo.entries) for (y in LauncherIcon.entries) {
            val e = entry(ctx, x, y)
            // Sixty of them: only those that are open are closed. The first one is open without having been asked to.
            val open = when (pm.getComponentEnabledSetting(e)) { PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true; PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> x == LauncherLogo.DISC && y == LauncherIcon.GREEN; else -> false }
            if (open && e != new) pm.setComponentEnabledSetting(e, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
        s.launcherLogo.value = l; s.launcherIcon.value = c
        // The long-press menu belongs to the entry point that was just closed.
        Graph.scope.launch { Shortcuts.publish(ctx.applicationContext) }
    }.isSuccess

    fun back(c: LauncherIcon): Int = when (c) {
        LauncherIcon.GREEN -> R.drawable.launcher_background; LauncherIcon.BLUE -> R.drawable.launcher_background_blue; LauncherIcon.SUNSET -> R.drawable.launcher_background_sunset
        LauncherIcon.VIOLET -> R.drawable.launcher_background_violet; LauncherIcon.NIGHT -> R.drawable.launcher_background_night; LauncherIcon.SNOW -> R.drawable.launcher_background_snow
        LauncherIcon.PINK -> R.drawable.launcher_background_pink; LauncherIcon.TEAL -> R.drawable.launcher_background_teal; LauncherIcon.GOLD -> R.drawable.launcher_background_gold; LauncherIcon.RED -> R.drawable.launcher_background_red
    }

    /** Its middle, for what is drawn behind a picture. */
    fun tint(c: LauncherIcon): Int = when (c) {
        LauncherIcon.GREEN -> 0xFF10573A; LauncherIcon.BLUE -> 0xFF3566D6; LauncherIcon.SUNSET -> 0xFFE05F54; LauncherIcon.VIOLET -> 0xFF7546D3; LauncherIcon.NIGHT -> 0xFF191B22
        LauncherIcon.SNOW -> 0xFFF1F3F7; LauncherIcon.PINK -> 0xFFDA5092; LauncherIcon.TEAL -> 0xFF1C909C; LauncherIcon.GOLD -> 0xFFC9861A; LauncherIcon.RED -> 0xFFD13A3C
    }.toInt()

    /** @param ink dark, for a pale background. */
    fun logo(l: LauncherLogo, ink: Boolean): Int = when (l) {
        LauncherLogo.DISC -> if (ink) R.drawable.launcher_logo_disc_ink else R.drawable.launcher_logo_disc
        LauncherLogo.HANDSET -> if (ink) R.drawable.launcher_logo_handset_ink else R.drawable.launcher_logo_handset
        LauncherLogo.WAVES -> if (ink) R.drawable.launcher_logo_waves_ink else R.drawable.launcher_logo_waves
        LauncherLogo.BUBBLE -> if (ink) R.drawable.launcher_logo_bubble_ink else R.drawable.launcher_logo_bubble
        LauncherLogo.KEYPAD -> if (ink) R.drawable.launcher_logo_keypad_ink else R.drawable.launcher_logo_keypad
        LauncherLogo.DIAL -> if (ink) R.drawable.launcher_logo_dial_ink else R.drawable.launcher_logo_dial
    }
}

/**
 * What Android does not allow for the icon of the app itself: any colour, any picture. The app then puts a second
 * icon on the home screen, which opens it just the same, and changes that one afterwards.
 */
object OwnIcon {
    private const val ID = "own_icon"
    /** 108 units, of which launchers show the middle 72. */
    private const val PX = 432
    private fun file(ctx: Context) = File(ctx.filesDir, "own_icon.png")

    /** Blocking. */
    fun save(ctx: Context, picture: ByteArray): Boolean = runCatching {
        val part = File(ctx.filesDir, "own_icon.part")
        part.writeBytes(picture)
        check(part.renameTo(file(ctx)))
        Graph.settings.iconPicture.value += 1
    }.isSuccess

    /** Blocking. */
    fun picture(ctx: Context): Bitmap? = file(ctx).takeIf { it.exists() }?.let { runCatching { BitmapFactory.decodeFile(it.path) }.getOrNull() }

    fun ink(argb: Int): Boolean = ColorUtils.calculateLuminance(argb) > 0.6

    /** @param logo null: the user's picture. Blocking. */
    private fun draw(ctx: Context, logo: LauncherLogo?, argb: Int): Bitmap? {
        val out = Bitmap.createBitmap(PX, PX, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        p.shader = LinearGradient(PX * 0.18f, PX * 0.13f, PX * 0.82f, PX * 0.87f, ColorUtils.blendARGB(argb, Color.WHITE, 0.16f), ColorUtils.blendARGB(argb, Color.BLACK, 0.22f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, PX.toFloat(), PX.toFloat(), p)
        p.shader = null
        if (logo == null) {
            val b = picture(ctx) ?: return null
            val edge = PX / 6
            c.drawBitmap(b, null, Rect(edge, edge, PX - edge, PX - edge), p)
        } else {
            val d = ctx.getDrawable(Launcher.logo(logo, false)) ?: return null
            if (ink(argb)) d.setTint(ColorUtils.blendARGB(argb, Color.BLACK, 0.72f))
            d.setBounds(0, 0, PX, PX); d.draw(c)
        }
        return out
    }

    enum class Done { ASKED, CHANGED, IMPOSSIBLE }

    fun placed(ctx: Context): Boolean = runCatching { ctx.getSystemService(ShortcutManager::class.java)?.pinnedShortcuts?.any { it.id == ID } }.getOrNull() == true

    /** Blocking. The one already there changes by itself; else the launcher asks where to put it. */
    fun place(ctx: Context, logo: LauncherLogo?, argb: Int, name: String): Done {
        val sm = ctx.getSystemService(ShortcutManager::class.java) ?: return Done.IMPOSSIBLE
        val info = ShortcutInfo.Builder(ctx, ID)
            .setShortLabel(name.ifBlank { ctx.getString(R.string.app_name) })
            .setIcon(Icon.createWithAdaptiveBitmap(draw(ctx, logo, argb) ?: return Done.IMPOSSIBLE))
            .setIntent(Intent(Intent.ACTION_MAIN).setClass(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            .build()
        return runCatching {
            if (placed(ctx)) { sm.updateShortcuts(listOf(info)); Done.CHANGED }
            else if (sm.isRequestPinShortcutSupported && sm.requestPinShortcut(info, null)) Done.ASKED else Done.IMPOSSIBLE
        }.getOrDefault(Done.IMPOSSIBLE)
    }
}
