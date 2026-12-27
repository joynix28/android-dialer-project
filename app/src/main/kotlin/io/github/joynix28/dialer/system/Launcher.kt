// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.LauncherIcon
import kotlinx.coroutines.launch

/** The icon on the home screen: one entry point per colour in the manifest, a single one of them open. */
object Launcher {
    private fun entry(ctx: Context, i: LauncherIcon) = ComponentName(ctx.packageName, "io.github.joynix28.dialer.Icon" + i.name.lowercase().replaceFirstChar { it.uppercase() })

    fun set(ctx: Context, i: LauncherIcon): Boolean = runCatching {
        val old = Graph.settings.launcherIcon.value
        if (old == i) return false
        val pm = ctx.packageManager
        // The new one first: there is always a way in.
        pm.setComponentEnabledSetting(entry(ctx, i), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        LauncherIcon.entries.filter { it != i }.forEach { pm.setComponentEnabledSetting(entry(ctx, it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP) }
        Graph.settings.launcherIcon.value = i
        // The long-press menu belongs to the entry point that was just closed.
        Graph.scope.launch { Shortcuts.publish(ctx.applicationContext) }
    }.isSuccess

    /** Background and drawing, for the page that offers them. */
    fun art(i: LauncherIcon): Pair<Int, Int> = when (i) {
        LauncherIcon.GREEN -> R.drawable.launcher_background to R.drawable.launcher_foreground
        LauncherIcon.BLUE -> R.drawable.launcher_background_blue to R.drawable.launcher_foreground_blue
        LauncherIcon.SUNSET -> R.drawable.launcher_background_sunset to R.drawable.launcher_foreground_sunset
        LauncherIcon.VIOLET -> R.drawable.launcher_background_violet to R.drawable.launcher_foreground_violet
        LauncherIcon.NIGHT -> R.drawable.launcher_background_night to R.drawable.launcher_foreground_night
        LauncherIcon.SNOW -> R.drawable.launcher_background_snow to R.drawable.launcher_foreground_snow
    }
}
