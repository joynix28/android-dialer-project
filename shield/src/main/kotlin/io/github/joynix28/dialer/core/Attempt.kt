// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.core

import java.util.concurrent.TimeoutException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One attempt at a time, whoever asks for it: those who come meanwhile get the answer of the one under way.
 *
 * It always has an end. One that was caught in somebody else's code once held back all those after it, until the app was
 * started again: after [longest] it is given up here, whether it listens or not, and the next one starts from nothing.
 * No Android in this file, see AttemptTest.
 *
 * @param failed what to answer for one that broke or took too long. @param ended told once for each, before those who wait.
 */
class Attempt<T : Any>(private val scope: CoroutineScope, private val longest: Long, private val failed: (Throwable) -> T, private val ended: (T) -> Unit = {}) {
    private class Try<T> { val answer = CompletableDeferred<T>(); var over = false; var work: Job? = null }
    private var now: Try<T>? = null

    val active: Boolean get() = synchronized(this) { now?.over == false }

    /** @param begin when it is a new one, before it starts. */
    fun join(begin: () -> Unit = {}, work: suspend () -> T): Deferred<T> = synchronized(this) {
        now?.takeIf { !it.over }?.let { return it.answer }
        val t = Try<T>()
        now = t
        begin()
        t.work = scope.launch { end(t, runCatching { work() }.getOrElse(failed)) }
        scope.launch {
            if (withTimeoutOrNull(longest) { t.answer.join() } == null) { end(t, failed(TimeoutException("nothing after ${longest / 1_000} s"))); t.work?.cancel() }
        }
        t.answer
    }

    private fun end(t: Try<T>, what: T) {
        synchronized(this) { if (t.over) return; t.over = true }
        ended(what)
        t.answer.complete(what)
    }

    /** What was begun is of no use any more. Those who wait for it are told [what], nobody else anything. */
    fun drop(what: T) {
        val t = synchronized(this) { now?.takeIf { !it.over }?.also { it.over = true } } ?: return
        t.work?.cancel()
        t.answer.complete(what)
    }
}
