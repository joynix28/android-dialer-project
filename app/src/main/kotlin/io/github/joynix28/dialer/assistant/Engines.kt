// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import android.util.Base64
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.ai.Ear
import io.github.joynix28.dialer.ai.Prompts
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.system.Net
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Gemini Live: the sound goes both ways on one connection, the model answers within a second and
 * notices when it is interrupted.
 */
internal class LiveEngine(private val key: String, private val prompt: String, private val voice: String, private val pace: Int, private val language: String) {

    /** @param tuned with the pace the user chose; a model that does not know these words closes the connection. */
    private fun setup(model: String, tuned: Boolean) = JSONObject().put(
        "setup",
        JSONObject().put("model", "models/$model")
            .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("AUDIO")).put("temperature", 0.7)
                .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice)))))
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt))))
            .put("tools", JSONArray().put(JSONObject().put("functionDeclarations", JSONArray()
                .put(tool("end_call", "Hang up. Only after the caller said goodbye or that there is nothing else, or after refusing a sales call.", "why"))
                .put(tool("report_urgent", "Alert the owner at once: danger, accident, health, or something that cannot wait.", "reason")))))
            // Only a hint, and often ignored: see Scribe.
            .put("inputAudioTranscription", JSONObject().also { if (tuned) it.put("languageCodes", JSONArray().put(language)) }).put("outputAudioTranscription", JSONObject()).also {
            if (tuned) it.put("realtimeInputConfig", JSONObject().put("automaticActivityDetection", JSONObject().put("endOfSpeechSensitivity", "END_SENSITIVITY_LOW").put("prefixPaddingMs", 200).put("silenceDurationMs", pace)))
        },
    )

    private fun tool(name: String, text: String, arg: String?) = JSONObject().put("name", name).put("description", text).also { t ->
        if (arg != null) t.put("parameters", JSONObject().put("type", "OBJECT").put("properties", JSONObject().put(arg, JSONObject().put("type", "STRING"))).put("required", JSONArray().put(arg)))
    }

    /** @return true when the call is over, false when the connection was lost on the way. Throws when the service cannot be used, before anything was said. */
    suspend fun run(frames: ReceiveChannel<ShortArray>, stage: Stage): Boolean = withContext(Dispatchers.IO) {
        var ws: WebSocket? = null
        var why: Throwable? = null
        for ((m, tuned) in MODELS.flatMap { listOf(it to true, it to false) }.sortedByDescending { it == good }) {
            try {
                Net.check()
                val w = WebSocket.connect("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent", mapOf("x-goog-api-key" to key))
                w.send(setup(m, tuned).toString())
                w.patience(8_000)
                val first = try { w.read() } catch (e: IOException) { w.close(); throw e }
                if (first != null && JSONObject(first).has("setupComplete")) { w.patience(0); ws = w; good = m to tuned; break }
                w.close()
                why = IOException(first?.take(200))
            } catch (e: IOException) { why = e }
            Journal.add("assistant", "$m: ${why.message}")
        }
        val w = ws ?: throw why ?: IOException("live")
        var lost = false
        val done = try { Net.watch { w.close() } } catch (e: IOException) { w.close(); throw e }
        val ear = SpeechCutter(Bridge.RATE, pace)
        try {
            coroutineScope {
                val reader = launch { runInterruptible { while (true) { val t = w.read() ?: break; message(JSONObject(t), w, stage) } } }
                try {
                    // 100 ms at a time: a good balance between delay and overhead.
                    val pack = ArrayList<ShortArray>(5)
                    for (f in frames) {
                        // The service never says that it is thinking: the end of a sentence does.
                        val before = ear.speaking
                        if (ear.add(f) != null) stage.thinking() else if (ear.speaking && !before) stage.hearing()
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
        } catch (e: IOException) { lost = true; Journal.add("assistant", "live connection lost: ${e.message}") } finally { done(); w.close() }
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
                var result = "ok"
                when (f.optString("name")) {
                    "end_call" -> if (stage.mayEnd("sales" in f.optJSONObject("args")?.optString("why").orEmpty().lowercase())) stage.end() else result = "Not yet: the caller has not said goodbye. Ask whether there is anything else, then wait for the answer."
                    "report_urgent" -> stage.urgent(f.optJSONObject("args")?.optString("reason").orEmpty())
                }
                answers.put(JSONObject().put("id", f.optString("id")).put("name", f.optString("name")).put("response", JSONObject().put("result", result)))
            }
            w.send(JSONObject().put("toolResponse", JSONObject().put("functionResponses", answers)).toString())
        }
    }

    private companion object {
        val MODELS = listOf("gemini-3.8-live", "gemini-3.1-flash-live-preview")
        /** The door that opened last: tried first, the others cost the caller a silence. */
        @Volatile var good: Pair<String, Boolean>? = null
    }
}

/**
 * Sentence by sentence, with any service: listen, think, then the phone's own voice.
 *
 * It keeps listening while it thinks. A caller who goes on after a pause cancels the answer being
 * prepared, and both halves of the sentence are answered together: this is what lets the pause be short.
 */
internal class StepEngine(private val client: AiClient, prompt: String, past: List<Pair<String, String>>, private val tongue: Tongue, private val pace: Int) {
    private val history = ArrayList(listOf("system" to prompt + "\n" + Prompts.STEP_SHAPE) + past)
    private var failures = 0
    /** Said by the caller and not answered yet. */
    private var open = ShortArray(0)
    @Volatile private var over = false
    private companion object {
        /** Whoever talks for so long gets an answer, even if they go on. */
        const val LONG = 20 * Bridge.RATE
    }

    suspend fun run(frames: ReceiveChannel<ShortArray>, stage: Stage) = coroutineScope {
        val cutter = SpeechCutter(Bridge.RATE, pace)
        var work: Job? = null
        for (f in frames) {
            val before = cutter.speaking
            val said = cutter.add(f)
            if (over) { if (work?.isActive == true) continue else break }
            if (cutter.speaking) {
                if (!before) stage.hearing()
                // A third of a second of voice: they really mean to speak.
                if (cutter.voiceMs >= 320 && work?.isActive == true && !over && open.size < LONG) { work.cancel(); work = null }
                if (cutter.voiceMs >= 320 && stage.speaking && !over) stage.interrupted()
                continue
            }
            if (said != null) synchronized(this@StepEngine) { open = if (open.size + said.size > 2 * LONG) said else open + said }
            // A cough stopped the thinking: start again with what is still open.
            if (before && work?.isActive != true) {
                val sound = synchronized(this@StepEngine) { open }
                if (sound.isEmpty()) continue
                stage.thinking()
                work = launch { turn(sound, stage) }
            }
        }
        // The goodbye is still being said.
        if (over) work?.join() else work?.cancel()
    }

    private suspend fun turn(sound: ShortArray, stage: Stage) {
        val ms = sound.size / (Bridge.RATE / 1000)
        val hint = history.lastOrNull { it.first == "assistant" }?.second.orEmpty().takeLast(200)
        val r = try {
            client.reply(history.toList(), Pcm.wav(sound, Bridge.RATE), Ear(tongue.now, tongue.free(ms), hint)) { Recogniser.possible(it, ms, hint) }
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            Journal.add("assistant", "no answer: ${e.message}")
            if (++failures >= 3) throw e
            synchronized(this) { open = ShortArray(0) }
            stage.repeat()
            return
        }
        currentCoroutineContext().ensureActive()
        // From here on the words are answered.
        synchronized(this) { open = ShortArray(0) }
        failures = 0
        if (r.heard.isBlank()) { stage.idle(); return }
        tongue.saw(r.language, ms, r.sure)
        stage.heard(r.heard, true)
        history += "user" to r.heard
        if (r.urgent) stage.urgent(r.reason.ifBlank { r.heard })
        val leave = r.end && stage.mayEnd(r.sales)
        val say = if (r.end && !leave) listOf(Farewell.without(r.say), stage.anythingElse).filter { it.isNotBlank() }.joinToString(" ") else r.say
        if (leave) over = true
        if (say.isBlank()) { if (leave) stage.end() else stage.idle(); return }
        history += "assistant" to say
        stage.told(say, true)
        // The first sentence is heard while the next ones are being made.
        for (s in Farewell.sentences(say)) stage.voice(s)?.let { currentCoroutineContext().ensureActive(); stage.play(it.first, it.second) }
        if (leave) stage.end()
    }
}
