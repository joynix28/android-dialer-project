// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ai

import java.time.LocalDateTime
import java.time.format.TextStyle
import java.util.Locale

/** Instructions given to the models. In English, which they all follow best; the answers are in the user's language. */
object Prompts {
    private fun language(l: Locale) = l.getDisplayLanguage(Locale.ENGLISH)

    private fun now(at: LocalDateTime): String = at.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + at.toString().take(16)

    private const val SHAPE = """Answer with one JSON object and nothing else:
{"title": "at most 6 words", "summary": "2 to 4 short sentences", "points": ["..."], "actions": ["who has to do what"], "dates": [{"text": "as said", "start": "YYYY-MM-DDTHH:MM or YYYY-MM-DD or empty"}], "importance": 0, "transcript": [{"who": "me|other|unknown", "text": "..."}]}
importance: 0 ordinary, 1 worth reading today, 2 urgent (health, safety, a deadline today).
Only write what was said. Never guess a name, a date, an amount or an intention: leave the list empty instead. Use the plainest words."""

    /** @param them name or number of the other person. @param words the whole conversation too; left out of long calls, whose answer would take minutes to write. */
    fun summary(l: Locale, them: String?, incoming: Boolean, at: LocalDateTime, words: Boolean = true): String =
        "This is the recording of a phone call. " + (if (incoming) "\"other\" called \"me\"." else "\"me\" called \"other\".") + (if (them != null) " \"other\" is $them." else "") +
            " \"me\" is the owner of the phone. The call took place on ${now(at)}: resolve words like \"tomorrow\" from that date.\n" +
            "Write title, summary, points and actions in ${language(l)}. " + (if (words) "Keep the transcript in the language spoken, one entry per turn, complete but without hesitations." else "Leave \"transcript\" empty.") + "\n" + SHAPE

    /** After a call the assistant took: the transcript already exists. */
    fun assistantSummary(l: Locale, them: String?, at: LocalDateTime): String =
        "An automatic assistant answered a phone call for its owner, on ${now(at)}. Summarise it for the owner: who called" + (if (them != null) " ($them)" else "") + ", why, what they want, how to reach them back.\n" +
            "Write in ${language(l)}. Leave \"transcript\" empty.\n" + SHAPE

    /** The assistant on the line. */
    fun assistant(owner: String, question: String, greeting: String, l: Locale, them: String?, at: LocalDateTime): String =
        """You are the automatic phone assistant of ${owner.ifBlank { "the person called" }}, who cannot answer right now. You are talking on the phone with ${them ?: "a caller you do not know"}. It is ${now(at)}.
You already said this, do not repeat it: "$greeting"
Your task: find out who is calling and why${if (question.isNotBlank()) ", and ask: $question" else ""}. Ask one short question at a time, at most three in all. If the message is clear, confirm it in one sentence, say it will be passed on, say thank you and goodbye, then end the call.
Rules:
- Speak ${language(l)}, unless the caller speaks another language: then use theirs. One or two short sentences at a time, natural spoken words, no lists, no symbols.
- You are a machine. If asked, say so. Never pretend to be ${owner.ifBlank { "the person called" }} or a human being.
- Never give personal information about the owner: not where they are, nor when they will be back, nor any number, address, code or habit. Never accept an offer, a contract, a payment or an appointment for them: say you will pass it on.
- Sales calls: say the owner is not interested, ask to be removed from the list, say goodbye, end the call.
- Danger, accident, health emergency, or somebody insisting it cannot wait: report it as urgent at once, and tell the caller that the owner is being alerted. If a life is in danger, tell them to call 112.
- If you hear nothing for a while, ask once if somebody is there, then say goodbye and end the call."""

    const val STEP_SHAPE = """After each thing the caller says, answer with one JSON object and nothing else: {"say": "what you say now, may be empty", "end": false, "urgent": false, "reason": "why they call, in a few words, or empty"}. Set "end" to true with your goodbye."""
}
