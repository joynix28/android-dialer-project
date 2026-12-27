// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ai

import org.json.JSONArray
import org.json.JSONObject

/** One call in a few lines. Every field may be empty: nothing is invented to fill them. */
data class CallSummary(
    val title: String,
    val summary: String,
    val points: List<String> = emptyList(),
    /** What remains to be done, and by whom. */
    val actions: List<String> = emptyList(),
    val dates: List<Moment> = emptyList(),
    /** 0 ordinary, 1 worth a look, 2 urgent. */
    val importance: Int = 0,
    val transcript: List<Turn> = emptyList(),
) {
    /** @param start "2026-12-28T14:30" or "2026-12-28", empty when the call only said "next week". */
    data class Moment(val text: String, val start: String)
    data class Turn(val who: Who, val text: String)
    enum class Who { ME, OTHER, ASSISTANT, UNKNOWN }

    fun toJson(): JSONObject = JSONObject().put("title", title).put("summary", summary).put("points", JSONArray(points)).put("actions", JSONArray(actions))
        .put("dates", JSONArray(dates.map { JSONObject().put("text", it.text).put("start", it.start) })).put("importance", importance)
        .put("transcript", JSONArray(transcript.map { JSONObject().put("who", it.who.name.lowercase()).put("text", it.text) }))

    companion object {
        fun parse(raw: String): CallSummary {
            // Some models wrap their JSON in a sentence or in a code block.
            val from = raw.indexOf('{')
            val to = raw.lastIndexOf('}')
            if (from < 0 || to <= from) throw AiException(AiException.Kind.ANSWER, raw.take(120))
            val o = Http.parse(raw.substring(from, to + 1))
            fun texts(k: String) = o.optJSONArray(k).items { a, i -> a.optString(i) }.map { it.trim() }.filter { it.isNotEmpty() && it != "null" }
            return CallSummary(
                title = o.optString("title").trim().ifBlank { o.optString("summary").trim().take(48) }, summary = o.optString("summary").trim(), points = texts("points"), actions = texts("actions"),
                dates = o.optJSONArray("dates").items { a, i -> a.optJSONObject(i) }.filterNotNull().map { Moment(it.optString("text").trim(), it.optString("start").trim().takeIf { s -> date.matches(s) }.orEmpty()) }.filter { it.text.isNotEmpty() },
                importance = o.optInt("importance", 0).coerceIn(0, 2),
                transcript = o.optJSONArray("transcript").items { a, i -> a.optJSONObject(i) }.filterNotNull().map { t ->
                    Turn(Who.entries.firstOrNull { it.name.equals(t.optString("who"), true) } ?: Who.UNKNOWN, t.optString("text").trim())
                }.filter { it.text.isNotEmpty() },
            )
        }

        private val date = Regex("\\d{4}-\\d{2}-\\d{2}(T\\d{2}:\\d{2}(:\\d{2})?)?")
        private fun <T> JSONArray?.items(read: (JSONArray, Int) -> T): List<T> = if (this == null) emptyList() else (0 until length()).map { read(this, it) }
    }
}
