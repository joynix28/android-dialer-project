// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

import android.content.Context
import android.net.Uri
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.spam.RuleType
import io.github.joynix28.dialer.spam.SpamAction
import io.github.joynix28.dialer.spam.SpamRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Everything the user set up in the app, as one readable JSON file. Contacts and the call
 * log belong to Android and recordings are plain files, so none of them is in here.
 */
object Backup {
    private const val FORMAT = 1

    suspend fun write(ctx: Context, target: Uri): Boolean = withContext(Dispatchers.IO) {
        Logbook.add("app", "backup being written")
        runCatching { ctx.contentResolver.openOutputStream(target, "wt")?.use { it.write(text().toByteArray()) } ?: error("no stream") }.isSuccess
    }

    /** The whole of it, as it is written in the file. */
    suspend fun text(): String = withContext(Dispatchers.IO) {
        val db = Graph.db
        val o = JSONObject()
        o.put("format", FORMAT)
        o.put("app", "joynix-phone")
        o.put("settings", JSONObject(Graph.settings.export()))
        o.put("rules", JSONArray().apply {
            db.rulesNow().forEach { r ->
                put(JSONObject().put("pattern", r.pattern).put("type", r.type.name).put("action", r.action.name).put("label", r.label).put("enabled", r.enabled))
            }
        })
        o.put("speedDial", JSONArray().apply {
            db.speedDialNow().forEach { put(JSONObject().put("slot", it.slot).put("number", it.number).put("name", it.name)) }
        })
        o.put("notes", JSONObject(db.notesNow()))
        o.put("lists", JSONArray().apply { db.listsNow().filter { it.url.isNotBlank() }.forEach { put(it.url) } })
        o.toString(2)
    }

    /** Adds to what exists; the same rule is never added twice. @return false when the file is not a backup. */
    suspend fun read(ctx: Context, source: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching { ctx.contentResolver.openInputStream(source)?.bufferedReader()?.use { it.readText() } ?: error("no stream") }.map { take(it) }.getOrDefault(false)
    }

    /** The same from the text of the file. */
    suspend fun take(text: String): Boolean = withContext(Dispatchers.IO) {
        Logbook.add("app", "backup being read")
        runCatching {
            val o = JSONObject(text)
            require(o.optString("app") == "joynix-phone" && o.optInt("format") in 1..FORMAT)
            o.optJSONObject("settings")?.let { s -> Graph.settings.import(s.keys().asSequence().associateWith { s.getString(it) }) }
            val known = Graph.db.rules.first()
            o.optJSONArray("rules")?.objects()?.forEach { r ->
                val type = RuleType.entries.firstOrNull { it.name == r.optString("type") } ?: return@forEach
                val action = SpamAction.entries.firstOrNull { it.name == r.optString("action") } ?: return@forEach
                val pattern = r.optString("pattern")
                if (pattern.isBlank() || known.any { it.pattern == pattern && it.type == type }) return@forEach
                Graph.db.saveRule(SpamRule(0, pattern, type, action, r.optString("label"), r.optBoolean("enabled", true)))
            }
            o.optJSONArray("speedDial")?.objects()?.forEach { d ->
                val slot = d.optInt("slot")
                if (slot in 2..9) Graph.db.setSpeedDial(slot, d.optString("number"), d.optString("name"))
            }
            o.optJSONObject("notes")?.let { n -> n.keys().forEach { k -> Graph.db.setNote(k, n.getString(k)) } }
            val lists = o.optJSONArray("lists")
            if (lists != null) for (i in 0 until lists.length()) runCatching { Graph.spam.download(lists.getString(i)) }
        }.isSuccess
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
}
