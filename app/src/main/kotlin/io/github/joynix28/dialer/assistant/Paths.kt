// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

/** What the person on the line says they hear. */
enum class Heard { ASSISTANT, BOTH, NOTHING }

/**
 * One way to speak in a call, and what keeps the microphone of the phone out of it, see CallBridge.
 *
 * @param device the driver switches the microphone itself off. @param usual the ordinary mute of a call.
 */
internal data class Path(val route: Int, val device: Boolean, val usual: Boolean) {
    val code: Int get() = route + (if (device) 10 else 0) + if (usual) 100 else 0
    /** This one shuts the microphone at least as firmly as [o]. */
    fun covers(o: Path) = (device || !o.device) && (usual || !o.usual)

    companion object {
        fun of(code: Int) = Path(code % 10, code % 100 >= 10, code >= 100)
    }
}

/**
 * Which way to try next. The firmest lock comes first: the caller must hear the assistant alone. Phones
 * where a lock also silences the assistant get a lighter one. Pure code.
 */
internal object Paths {
    private val all: List<Path> = (0..3).flatMap { r ->
        // Outside of Android's own redirection only the usual mute is known to hold.
        listOfNotNull(Path(r, true, true), Path(r, true, false).takeIf { r < 2 }, Path(r, false, true))
    }

    /** @param start remembered from another call. @param said what each way tried so far gave; null: the phone refused it. */
    fun next(start: Int?, said: Map<Path, Heard?>): Path? {
        val first = start?.let { Path.of(it) }?.takeIf { it in all }
        val order = if (first == null) all else listOf(first) + all.filter { it.route == first.route } + all
        return order.distinct().firstOrNull { p ->
            p !in said && said.none { (q, h) ->
                q.route == p.route && when (h) {
                    // This route does not open at all.
                    null -> true
                    Heard.BOTH -> q.covers(p)
                    Heard.NOTHING -> p.covers(q)
                    Heard.ASSISTANT -> false
                }
            }
        }
    }

    /** Nothing keeps the microphone out: the best of those where the assistant was heard at least. */
    fun fallback(said: Map<Path, Heard?>): Path? = said.entries.firstOrNull { it.value == Heard.BOTH }?.key
}
