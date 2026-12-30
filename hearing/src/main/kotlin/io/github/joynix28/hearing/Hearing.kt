// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.hearing

import java.io.File

/** The engine that writes down what it hears, see NOTICE. One thread at a time, except [stop]. */
class Hearing private constructor(private val handle: Long) {
    /** @param at @param until in hundredths of a second from the beginning of the piece. @param sure mean log probability of the words. @param nobody how likely it is that nobody spoke. */
    data class Line(val at: Long, val until: Long, val sure: Double, val nobody: Double, val text: String)

    /** @param sound one channel, 16 000 samples a second, between -1 and 1. @return null when it was stopped, or failed. */
    fun listen(sound: FloatArray, language: String, threads: Int): List<Line>? = listen(handle, sound, language, threads)?.lines()?.mapNotNull { l ->
        val (at, until, sure, nobody, text) = l.split('\t', limit = 5).takeIf { it.size == 5 } ?: return@mapNotNull null
        Line(at.toLong(), until.toLong(), sure.toDoubleOrNull() ?: 0.0, nobody.toDoubleOrNull() ?: 0.0, text.trim()).takeIf { it.text.isNotEmpty() }
    }

    /** From any thread: [listen] comes back within a moment. */
    fun stop() = stop(handle)
    fun close() = close(handle)

    private external fun listen(handle: Long, sound: FloatArray, language: String, threads: Int): String?
    private external fun stop(handle: Long)
    private external fun close(handle: Long)
    private external fun open(path: String): Long

    companion object {
        val possible: Boolean get() = android.os.Process.is64Bit()

        private val loaded: Boolean by lazy {
            // Written by the kernel: what this processor can do.
            val quick = runCatching { File("/proc/cpuinfo").readText() }.getOrDefault("").let { "asimddp" in it && "asimdhp" in it }
            (quick && runCatching { System.loadLibrary("hearing_dot") }.isSuccess) || runCatching { System.loadLibrary("hearing") }.isSuccess
        }

        /** Reads the whole model in memory: off the main thread. */
        fun open(model: File): Hearing? {
            if (!possible || !loaded) return null
            val h = Hearing(0).open(model.path)
            return if (h == 0L) null else Hearing(h)
        }
    }
}
