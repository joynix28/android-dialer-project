// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.Logbook
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Turns a sentence into sound, in memory. The phone's own speech engine first: free, immediate, no
 * network. Phones without one, or without this language, borrow the voice of the AI service.
 */
internal class Voice(private val ctx: Context, private val wish: Wish? = null) {
    /** A voice, a pace and a height of its own, in percent. @param name under which what it said is kept apart. */
    class Wish(val name: String, val voice: (Locale) -> String?, val speed: () -> Int, val pitch: () -> Int) {
        fun now(l: Locale) = "${voice(l).orEmpty()}/${speed()}/${pitch()}"
    }

    private val lock = Mutex()
    private var tts: TextToSpeech? = null
    /** The language the engine is set to: asking again for each sentence costs up to half a second. */
    private var set: Locale? = null
    private var granted: String? = null
    @Volatile private var under: Utterance? = null
    private var number = 0
    /** Nothing was said last time because no voice here speaks that language, not because the engine was too slow. */
    @Volatile var foreign = false
        private set
    /** The last sentence came to its end: one that broke off is heard as it is, and never kept. */
    @Volatile var whole = true
        private set
    /** The engine writes there too. One for each of us: several may be speaking at the same time. */
    private val paper by lazy { File(ctx.cacheDir, "say-" + Integer.toHexString(System.identityHashCode(this)) + ".wav") }
    private var last: Triple<String, String, Pair<ShortArray, Int>>? = null

    /** A sentence on its way out of the engine. */
    private class Utterance(val id: String) {
        val bits = Channel<ByteArray>(Channel.UNLIMITED)
        @Volatile var rate = 0
        @Volatile var format = AudioFormat.ENCODING_PCM_16BIT
        @Volatile var channels = 1
        @Volatile var failed = false
    }

    private suspend fun engine(): TextToSpeech? {
        tts?.let { return it }
        val t0 = SystemClock.elapsedRealtime()
        val ready = CompletableDeferred<Boolean>()
        val t = withContext(Dispatchers.Main) { TextToSpeech(ctx) { ready.complete(it == TextToSpeech.SUCCESS) } }
        // A phone without an engine says so at once: only one that is slow, or was put to sleep, is waited for.
        if (withTimeoutOrNull(15_000) { ready.await() } != true) { Logbook.bad("voice", "the speech engine did not wake up in ${SystemClock.elapsedRealtime() - t0} ms"); runCatching { t.shutdown() }; return null }
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            private fun of(id: String?) = under?.takeIf { it.id == id }
            override fun onStart(id: String?) = Unit
            override fun onBeginSynthesis(id: String?, rate: Int, format: Int, channels: Int) { of(id)?.let { it.rate = rate; it.format = format; it.channels = channels } }
            override fun onAudioAvailable(id: String?, audio: ByteArray?) { if (audio != null) of(id)?.bits?.trySend(audio) }
            override fun onDone(id: String?) { of(id)?.bits?.close() }
            override fun onStop(id: String?, interrupted: Boolean) { of(id)?.let { it.failed = true; it.bits.close() } }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { of(id)?.let { it.failed = true; it.bits.close() } }
            override fun onError(id: String?, code: Int) { Logbook.bad("voice", "the speech engine says error $code"); of(id)?.let { it.failed = true; it.bits.close() } }
        })
        Logbook.add("voice", "speech engine ${t.defaultEngine} awake in ${SystemClock.elapsedRealtime() - t0} ms")
        tts = t
        set = null
        return t
    }

    /**
     * @param keep a sentence said again in other calls: it stays on the phone, and is there at once the next time. @param ai the service's voice first, the phone's if it does not come.
     * @return samples and their rate, null when nobody can say it.
     */
    suspend fun say(text: String, locale: Locale, keep: Boolean = false, ai: Boolean = false): Pair<ShortArray, Int>? {
        val all = ArrayList<ShortArray>()
        var rate = 0
        if (!flow(text, locale, keep, ai) { s, r -> all += s; rate = r }) return null
        return join(all) to rate
    }

    /**
     * The same, handed over while it is being made: the first of it is there after a tenth of a second, whatever the
     * length of the sentence. @return false when nobody can say it.
     */
    suspend fun flow(text: String, locale: Locale, keep: Boolean = false, ai: Boolean = false, give: suspend (ShortArray, Int) -> Unit): Boolean = lock.withLock {
        val tag = locale.toLanguageTag() + if (ai) "+" else ""
        last?.takeIf { it.first == text && it.second == tag }?.let { whole = true; give(it.third.first, it.third.second); return@withLock true }
        val kept = file(text, locale)
        // The sentences of every call are kept in the voice that will go on talking, when the service has one.
        if (keep) (read(kept) ?: if (ai) null else mine(text, locale)?.let(::read))?.let { last = Triple(text, tag, it); whole = true; give(it.first, it.second); return@withLock true }
        val all = ArrayList<ShortArray>()
        var rate = 0
        val pass: suspend (ShortArray, Int) -> Unit = { s, r -> all += s; rate = r; give(s, r) }
        var by = if (ai) borrowed(text, false, pass) else Got.NOTHING
        val service = by != Got.NOTHING
        if (!service) by = own(text, locale, pass)
        val phone = !service && by != Got.NOTHING
        if (by == Got.NOTHING && !ai) by = borrowed(text, true, pass)
        if (by == Got.NOTHING || all.isEmpty()) return@withLock false
        whole = by == Got.ALL
        if (!whole) return@withLock true
        val sound = join(all) to rate
        last = Triple(text, tag, sound)
        if (keep && service) store(kept, sound) else if (keep && phone) mine(text, locale)?.let { store(it, sound) }
        true
    }

    /** Everything slow, before somebody waits for a word: the engine, its language, its voice. */
    suspend fun warm(locale: Locale) { lock.withLock { if (tts == null || set != locale) runCatching { own("ok", locale) { _, _ -> } } } }

    private fun join(l: List<ShortArray>): ShortArray { val o = ShortArray(l.sumOf { it.size }); var i = 0; for (f in l) { f.copyInto(o, i); i += f.size }; return o }

    private fun file(text: String, locale: Locale) = File(ctx.cacheDir, "voice-" + Integer.toHexString((locale.toLanguageTag() + Graph.settings.assistantVoice.value.id + text).hashCode()) + ".wav")
    private fun store(f: File, s: Pair<ShortArray, Int>) = runCatching { f.writeBytes(Pcm.wav(s.first, s.second)) }

    /** The same by the phone itself. Null: its voice for this language was never seen. */
    private fun mine(text: String, locale: Locale) = signature(locale, wish?.name.orEmpty())?.let { File(ctx.cacheDir, "voice-own-" + Integer.toHexString((it + text).hashCode()) + ".wav") }

    /**
     * Asks the service, once, to say this sentence with the voice of its live conversations. A greeting and an answer in two voices sound broken.
     * @return true once it is on the phone.
     */
    suspend fun keep(text: String, locale: Locale): Boolean {
        val f = file(text, locale)
        if (f.exists()) return true
        val all = ArrayList<ShortArray>()
        var rate = 0
        // Not under the lock: somebody on the line may need the voice meanwhile.
        if (borrowed(text, true) { s, r -> all += s; rate = r } != Got.ALL) return false
        store(f, join(all) to rate)
        lock.withLock { if (last?.first == text) last = null }
        return f.exists()
    }

    private fun read(f: File): Pair<ShortArray, Int>? = if (f.exists()) runCatching { Pcm.parseWav(f.readBytes()) }.getOrNull() else null

    /** Has the phone itself a voice for this language? Null: it could not be asked. */
    suspend fun has(locale: Locale): Boolean? = lock.withLock { engine()?.let { it.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE } }

    fun close() { tts?.let { runCatching { it.shutdown() } }; tts = null; set = null }

    /** Another language's voice reading these words would not be understood. */
    private fun speaks(t: TextToSpeech, locale: Locale): Boolean {
        val wanted = wish?.now(locale)
        if (set == locale && granted == wanted) return true
        val fit = t.isLanguageAvailable(locale)
        foreign = fit < TextToSpeech.LANG_AVAILABLE
        if (foreign) { Journal.add("voice", "no ${locale.language} voice ($fit)", true); return false }
        t.language = locale
        // A voice made far away starts late, and falls silent with the network: the best of those that live here instead.
        runCatching {
            val v = t.voice
            if (v != null && v.isNetworkConnectionRequired) t.voices.orEmpty()
                .filter { !it.isNetworkConnectionRequired && it.locale.language == v.locale.language && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
                .maxWithOrNull(compareBy({ it.locale.country == v.locale.country }, { it.quality }, { -it.latency }))?.let { t.voice = it }
        }
        fun usual(what: String) = runCatching { Settings.Secure.getInt(ctx.contentResolver, what, 100) }.getOrDefault(100)
        wish?.let { w ->
            runCatching {
                w.voice(locale)?.let { n -> local(t, locale).firstOrNull { it.name == n } }?.let { t.voice = it }
                // On top of what the user set for the whole phone, which an app that asks for a pace leaves behind.
                t.setSpeechRate(usual("tts_default_rate") * w.speed() / 10_000f)
                t.setPitch(usual("tts_default_pitch") * w.pitch() / 10_000f)
            }
        }
        // What was kept in another voice, or at another pace, is not used any more.
        runCatching {
            val tag = wish?.name.orEmpty() + locale.toLanguageTag() + "="
            val pace = listOf("tts_default_rate", "tts_default_pitch").joinToString("/") { usual(it).toString() }
            val now = tag + listOfNotNull(t.defaultEngine, t.voice?.name.toString(), pace, wish?.run { "${speed()}/${pitch()}" }).joinToString("/")
            val all = Graph.settings.phoneVoices
            if (now !in all.value) all.value = all.value.filterNot { it.startsWith(tag) } + now
        }
        set = locale
        granted = wanted
        return true
    }

    private fun local(t: TextToSpeech, locale: Locale) = t.voices.orEmpty().filter { !it.isNetworkConnectionRequired && it.locale.language == locale.language && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }

    /** Those that live on this phone and speak this language, those of the same country first; and the one that speaks now. */
    suspend fun voices(locale: Locale): Pair<List<String>, String?> = lock.withLock {
        val t = engine() ?: return@withLock emptyList<String>() to null
        withContext(Dispatchers.IO) {
            if (!speaks(t, locale)) return@withContext emptyList<String>() to null
            // The one that only bears the name of the language is one of the others under another name.
            val all = runCatching { local(t, locale) }.getOrDefault(emptyList()).sortedWith(compareBy({ it.locale.country != locale.country }, { it.name }))
            val real = all.filterNot { it.name.endsWith("-language") }.ifEmpty { all }
            real.map { it.name } to t.voice?.name
        }
    }

    /** Wakes the engine, and looks which voice the user gave it. */
    suspend fun look(locale: Locale) { lock.withLock { engine()?.let { withContext(Dispatchers.IO) { speaks(it, locale) } } } }

    /** How much of a sentence came. */
    private enum class Got { NOTHING, PART, ALL }

    private suspend fun own(text: String, locale: Locale, give: suspend (ShortArray, Int) -> Unit): Got {
        for (chance in 1..2) {
            val t = engine() ?: if (chance == 1) continue else { Journal.add("voice", "no speech engine on this phone, or it sleeps", true); return Got.NOTHING }
            if (!withContext(Dispatchers.IO) { speaks(t, locale) }) return Got.NOTHING
            val u = Utterance("say${++number}")
            under = u
            val f = paper
            if (t.synthesizeToFile(text, Bundle(), f, u.id) != TextToSpeech.SUCCESS) {
                // Android had put the engine away: woken up again, once.
                Logbook.bad("voice", "the speech engine was gone")
                close()
                continue
            }
            var got = 0
            var over = false
            try {
                while (true) {
                    // An old phone with much to do may need long for the first word; one that works has it in a tenth of a second.
                    val b = withTimeoutOrNull(if (got > 0) 5_000L else if (chance == 1) 15_000L else 10_000L) { u.bits.receiveCatching() }
                    if (b == null) { u.failed = true; break }
                    val s = Pcm.samples(b.getOrNull() ?: run { over = true; null } ?: break, u.format, u.channels)
                    if (s.isEmpty() || u.rate <= 0) continue
                    got += s.size
                    give(s, u.rate)
                }
                // An engine that keeps its sound for itself until the file is there.
                if (got == 0 && !u.failed) withContext(Dispatchers.IO) { read(f) }?.takeIf { it.first.size > it.second / 10 }?.let { got = it.first.size; give(it.first, it.second) }
            } finally {
                under = null
                if (!over) runCatching { t.stop() }
                runCatching { f.delete() }
            }
            if (got > 0) return if (u.failed) Got.PART else Got.ALL
            // It did its work: there was nothing in it to say.
            if (over && !u.failed) return Got.NOTHING
            Journal.add("voice", "the speech engine gave nothing, ${text.length} letters", true)
            if (chance == 1) close()
        }
        return Got.NOTHING
    }

    /** The service was late or refused: left alone until then, and nobody waits for it again and again. */
    @Volatile private var restUntil = 0L
    private var late = 0
    /** The phone speaks in its place for now. */
    val resting: Boolean get() = SystemClock.elapsedRealtime() < restUntil

    /** @param patient nobody is on the line. */
    private suspend fun borrowed(text: String, patient: Boolean, give: suspend (ShortArray, Int) -> Unit): Got {
        val client = AiClient.current() ?: return Got.NOTHING
        if (!patient && resting) return Got.NOTHING
        val t0 = SystemClock.elapsedRealtime()
        val bits = Channel<Pair<ByteArray, Int>>(Channel.UNLIMITED)
        var any = false
        var broken = false
        var why = "it has no voice"
        coroutineScope {
            val asked = launch(Dispatchers.IO) {
                try { client.speak(text, Graph.settings.assistantVoice.value.id) { b, rate -> bits.send(b to rate) } }
                catch (e: CancellationException) { throw e } catch (t: Throwable) { why = t.message ?: t.javaClass.simpleName; broken = true } finally { bits.close() }
            }
            try {
                while (true) {
                    val x = withTimeoutOrNull(if (any) 6_000L else if (patient) 14_000L else FIRST_MS) { bits.receiveCatching() }
                    if (x == null) { why = "too late"; broken = true; break }
                    val (b, rate) = x.getOrNull() ?: break
                    if (!any) Logbook.add("voice", "the service began to speak after ${SystemClock.elapsedRealtime() - t0} ms")
                    any = true
                    // In one piece it is a file, as it goes it is bare sound.
                    val s = Pcm.parseWav(b) ?: (Pcm.shorts(b) to rate)
                    give(s.first, s.second)
                }
            } finally { asked.cancel() }
        }
        if (any) late = 0
        else if (!patient) { late++; restUntil = SystemClock.elapsedRealtime() + if (late > 1) 600_000L else 30_000L }
        if (any) Journal.add("voice", "borrowed from the service")
        else Journal.add("voice", "the service does not speak: $why" + if (patient) "" else ", the phone does for ${(restUntil - SystemClock.elapsedRealtime()) / 1000} s", true)
        return if (!any) Got.NOTHING else if (broken) Got.PART else Got.ALL
    }

    companion object {
        private const val FIRST_MS = 3_000L

        /** The phone's voice for this language, as it was seen last. */
        fun signature(locale: Locale, name: String = ""): String? = (name + locale.toLanguageTag() + "=").let { tag -> Graph.settings.phoneVoices.value.firstOrNull { it.startsWith(tag) } }
    }
}

/** On this phone, to hear beforehand what the other person will. */
internal object Speech {
    suspend fun play(sound: Pair<ShortArray, Int>) = withContext(Dispatchers.IO) {
        val (pcm, rate) = sound
        val t = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2).build()
        try { t.write(pcm, 0, pcm.size); t.play(); delay(pcm.size * 1000L / rate + 200) } finally { t.release() }
    }
}
