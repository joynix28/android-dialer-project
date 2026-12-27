// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale

/** The phone's own speech engine, written to memory instead of the loudspeaker. Works without a network. */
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

    /** @return samples and their rate, null when the phone has no voice for this. The last sentence is kept: the greeting is ready before the call is answered. */
    suspend fun say(text: String, locale: Locale): Pair<ShortArray, Int>? = lock.withLock {
        last?.takeIf { it.first == text && it.second == locale.toLanguageTag() }?.let { return it.third }
        val t = engine() ?: return null
        if (t.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE) t.language = locale
        val f = File(ctx.cacheDir, "voice.wav")
        val done = CompletableDeferred<Boolean>().also { waiting = it }
        if (t.synthesizeToFile(text, Bundle(), f, "say") != TextToSpeech.SUCCESS) return null
        if (withTimeoutOrNull(12_000) { done.await() } != true) return null
        val r = withContext(Dispatchers.IO) { runCatching { Pcm.parseWav(f.readBytes()) }.getOrNull().also { f.delete() } } ?: return null
        last = Triple(text, locale.toLanguageTag(), r)
        r
    }
}
