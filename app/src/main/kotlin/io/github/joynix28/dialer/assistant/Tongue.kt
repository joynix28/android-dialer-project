// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import io.github.joynix28.dialer.ai.Ear
import io.github.joynix28.dialer.core.Languages
import java.util.Locale

/**
 * Which language the person on the line speaks. "J'ai pas compris", said in one second over a telephone
 * line, sounds like Spanish to a recogniser that has to guess: it is told the language instead, and only
 * a sentence long enough to be sure of may change it. Pure code.
 *
 * @param own the one to begin with. @param known those the user expects: two clear seconds are enough for
 * them. @param strict the user named them: no other is believed.
 */
internal class Tongue(own: String, known: List<String> = emptyList(), private val strict: Boolean = false) {
    private val known = (listOf(own) + known).distinct()
    @Volatile var now: String = own
        private set

    /** May the service find the language by itself in a sound of this length? With several expected, sooner. */
    fun free(ms: Int): Boolean = if (known.size > 1 || now !in known) ms >= SHORT_MS else !strict && ms >= LONG_MS

    fun ear(ms: Int, hint: String) = Ear(now, free(ms), hint, if (strict || ms < LONG_MS) known else emptyList(), known)

    /** @param sure from the service: mean log probability of the words, null when it does not say. */
    fun saw(language: String?, ms: Int, sure: Double?) {
        val l = code(language) ?: return
        if (l == now || sure != null && sure <= DOUBT) return
        if (if (l in known) ms >= SHORT_MS else !strict && ms >= LONG_MS) now = l
    }

    /** The user says so. */
    fun set(l: String) { now = l }

    companion object {
        const val LONG_MS = 6_000
        const val SHORT_MS = 2_000
        const val DOUBT = -0.55
        private val names by lazy { Locale.getISOLanguages().associateBy { Locale.forLanguageTag(it).getDisplayLanguage(Locale.ENGLISH).lowercase() } }

        /** "French", "french", "fr" or "fr-FR", according to the service. */
        fun code(language: String?): String? {
            val l = language?.trim()?.lowercase()?.ifEmpty { null } ?: return null
            return (if (l.length == 2) l else if (l.length > 2 && l[2] in "-_") l.take(2) else names[l])?.let(Languages::code)
        }
    }
}

/** A piece of what a recogniser heard, with its own doubts. */
internal class Piece(val text: String, val sure: Double, val noSpeech: Double, val repeats: Double)

internal object Recogniser {
    /** Silence and noise come back as film credits or as the same words over and over: left out. */
    fun clean(pieces: List<Piece>): String = pieces.filterNot { it.noSpeech > 0.6 && it.sure < -0.7 || it.repeats > 2.6 || it.sure < -1.6 }.joinToString("") { it.text }.trim()

    fun sure(pieces: List<Piece>): Double? = pieces.filter { it.text.isNotBlank() }.takeIf { it.isNotEmpty() }?.let { l -> l.sumOf { it.sure } / l.size }

    /** Too long for its sound, or only the hint given back: nobody said that. */
    fun possible(text: String, ms: Int, hint: String): Boolean {
        val t = text.trim()
        if (t.count { it.isLetter() } < 2) return false
        if (t.length > ms / 12 + 10) return false
        return !(t.length > 12 && hint.contains(t.trimEnd('.', '!', '?', ' '), ignoreCase = true))
    }
}
