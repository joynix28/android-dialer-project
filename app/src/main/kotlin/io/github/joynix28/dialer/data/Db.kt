// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.joynix28.dialer.spam.ListParser
import io.github.joynix28.dialer.spam.RuleType
import io.github.joynix28.dialer.spam.SpamAction
import io.github.joynix28.dialer.spam.SpamReason
import io.github.joynix28.dialer.spam.SpamRule
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext

data class FilteredCall(
    val id: Long,
    val number: String,
    val dateMillis: Long,
    val action: SpamAction,
    val reason: SpamReason,
    val detail: String,
)

data class BlockList(val id: Long, val name: String, val url: String, val count: Int, val updatedAt: Long, val enabled: Boolean = true)

/** What the artificial intelligence made of a call. [json] holds a [io.github.joynix28.dialer.ai.CallSummary]. */
data class SummaryRow(
    val id: Long, val callId: String, val number: String, val name: String?, val startedAt: Long, val durationMs: Long, val title: String, val text: String, val json: String,
    /** The assistant answered this call in the user's place. */
    val assistant: Boolean,
)

data class Recording(
    val id: Long,
    val callId: String,
    val number: String,
    val name: String?,
    val startedAt: Long,
    val durationMs: Long,
    val incoming: Boolean,
    val path: String,
    val secondPath: String?,
    val method: String,
    val starred: Boolean,
)

/** App-owned data. Contacts and the call log stay in the system providers. */
class Db(context: Context) : SQLiteOpenHelper(context, "joynix-phone.db", null, VERSION) {

    enum class Table { RULES, LISTS, FILTERED, NOTES, RECORDINGS, SPEED_DIAL, SIM_CHOICE, SUMMARIES }

    private val io: CoroutineDispatcher = Dispatchers.IO
    private val changes = MutableSharedFlow<Table>(extraBufferCapacity = 64)

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE rules(id INTEGER PRIMARY KEY, pattern TEXT NOT NULL, type TEXT NOT NULL, action TEXT NOT NULL, label TEXT NOT NULL DEFAULT '', enabled INTEGER NOT NULL DEFAULT 1)")
        db.execSQL("CREATE TABLE lists(id INTEGER PRIMARY KEY, name TEXT NOT NULL, url TEXT NOT NULL DEFAULT '', count INTEGER NOT NULL DEFAULT 0, updated INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE listed(num TEXT NOT NULL, prefix INTEGER NOT NULL, list INTEGER NOT NULL REFERENCES lists(id) ON DELETE CASCADE, PRIMARY KEY(num, prefix, list)) WITHOUT ROWID")
        db.execSQL("CREATE TABLE filtered(id INTEGER PRIMARY KEY, number TEXT NOT NULL, date INTEGER NOT NULL, action TEXT NOT NULL, reason TEXT NOT NULL, detail TEXT NOT NULL DEFAULT '')")
        db.execSQL("CREATE INDEX filtered_date ON filtered(date)")
        db.execSQL("CREATE TABLE notes(num TEXT PRIMARY KEY, text TEXT NOT NULL, updated INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE recordings(id INTEGER PRIMARY KEY, call_id TEXT NOT NULL UNIQUE, number TEXT NOT NULL, name TEXT, started INTEGER NOT NULL, duration INTEGER NOT NULL, incoming INTEGER NOT NULL, path TEXT NOT NULL, path2 TEXT, method TEXT NOT NULL, starred INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE INDEX recordings_started ON recordings(started)")
        db.execSQL("CREATE TABLE speed_dial(slot INTEGER PRIMARY KEY, number TEXT NOT NULL, name TEXT NOT NULL DEFAULT '')")
        db.execSQL("CREATE TABLE sim_choice(num TEXT PRIMARY KEY, account TEXT NOT NULL)")
        toVersion2(db)
    }

    private fun toVersion2(db: SQLiteDatabase) {
        db.execSQL("ALTER TABLE lists ADD COLUMN enabled INTEGER NOT NULL DEFAULT 1")
        db.execSQL("CREATE TABLE summaries(id INTEGER PRIMARY KEY, call_id TEXT NOT NULL UNIQUE, number TEXT NOT NULL, name TEXT, started INTEGER NOT NULL, duration INTEGER NOT NULL DEFAULT 0, title TEXT NOT NULL, text TEXT NOT NULL, json TEXT NOT NULL, assistant INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE INDEX summaries_started ON summaries(started)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // One step per version, never dropping user data.
        if (oldVersion < 2) toVersion2(db)
    }

    fun observe(vararg tables: Table): Flow<Unit> =
        changes.filter { it in tables }.map { }.onStart { emit(Unit) }.conflate()

    private fun <T> watch(vararg tables: Table, load: () -> T): Flow<T> = observe(*tables).map { load() }.flowOn(io)

    private suspend fun <T> write(vararg tables: Table, block: SQLiteDatabase.() -> T): T = withContext(io) {
        val db = writableDatabase
        db.beginTransaction()
        val r = try {
            db.block().also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
        }
        tables.forEach { changes.tryEmit(it) }
        r
    }

    private fun <T> select(sql: String, vararg args: String, read: (Cursor) -> T): List<T> =
        readableDatabase.rawQuery(sql, args).use { c ->
            buildList(c.count) { while (c.moveToNext()) add(read(c)) }
        }

    // --- Rules

    @Volatile private var ruleCache: List<SpamRule>? = null

    /** Blocking; called from the screening service, which has five seconds to answer. */
    fun rulesNow(): List<SpamRule> = ruleCache ?: select("SELECT id, pattern, type, action, label, enabled FROM rules ORDER BY id DESC") { c ->
        SpamRule(
            id = c.getLong(0),
            pattern = c.getString(1),
            type = enumOr(c.getString(2), RuleType.EXACT),
            action = enumOr(c.getString(3), SpamAction.BLOCK),
            label = c.getString(4),
            enabled = c.getInt(5) != 0,
        )
    }.also { ruleCache = it }

    val rules: Flow<List<SpamRule>> = watch(Table.RULES) { rulesNow() }

    suspend fun saveRule(r: SpamRule) {
        ruleCache = null
        write(Table.RULES) {
            val v = ContentValues().apply {
                put("pattern", r.pattern); put("type", r.type.name); put("action", r.action.name)
                put("label", r.label); put("enabled", if (r.enabled) 1 else 0)
            }
            if (r.id == 0L) insert("rules", null, v) else update("rules", v, "id=?", arrayOf(r.id.toString()))
        }
        ruleCache = null
    }

    suspend fun deleteRule(id: Long) {
        write(Table.RULES) { delete("rules", "id=?", arrayOf(id.toString())) }
        ruleCache = null
        changes.tryEmit(Table.RULES)
    }

    // --- Imported lists

    val lists: Flow<List<BlockList>> = watch(Table.LISTS) { listsNow() }

    fun listsNow(): List<BlockList> = select("SELECT id, name, url, count, updated, enabled FROM lists ORDER BY name") { c ->
        BlockList(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3), c.getLong(4), c.getInt(5) != 0)
    }

    /** Switched off, a list keeps its numbers but no longer judges calls. */
    suspend fun enableList(id: Long, on: Boolean) {
        write(Table.LISTS) { update("lists", ContentValues().apply { put("enabled", if (on) 1 else 0) }, "id=?", arrayOf(id.toString())) }
    }

    suspend fun enableList(url: String, on: Boolean) { listsNow().filter { it.url == url }.forEach { enableList(it.id, on) } }

    /** Replaces the content of the list with the same [url] (or [name] when it comes from a file). */
    suspend fun replaceList(name: String, url: String, entries: List<ListParser.Entry>, normalise: (ListParser.Entry) -> String?): Int =
        write(Table.LISTS) {
            // A refresh must not switch a list back on.
            val was = if (url.isEmpty()) 1 else rawQuery("SELECT enabled FROM lists WHERE url=?", arrayOf(url)).use { if (it.moveToFirst()) it.getInt(0) else 1 }
            if (url.isNotEmpty()) delete("lists", "url=?", arrayOf(url)) else delete("lists", "url='' AND name=?", arrayOf(name))
            val id = insertOrThrow("lists", null, ContentValues().apply {
                put("name", name); put("url", url); put("count", 0); put("updated", System.currentTimeMillis()); put("enabled", was)
            })
            var n = 0
            compileStatement("INSERT OR IGNORE INTO listed(num, prefix, list) VALUES(?,?,?)").use { st ->
                for (e in entries) {
                    if (e.type != RuleType.EXACT && e.type != RuleType.PREFIX) continue
                    val num = normalise(e) ?: continue
                    st.bindString(1, num)
                    st.bindLong(2, if (e.type == RuleType.PREFIX) 1 else 0)
                    st.bindLong(3, id)
                    if (st.executeInsert() >= 0) n++
                }
            }
            update("lists", ContentValues().apply { put("count", n) }, "id=?", arrayOf(id.toString()))
            n
        }

    suspend fun deleteList(id: Long) {
        write(Table.LISTS) { delete("lists", "id=?", arrayOf(id.toString())) }
    }

    /** Name of a list holding [national] (exactly or by prefix). Blocking, indexed. */
    fun findListed(national: String): String? {
        if (national.length < 3) return null
        val prefixes = (2..national.length).map { national.take(it) }
        val marks = prefixes.joinToString(",") { "?" }
        return select(
            "SELECT l.name FROM listed x JOIN lists l ON l.id=x.list AND l.enabled=1 WHERE (x.prefix=0 AND x.num=?) OR (x.prefix=1 AND x.num IN ($marks)) LIMIT 1",
            national, *prefixes.toTypedArray(),
        ) { it.getString(0) }.firstOrNull()
    }

    // --- Filtered calls

    val filtered: Flow<List<FilteredCall>> = watch(Table.FILTERED) {
        select("SELECT id, number, date, action, reason, detail FROM filtered ORDER BY date DESC LIMIT 500") { c ->
            FilteredCall(
                c.getLong(0), c.getString(1), c.getLong(2),
                enumOr(c.getString(3), SpamAction.BLOCK), enumOr(c.getString(4), SpamReason.NONE), c.getString(5),
            )
        }
    }

    suspend fun addFiltered(number: String, action: SpamAction, reason: SpamReason, detail: String) {
        write(Table.FILTERED) {
            insert("filtered", null, ContentValues().apply {
                put("number", number); put("date", System.currentTimeMillis())
                put("action", action.name); put("reason", reason.name); put("detail", detail)
            })
            delete("filtered", "date<?", arrayOf((System.currentTimeMillis() - FILTERED_KEEP_MS).toString()))
        }
    }

    suspend fun clearFiltered() {
        write(Table.FILTERED) { delete("filtered", null, null) }
    }

    // --- Notes, speed dial, SIM per number (keys come from PhoneNumbers.key)

    fun note(key: String): Flow<String> = watch(Table.NOTES) { noteNow(key) }

    fun noteNow(key: String): String =
        select("SELECT text FROM notes WHERE num=?", key) { it.getString(0) }.firstOrNull().orEmpty()

    fun notesNow(): Map<String, String> = select("SELECT num, text FROM notes") { it.getString(0) to it.getString(1) }.toMap()

    suspend fun setNote(key: String, text: String) {
        if (key.isEmpty()) return
        write(Table.NOTES) {
            if (text.isBlank()) delete("notes", "num=?", arrayOf(key))
            else replace("notes", null, ContentValues().apply {
                put("num", key); put("text", text); put("updated", System.currentTimeMillis())
            })
        }
    }

    data class SpeedDial(val slot: Int, val number: String, val name: String)

    val speedDial: Flow<List<SpeedDial>> = watch(Table.SPEED_DIAL) { speedDialNow() }

    fun speedDialNow(): List<SpeedDial> = select("SELECT slot, number, name FROM speed_dial ORDER BY slot") {
        SpeedDial(it.getInt(0), it.getString(1), it.getString(2))
    }

    suspend fun setSpeedDial(slot: Int, number: String?, name: String = "") {
        write(Table.SPEED_DIAL) {
            if (number.isNullOrBlank()) delete("speed_dial", "slot=?", arrayOf(slot.toString()))
            else replace("speed_dial", null, ContentValues().apply {
                put("slot", slot); put("number", number); put("name", name)
            })
        }
    }

    fun simChoice(key: String): String? =
        select("SELECT account FROM sim_choice WHERE num=?", key) { it.getString(0) }.firstOrNull()

    suspend fun setSimChoice(key: String, account: String?) {
        if (key.isEmpty()) return
        write(Table.SIM_CHOICE) {
            if (account == null) delete("sim_choice", "num=?", arrayOf(key))
            else replace("sim_choice", null, ContentValues().apply { put("num", key); put("account", account) })
        }
    }

    // --- Recordings

    val recordings: Flow<List<Recording>> = watch(Table.RECORDINGS) { recordingsNow() }

    fun recordingsNow(): List<Recording> =
        select("SELECT id, call_id, number, name, started, duration, incoming, path, path2, method, starred FROM recordings ORDER BY started DESC") { c ->
            Recording(
                id = c.getLong(0), callId = c.getString(1), number = c.getString(2), name = c.text(3),
                startedAt = c.getLong(4), durationMs = c.getLong(5), incoming = c.getInt(6) != 0,
                path = c.getString(7), secondPath = c.text(8), method = c.getString(9), starred = c.getInt(10) != 0,
            )
        }

    suspend fun saveRecording(r: Recording) {
        write(Table.RECORDINGS) {
            insertWithOnConflict("recordings", null, ContentValues().apply {
                put("call_id", r.callId); put("number", r.number); put("name", r.name)
                put("started", r.startedAt); put("duration", r.durationMs); put("incoming", if (r.incoming) 1 else 0)
                put("path", r.path); put("path2", r.secondPath); put("method", r.method); put("starred", if (r.starred) 1 else 0)
            }, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    suspend fun starRecording(id: Long, starred: Boolean) {
        write(Table.RECORDINGS) {
            update("recordings", ContentValues().apply { put("starred", if (starred) 1 else 0) }, "id=?", arrayOf(id.toString()))
        }
    }

    suspend fun deleteRecordings(ids: Collection<Long>) {
        write(Table.RECORDINGS) { ids.forEach { delete("recordings", "id=?", arrayOf(it.toString())) } }
    }

    suspend fun moveRecording(id: Long, path: String) {
        write(Table.RECORDINGS) { update("recordings", ContentValues().apply { put("path", path) }, "id=?", arrayOf(id.toString())) }
    }

    // --- Summaries

    val summaries: Flow<List<SummaryRow>> = watch(Table.SUMMARIES) { summariesNow() }

    fun summariesNow(): List<SummaryRow> = readSummaries("ORDER BY started DESC LIMIT 1000")
    fun summary(callId: String): Flow<SummaryRow?> = watch(Table.SUMMARIES) { summaryNow(callId) }
    fun summaryNow(callId: String): SummaryRow? = readSummaries("WHERE call_id=?", callId).firstOrNull()

    private fun readSummaries(where: String, vararg args: String) =
        select("SELECT id, call_id, number, name, started, duration, title, text, json, assistant FROM summaries $where", *args) { c ->
            SummaryRow(c.getLong(0), c.getString(1), c.getString(2), c.text(3), c.getLong(4), c.getLong(5), c.getString(6), c.getString(7), c.getString(8), c.getInt(9) != 0)
        }

    suspend fun saveSummary(s: SummaryRow) {
        write(Table.SUMMARIES) {
            insertWithOnConflict("summaries", null, ContentValues().apply {
                put("call_id", s.callId); put("number", s.number); put("name", s.name); put("started", s.startedAt); put("duration", s.durationMs)
                put("title", s.title); put("text", s.text); put("json", s.json); put("assistant", if (s.assistant) 1 else 0)
            }, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    suspend fun deleteSummary(callId: String) { write(Table.SUMMARIES) { delete("summaries", "call_id=?", arrayOf(callId)) } }

    private fun Cursor.text(i: Int): String? = if (isNull(i)) null else getString(i)

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: fallback

    private companion object {
        const val VERSION = 2
        const val FILTERED_KEEP_MS = 365L * 24 * 3600 * 1000
    }
}
