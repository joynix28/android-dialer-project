// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** Short sounds of the assistant itself. Pure code. */
internal object Tones {
    /** "I heard you, I am thinking": two soft notes going up. */
    fun thinking(rate: Int): ShortArray = note(rate, 587.0, 95, 0.17) + ShortArray(rate / 40) + note(rate, 784.0, 130, 0.17)
    /** "Still thinking": one of them, fainter. */
    fun still(rate: Int): ShortArray = note(rate, 587.0, 120, 0.11)

    private fun note(rate: Int, hz: Double, ms: Int, level: Double): ShortArray {
        val n = rate * ms / 1000
        val fade = rate / 60.0
        return ShortArray(n) { i -> (sin(2 * PI * hz * i / rate) * level * 32767 * min(1.0, min(i, n - i) / fade)).toInt().toShort() }
    }
}

/**
 * Decides when the assistant may hang up. Models like to be done with a call: they thank and say
 * goodbye after one answer. The line stays open until the caller has had a chance to say more. Pure code.
 */
internal class Farewell {
    private var askedAt = -1

    /** @param turns how many times the caller has spoken. @param last their last words. @param sales somebody selling something. */
    fun mayEnd(turns: Int, last: String, sales: Boolean): Boolean {
        if (sales || said(last)) return true
        if (askedAt in 0 until turns) return true
        askedAt = turns
        return false
    }

    companion object {
        private val BYE = Regex(
            "au revoir|bonne (journ[ée]e|soir[ée]e|fin de)|[àa] bient[ôo]t|[àa] plus tard|c'est tout\\b|rien d'autre|\\b(good ?)?bye\\b|that's all|have a (good|nice)|adi[óo]s|hasta (luego|pronto)|eso es todo|" +
                "tsch(ü|ue)ss|auf wieder(h[öo]ren|sehen)|das (war|ist) alles|arrivederci|\\bciao\\b|[èe] tutto|\\btchau\\b|\\badeus\\b|[ée] tudo\\b|مع السلامة|إلى اللقاء|هذا كل شيء",
            RegexOption.IGNORE_CASE,
        )

        fun said(text: String): Boolean = BYE.containsMatchIn(text.replace('’', '\''))

        /** What was said before the goodbye that comes too early. */
        fun without(text: String): String = split(text).filterNot { said(it) }.joinToString(" ")

        private fun split(text: String) = text.trim().split(Regex("(?<=[.!?…؟])\\s+")).filter { it.isNotBlank() }

        /** One at a time: the first can be heard while the next is still being made. */
        fun sentences(text: String): List<String> {
            val out = ArrayList<String>()
            for (p in split(text)) {
                // "M." or "Oui." alone would leave a hole in the voice.
                if (out.isNotEmpty() && out.last().length < 12) out[out.lastIndex] = out.last() + " " + p else out += p
            }
            return out
        }
    }
}
