// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.core.Journal
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Turns a sentence into sound, in memory. The phone's own speech engine first: free, immediate, no
 * network. Phones without one, or without this language, borrow the voice of the AI service.
 */
internal class Voice(private val ctx: Context) {
    private val lock = Mutex()
    private var tts: TextToSpeech? = null
    private var waiting: CompletableDeferred<Boolean>? = null
    private var last: Triple<String, String, Pair<ShortArray, Int>>? = null

    private suspend fun engine(): TextToSpeech? {
        tts?.let { return it }
        val ready = CompletableDeferred<Boolean>()
        val t = withContext(Dispatchers.Main) { TextToSpeech(ctx) { ready.complete(it == TextToSpeech.SUCCESS) } }
        if (withTimeoutOrNull(6_000) { ready.await() } != true) { runCatching { t.shutdown() }; return null }
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) { waiting?.complete(true) }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { waiting?.complete(false) }
            override fun onError(id: String?, code: Int) { waiting?.complete(false) }
        })
        tts = t
        return t
    }

    /** @param keep a sentence said again in other calls: its borrowed voice stays on the phone. @return samples and their rate, null when nobody can say it. */
    suspend fun say(text: String, locale: Locale, keep: Boolean = false): Pair<ShortArray, Int>? = lock.withLock {
        last?.takeIf { it.first == text && it.second == locale.toLanguageTag() }?.let { return it.third }
        val kept = file(text, locale)
        // The sentences of every call are kept in the voice that will go on talking, when the service has one.
        val r = (if (keep) read(kept) else null) ?: own(text, locale) ?: borrowed(text)?.also { if (keep) store(kept, it) } ?: return null
        last = Triple(text, locale.toLanguageTag(), r)
        r
    }

    private fun file(text: String, locale: Locale) = File(ctx.cacheDir, "voice-" + Integer.toHexString((locale.toLanguageTag() + Graph.settings.assistantVoice.value.id + text).hashCode()) + ".wav")
    private fun store(f: File, s: Pair<ShortArray, Int>) = runCatching { f.writeBytes(Pcm.wav(s.first, s.second)) }

    /** Asks the service, once, to say this sentence with the voice of its live conversations. A greeting and an answer in two voices sound broken. */
    suspend fun keep(text: String, locale: Locale) {
        val f = file(text, locale)
        if (f.exists()) return
        val s = borrowed(text) ?: return
        store(f, s)
        lock.withLock { if (last?.first == text) last = null }
    }

    private fun read(f: File): Pair<ShortArray, Int>? = if (f.exists()) runCatching { Pcm.parseWav(f.readBytes()) }.getOrNull() else null

    private suspend fun own(text: String, locale: Locale): Pair<ShortArray, Int>? {
        val t = engine() ?: run { Journal.add("voice", "no speech engine on this phone"); return null }
        // Another language's voice reading these words would not be understood.
        val fit = t.isLanguageAvailable(locale)
        if (fit < TextToSpeech.LANG_AVAILABLE) { Journal.add("voice", "no ${locale.language} voice ($fit)"); return null }
        t.language = locale
        val f = File(ctx.cacheDir, "voice.wav")
        val done = CompletableDeferred<Boolean>().also { waiting = it }
        if (t.synthesizeToFile(text, Bundle(), f, "say") != TextToSpeech.SUCCESS || withTimeoutOrNull(8_000) { done.await() } != true) { Journal.add("voice", "the speech engine failed"); return null }
        return withContext(Dispatchers.IO) { read(f).also { f.delete() } }?.takeIf { it.first.size > it.second / 10 }
    }

    private suspend fun borrowed(text: String): Pair<ShortArray, Int>? = try {
        val r = withTimeoutOrNull(12_000) { AiClient.current()?.speak(text, Graph.settings.assistantVoice.value.id) }
        Journal.add("voice", if (r == null) "the service has no voice" else "borrowed from the service")
        r?.let { (b, rate) -> Pcm.parseWav(b) ?: (Pcm.shorts(b, b.size / 2 * 2) to rate) }
    } catch (e: CancellationException) { throw e } catch (t: Throwable) { Journal.add("voice", "the service refused: ${t.message}"); null }
}
