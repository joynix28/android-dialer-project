// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.content.Context
import android.os.PowerManager
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Console
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * A new version runs slower than the one it replaces until Android has compiled it, some night while the phone charges: lists
 * stumble, the call screen takes its time. Who has the link does not wait for that night: Android is asked to do it at once, in
 * the background and once for each installation. What is worth compiling is in baseline-prof.txt.
 */
object Tune {
    suspend fun look(ctx: Context) = withContext(Dispatchers.IO) {
        val s = Graph.settings
        val now = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime.toString() }.getOrNull() ?: return@withContext
        if (s.tunedFor.value == now) return@withContext
        // Nobody is woken for it: it is done whenever somebody is there, today or another day.
        Graph.recorder.shizuku.service.filterNotNull().first()
        // The first seconds belong to who opened the app, and the list of what to compile is handed to Android meanwhile.
        delay(40_000)
        while (!Updates.free(ctx)) delay(60_000)
        if (ctx.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true) return@withContext
        val helper = Graph.recorder.shizuku.service.value ?: return@withContext
        s.tunedFor.value = now
        Console.add("app", "made fast again after its installation: " + runCatching { helper.setUp("compile") }.getOrElse { it.message.orEmpty() }.ifEmpty { "asked" })
    }
}
