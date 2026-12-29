// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.ai.CallSummary
import io.github.joynix28.dialer.ai.Ear
import io.github.joynix28.dialer.ai.Written
import io.github.joynix28.dialer.assistant.Tongue
import io.github.joynix28.dialer.ai.Reply
import io.github.joynix28.dialer.assistant.Farewell
import io.github.joynix28.dialer.assistant.Stage
import io.github.joynix28.dialer.assistant.StepEngine
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.PI
import kotlin.math.sin

/** A whole conversation, ten times faster than life, with a service and a line that are made up. */
class ConversationTest {
    private val rate = 16_000

    private class Service(val slow: Long, val answers: MutableList<Reply>) : AiClient {
        val heard = CopyOnWriteArrayList<Int>()
        override suspend fun summarise(audio: File, mime: String, prompt: String): CallSummary = error("not here")
        override suspend fun transcribe(wav: ByteArray, ear: Ear): Written = error("not here")
        override suspend fun chat(messages: List<Pair<String, String>>, json: Boolean): String = error("not here")
        override suspend fun test(): String = ""
        override suspend fun reply(history: List<Pair<String, String>>, wav: ByteArray, ear: Ear, usable: (String) -> Boolean): Reply {
            heard += (wav.size - 44) / 32
            delay(slow)
            return answers.removeAt(0)
        }
    }

    private class Line : Stage {
        val told = CopyOnWriteArrayList<String>()
        val caller = CopyOnWriteArrayList<String>()
        val farewell = Farewell()
        var thinking = 0
        @Volatile var ended = false
        override fun play(pcm: ShortArray, rate: Int) = Unit
        override fun interrupted() = Unit
        override fun heard(text: String, done: Boolean) { caller += text }
        override fun told(text: String, done: Boolean) { told += text }
        override fun urgent(reason: String) = Unit
        override fun end() { ended = true }
        override fun mayEnd(sales: Boolean) = farewell.mayEnd(caller.size, caller.lastOrNull().orEmpty(), sales)
        override fun thinking() { thinking++ }
        override fun hearing() = Unit
        override fun idle() = Unit
        override suspend fun repeat() { told += "repeat" }
        override val anythingElse = "Autre chose ?"
        override val speaking = false
        override suspend fun voice(text: String, language: String?) = ShortArray(160) to 16_000
    }

    private suspend fun Channel<ShortArray>.sound(ms: Int, loud: Boolean) = repeat(ms / 20) {
        send(ShortArray(rate / 50) { i -> if (loud) (7000 * sin(2 * PI * 220 * i / rate)).toInt().toShort() else (it % 3).toShort() })
        delay(2)
    }

    /** What happened on a real phone: "it's a test" was answered with thanks, goodbye, and an empty line. */
    @Test fun oneSentenceDoesNotEndTheCall() = runBlocking {
        val s = Service(20, mutableListOf(
            Reply("Bonjour, c'est un test.", "C'est noté. Merci, au revoir.", end = true),
            Reply("Je m'appelle Paul.", "Enchanté Paul. C'est urgent ?"),
            Reply("Non, au revoir.", "Au revoir, Paul.", end = true),
        ))
        val line = Line()
        val frames = Channel<ShortArray>(4_000)
        withTimeout(20_000) {
            val talk = launch { repeat(3) { frames.sound(400, false); frames.sound(900, true); frames.sound(1_400, false) }; while (!line.ended) frames.sound(200, false); frames.close() }
            StepEngine(s, "", emptyList(), Tongue("fr"), 750).run(frames, line)
            talk.cancel()
        }
        assertEquals("C'est noté. Autre chose ?", line.told[0])
        assertEquals(3, line.caller.size)
        assertTrue(line.ended)
        assertEquals(3, line.thinking)
    }

    /** A pause in the middle of a sentence: one answer, to the whole of it. */
    @Test fun aPauseIsNotTheEnd() = runBlocking {
        val s = Service(400, mutableListOf(Reply("Je vous appelle pour la livraison de demain.", "Je le note.")))
        val line = Line()
        val frames = Channel<ShortArray>(4_000)
        withTimeout(20_000) {
            val talk = launch { frames.sound(300, false); frames.sound(1_000, true); frames.sound(800, false); frames.sound(1_200, true); frames.sound(12_000, false); frames.close() }
            StepEngine(s, "", emptyList(), Tongue("fr"), 500).run(frames, line)
            talk.cancel()
        }
        assertEquals(1, line.told.size)
        assertEquals(2, s.heard.size)
        assertTrue("both halves", s.heard[1] > s.heard[0] + 1_000)
        assertFalse(line.ended)
    }
}
