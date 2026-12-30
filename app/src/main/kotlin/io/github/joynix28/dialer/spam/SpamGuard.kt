// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.spam

import android.content.ContentValues
import android.content.Context
import android.provider.BlockedNumberContract
import android.provider.BlockedNumberContract.BlockedNumbers
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.Settings
import io.github.joynix28.dialer.data.Contacts
import io.github.joynix28.dialer.data.Db
import io.github.joynix28.dialer.data.Sims
import io.github.joynix28.dialer.system.Net
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalTime
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Feeds [SpamEngine] with what this phone knows, and applies block/allow requests. */
class SpamGuard(
    private val ctx: Context,
    private val settings: Settings,
    private val db: Db,
    private val contacts: Contacts,
    private val sims: Sims,
) {
    private val verdicts = ConcurrentHashMap<String, SpamVerdict>()

    /** Blocking: reads local databases only. Never throws, a broken filter must not lose a call. */
    fun evaluateNow(number: String?, hidden: Boolean, verificationFailed: Boolean, emergency: Boolean): SpamVerdict = runCatching {
        val iso = sims.countryIso
        val caller = if (hidden) null else contacts.callerNow(number)
        val now = LocalTime.now()
        val cfg = settings.spamConfig(iso)
        val info = IncomingInfo(
            number = number,
            hidden = hidden,
            isContact = caller != null,
            isFavourite = caller?.starred == true,
            isEmergency = emergency,
            helpAwaited = settings.helpAwaited,
            verificationFailed = verificationFailed,
            listedIn = if (hidden || !cfg.enabled) null else db.findListed(PhoneNumbers.national(number, iso)),
            minuteOfDay = now.hour * 60 + now.minute,
            repeated = !hidden && !number.isNullOrBlank() && Graph.callLogs.calledRecently(number, REPEAT_WINDOW_MS),
            ownNumbers = sims.ownNumbers(),
        )
        SpamEngine.evaluate(info, cfg, db.rulesNow()).also { v ->
            if (verdicts.size > 200) verdicts.clear()
            verdicts[PhoneNumbers.key(number, iso)] = v
        }
    }.getOrDefault(SpamVerdict.Allowed)

    /** Verdict given when the call came in, for the call screen. */
    fun lastVerdict(number: String?): SpamVerdict? = verdicts[PhoneNumbers.key(number, sims.countryIso)]

    // --- Block / allow

    private val systemListUsable: Boolean
        get() = runCatching { BlockedNumberContract.canCurrentUserBlockNumbers(ctx) }.getOrDefault(false)

    /** Adds a personal rule and the system block list, so SMS apps follow too. */
    suspend fun block(number: String, label: String = "") {
        setRule(number, SpamAction.BLOCK, label)
        withContext(Dispatchers.IO) {
            if (systemListUsable) runCatching {
                ctx.contentResolver.insert(BlockedNumbers.CONTENT_URI, ContentValues().apply { put(BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number) })
            }
        }
    }

    suspend fun allow(number: String, label: String = "") {
        setRule(number, SpamAction.ALLOW, label)
        removeFromSystem(number)
    }

    /** Back to neutral: neither blocked nor allowed. */
    suspend fun forget(number: String) {
        val iso = sims.countryIso
        withContext(Dispatchers.IO) { db.rulesNow() }
            .filter { it.type == RuleType.EXACT && PhoneNumbers.same(it.pattern, number, iso) }
            .forEach { db.deleteRule(it.id) }
        removeFromSystem(number)
    }

    private suspend fun setRule(number: String, action: SpamAction, label: String) {
        Logbook.add("spam", "rule for one number: $action")
        val iso = sims.countryIso
        val old = withContext(Dispatchers.IO) { db.rulesNow() }.firstOrNull { it.type == RuleType.EXACT && PhoneNumbers.same(it.pattern, number, iso) }
        db.saveRule(SpamRule(old?.id ?: 0, PhoneNumbers.dialable(number), RuleType.EXACT, action, label.ifBlank { old?.label.orEmpty() }))
    }

    private suspend fun removeFromSystem(number: String) = withContext(Dispatchers.IO) {
        if (systemListUsable) runCatching { BlockedNumberContract.unblock(ctx, number) }
    }

    suspend fun isBlocked(number: String): Boolean = withContext(Dispatchers.IO) {
        val iso = sims.countryIso
        SpamEngine.bestRule(number, iso, db.rulesNow())?.action == SpamAction.BLOCK ||
            (systemListUsable && runCatching { BlockedNumberContract.isBlocked(ctx, number) }.getOrDefault(false))
    }

    /** Numbers blocked in the system list but not by a rule of ours. */
    suspend fun systemBlocked(): List<String> = withContext(Dispatchers.IO) {
        if (!systemListUsable) return@withContext emptyList()
        val iso = sims.countryIso
        val mine = db.rulesNow().filter { it.type == RuleType.EXACT }
        runCatching {
            ctx.contentResolver.query(BlockedNumbers.CONTENT_URI, arrayOf(BlockedNumbers.COLUMN_ORIGINAL_NUMBER), null, null, null)?.use { c ->
                buildList { while (c.moveToNext()) c.getString(0)?.let { add(it) } }
            }
        }.getOrNull().orEmpty().filter { n -> mine.none { PhoneNumbers.same(it.pattern, n, iso) } }
    }

    // --- Lists

    /** @return number of entries kept. */
    suspend fun importText(name: String, url: String, text: String): Int = withContext(Dispatchers.Default) {
        val iso = sims.countryIso
        val parsed = ListParser.parse(text)
        // Patterns with holes cannot be indexed: they become ordinary rules.
        parsed.entries.filter { it.type == RuleType.WILDCARD }.take(MAX_WILDCARDS).forEach { e ->
            if (withContext(Dispatchers.IO) { db.rulesNow() }.none { it.pattern == e.pattern }) {
                db.saveRule(SpamRule(0, e.pattern, RuleType.WILDCARD, SpamAction.BLOCK, e.label.ifBlank { name }))
            }
        }
        db.replaceList(name, url, parsed.entries) { e ->
            when (e.type) {
                RuleType.PREFIX -> SpamEngine.canonicalPrefix(e.pattern, iso).takeIf { it.length >= 2 }
                else -> PhoneNumbers.national(e.pattern, iso).takeIf { it.length >= 3 }
            }
        }
    }

    /** Downloads a list the user subscribed to. HTTPS only; nothing about the user is sent. */
    suspend fun download(url: String): Int = importText(URL(url).host.removePrefix("www."), url, withContext(Dispatchers.IO) { fetch(url) })

    /** Blocking. @param key sent as a bearer token, only to services the user has an account on. */
    fun fetch(url: String, key: String? = null): String {
        if (URL(url).protocol != "https") throw IOException("https")
        return Net.use(url) { c ->
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("Accept", "text/plain, text/csv, application/json")
            if (key != null) c.setRequestProperty("Authorization", "Bearer $key")
            if (c.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${c.responseCode}")
            c.inputStream.bufferedReader().use { r ->
                val sb = StringBuilder()
                val buf = CharArray(16 * 1024)
                while (true) {
                    val n = r.read(buf)
                    if (n < 0) break
                    sb.append(buf, 0, n)
                    if (sb.length > MAX_LIST_CHARS) throw IOException("size")
                }
                sb.toString()
            }
        }
    }

    private companion object {
        const val REPEAT_WINDOW_MS = 5 * 60_000L
        const val MAX_LIST_CHARS = 20_000_000
        const val MAX_WILDCARDS = 200
    }
}
