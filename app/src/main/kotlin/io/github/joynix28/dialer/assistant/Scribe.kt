// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import android.os.SystemClock
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.core.Journal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Writes down what the caller says from the sound itself, sentence by sentence, while a service that only
 * guesses at it leads the conversation. The sound stays in memory until it is written, and no longer.
 * One request for a whole turn: these services count requests, and few of them are free.
 */
internal class Scribe(private val scope: CoroutineScope, private val script: Transcript, private val tongue: Tongue, private val client: AiClient, private val changed: () -> Unit) {
    private class Turn(var sound: ShortArray, var voiceMs: Int, var job: Job? = null)

    private val ear = SpeechCutter(Bridge.RATE, END_MS)
    private val turns = HashMap<Int, Turn>()
    @Volatile var on = false
    val speaking: Boolean get() = ear.speaking

    /** 20 ms of the caller. */
    @Synchronized fun add(f: ShortArray) {
        if (!on) return
        val voice = ear.voiceMs
        ear.add(f)?.let { caught(it, voice, END_MS) }
    }

    /** The assistant answers: what came before is a whole turn, even if a street or a fan never lets the line fall silent. */
    @Synchronized fun answered() {
        val voice = ear.voiceMs
        if (on && voice >= 600) ear.flush()?.let { caught(it, voice, 0) }
    }

    private fun caught(said: ShortArray, voiceMs: Int, silence: Int) {
        // A breath, a cough: not worth a request.
        if (voiceMs < 200) return
        val now = SystemClock.elapsedRealtime()
        val id = script.spoken(now - said.size / (Bridge.RATE / 1000), now - silence)
        val t = turns.getOrPut(id) { Turn(ShortArray(0), 0) }
        t.sound = if (t.sound.size > MOST) said else t.sound + said
        t.voiceMs += voiceMs
        t.job?.cancel()
        t.job = scope.launch(Dispatchers.IO) {
            // They may go on after a breath: both halves are written together.
            delay(500)
            write(id, t)
        }
    }

    private suspend fun write(id: Int, t: Turn) {
        val sound = t.sound
        val ms = sound.size / (Bridge.RATE / 1000)
        val hint = script.entries().takeWhile { it.id != id }.lastOrNull { it.assistant }?.text.orEmpty().takeLast(200)
        for (attempt in 1..2) {
            try {
                val w = client.transcribe(Pcm.wav(sound, Bridge.RATE), tongue.ear(t.voiceMs, hint))
                val before = tongue.now
                tongue.saw(w.language, t.voiceMs, w.sure)
                if (tongue.now != before) Journal.add("assistant", "they speak ${tongue.now} now, not $before")
                script.written(id, if (Recogniser.possible(w.text, ms, hint)) w.text else "", t.voiceMs)
                synchronized(this) { if (t.sound === sound) turns.remove(id) }
                changed()
                return
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                Journal.add("assistant", "not written: ${e.message}")
                if (attempt == 1) delay(2_500)
            }
        }
        script.written(id, null, t.voiceMs)
        changed()
    }

    /** The line is closed: the last words, cut short, are written too. */
    suspend fun finish() {
        val left = synchronized(this) {
            val voice = ear.voiceMs
            if (on) ear.flush()?.let { caught(it, voice, 0) }
            on = false
            turns.values.mapNotNull { it.job }
        }
        withTimeoutOrNull(25_000) { left.joinAll() }
    }

    private companion object { const val END_MS = 700; const val MOST = 90 * Bridge.RATE }
}
