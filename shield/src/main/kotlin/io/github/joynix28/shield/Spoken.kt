// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.shield

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import io.github.joynix28.dialer.assistant.Bridge
import io.github.joynix28.dialer.assistant.Pcm
import io.github.joynix28.dialer.core.Journal
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A refusal said aloud to the other person: every recorder keeps it, whichever it is.
 * The law differs from one country to the next: the sentence says that it may be an offence, and names an article only where it is known.
 */
enum class Tongue(val tag: String, val label: String, val short: String, val law: String) {
    FR("fr-FR", "Français", "Je refuse que cet appel soit enregistré.", "Enregistrer mes paroles sans mon accord est une atteinte à la vie privée, punie par l'article 226-1 du code pénal."),
    EN("en-GB", "English", "I do not consent to this call being recorded.", "Recording me without my consent may be a breach of my privacy and a criminal offence."),
    ES("es-ES", "Español", "No autorizo que se grabe esta llamada.", "Grabarme sin mi consentimiento puede vulnerar mi intimidad y constituir un delito."),
    PT("pt-PT", "Português", "Não autorizo a gravação desta chamada.", "Gravar-me sem o meu consentimento pode violar a minha vida privada e constituir crime."),
    DE("de-DE", "Deutsch", "Ich widerspreche der Aufzeichnung dieses Gesprächs.", "Eine Aufnahme ohne meine Einwilligung verletzt mein Persönlichkeitsrecht und kann strafbar sein."),
    IT("it-IT", "Italiano", "Non autorizzo la registrazione di questa chiamata.", "Registrarmi senza il mio consenso può violare la mia vita privata e costituire reato."),
    TR("tr-TR", "Türkçe", "Bu görüşmenin kaydedilmesine izin vermiyorum.", "Rızam olmadan kayıt yapmak özel hayatımın ihlali ve suç olabilir."),
    AR("ar", "العربية", "أرفض تسجيل هذه المكالمة.", "تسجيل كلامي دون موافقتي قد يكون انتهاكًا لخصوصيتي وجريمة يعاقب عليها القانون."),
}

object Spoken {
    private val lock = Mutex()

    fun text(): String = Shield.own.value.trim().ifEmpty { Shield.tongue.value.let { if (Shield.law.value) it.short + " " + it.law else it.short } }

    /** Made by the voice of the phone, once for each sentence. @return 16 000 samples a second, as loud as they go, or null when the phone has no voice for that language. */
    suspend fun sound(ctx: Context): ShortArray? = lock.withLock {
        withContext(Dispatchers.IO) {
            val t = Shield.tongue.value; val words = text()
            val f = File(ctx.cacheDir, "said-${t.name}-${words.hashCode()}.wav")
            if (!f.exists() && !make(ctx, t, words, f)) { f.delete(); return@withContext null }
            runCatching { loud(read(f)) }.onFailure { Journal.add("spoken", "${it.javaClass.simpleName} ${it.message}", true); f.delete() }.getOrNull()
        }
    }

    private suspend fun make(ctx: Context, t: Tongue, words: String, f: File): Boolean {
        val up = CompletableDeferred<Boolean>(); val done = CompletableDeferred<Boolean>()
        val voice = TextToSpeech(ctx.applicationContext) { up.complete(it == TextToSpeech.SUCCESS) }
        try {
            if (withTimeoutOrNull(8_000) { up.await() } != true) { Journal.add("spoken", "no voice on this phone", true); return false }
            if (voice.setLanguage(Locale.forLanguageTag(t.tag)) < TextToSpeech.LANG_AVAILABLE) { Journal.add("spoken", "no voice for ${t.tag}", true); return false }
            voice.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) { done.complete(true) }
                @Deprecated("Deprecated in Java") override fun onError(id: String?) { done.complete(false) }
                override fun onError(id: String?, code: Int) { Journal.add("spoken", "error $code", true); done.complete(false) }
            })
            if (voice.synthesizeToFile(words, null, f, "said") != TextToSpeech.SUCCESS) return false
            return withTimeoutOrNull(25_000) { done.await() } == true
        } finally { voice.shutdown() }
    }

    /** A WAV as speech engines write them: the parts are looked for, their order is not certain. */
    private fun read(f: File): ShortArray {
        val b = f.readBytes()
        fun int(i: Int) = (b[i].toInt() and 255) or (b[i + 1].toInt() and 255 shl 8) or (b[i + 2].toInt() and 255 shl 16) or (b[i + 3].toInt() shl 24)
        fun two(i: Int) = (b[i].toInt() and 255) or (b[i + 1].toInt() and 255 shl 8)
        var at = 12; var rate = 22_050; var channels = 1
        while (at + 8 <= b.size) {
            val name = String(b, at, 4, Charsets.US_ASCII); val size = int(at + 4)
            if (name == "fmt ") { channels = two(at + 10); rate = int(at + 12) }
            if (name == "data") {
                val end = if (size <= 0 || at + 8 + size > b.size) b.size else at + 8 + size
                val all = Pcm.shorts(b.copyOfRange(at + 8, end), (end - at - 8) / 2 * 2)
                val one = if (channels == 1) all else ShortArray(all.size / channels) { all[it * channels] }
                return Pcm.resample(one, rate, Bridge.RATE)
            }
            at += 8 + size + (size and 1)
        }
        error("no sound in it")
    }

    private fun loud(s: ShortArray): ShortArray {
        val top = s.maxOfOrNull { kotlin.math.abs(it.toInt()) } ?: 0
        check(top > 200) { "silent" }
        val k = 29_000f / top
        return ShortArray(s.size) { (s[it] * k).toInt().toShort() }
    }
}
