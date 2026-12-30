// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ai

import android.util.Base64
import android.util.Base64OutputStream
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.assistant.Piece
import io.github.joynix28.dialer.assistant.Recogniser
import io.github.joynix28.dialer.assistant.Tongue
import io.github.joynix28.dialer.core.AiProvider
import io.github.joynix28.dialer.system.Net
import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** What the app needs from a service, whichever the user chose. */
interface AiClient {
    /** The sound of a call, turned into a summary with its transcript. */
    suspend fun summarise(audio: File, mime: String, prompt: String): CallSummary
    /** A few seconds of speech. */
    suspend fun transcribe(wav: ByteArray, ear: Ear): Written
    /** @param messages pairs of role ("system", "user", "assistant") and text. @param json the answer must be one JSON object. */
    suspend fun chat(messages: List<Pair<String, String>>, json: Boolean): String
    /** A real question, as short as can be: listing models would also work with a key that may not use them. @return model used. */
    suspend fun test(): String
    /**
     * The caller has just spoken: what the assistant says next. Somebody is waiting on the line, so speed comes first.
     * @param history as in [chat], without these last words. @param usable false when the transcript cannot be what was said.
     */
    suspend fun reply(history: List<Pair<String, String>>, wav: ByteArray, ear: Ear, usable: (String) -> Boolean): Reply {
        val w = transcribe(wav, ear)
        if (!usable(w.text)) return Reply("")
        return Reply.parse(chat(history + ("user" to w.text), true), w.text).copy(language = w.language ?: ear.language, sure = w.sure)
    }
    /**
     * Speaks one sentence with the service's voice, handed over as it comes: a file, or bare 16-bit sound and its rate.
     * @return false when it has no voice.
     */
    suspend fun speak(text: String, voice: String = "Kore", give: suspend (ByteArray, Int) -> Unit): Boolean = false

    companion object {
        /** All the services with a key, as one: see [Relay]. Null when there is none. @param first asked before the others, NONE for the one of the settings. */
        fun current(first: AiProvider = AiProvider.NONE): AiClient? = if (ready(Graph.keys.counts.value)) Relay(first) else null
        /** The same, in the order of those who write speech down best. */
        fun writer(first: AiProvider = AiProvider.NONE): AiClient? = if (ready(Graph.keys.counts.value)) Relay(first, ears = true) else null

        /** Whose key this looks like, null when it could be anybody's. */
        fun owner(key: String): AiProvider? = key.trim().let {
            when {
                it.startsWith("gsk_") -> AiProvider.GROQ
                it.startsWith("AIza") || it.startsWith("AQ.") -> AiProvider.GEMINI
                it.length == 32 && it.all { c -> c.isLetterOrDigit() } && it.any { c -> c.isUpperCase() } -> AiProvider.MISTRAL
                else -> null
            }
        }

        fun count(p: AiProvider, counts: Map<Keys.Name, Int>): Int = when (p) {
            AiProvider.NONE -> 0
            AiProvider.GEMINI -> counts[Keys.Name.GEMINI] ?: 0
            AiProvider.GROQ -> counts[Keys.Name.GROQ] ?: 0
            AiProvider.MISTRAL -> counts[Keys.Name.MISTRAL] ?: 0
            AiProvider.CLOUDFLARE -> minOf(counts[Keys.Name.CLOUDFLARE_ACCOUNT] ?: 0, counts[Keys.Name.CLOUDFLARE_TOKEN] ?: 0)
        }

        /** Any service will do. */
        fun ready(counts: Map<Keys.Name, Int>): Boolean = !Net.closed && keyed(counts)
        fun keyed(counts: Map<Keys.Name, Int>): Boolean = AiProvider.entries.any { count(it, counts) > 0 }
    }
}

/** One turn of the assistant. @param heard the caller's words, empty when there were none. */
data class Reply(val heard: String, val say: String = "", val end: Boolean = false, val sales: Boolean = false, val urgent: Boolean = false, val reason: String = "", val language: String? = null, val sure: Double? = null, /** The language of [say]. */ val speaks: String? = null) {
    companion object {
        fun parse(raw: String, heard: String?): Reply {
            val o = JSONObject(raw.substring(raw.indexOf('{').coerceAtLeast(0), raw.lastIndexOf('}') + 1))
            return Reply(heard ?: o.optString("heard").trim(), o.optString("say").trim(), o.optBoolean("end"), o.optBoolean("sales"), o.optBoolean("urgent"), o.optString("reason").trim(), o.optString("spoken").trim().ifEmpty { null }, null, o.optString("language").trim().ifEmpty { null })
        }
    }
}

/** What is left of the time given to the whole task, never more than [most] for one request. */
private suspend fun patience(most: Int): Int {
    val left = currentCoroutineContext()[Deadline]?.left() ?: return most
    if (left < 1_500) throw AiException(AiException.Kind.SLOW)
    return minOf(most, left)
}

private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { try { block() } catch (t: java.io.IOException) { throw AiException.of(t) } catch (t: org.json.JSONException) { throw AiException.of(t) } }

private fun File.base64(): String = java.io.ByteArrayOutputStream((length() * 4 / 3 + 8).toInt()).also { o -> Base64OutputStream(o, Base64.NO_WRAP).use { b -> inputStream().use { it.copyTo(b) } } }.toString("US-ASCII")

/**
 * Google Gemini: listens to the recording itself, so it also tells the voices apart.
 * @param others another service can take over: no need to knock at every model of a crowded one.
 */
class Gemini(private val key: String, private val others: Boolean = false) : AiClient {
    private val headers = mapOf("x-goog-api-key" to key)

    /** @param silent an empty answer is an answer: nobody spoke. */
    private suspend fun generate(parts: JSONArray, system: String? = null, json: Boolean, most: Int = 50_000, silent: Boolean = false): String {
        var last: AiException? = null
        var crowds = 0
        for (m in models()) {
            // Little thinking: a call is heard once and told in a few lines, and somebody is waiting.
            for (think in listOf(true, false)) {
                val config = JSONObject().put("temperature", 0.2)
                if (json) config.put("responseMimeType", "application/json")
                if (think) config.put("thinkingConfig", JSONObject().put("thinkingLevel", "low"))
                val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts))).put("generationConfig", config)
                if (system != null) body.put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                try {
                    val r = Http.json("$BASE/models/$m:generateContent", headers, body, patience(most))
                    val first = r.optJSONArray("candidates")?.optJSONObject(0)
                    val c = first?.optJSONObject("content")?.optJSONArray("parts")
                    val text = if (c == null) "" else (0 until c.length()).joinToString("") { c.optJSONObject(it)?.takeIf { p -> !p.optBoolean("thought") }?.optString("text").orEmpty() }
                    if (text.isBlank() && !silent) throw AiException(AiException.Kind.ANSWER, first?.optString("finishReason").orEmpty().ifBlank { r.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty() })
                    good = m
                    return text
                } catch (e: AiException) {
                    last = e
                    if (think && e.kind == AiException.Kind.SERVICE && "think" in e.detail.lowercase()) continue
                    // Unknown, crowded or silent model: the next one may answer. Anything else would fail everywhere.
                    if (e.kind !in listOf(AiException.Kind.SERVICE, AiException.Kind.BUSY, AiException.Kind.QUOTA, AiException.Kind.ANSWER, AiException.Kind.SLOW)) throw e
                    if (e.kind == AiException.Kind.BUSY && ++crowds >= 2 && others) throw e
                    break
                } catch (e: java.net.SocketTimeoutException) {
                    last = AiException(AiException.Kind.SLOW, m)
                    break
                }
            }
            if (good == m) good = null
        }
        throw last ?: AiException(AiException.Kind.SERVICE)
    }

    /** Names change every few months: when the known ones are gone, ask which exist. */
    private fun models(): List<String> {
        val known = listOfNotNull(good) + KNOWN
        if (listed == null && good == null) return known + MORE
        return (known + listed.orEmpty()).distinct()
    }

    override suspend fun summarise(audio: File, mime: String, prompt: String): CallSummary = io {
        val type = if (mime == "audio/mp4") "audio/m4a" else mime
        if (audio.length() < INLINE_MAX) {
            CallSummary.parse(generate(JSONArray().put(JSONObject().put("inline_data", JSONObject().put("mime_type", type).put("data", audio.base64()))).put(JSONObject().put("text", prompt)), null, true))
        } else {
            val (name, uri) = upload(audio, type)
            try {
                CallSummary.parse(generate(JSONArray().put(JSONObject().put("file_data", JSONObject().put("mime_type", type).put("file_uri", uri))).put(JSONObject().put("text", prompt)), null, true))
            } finally { runCatching { Http.send("DELETE", "$BASE/$name", headers) } }
        }
    }

    /** Long calls go through a temporary file, deleted right after. */
    private suspend fun upload(f: File, type: String): Pair<String, String> {
        val start = JSONObject().put("file", JSONObject().put("display_name", "call")).toString().toByteArray()
        val url = Http.send(
            "POST", "https://generativelanguage.googleapis.com/upload/v1beta/files",
            headers + mapOf("X-Goog-Upload-Protocol" to "resumable", "X-Goog-Upload-Command" to "start", "X-Goog-Upload-Header-Content-Length" to f.length().toString(), "X-Goog-Upload-Header-Content-Type" to type),
            "application/json", start.size.toLong(), { it.write(start) }, patience(20_000),
        ).header("X-Goog-Upload-URL") ?: throw AiException(AiException.Kind.SERVICE, "upload")
        var file = Http.parse(Http.send("POST", url, mapOf("X-Goog-Upload-Offset" to "0", "X-Goog-Upload-Command" to "upload, finalize"), type, f.length(), { o -> f.inputStream().use { it.copyTo(o) } }, patience(300_000)).body).getJSONObject("file")
        var left = 60
        while (file.optString("state") == "PROCESSING" && left-- > 0) { delay(1_000); file = Http.parse(Http.send("GET", "$BASE/${file.getString("name")}", headers, timeoutMs = patience(20_000)).body) }
        return file.getString("name") to file.getString("uri")
    }

    override suspend fun transcribe(wav: ByteArray, ear: Ear): Written = io {
        val said = generate(
            JSONArray().put(JSONObject().put("inline_data", JSONObject().put("mime_type", "audio/wav").put("data", Base64.encodeToString(wav, Base64.NO_WRAP))))
                .put(JSONObject().put("text", Prompts.write(ear))),
            null, false, 20_000, silent = true,
        ).trim()
        // "en: Hello", as asked when several languages are possible.
        val tag = TAG.find(said)?.takeIf { ear.free && Tongue.code(it.groupValues[1]) != null }
        if (tag == null) Written(said) else Written(said.substring(tag.value.length).trim(), tag.groupValues[1])
    }

    /** Listens and answers in one request: half the wait of writing the words down first. */
    override suspend fun reply(history: List<Pair<String, String>>, wav: ByteArray, ear: Ear, usable: (String) -> Boolean): Reply = io {
        val turns = JSONArray()
        fun turn(role: String, part: JSONObject) = turns.put(JSONObject().put("role", role).put("parts", JSONArray().put(part)))
        val talk = history.filter { it.first != "system" && it.second.isNotBlank() }
        if (talk.firstOrNull()?.first == "assistant") turn("user", JSONObject().put("text", "(The phone rings. You answer.)"))
        talk.forEach { (r, t) -> turn(if (r == "assistant") "model" else "user", JSONObject().put("text", t)) }
        turn("user", JSONObject().put("inlineData", JSONObject().put("mimeType", "audio/wav").put("data", Base64.encodeToString(wav, Base64.NO_WRAP))))
        val system = history.filter { it.first == "system" }.joinToString("\n") { it.second } + "\nThe caller's words come as sound. Add \"heard\" first in your object: exactly what they said, or empty if nobody speaks; and \"spoken\": the two-letter code of the language they said it in. " + Prompts.tongue(ear)
        val config = JSONObject().put("temperature", 0.6).put("responseMimeType", "application/json")
        var last: AiException? = null
        for ((m, level) in QUICK.sortedByDescending { it.first == quick }) try {
            val body = JSONObject().put("contents", turns).put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                .put("generationConfig", JSONObject(config.toString()).put("thinkingConfig", JSONObject().put("thinkingLevel", level)))
            val c = Http.json("$BASE/models/$m:generateContent", headers, body, patience(12_000)).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: throw AiException(AiException.Kind.ANSWER)
            val r = Reply.parse((0 until c.length()).joinToString("") { c.optJSONObject(it)?.takeIf { p -> !p.optBoolean("thought") }?.optString("text").orEmpty() }, null)
            quick = m
            return@io if (usable(r.heard)) r else Reply("")
        } catch (e: AiException) {
            last = e
            if (quick == m) quick = null
            if (e.kind == AiException.Kind.KEY || e.kind == AiException.Kind.NETWORK || e.kind == AiException.Kind.REGION || e.kind == AiException.Kind.BUSY && others) throw e
        } catch (e: java.net.SocketTimeoutException) { last = AiException(AiException.Kind.SLOW, m) }
        throw last ?: AiException(AiException.Kind.SERVICE)
    }

    override suspend fun chat(messages: List<Pair<String, String>>, json: Boolean): String = io {
        val system = messages.filter { it.first == "system" }.joinToString("\n") { it.second }
        val talk = messages.filter { it.first != "system" }.joinToString("\n") { (r, t) -> (if (r == "assistant") "You: " else "") + t }
        generate(JSONArray().put(JSONObject().put("text", talk)), system.ifBlank { null }, json)
    }

    override suspend fun test(): String = io {
        // Which models this key may use: free, and it survives the day the names below are gone.
        runCatching {
            val r = Http.parse(Http.send("GET", "$BASE/models?pageSize=200", headers, timeoutMs = patience(15_000)).body).optJSONArray("models")
            listed = (0 until (r?.length() ?: 0)).mapNotNull { r?.optJSONObject(it) }
                .filter { m -> m.optJSONArray("supportedGenerationMethods")?.toString()?.contains("generateContent") == true }.map { it.optString("name").removePrefix("models/") }
                .filter { it.contains("flash") && listOf("live", "image", "tts", "audio", "preview").none { x -> x in it } }.sortedDescending()
        }.onFailure { if (it is AiException && it.kind != AiException.Kind.SERVICE) throw it }
        generate(JSONArray().put(JSONObject().put("text", "Answer with the single word: ok")), null, false, 20_000)
        good.orEmpty()
    }

    override suspend fun speak(text: String, voice: String, give: suspend (ByteArray, Int) -> Unit): Boolean = io {
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text))))).put(
            "generationConfig",
            JSONObject().put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice)))),
        )
        var last: AiException? = null
        for (m in (listOfNotNull(spoke) + VOICES).distinct()) {
            var any = false
            try {
                val e = Http.Events("$BASE/models/$m:streamGenerateContent?alt=sse", headers, body, patience(12_000))
                coroutineScope {
                    // Nobody waits any more: the line is cut at once, whatever it was about to say.
                    val guard = launch(start = CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { e.close() } }
                    try {
                        e.open()
                        var odd = ByteArray(0)
                        while (true) {
                            val parts = (e.next() ?: break).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: continue
                            for (i in 0 until parts.length()) {
                                val d = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                                val rate = d.optString("mimeType").substringAfter("rate=", "24000").takeWhile { it.isDigit() }.toIntOrNull() ?: 24_000
                                // Half a sample at the end of a piece belongs to the next one.
                                val b = odd + Base64.decode(d.optString("data"), Base64.DEFAULT)
                                odd = if (b.size % 2 == 0) ByteArray(0) else b.copyOfRange(b.size - 1, b.size)
                                if (b.size < 2) continue
                                any = true
                                give(b.copyOf(b.size / 2 * 2), rate)
                            }
                        }
                    } finally { guard.cancel() }
                }
                if (any) { spoke = m; return@io true }
            } catch (t: java.io.IOException) {
                currentCoroutineContext().ensureActive()
                // Half a sentence was heard: it is not begun again in another voice.
                if (any) return@io true
                val e = AiException.of(t)
                last = e
                if (spoke == m) spoke = null
                if (e.kind == AiException.Kind.KEY || e.kind == AiException.Kind.REGION || e.kind == AiException.Kind.NETWORK) throw e
            }
        }
        last?.let { throw it }
        false
    }

    companion object {
        const val BASE = "https://generativelanguage.googleapis.com/v1beta"
        val TAG = Regex("^([a-z]{2}):\\s*")
        private const val INLINE_MAX = 13_000_000L
        private val KNOWN = listOf("gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite")
        /** For a conversation: those that answer first, with the least thinking each allows. */
        private val QUICK = listOf("gemini-3.6-flash" to "minimal", "gemini-3.5-flash-lite" to "minimal", "gemini-3.8-flash" to "low")
        @Volatile private var quick: String? = null
        private val MORE = listOf("gemini-flash-latest", "gemini-flash-lite-latest")
        private val VOICES = listOf("gemini-3.8-flash-lite-tts", "gemini-3.8-flash-tts", "gemini-3.1-flash-tts-preview")
        /** The one that answered last: asked first. */
        @Volatile private var spoke: String? = null
        @Volatile private var good: String? = null
        @Volatile private var listed: List<String>? = null
    }
}

/** Services that speak the OpenAI dialect: speech to text first, then a text model. */
abstract class TwoSteps : AiClient {
    protected abstract suspend fun listen(audio: ByteArray, name: String, mime: String, ear: Ear?): Written

    override suspend fun summarise(audio: File, mime: String, prompt: String): CallSummary = io {
        if (audio.length() > 25_000_000) throw AiException(AiException.Kind.SIZE)
        val text = listen(audio.readBytes(), if (mime == "audio/wav") "call.wav" else "call.m4a", if (mime == "audio/mp4") "audio/m4a" else mime, null).text
        if (text.isBlank()) throw AiException(AiException.Kind.SILENCE)
        CallSummary.parse(chat(listOf("system" to prompt, "user" to "Raw transcript, voices not separated:\n$text"), true))
    }

    override suspend fun transcribe(wav: ByteArray, ear: Ear): Written = io {
        val w = listen(wav, "speech.wav", "audio/wav", ear)
        if (ear.doubts(w)) listen(wav, "speech.wav", "audio/wav", ear.copy(free = false)) else w
    }

    /** Whisper's own answer, wherever it runs: its doubts tell speech from noise. */
    protected fun written(r: JSONObject, language: String?): Written {
        val s = r.optJSONArray("segments")
        val p = (0 until (s?.length() ?: 0)).mapNotNull { s?.optJSONObject(it) }.map { Piece(it.optString("text"), it.optDouble("avg_logprob", 0.0), it.optDouble("no_speech_prob", 0.0), it.optDouble("compression_ratio", 1.0)) }
        return if (p.isEmpty()) Written(r.optString("text").trim(), language) else Written(Recogniser.clean(p), language, Recogniser.sure(p))
    }

    protected suspend fun completion(url: String, headers: Map<String, String>, model: String, messages: List<Pair<String, String>>, json: Boolean): String {
        val body = JSONObject().put("model", model).put("temperature", 0.2)
            .put("messages", JSONArray(messages.map { (r, t) -> JSONObject().put("role", r).put("content", t) }))
        // These think before they answer, and somebody is waiting.
        if ("gpt-oss" in model) body.put("reasoning_effort", "low")
        if ("qwen3" in model) body.put("reasoning_effort", "none").put("reasoning_format", "hidden")
        if (json) body.put("response_format", JSONObject().put("type", "json_object"))
        return Http.json(url, headers, body, patience(45_000)).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content")?.takeIf { it.isNotBlank() }
            ?: throw AiException(AiException.Kind.ANSWER)
    }
}

class Groq(key: String) : TwoSteps() {
    private val headers = mapOf("Authorization" to "Bearer $key")
    private val models = listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b", "qwen/qwen3.8-27b")
    /** The one that errs least, then the other: each has its own free requests, few of them. */
    private val ears = listOf("whisper-large-v3", "whisper-large-v3-turbo")

    override suspend fun listen(audio: ByteArray, name: String, mime: String, ear: Ear?): Written {
        var last: AiException? = null
        for (m in ears) try {
            val r = Http.form(
                "$BASE/audio/transcriptions", headers,
                buildMap { put("model", m); put("response_format", "verbose_json"); put("temperature", "0"); if (ear != null && !ear.free) put("language", ear.language); if (ear != null && ear.hint.isNotBlank()) put("prompt", ear.hint) },
                name, mime, audio, patience(60_000),
            )
            return written(r, r.optString("language").ifBlank { null })
        } catch (e: AiException) { last = e; if (e.kind == AiException.Kind.KEY || e.kind == AiException.Kind.NETWORK || e.kind == AiException.Kind.SLOW) throw e }
        throw last ?: AiException(AiException.Kind.SERVICE)
    }

    override suspend fun chat(messages: List<Pair<String, String>>, json: Boolean): String = io {
        var last: AiException? = null
        for (m in models) try { return@io completion("$BASE/chat/completions", headers, m, messages, json) } catch (e: AiException) { last = e; if (e.kind == AiException.Kind.KEY || e.kind == AiException.Kind.NETWORK) throw e }
        throw last ?: AiException(AiException.Kind.SERVICE)
    }

    override suspend fun test(): String = io { chat(listOf("user" to "Answer with the single word: ok"), false); models.first() }

    private companion object { const val BASE = "https://api.groq.com/openai/v1" }
}

/** Mistral, in Europe. */
class Mistral(key: String) : TwoSteps() {
    private val headers = mapOf("Authorization" to "Bearer $key")
    private val models = listOf("mistral-small-latest", "ministral-8b-latest")

    override suspend fun listen(audio: ByteArray, name: String, mime: String, ear: Ear?): Written =
        Http.form("$BASE/audio/transcriptions", headers, buildMap { put("model", "voxtral-mini-latest"); if (ear != null && !ear.free) put("language", ear.language) }, name, mime, audio, patience(60_000))
            .let { Written(it.optString("text").trim(), it.optString("language").takeIf { l -> l.isNotBlank() && l != "null" }) }

    override suspend fun chat(messages: List<Pair<String, String>>, json: Boolean): String = io {
        var last: AiException? = null
        for (m in models) try { return@io completion("$BASE/chat/completions", headers, m, messages, json) } catch (e: AiException) { last = e; if (e.kind == AiException.Kind.KEY || e.kind == AiException.Kind.NETWORK) throw e }
        throw last ?: AiException(AiException.Kind.SERVICE)
    }

    override suspend fun test(): String = io { chat(listOf("user" to "Answer with the single word: ok"), false); models.first() }

    private companion object { const val BASE = "https://api.mistral.ai/v1" }
}

class Cloudflare(private val account: String, token: String) : TwoSteps() {
    private val headers = mapOf("Authorization" to "Bearer $token")
    private val base get() = "https://api.cloudflare.com/client/v4/accounts/$account/ai"
    private val models = listOf("@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/openai/gpt-oss-20b")

    override suspend fun listen(audio: ByteArray, name: String, mime: String, ear: Ear?): Written {
        val body = JSONObject().put("audio", Base64.encodeToString(audio, Base64.NO_WRAP))
        if (ear != null && !ear.free) body.put("language", ear.language)
        if (ear != null && ear.hint.isNotBlank()) body.put("initial_prompt", ear.hint)
        val r = Http.json("$base/run/@cf/openai/whisper-large-v3-turbo", headers, body, patience(60_000)).optJSONObject("result") ?: return Written("")
        return written(r, r.optJSONObject("transcription_info")?.optString("language")?.ifBlank { null })
    }

    override suspend fun chat(messages: List<Pair<String, String>>, json: Boolean): String = io {
        var last: AiException? = null
        for (m in models) try { return@io completion("$base/v1/chat/completions", headers, m, messages, json) } catch (e: AiException) { last = e; if (e.kind == AiException.Kind.KEY || e.kind == AiException.Kind.NETWORK) throw e }
        throw last ?: AiException(AiException.Kind.SERVICE)
    }

    override suspend fun test(): String = io { completion("$base/v1/chat/completions", headers, models.last(), listOf("user" to "Answer with the word ok."), false); models.first() }
}
