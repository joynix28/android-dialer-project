// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ai

import android.os.SystemClock
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.AiProvider
import io.github.joynix28.dialer.core.Journal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File

/** Every key of every service the user entered, in the order they are asked. */
internal object Doors {
    private val rota = Rota(SystemClock::elapsedRealtime)
    /** Speech has its own free requests: a service that writes no more today still talks. */
    private val ears = Rota(SystemClock::elapsedRealtime)

    /** What each key last said, for the settings page. A null exception: it works. */
    data class Said(val why: AiException?, val at: Long)
    private val _said = MutableStateFlow<Map<Door, Said>>(emptyMap())
    val said: StateFlow<Map<Door, Said>> = _said

    /** The one asked first, then the others. */
    fun services(first: AiProvider = Graph.settings.aiProvider.value): List<AiProvider> = (listOf(first) + AiProvider.entries).distinct() - AiProvider.NONE

    /** Those made for writing speech down come first, unless the user chose. */
    fun writers(first: AiProvider): List<AiProvider> = (listOf(first, AiProvider.GROQ, AiProvider.MISTRAL, AiProvider.CLOUDFLARE, AiProvider.GROK, AiProvider.GEMINI)).distinct() - AiProvider.NONE

    fun all(of: List<AiProvider> = services()): List<Door> = of.flatMap { p -> List(AiClient.count(p, Graph.keys.counts.value)) { Door(p.name, it) } }
    fun next(first: AiProvider = AiProvider.NONE, write: Boolean = false): List<Door> =
        if (write) ears.order(all(writers(first))) else rota.order(all(if (first == AiProvider.NONE) services() else services(first)))
    fun rest(d: Door): Long = rota.rest(d)

    fun client(d: Door, others: Boolean = false): AiClient? {
        val k = Graph.keys
        return when (AiProvider.valueOf(d.service)) {
            AiProvider.NONE -> null
            AiProvider.GEMINI -> k.get(Keys.Name.GEMINI, d.key)?.let { Gemini(it, others) }
            AiProvider.GROQ -> k.get(Keys.Name.GROQ, d.key)?.let { Groq(it) }
            AiProvider.MISTRAL -> k.get(Keys.Name.MISTRAL, d.key)?.let { Mistral(it) }
            AiProvider.GROK -> k.get(Keys.Name.GROK, d.key)?.let { Grok(it) }
            AiProvider.CLOUDFLARE -> k.get(Keys.Name.CLOUDFLARE_ACCOUNT, d.key)?.let { a -> k.get(Keys.Name.CLOUDFLARE_TOKEN, d.key)?.let { Cloudflare(a, it) } }
        }
    }

    fun fine(d: Door, write: Boolean = false) { if (write) { ears.fine(d); return }; rota.fine(d); _said.update { it + (d to Said(null, SystemClock.elapsedRealtime())) } }

    fun failed(d: Door, e: AiException, write: Boolean = false) {
        // Says nothing about the key.
        if (e.kind == AiException.Kind.OFFLINE) return
        (if (write) ears else rota).trouble(
            d,
            when (e.kind) {
                AiException.Kind.BUSY, AiException.Kind.SLOW -> Trouble.CROWDED
                AiException.Kind.QUOTA -> Trouble.QUOTA
                AiException.Kind.KEY -> Trouble.KEY
                AiException.Kind.REGION -> Trouble.REGION
                else -> Trouble.OTHER
            },
        )
        if (write) return
        _said.update { it + (d to Said(e, SystemClock.elapsedRealtime())) }
    }

    fun forget(p: AiProvider) { rota.forget(p.name); ears.forget(p.name); _said.update { m -> m.filterKeys { it.service != p.name } } }

    /** Asks this very key, resting or not. @return the model that answered. */
    suspend fun test(d: Door): String = try {
        (client(d) ?: throw AiException(AiException.Kind.NONE)).test().also { fine(d) }
    } catch (e: CancellationException) { throw e } catch (t: Throwable) { throw AiException.of(t).also { failed(d, it) } }
}

/**
 * All of the user's services as one. When one is crowded, out of quota or down, the same request goes to
 * the next: the caller on the line and the person waiting for a summary never see it.
 */
internal class Relay(private val first: AiProvider = AiProvider.NONE, private val ears: Boolean = false) : AiClient {
    private suspend fun <T> walk(fast: Boolean, block: suspend (AiClient) -> T): T {
        val seen = ArrayList<AiException>()
        // Those met during this walk: their other keys share the crowd.
        val closed = HashSet<String>()
        val doors = Doors.next(first, ears)
        for ((i, d) in doors.withIndex()) {
            if (d.service in closed) continue
            val more = doors.drop(i + 1).any { it.service !in closed }
            val client = Doors.client(d, others = doors.any { it.service != d.service }) ?: continue
            val left = currentCoroutineContext()[Deadline]?.left()
            // Never spend the whole time on the first: the others need some to be of any help.
            val share = when {
                fast -> if (more) 9_000 else 14_000
                left == null -> null
                more -> maxOf(left * 55 / 100, minOf(left, 20_000))
                else -> left
            }
            try {
                val r = if (share == null) block(client) else withContext(Deadline.after(share.toLong())) { block(client) }
                if (seen.isNotEmpty()) Journal.add("ai", "$d answered instead")
                Doors.fine(d, ears)
                return r
            } catch (e: CancellationException) { throw e } catch (t: Throwable) {
                val e = AiException.of(t)
                Journal.add("ai", "$d: ${e.kind}" + if (more) ", asking the next one" else "", true)
                // Nobody would hear more in it.
                if (e.kind == AiException.Kind.SILENCE || e.kind == AiException.Kind.FILE) throw e
                Doors.failed(d, e, ears)
                seen += e
                if (e.kind == AiException.Kind.BUSY || e.kind == AiException.Kind.REGION || e.kind == AiException.Kind.SLOW) closed += d.service
            }
        }
        // What will pass by itself is the news, more than a wrong key further down.
        throw seen.firstOrNull { it.passing } ?: seen.lastOrNull() ?: AiException(AiException.Kind.NONE)
    }

    override suspend fun summarise(audio: File, mime: String, prompt: String): CallSummary = try {
        walk(false) { it.summarise(audio, mime, prompt) }
    } catch (e: AiException) {
        // Everybody was busy at once: these crowds often last seconds.
        if (!e.passing || (currentCoroutineContext()[Deadline]?.left() ?: 0) < 25_000) throw e
        delay(5_000)
        walk(false) { it.summarise(audio, mime, prompt) }
    }

    override suspend fun transcribe(wav: ByteArray, ear: Ear): Written = walk(true) { it.transcribe(wav, ear) }
    override suspend fun chat(messages: List<Pair<String, String>>, json: Boolean): String = walk(false) { it.chat(messages, json) }
    override suspend fun reply(history: List<Pair<String, String>>, wav: ByteArray, ear: Ear, usable: (String) -> Boolean): Reply = walk(true) { it.reply(history, wav, ear, usable) }
    override suspend fun test(): String = walk(false) { it.test() }

    override suspend fun speak(text: String, voice: String, give: suspend (ByteArray, Int) -> Unit): Boolean {
        var last: Throwable? = null
        for (d in Doors.next()) try {
            if (Doors.client(d)?.speak(text, voice, give) == true) return true
        } catch (e: CancellationException) { throw e } catch (t: Throwable) { last = t; Journal.add("ai", "$d does not speak: ${(t as? AiException)?.kind ?: t.javaClass.simpleName}", true) }
        last?.let { throw it }
        return false
    }
}
