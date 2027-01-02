// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.Languages
import io.github.joynix28.dialer.system.Net
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Writes down what the other person says with the speech recognition of the phone, without any AI service.
 * It never opens the microphone: the sound of the call is given to it, one sentence at a time, while it is
 * being said. Android 13 made this possible.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class PhoneEar(private val ctx: Context, private val scope: CoroutineScope, private val script: Transcript, private val tongue: Tongue, private val known: List<String>, private val changed: () -> Unit, private val failed: (Trouble) -> Unit) {
    enum class Trouble { ABSENT, LANGUAGE, SILENT }
    /** LOCAL works on the phone alone; OTHER is the recognition app the phone names, which may ask its own servers. */
    enum class Kind { NONE, LOCAL, OTHER }
    enum class Has { YES, TO_DOWNLOAD, COMING, NO, UNKNOWN }

    private class Turn(val from: Long) { val frames = Channel<ShortArray>(Channel.UNLIMITED) }

    private val cutter = SpeechCutter(Bridge.RATE, 700, 20_000)
    private val before = ArrayDeque<ShortArray>()
    private val turns = Channel<Turn>(Channel.UNLIMITED)
    private var turn: Turn? = null
    private var job: Job? = null
    /** It wrote something at least once in this call; how many times it found nothing. */
    private var wrote = false
    private var empty = 0
    val speaking: Boolean get() = cutter.speaking

    fun start() {
        job = scope.launch {
            // Better said now than guessed from an empty screen. Before the first sentence: some phones hold one conversation at a time.
            val h = has(ctx, tongue.now)
            Journal.add("text", "ear: ${kind(ctx)}, ${tongue.now} $h")
            if (h == Has.TO_DOWNLOAD || h == Has.COMING || h == Has.NO) failed(Trouble.LANGUAGE)
            for (t in turns) runCatching { write(t) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; Journal.add("text", "ear: ${it.javaClass.simpleName} ${it.message}") }
        }
    }

    /** 20 ms of the other person. */
    @Synchronized fun add(f: ShortArray) {
        val was = cutter.speaking
        cutter.add(f)
        if (!cutter.speaking) {
            turn?.frames?.let { it.trySend(f); it.close() }
            turn = null
            if (was) before.clear()
            before.addLast(f)
            while (before.size > 20) before.removeFirst()
            return
        }
        val t = turn ?: Turn(SystemClock.elapsedRealtime()).also { n ->
            turn = n
            // The first sound of the first word came before we knew that it was one.
            before.forEach { n.frames.trySend(it) }
            before.clear()
            turns.trySend(n)
        }
        t.frames.trySend(f)
    }

    /** @return once the last words are written, or given up. */
    suspend fun finish() {
        synchronized(this) { turn?.frames?.close(); turn = null; turns.close() }
        withTimeoutOrNull(6_000) { job?.join() }
        job?.cancel()
    }

    fun stop() { synchronized(this) { turn?.frames?.close(); turn = null; turns.close() }; job?.cancel() }

    private suspend fun write(t: Turn) {
        val id = script.opened(t.from)
        val text = StringBuilder()
        var tries = 0
        // A recogniser that ends too early is started again on what is left of the sentence.
        while (!t.frames.isClosedForReceive && tries++ < 4) {
            val r = session(t) { partial -> script.partly(id, (text.toString() + " " + partial)); changed() }
            if (r.isNotBlank()) text.append(' ').append(r.trim())
        }
        script.written(id, text.toString().trim(), 0)
        changed()
    }

    private suspend fun session(t: Turn, partial: (String) -> Unit): String = coroutineScope {
        val pipe = ParcelFileDescriptor.createPipe()
        val done = CompletableDeferred<Int>()
        val all = StringBuilder()
        val over = AtomicBoolean(false)
        val ear = withContext(Dispatchers.Main) { make(ctx) }
        if (ear == null) { pipe.forEach { it.close() }; failed(Trouble.ABSENT); while (t.frames.receiveCatching().isSuccess) Unit; return@coroutineScope "" }
        val writer = launch(Dispatchers.IO) {
            FileOutputStream(pipe[1].fileDescriptor).use { o ->
                while (!over.get()) { val f = t.frames.receiveCatching().getOrNull() ?: break; if (runCatching { o.write(Pcm.bytes(f)) }.isFailure) break }
                // Some recognisers only answer after a silence.
                if (!over.get()) runCatching { o.write(ByteArray(Bridge.RATE)) }
            }
            runCatching { pipe[1].close() }
        }
        try {
            withContext(Dispatchers.Main) {
                ear.setRecognitionListener(object : RecognitionListener {
                    private fun best(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    override fun onPartialResults(b: Bundle?) { val s = best(b); if (s.isNotBlank()) partial((all.toString() + " " + s).trim()) }
                    override fun onSegmentResults(b: Bundle) { val s = best(b); if (s.isNotBlank()) { all.append(' ').append(s); partial(all.toString().trim()) } }
                    override fun onEndOfSegmentedSession() { done.complete(0) }
                    override fun onResults(b: Bundle?) { all.append(' ').append(best(b)); done.complete(0) }
                    override fun onError(e: Int) { done.complete(e) }
                    override fun onReadyForSpeech(b: Bundle?) = Unit
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(v: Float) = Unit
                    override fun onBufferReceived(b: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit
                    override fun onEvent(t: Int, b: Bundle?) = Unit
                    override fun onLanguageDetection(b: Bundle) { if (known.size > 1) tongue.saw(b.getString(SpeechRecognizer.DETECTED_LANGUAGE), Tongue.SHORT_MS, null) }
                })
                ear.startListening(intent(ctx, tongue.now, known).putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0]))
            }
            val e = withTimeoutOrNull(34_000) { writer.join(); withTimeoutOrNull(8_000) { done.await() } ?: MUTE } ?: MUTE
            when (e) {
                0, SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Unit
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> { Journal.add("text", "ear: no ${tongue.now} ($e)"); failed(Trouble.LANGUAGE) }
                else -> { Journal.add("text", "ear: error $e"); 
                    // One noise without words means nothing; never a word is another matter.
                    if (all.isBlank() && !wrote && (e == MUTE || ++empty >= 4)) failed(Trouble.SILENT)
                }
            }
        } finally {
            over.set(true)
            // All of it in there: see VoiceCall.
            withContext(NonCancellable) {
                withContext(Dispatchers.Main) { runCatching { ear.destroy() } }
                runCatching { pipe[0].close() }
                writer.cancel()
            }
        }
        if (all.isNotBlank()) wrote = true
        all.toString().trim()
    }

    companion object {
        /** No answer at all. The numbers near zero belong to Android and to its recognisers. */
        private const val MUTE = -1_000
        /** Speech Recognition and Synthesis from Google: on most phones, and on the phone alone. */
        private val LOCAL = listOf("com.google.android.tts", "com.google.android.as")

        fun kind(ctx: Context): Kind = when {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx) || local(ctx) != null -> Kind.LOCAL
            !Net.closed && SpeechRecognizer.isRecognitionAvailable(ctx) -> Kind.OTHER
            else -> Kind.NONE
        }

        private fun local(ctx: Context): ComponentName? = runCatching {
            ctx.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0).map { it.serviceInfo }.filter { it.packageName in LOCAL && it.exported }.minByOrNull { LOCAL.indexOf(it.packageName) }?.let { ComponentName(it.packageName, it.name) }
        }.getOrNull()

        /** Main thread. */
        private fun make(ctx: Context): SpeechRecognizer? = when (kind(ctx)) {
            Kind.NONE -> null
            Kind.LOCAL -> if (SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)) SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx) else SpeechRecognizer.createSpeechRecognizer(ctx, local(ctx))
            Kind.OTHER -> SpeechRecognizer.createSpeechRecognizer(ctx)
        }

        private fun intent(ctx: Context, language: String, known: List<String> = emptyList()): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Tongues.full(ctx, language))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_LATENCY)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, Bridge.RATE)
            putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
            if (known.size > 1 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val all = ArrayList(known.map { Tongues.full(ctx, it) })
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_QUICK_RESPONSE)
                putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, all)
            }
        }

        /** Can the phone write this language down by itself? */
        suspend fun has(ctx: Context, language: String): Has = withContext(Dispatchers.Main) {
            val r = make(ctx) ?: return@withContext Has.NO
            val said = CompletableDeferred<Has>()
            val tag = Tongues.full(ctx, language)
            fun List<String>.holds() = any { it.equals(tag, true) } || any { Languages.code(it) == language }
            try {
                r.checkRecognitionSupport(intent(ctx, language), ctx.mainExecutor, object : RecognitionSupportCallback {
                    override fun onSupportResult(s: RecognitionSupport) {
                        said.complete(when { s.installedOnDeviceLanguages.holds() -> Has.YES; s.pendingOnDeviceLanguages.holds() -> Has.COMING; s.supportedOnDeviceLanguages.holds() -> Has.TO_DOWNLOAD; s.onlineLanguages.holds() -> Has.YES; else -> Has.NO })
                    }
                    override fun onError(error: Int) { said.complete(Has.UNKNOWN) }
                })
                withTimeoutOrNull(4_000) { said.await() } ?: Has.UNKNOWN
            } finally { runCatching { r.destroy() } }
        }

        /** Asks the phone for the words of a language. Android shows its own window when it wants to. */
        suspend fun download(ctx: Context, language: String) = withContext(Dispatchers.Main) {
            val r = make(ctx) ?: return@withContext
            runCatching { r.triggerModelDownload(intent(ctx, language)) }
            kotlinx.coroutines.delay(2_000)
            runCatching { r.destroy() }
        }
    }
}
