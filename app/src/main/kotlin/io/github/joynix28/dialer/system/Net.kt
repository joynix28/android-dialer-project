// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.net.Network
import android.speech.tts.TextToSpeech
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Journal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * The only way out of this app: everything that talks to the internet passes here, and nothing does once the user
 * chose to do without. NetTest reads the sources to make sure that no other door exists.
 */
object Net {
    class Closed : IOException("no internet, by choice")

    /** Also before the choice was offered: nothing leaves the phone during the first steps. */
    val closed: Boolean get() = Graph.settings.noInternet.value || !Graph.settings.onboardingDone.value

    private val _asked = MutableStateFlow(false)
    /** Something was touched that cannot work without: a dialog says so, see ui/components/NetParts.kt. */
    val asked: StateFlow<Boolean> = _asked
    fun answered() { _asked.value = false }

    /** To be asked before anything the user starts. @return true when it cannot be: the user is being told. */
    fun missing(): Boolean { if (closed) _asked.value = true; return closed }

    fun check() { if (closed) throw Closed() }

    /** What is under way, to be cut when the user closes the door. */
    private val live = LinkedHashSet<() -> Unit>()

    /** @return to be called at the end. */
    fun watch(cut: () -> Unit): () -> Unit {
        synchronized(live) { live += cut }
        if (closed) { runCatching(cut); throw Closed() }
        return { synchronized(live) { live -= cut } }
    }

    /** @param keep the line stays open for the next request, a matter of seconds saved when several follow. It then says goodbye later, even after [close]. */
    fun open(url: String, through: Network? = null, keep: Boolean = false): HttpURLConnection {
        check()
        val u = URL(url)
        return ((if (through == null) u.openConnection() else through.openConnection(u)) as HttpURLConnection).also { if (!keep) it.setRequestProperty("Connection", "close") }
    }

    /** A connection for the time of [block]. */
    inline fun <T> use(url: String, through: Network? = null, block: (HttpURLConnection) -> T): T {
        val c = open(url, through)
        val done = watch { c.disconnect() }
        try { return block(c) } finally { done(); c.disconnect() }
    }

    fun close() {
        Graph.settings.noInternet.value = true
        Journal.add("network", "closed by the user")
        Updates.cancel()
        // Twice more: a connection may have been about to open.
        Graph.scope.launch(Dispatchers.IO) { repeat(3) { synchronized(live) { live.toList() }.forEach { runCatching(it) }; delay(700) } }
    }

    fun reopen() { Graph.settings.noInternet.value = false; Journal.add("network", "opened by the user") }

    /** The voices of the phone belong to another app, and some are made far away: one that lives here is taken instead. */
    fun keepHome(t: TextToSpeech) {
        if (!closed) return
        runCatching {
            val now = t.voice
            if (now != null && !now.isNetworkConnectionRequired) return
            t.voices?.filter { !it.isNetworkConnectionRequired && it.locale.language == (now?.locale ?: Locale.getDefault()).language }?.maxByOrNull { it.quality }?.let { t.voice = it }
        }
    }
}
