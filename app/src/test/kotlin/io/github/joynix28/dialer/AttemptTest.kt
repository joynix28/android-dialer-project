// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.core.Attempt
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The link of the app was held back for a whole morning by one attempt that never came back: every touch on "Start" joined it. */
class AttemptTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val ended = Collections.synchronizedList(mutableListOf<String>())
    private fun attempt(longest: Long = 5_000) = Attempt(scope, longest, { "failed: ${it.javaClass.simpleName}" }, { ended.add(it) })

    @Test fun `those who come meanwhile get the answer of the one under way`() = runBlocking {
        val a = attempt(); val begun = AtomicInteger()
        val said = List(20) { async(Dispatchers.Default) { a.join { begun.incrementAndGet(); delay(150); "there" }.await() } }.awaitAll()
        assertEquals(List(20) { "there" }, said)
        assertEquals(1, begun.get())
        assertEquals(listOf("there"), ended)
        assertEquals("again", a.join { "again" }.await())
    }

    @Test fun `one that never comes back does not hold the next one`() = runBlocking {
        val a = attempt(200); val never = CountDownLatch(1)
        // Deaf to everything, as the library was: it cannot even be cancelled.
        val first = a.join { while (never.count > 0) runCatching { never.await() }; "too late" }
        assertEquals("failed: TimeoutException", withTimeout(2_000) { first.await() })
        assertFalse(a.active)
        assertEquals("there", withTimeout(2_000) { a.join { "there" }.await() })
        // And what it says when it wakes up at last is heard by nobody.
        never.countDown(); delay(100)
        assertEquals(listOf("failed: TimeoutException", "there"), ended)
    }

    @Test fun `one that was dropped lets go of those who wait, and tells nobody else`() = runBlocking {
        val a = attempt(); val stopped = CompletableDeferred<Boolean>()
        val first = a.join { try { delay(60_000); "no" } finally { stopped.complete(true) } }
        delay(50); a.drop("dropped")
        assertEquals("dropped", withTimeout(1_000) { first.await() })
        assertEquals("there", a.join { "there" }.await())
        // On a thread of its own, when that one gets its turn.
        assertTrue(withTimeout(2_000) { stopped.await() })
        assertEquals(listOf("there"), ended)
    }

    @Test fun `what breaks is an answer too`() = runBlocking {
        val a = attempt()
        assertEquals("failed: IllegalStateException", a.join { error("broken") }.await())
        assertEquals("there", a.join { "there" }.await())
    }

    @Test fun `it is known to have begun before it does anything`() = runBlocking {
        val seen = Collections.synchronizedList(mutableListOf<String>())
        attempt().join({ seen.add("begin") }) { seen.add("work"); "there" }.await()
        assertEquals(listOf("begin", "work"), seen)
    }
}
