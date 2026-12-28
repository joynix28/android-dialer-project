// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.spam

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as SystemSettings
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.ai.Keys
import io.github.joynix28.dialer.system.Net
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Public sources of unwanted numbers. Each can be switched off; none learns who calls. */
object Sources {
    /** Ranges of automated callers from the French regulator's open data, checked every morning by the numeros-fr project. */
    const val ARCEP = "https://raw.githubusercontent.com/pdg-yns/numeros-fr/main/data/filters/automated-list.txt"
    const val US = "https://raw.githubusercontent.com/foureight84/SpamCallerBlocklist/main/dist/blocklist.txt"
    const val PHONEBLOCK = "https://phoneblock.net/phoneblock/api/blocklist?format=json&minVotes=10"
    private const val SARACROCHE = "com.cbouvat.android.saracroche"

    /** @return number of prefixes, after checking that the file still looks like one. */
    suspend fun arcep(): Int {
        val list = withContext(Dispatchers.IO) { Graph.spam.fetch(ARCEP) }.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (list.size !in 10..400 || list.any { !Regex("0\\d{3,8}").matches(it) }) throw IOException("format")
        Graph.settings.arcepPrefixes.value = list
        Graph.settings.arcepUpdatedAt.value = System.currentTimeMillis().toString()
        SpamPacks.fresh = list
        return list.size
    }

    suspend fun us(): Int = Graph.spam.importText("Spam Caller Blocklist", US, withContext(Dispatchers.IO) { Graph.spam.fetch(US) })

    suspend fun phoneBlock(): Int {
        val key = Graph.keys.get(Keys.Name.PHONEBLOCK) ?: throw IOException("key")
        return Graph.spam.importText("PhoneBlock", PHONEBLOCK, withContext(Dispatchers.IO) { Graph.spam.fetch(PHONEBLOCK, key) })
    }

    /** Refreshes what is switched on. @return false when something should be tried again. */
    suspend fun refresh(): Boolean {
        if (Net.closed) return true
        val s = Graph.settings
        var ok = true
        if (s.arcepUpdates.value) ok = runCatching { arcep() }.isSuccess && ok
        if (s.usList.value) ok = runCatching { us() }.isSuccess && ok
        if (s.phoneBlock.value && Keys.Name.PHONEBLOCK in Graph.keys.known.value) ok = runCatching { phoneBlock() }.isSuccess && ok
        Graph.db.listsNow().filter { it.enabled && it.url.isNotBlank() && it.url != US && it.url != PHONEBLOCK }.forEach { l -> ok = runCatching { Graph.spam.download(l.url) }.isSuccess && ok }
        return ok
    }

    // --- Saracroche, side by side: Android lets one other app judge calls next to the phone app.

    fun saracrocheInstalled(ctx: Context): Boolean = runCatching { ctx.packageManager.getPackageInfo(SARACROCHE, 0) }.isSuccess
    fun saracrocheIntent(ctx: Context): Intent =
        ctx.packageManager.getLaunchIntentForPackage(SARACROCHE) ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://saracroche.org/fr/"))
    fun screeningIntent(): Intent = Intent(SystemSettings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
}
