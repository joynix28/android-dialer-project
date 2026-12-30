// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CallLog.Calls
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

@OptIn(FlowPreview::class)
class CallLogs(private val ctx: Context, scope: CoroutineScope, private val settings: Settings, private val sims: Sims) {
    private val resolver = ctx.contentResolver
    private val limit = MutableStateFlow(PAGE)

    val canRead: Boolean get() = canReadNow()

    private val access = MutableStateFlow(canReadNow())

    /** Call after a permission prompt: observers registered without access never fire. */
    fun recheckAccess() { access.value = canReadNow() }

    private fun canReadNow() = ctx.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED

    @OptIn(ExperimentalCoroutinesApi::class)
    private val changes = access.flatMapLatest { allowed -> observe(allowed) }

    private fun observe(allowed: Boolean) = callbackFlow {
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        send(Unit)
        if (allowed) runCatching { resolver.registerContentObserver(Calls.CONTENT_URI, true, obs) }
        awaitClose { resolver.unregisterContentObserver(obs) }
    }

    /** Null while loading. */
    val groups: StateFlow<List<CallGroup>?> =
        combine(changes.debounce(150).conflate(), limit, settings.groupCalls.flow) { _, n, grouped ->
            val zone = ZoneId.systemDefault()
            CallGrouping.group(load(n), sims.countryIso, grouped) { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay() }
        }.flowOn(Dispatchers.IO).stateIn(scope, SharingStarted.WhileSubscribed(10_000), null)

    fun loadMore() {
        val loaded = groups.value?.sumOf { it.count } ?: return
        if (loaded >= limit.value) limit.value += PAGE
    }

    private fun load(max: Int, where: String? = null, args: Array<String>? = null): List<CallEntry> {
        if (!canRead) return emptyList()
        val uri = Calls.CONTENT_URI.buildUpon().appendQueryParameter(Calls.LIMIT_PARAM_KEY, max.toString()).build()
        val cols = arrayOf(
            Calls._ID, Calls.NUMBER, Calls.NUMBER_PRESENTATION, Calls.TYPE, Calls.DATE, Calls.DURATION, Calls.CACHED_NAME,
            Calls.GEOCODED_LOCATION, Calls.PHONE_ACCOUNT_ID, Calls.FEATURES, Calls.NEW,
        )
        return runCatching { resolver.query(uri, cols, where, args, "${Calls.DATE} DESC") }.getOrNull()?.use { c ->
            buildList(c.count) {
                while (c.moveToNext()) {
                    val feat = c.getInt(9)
                    add(
                        CallEntry(
                            id = c.getLong(0),
                            number = c.getString(1).orEmpty(),
                            hidden = c.getInt(2) != Calls.PRESENTATION_ALLOWED || c.getString(1).isNullOrBlank(),
                            kind = kindOf(c.getInt(3)),
                            dateMillis = c.getLong(4),
                            durationSec = c.getLong(5),
                            cachedName = c.getString(6),
                            location = c.getString(7)?.takeIf { it.isNotBlank() },
                            accountId = c.getString(8),
                            video = feat and Calls.FEATURES_VIDEO != 0,
                            wifi = feat and Calls.FEATURES_WIFI != 0,
                            hd = feat and Calls.FEATURES_HD_CALL != 0,
                            isNew = c.getInt(10) != 0,
                        ),
                    )
                }
            }
        }.orEmpty()
    }

    private fun kindOf(type: Int): CallKind = when (type) {
        Calls.OUTGOING_TYPE -> CallKind.OUTGOING
        Calls.MISSED_TYPE -> CallKind.MISSED
        Calls.REJECTED_TYPE -> CallKind.REJECTED
        Calls.BLOCKED_TYPE -> CallKind.BLOCKED
        Calls.VOICEMAIL_TYPE -> CallKind.VOICEMAIL
        Calls.ANSWERED_EXTERNALLY_TYPE -> CallKind.ANSWERED_ELSEWHERE
        else -> CallKind.INCOMING
    }

    /** Full history with one person. */
    suspend fun history(numbers: List<String>): List<CallEntry> = withContext(Dispatchers.IO) {
        val iso = sims.countryIso
        val tails = numbers.map { PhoneNumbers.digits(it).takeLast(7) }.filter { it.length >= 2 }.distinct()
        if (tails.isEmpty()) return@withContext emptyList()
        val where = tails.joinToString(" OR ") { "${Calls.NUMBER} LIKE ?" }
        load(1000, where, tails.map { "%$it" }.toTypedArray())
            .filter { e -> numbers.any { PhoneNumbers.same(it, e.number, iso) || PhoneNumbers.key(it, iso) == PhoneNumbers.key(e.number, iso) } }
    }

    suspend fun lastDialled(): String? = withContext(Dispatchers.IO) {
        load(1, "${Calls.TYPE}=?", arrayOf(Calls.OUTGOING_TYPE.toString())).firstOrNull()?.number
    }

    suspend fun missed(sinceNew: Boolean = true, max: Int = 20): List<CallEntry> = withContext(Dispatchers.IO) {
        load(max, "${Calls.TYPE}=?" + if (sinceNew) " AND ${Calls.NEW}=1" else "", arrayOf(Calls.MISSED_TYPE.toString()))
    }

    suspend fun recent(max: Int): List<CallEntry> = withContext(Dispatchers.IO) { load(max) }

    /** Did [number] already call in the last [windowMs]? Blocking. */
    fun calledRecently(number: String, windowMs: Long): Boolean {
        val iso = sims.countryIso
        val since = System.currentTimeMillis() - windowMs
        return load(20, "${Calls.DATE}>? AND ${Calls.TYPE}!=?", arrayOf(since.toString(), Calls.OUTGOING_TYPE.toString()))
            .any { PhoneNumbers.same(it.number, number, iso) }
    }

    /** How many times [number] called in the last [windowMs]. The call now ringing is not in the log yet. Blocking. */
    fun callsBefore(number: String, windowMs: Long): Int {
        val iso = sims.countryIso
        return load(200, "${Calls.DATE}>? AND ${Calls.TYPE}!=?", arrayOf((System.currentTimeMillis() - windowMs).toString(), Calls.OUTGOING_TYPE.toString())).count { PhoneNumbers.same(it.number, number, iso) }
    }

    /** Clears the "new" flag, which also drives launcher badges. */
    suspend fun markSeen() = withContext(Dispatchers.IO) {
        if (ctx.checkSelfPermission(Manifest.permission.WRITE_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return@withContext
        val v = ContentValues().apply { put(Calls.NEW, 0); put(Calls.IS_READ, 1) }
        runCatching { resolver.update(Calls.CONTENT_URI, v, "${Calls.NEW}=1 AND ${Calls.TYPE}=?", arrayOf(Calls.MISSED_TYPE.toString())) }
    }

    /**
     * The switchboard answered and nobody came: for the owner of the phone that call was missed, and every list has to
     * say so. Android writes a call down a moment after its end.
     * @param at when it came in. @return false when it was not found.
     */
    suspend fun turnMissed(number: String, at: Long): Boolean = withContext(Dispatchers.IO) {
        if (ctx.checkSelfPermission(Manifest.permission.WRITE_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return@withContext false
        repeat(15) {
            val row = load(6, "${Calls.DATE}>? AND ${Calls.TYPE} IN (?,?)", arrayOf((at - 20_000).toString(), Calls.INCOMING_TYPE.toString(), Calls.MISSED_TYPE.toString()))
                .firstOrNull { if (number.isBlank()) it.hidden else PhoneNumbers.same(it.number, number, sims.countryIso) }
            // They hung up before anybody had answered: Android says it by itself.
            if (row?.kind == CallKind.MISSED) return@withContext true
            if (row != null) {
                val v = ContentValues().apply { put(Calls.TYPE, Calls.MISSED_TYPE); put(Calls.DURATION, 0); put(Calls.NEW, 1); put(Calls.IS_READ, 0) }
                return@withContext runCatching { resolver.update(Calls.CONTENT_URI, v, "${Calls._ID}=?", arrayOf(row.id.toString())) }.getOrDefault(0) > 0
            }
            delay(400)
        }
        false
    }

    suspend fun delete(ids: Collection<Long>): Int = withContext(Dispatchers.IO) {
        ids.chunked(200).sumOf { part ->
            runCatching { resolver.delete(Calls.CONTENT_URI, "${Calls._ID} IN (${part.joinToString(",")})", null) }.getOrDefault(0)
        }
    }

    suspend fun clear(): Int = withContext(Dispatchers.IO) {
        runCatching { resolver.delete(Calls.CONTENT_URI, null, null) }.getOrDefault(0)
    }

    private companion object { const val PAGE = 1500 }
}
