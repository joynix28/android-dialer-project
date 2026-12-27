// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import android.util.Base64
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.ai.Prompts
import io.github.joynix28.dialer.core.Journal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Gemini Live: the sound goes both ways on one connection, the model answers within a second and
 * notices when it is interrupted.
 */
internal class LiveEngine(private val key: String, private val prompt: String) {

    private fun setup(model: String) = JSONObject().put(
        "setup",
        JSONObject().put("model", "models/$model")
            .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("AUDIO")).put("temperature", 0.4))
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt))))
            .put("tools", JSONArray().put(JSONObject().put("functionDeclarations", JSONArray()
                .put(tool("end_call", "Hang up. Call it after having said goodbye.", null))
                .put(tool("report_urgent", "Alert the owner at once: danger, accident, health, or something that cannot wait.", "reason")))))
            .put("inputAudioTranscription", JSONObject()).put("outputAudioTranscription", JSONObject()),
    )

    private fun tool(name: String, text: String, arg: String?) = JSONObject().put("name", name).put("description", text).also { t ->
        if (arg != null) t.put("parameters", JSONObject().put("type", "OBJECT").put("properties", JSONObject().put(arg, JSONObject().put("type", "STRING"))).put("required", JSONArray().put(arg)))
    }

    /** @return true when the call is over, false when the connection was lost on the way. Throws when the service cannot be used, before anything was said. */
    suspend fun run(frames: ReceiveChannel<ShortArray>, stage: Stage): Boolean = withContext(Dispatchers.IO) {
        var ws: WebSocket? = null
        var why: Throwable? = null
        for (m in MODELS) {
            try {
                val w = WebSocket.connect("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent", mapOf("x-goog-api-key" to key))
                w.send(setup(m).toString())
                w.patience(8_000)
                val first = try { w.read() } catch (e: IOException) { w.close(); throw e }
                if (first != null && JSONObject(first).has("setupComplete")) { w.patience(0); ws = w; break }
                w.close()
                why = IOException(first?.take(200))
            } catch (e: IOException) { why = e }
            Journal.add("assistant", "$m: ${why.message}")
        }
        val w = ws ?: throw why ?: IOException("live")
        var lost = false
        try {
            coroutineScope {
                val reader = launch { runInterruptible { while (true) { val t = w.read() ?: break; message(JSONObject(t), w, stage) } } }
                try {
                    // 100 ms at a time: a good balance between delay and overhead.
                    val pack = ArrayList<ShortArray>(5)
                    for (f in frames) {
                        pack += f
                        if (pack.size < 5) continue
                        val all = ShortArray(pack.sumOf { it.size }).also { o -> var i = 0; pack.forEach { p -> p.copyInto(o, i); i += p.size } }
                        pack.clear()
                        if (w.closed) { lost = true; break }
                        w.send(JSONObject().put("realtimeInput", JSONObject().put("audio", JSONObject().put("mimeType", "audio/pcm;rate=${Bridge.RATE}").put("data", Base64.encodeToString(Pcm.bytes(all), Base64.NO_WRAP)))).toString())
                    }
                } finally {
                    // Also frees the reader, which no cancellation can take out of a socket.
                    w.close()
                }
                reader.cancel()
            }
        } catch (e: IOException) { lost = true; Journal.add("assistant", "live connection lost: ${e.message}") } finally { w.close() }
        !lost
    }

    private fun message(m: JSONObject, w: WebSocket, stage: Stage) {
        m.optJSONObject("serverContent")?.let { c ->
            if (c.optBoolean("interrupted")) stage.interrupted()
            c.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let { stage.heard(it, false) }
            c.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let { stage.told(it, false) }
            c.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { p ->
                for (i in 0 until p.length()) {
                    val d = p.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                    val rate = d.optString("mimeType").substringAfter("rate=", "24000").takeWhile { it.isDigit() }.toIntOrNull() ?: 24_000
                    stage.play(Pcm.shorts(Base64.decode(d.optString("data"), Base64.DEFAULT)), rate)
                }
            }
            if (c.optBoolean("turnComplete")) stage.told("", true)
        }
        m.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { calls ->
            val answers = JSONArray()
            for (i in 0 until calls.length()) {
                val f = calls.optJSONObject(i) ?: continue
                when (f.optString("name")) {
                    "end_call" -> stage.end()
                    "report_urgent" -> stage.urgent(f.optJSONObject("args")?.optString("reason").orEmpty())
                }
                answers.put(JSONObject().put("id", f.optString("id")).put("name", f.optString("name")).put("response", JSONObject().put("result", "ok")))
            }
            w.send(JSONObject().put("toolResponse", JSONObject().put("functionResponses", answers)).toString())
        }
    }

    private companion object { val MODELS = listOf("gemini-3.8-live", "gemini-3.1-flash-live-preview") }
}

/** Sentence by sentence, with any service: speech to text, a short answer, then the phone's own voice. */
internal class StepEngine(private val client: AiClient, prompt: String, past: List<Pair<String, String>>, private val language: String) {
    private val history = ArrayList(listOf("system" to prompt + "\n" + Prompts.STEP_SHAPE) + past)
    private var failures = 0

    suspend fun run(frames: ReceiveChannel<ShortArray>, stage: Stage) {
        val cutter = SpeechCutter(Bridge.RATE)
        for (f in frames) {
            val said = cutter.add(f)
            // Half a second of voice over ours: the caller wants to speak.
            if (cutter.speaking && stage.speaking) stage.interrupted()
            if (said == null) continue
            stage.thinking()
            val done = runCatching { answer(said, stage) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            if (done.getOrDefault(false)) return
            if (done.isFailure && ++failures >= 3) throw done.exceptionOrNull()!!
            if (done.isSuccess) failures = 0
        }
    }

    /** @return true when the conversation is over. */
    private suspend fun answer(said: ShortArray, stage: Stage): Boolean {
        val text = client.transcribe(Pcm.wav(said, Bridge.RATE), language.takeIf { history.size < 4 })
        // Speech recognisers fill silence with film credits: too short to be a sentence, too long for its sound.
        if (text.count { it.isLetter() } < 2 || text.length > said.size / (Bridge.RATE / 1000) / 12) return false
        stage.heard(text, true)
        history += "user" to text
        val raw = client.chat(history, true)
        val o = JSONObject(raw.substring(raw.indexOf('{').coerceAtLeast(0), raw.lastIndexOf('}') + 1))
        val say = o.optString("say").trim()
        history += "assistant" to say
        if (o.optBoolean("urgent")) stage.urgent(o.optString("reason").ifBlank { text })
        if (say.isNotEmpty()) { stage.told(say, true); stage.voice(say)?.let { stage.play(it.first, it.second) } }
        if (o.optBoolean("end")) { stage.end(); return true }
        return false
    }
}
