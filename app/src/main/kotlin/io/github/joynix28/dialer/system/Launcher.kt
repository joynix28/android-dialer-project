// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.LauncherIcon
import io.github.joynix28.dialer.core.LauncherLogo
import kotlinx.coroutines.launch

/** The icon on the home screen: one entry point per logo and colour in the manifest, a single one of them open. */
object Launcher {
    private fun word(e: Enum<*>) = e.name.lowercase().replaceFirstChar { it.uppercase() }
    private fun entry(ctx: Context, l: LauncherLogo, c: LauncherIcon) = ComponentName(ctx.packageName, "io.github.joynix28.dialer.Icon" + (if (l == LauncherLogo.DISC) "" else word(l)) + word(c))

    /** Blocking for a moment. @return false when it is already this one, or refused. */
    fun set(ctx: Context, l: LauncherLogo, c: LauncherIcon): Boolean = runCatching {
        val s = Graph.settings
        if (s.launcherLogo.value == l && s.launcherIcon.value == c && !s.iconOfficial.value) return false
        open(ctx, entry(ctx, l, c))
        s.launcherLogo.value = l; s.launcherIcon.value = c; s.iconOfficial.value = false
    }.isSuccess

    /** The one that shows the user's picture, once it is in place, see RootIcon. */
    fun setOwn(ctx: Context): Boolean = runCatching {
        open(ctx, own(ctx))
        val pm = ctx.packageManager
        val nudge = ComponentName(ctx.packageName, "io.github.joynix28.dialer.IconNudge")
        val on = pm.getComponentEnabledSetting(nudge) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        pm.setComponentEnabledSetting(nudge, if (on) PackageManager.COMPONENT_ENABLED_STATE_DISABLED else PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        Graph.settings.iconOfficial.value = true
    }.isSuccess

    private fun own(ctx: Context) = ComponentName(ctx.packageName, "io.github.joynix28.dialer.IconOwn")

    private fun open(ctx: Context, new: ComponentName) {
        val pm = ctx.packageManager
        // The new one first: there is always a way in.
        pm.setComponentEnabledSetting(new, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        val first = entry(ctx, LauncherLogo.DISC, LauncherIcon.GREEN)
        for (e in LauncherLogo.entries.flatMap { l -> LauncherIcon.entries.map { entry(ctx, l, it) } } + own(ctx)) {
            // There are many: only those that are open are closed. The first one is open without having been asked to.
            val open = when (pm.getComponentEnabledSetting(e)) { PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true; PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> e == first; else -> false }
            if (open && e != new) pm.setComponentEnabledSetting(e, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
        // The long-press menu belongs to the entry point that was just closed.
        Graph.scope.launch { Shortcuts.publish(ctx.applicationContext) }
    }

    fun back(c: LauncherIcon): Int = when (c) {
        LauncherIcon.GREEN -> R.drawable.launcher_background; LauncherIcon.BLUE -> R.drawable.launcher_background_blue; LauncherIcon.SUNSET -> R.drawable.launcher_background_sunset
        LauncherIcon.VIOLET -> R.drawable.launcher_background_violet; LauncherIcon.NIGHT -> R.drawable.launcher_background_night; LauncherIcon.SNOW -> R.drawable.launcher_background_snow
        LauncherIcon.PINK -> R.drawable.launcher_background_pink; LauncherIcon.TEAL -> R.drawable.launcher_background_teal; LauncherIcon.GOLD -> R.drawable.launcher_background_gold; LauncherIcon.RED -> R.drawable.launcher_background_red
    }

    /** @param ink dark, for a pale background. */
    fun logo(l: LauncherLogo, ink: Boolean): Int = when (l) {
        LauncherLogo.DISC -> if (ink) R.drawable.launcher_logo_disc_ink else R.drawable.launcher_logo_disc
        LauncherLogo.HANDSET -> if (ink) R.drawable.launcher_logo_handset_ink else R.drawable.launcher_logo_handset
        LauncherLogo.WAVES -> if (ink) R.drawable.launcher_logo_waves_ink else R.drawable.launcher_logo_waves
        LauncherLogo.BUBBLE -> if (ink) R.drawable.launcher_logo_bubble_ink else R.drawable.launcher_logo_bubble
        LauncherLogo.KEYPAD -> if (ink) R.drawable.launcher_logo_keypad_ink else R.drawable.launcher_logo_keypad
        LauncherLogo.DIAL -> if (ink) R.drawable.launcher_logo_dial_ink else R.drawable.launcher_logo_dial
        LauncherLogo.HEART -> if (ink) R.drawable.launcher_logo_heart_ink else R.drawable.launcher_logo_heart
        LauncherLogo.STAR -> if (ink) R.drawable.launcher_logo_star_ink else R.drawable.launcher_logo_star
        LauncherLogo.CAT -> if (ink) R.drawable.launcher_logo_cat_ink else R.drawable.launcher_logo_cat
        LauncherLogo.GHOST -> if (ink) R.drawable.launcher_logo_ghost_ink else R.drawable.launcher_logo_ghost
        LauncherLogo.ROCKET -> if (ink) R.drawable.launcher_logo_rocket_ink else R.drawable.launcher_logo_rocket
        LauncherLogo.CROWN -> if (ink) R.drawable.launcher_logo_crown_ink else R.drawable.launcher_logo_crown
    }
}
