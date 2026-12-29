// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ai

import io.github.joynix28.dialer.assistant.Tongue

/**
 * How to listen to a sentence.
 * @param language "fr": the one expected. @param free long enough for the service to find out by itself. @param hint what was said just before.
 * @param only no other language is believed; empty: any. @param known those the user expects, the likeliest first.
 */
data class Ear(val language: String, val free: Boolean = false, val hint: String = "", val only: List<String> = emptyList(), val known: List<String> = emptyList()) {
    /** Not worth believing: most often the expected language, badly heard. */
    fun doubts(w: Written): Boolean {
        val l = Tongue.code(w.language) ?: return false
        return free && l != language && (w.sure != null && w.sure < Tongue.DOUBT || only.isNotEmpty() && l !in only)
    }
}

/** @param language as the service names it, null when it does not say. @param sure mean log probability of the words. */
class Written(val text: String, val language: String? = null, val sure: Double? = null)
