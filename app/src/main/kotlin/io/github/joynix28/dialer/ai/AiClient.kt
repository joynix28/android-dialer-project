// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ai

import android.util.Base64
import android.util.Base64OutputStream
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.AiProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** What the app needs from a service, whichever the user chose. */
interface AiClient {
    /** The sound of a call, turned into a summary with its transcript. */
    suspend fun summarise(audio: File, mime: String, prompt: String): CallSummary
    /** A few seconds of speech. @param language "fr", or null to let the service recognise it. */
    suspend fun transcribe(wav: ByteArray, language: String?): String
    /** @param messages pairs of role ("system", "user", "assistant") and text. @param json the answer must be one JSON object. */
    suspend fun chat(messages: List<Pair<String, String>>, json: Boolean): String
    /** Cheapest request that proves the key works. @return model used. */
    suspend fun test(): String

    companion object {
        /** Null when nothing is chosen or its key is missing. */
        fun current(p: AiProvider = Graph.settings.aiProvider.value): AiClient? {
            val k = Graph.keys
            return when (p) {
                AiProvider.NONE -> null
                AiProvider.GEMINI -> k.get(Keys.Name.GEMINI)?.let { Gemini(it) }
                AiProvider.GROQ -> k.get(Keys.Name.GROQ)?.let { Groq(it) }
                AiProvider.CLOUDFLARE -> k.get(Keys.Name.CLOUDFLARE_ACCOUNT)?.let { a -> k.get(Keys.Name.CLOUDFLARE_TOKEN)?.let { Cloudflare(a, it) } }
            }
        }

        fun ready(p: AiProvider, known: Set<Keys.Name>): Boolean = when (p) {
            AiProvider.NONE -> false
            AiProvider.GEMINI -> Keys.Name.GEMINI in known
            AiProvider.GROQ -> Keys.Name.GROQ in known
            AiProvider.CLOUDFLARE -> Keys.Name.CLOUDFLARE_ACCOUNT in known && Keys.Name.CLOUDFLARE_TOKEN in known
        }
    }
}

private suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { try { block() } catch (t: java.io.IOException) { throw AiException.of(t) } catch (t: org.json.JSONException) { throw AiException.of(t) } }

private fun File.base64(): String = java.io.ByteArrayOutputStream((length() * 4 / 3 + 8).toInt()).also { o -> Base64OutputStream(o, Base64.NO_WRAP).use { b -> inputStream().use { it.copyTo(b) } } }.toString("US-ASCII")

/** Google Gemini: listens to the recording itself, so it also tells the voices apart. */
class Gemini(private val key: String) : AiClient {
    private val headers = mapOf("x-goog-api-key" to key)

    private suspend fun generate(parts: JSONArray, system: String? = null, json: Boolean): String {
        val config = JSONObject().put("temperature", 0.2)
        if (json) config.put("responseMimeType", "application/json")
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts))).put("generationConfig", config)
        if (system != null) body.put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
        var last: AiException? = null
        for (m in models()) {
            try {
                val r = Http.json("$BASE/models/$m:generateContent", headers, body)
                val c = r.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: throw AiException(AiException.Kind.ANSWER, r.optJSONObject("promptFeedback")?.toString().orEmpty())
                good = m
                return (0 until c.length()).joinToString("") { c.optJSONObject(it)?.takeIf { p -> !p.optBoolean("thought") }?.optString("text").orEmpty() }
            } catch (e: AiException) {
                last = e
                // Unknown or crowded model: the next one may answer. Anything else would fail everywhere.
                if (e.kind != AiException.Kind.SERVICE && e.kind != AiException.Kind.QUOTA) throw e
            }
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
            "application/json", start.size.toLong(), { it.write(start) },
        ).header("X-Goog-Upload-URL") ?: throw AiException(AiException.Kind.SERVICE, "upload")
        var file = Http.parse(Http.send("POST", url, mapOf("X-Goog-Upload-Offset" to "0", "X-Goog-Upload-Command" to "upload, finalize"), type, f.length(), { o -> f.inputStream().use { it.copyTo(o) } }, 300_000).body).getJSONObject("file")
        var left = 60
        while (file.optString("state") == "PROCESSING" && left-- > 0) { delay(2_000); file = Http.parse(Http.send("GET", "$BASE/${file.getString("name")}", headers).body) }
        return file.getString("name") to file.getString("uri")
    }

    override suspend fun transcribe(wav: ByteArray, language: String?): String = io {
        generate(
            JSONArray().put(JSONObject().put("inline_data", JSONObject().put("mime_type", "audio/wav").put("data", Base64.encodeToString(wav, Base64.NO_WRAP))))
                .put(JSONObject().put("text", "Write exactly what is said, in the language spoken, without any comment. Empty answer if nobody speaks.")), null, false,
        ).trim()
    }

    override suspend fun chat(messages: List<Pair<String, String>>, json: Boolean): String = io {
        val system = messages.filter { it.first == "system" }.joinToString("\n") { it.second }
        val talk = messages.filter { it.first != "system" }.joinToString("\n") { (r, t) -> (if (r == "assistant") "You: " else "") + t }
        generate(JSONArray().put(JSONObject().put("text", talk)), system.ifBlank { null }, json)
    }

    override suspend fun test(): String = io {
        // Lists the models the key can use: free, and it proves the key.
        val r = Http.parse(Http.send("GET", "$BASE/models?pageSize=200", headers).body).optJSONArray("models")
        val names = (0 until (r?.length() ?: 0)).mapNotNull { r?.optJSONObject(it) }
            .filter { m -> m.optJSONArray("supportedGenerationMethods")?.toString()?.contains("generateContent") == true }.map { it.optString("name").removePrefix("models/") }
        listed = names.filter { it.contains("flash") && !it.contains("live") && !it.contains("image") && !it.contains("tts") && !it.contains("audio") }.sortedDescending()
        (KNOWN.firstOrNull { it in names } ?: listed?.firstOrNull() ?: throw AiException(AiException.Kind.SERVICE, "models")).also { good = it }
    }

    companion object {
        const val BASE = "https://generativelanguage.googleapis.com/v1beta"
        private const val INLINE_MAX = 13_000_000L
        private val KNOWN = listOf("gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite")
        private val MORE = listOf("gemini-flash-latest", "gemini-flash-lite-latest")
        @Volatile private var good: String? = null
        @Volatile private var listed: List<String>? = null
    }
}

/** Services that speak the OpenAI dialect: speech to text first, then a text model. */
abstract class TwoSteps : AiClient {
    protected abstract suspend fun listen(audio: ByteArray, name: String, mime: String, language: String?): String

    override suspend fun summarise(audio: File, mime: String, prompt: String): CallSummary = io {
        if (audio.length() > 25_000_000) throw AiException(AiException.Kind.SIZE)
        val text = listen(audio.readBytes(), if (mime == "audio/wav") "call.wav" else "call.m4a", if (mime == "audio/mp4") "audio/m4a" else mime, null)
        if (text.isBlank()) throw AiException(AiException.Kind.ANSWER, "silence")
        CallSummary.parse(chat(listOf("system" to prompt, "user" to "Raw transcript, voices not separated:\n$text"), true))
    }

    override suspend fun transcribe(wav: ByteArray, language: String?): String = io { listen(wav, "speech.wav", "audio/wav", language) }

    protected fun completion(url: String, headers: Map<String, String>, model: String, messages: List<Pair<String, String>>, json: Boolean): String {
        val body = JSONObject().put("model", model).put("temperature", 0.2)
            .put("messages", JSONArray(messages.map { (r, t) -> JSONObject().put("role", r).put("content", t) }))
        if (json) body.put("response_format", JSONObject().put("type", "json_object"))
        return Http.json(url, headers, body).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content")?.takeIf { it.isNotBlank() }
            ?: throw AiException(AiException.Kind.ANSWER)
    }
}

class Groq(key: String) : TwoSteps() {
    private val headers = mapOf("Authorization" to "Bearer $key")
    private val models = listOf("openai/gpt-oss-120b", "openai/gpt-oss-20b", "llama-3.3-70b-versatile")

    override suspend fun listen(audio: ByteArray, name: String, mime: String, language: String?): String =
        Http.form("$BASE/audio/transcriptions", headers, buildMap { put("model", "whisper-large-v3-turbo"); put("response_format", "json"); if (language != null) put("language", language) }, name, mime, audio).optString("text").trim()

    override suspend fun chat(messages: List<Pair<String, String>>, json: Boolean): String = io {
        var last: AiException? = null
        for (m in models) try { return@io completion("$BASE/chat/completions", headers, m, messages, json) } catch (e: AiException) { last = e; if (e.kind == AiException.Kind.KEY || e.kind == AiException.Kind.NETWORK) throw e }
        throw last ?: AiException(AiException.Kind.SERVICE)
    }

    override suspend fun test(): String = io { Http.send("GET", "$BASE/models", headers); models.first() }

    private companion object { const val BASE = "https://api.groq.com/openai/v1" }
}

class Cloudflare(private val account: String, token: String) : TwoSteps() {
    private val headers = mapOf("Authorization" to "Bearer $token")
    private val base get() = "https://api.cloudflare.com/client/v4/accounts/$account/ai"
    private val models = listOf("@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/openai/gpt-oss-20b")

    override suspend fun listen(audio: ByteArray, name: String, mime: String, language: String?): String {
        val body = JSONObject().put("audio", Base64.encodeToString(audio, Base64.NO_WRAP))
        if (language != null) body.put("language", language)
        return Http.json("$base/run/@cf/openai/whisper-large-v3-turbo", headers, body).optJSONObject("result")?.optString("text").orEmpty().trim()
    }

    override suspend fun chat(messages: List<Pair<String, String>>, json: Boolean): String = io {
        var last: AiException? = null
        for (m in models) try { return@io completion("$base/v1/chat/completions", headers, m, messages, json) } catch (e: AiException) { last = e; if (e.kind == AiException.Kind.KEY || e.kind == AiException.Kind.NETWORK) throw e }
        throw last ?: AiException(AiException.Kind.SERVICE)
    }

    override suspend fun test(): String = io { completion("$base/v1/chat/completions", headers, models.last(), listOf("user" to "Answer with the word ok."), false); models.first() }
}
