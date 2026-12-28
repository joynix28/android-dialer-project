// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Process.myUid
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Journal
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The user's picture as the icon of the app itself. Android 14 can replace a picture of an app by another one while it
 * runs (a "fabricated overlay"), but takes the order from root alone: the shell, hence Shizuku, has been refused since
 * the end of 2021. What is replaced is @drawable/launcher_own, declared for it in values/overlayable.xml.
 */
object RootIcon {
    val possible: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
    private const val TEMP = "/data/local/tmp/yad_own_icon.png"

    /** The words for root. The system may read a file from there, not from the app's own folder. */
    fun script(pkg: String, picture: String, user: Int): String = listOf(
        "cp '$picture' $TEMP", "chmod 644 $TEMP", "chcon u:object_r:shell_data_file:s0 $TEMP",
        "cmd overlay fabricate --target $pkg --target-name OwnIcon --name own_icon $pkg:drawable/launcher_own drawable $TEMP",
        "cmd overlay enable --user $user com.android.shell:own_icon", "rm -f $TEMP", "echo in-place",
    ).joinToString(" && ")

    /** Blocking, as long as the root manager asks its question. */
    fun place(ctx: Context, d: IconDesign): Boolean = possible && runCatching {
        val f = File(ctx.filesDir, "official_icon.png")
        f.outputStream().use { OwnIcon.draw(ctx, d).compress(Bitmap.CompressFormat.PNG, 100, it) }
        run(ctx, f) && Launcher.setOwn(ctx)
    }.getOrDefault(false)

    /** Blocking. The system forgets it when it starts. */
    fun again(ctx: Context) {
        val f = File(ctx.filesDir, "official_icon.png")
        if (possible && Graph.settings.iconOfficial.value && f.exists() && run(ctx, f)) Launcher.setOwn(ctx)
    }

    private fun run(ctx: Context, f: File): Boolean = runCatching {
        val p = ProcessBuilder("su", "-c", script(ctx.packageName, f.path, myUid() / 100_000)).redirectErrorStream(true).start()
        p.outputStream.close()
        val said = StringBuilder()
        val t = Thread { runCatching { p.inputStream.bufferedReader().forEachLine { if (said.length < 600) said.append(it).append(' ') } } }.apply { isDaemon = true; start() }
        if (!p.waitFor(40, TimeUnit.SECONDS)) p.destroy()
        t.join(500)
        Journal.add("root", "icon: $said")
        "in-place" in said
    }.getOrElse { Journal.add("root", "icon: ${it.message}"); false }
}
