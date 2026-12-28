// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.voicelab

/** The microphone at 16 kHz through AAudio. @param preset as in MediaRecorder.AudioSource. @param alone asks for a stream shared with nobody. */
class NativeMic(preset: Int, alone: Boolean) : AutoCloseable {
    private external fun open(preset: Int, alone: Boolean): Long
    private external fun kind(handle: Long): Int
    private external fun read(handle: Long, out: ShortArray): Int
    private external fun close(handle: Long)
    private var handle = open(preset, alone).also { check(it != 0L) { "refused" } }

    /** 1: really alone, 2: low latency. */
    val kind: Int = kind(handle)
    @Synchronized fun read(out: ShortArray): Int = if (handle == 0L) -1 else read(handle, out)
    @Synchronized override fun close() { val h = handle; handle = 0; if (h != 0L) close(h) }

    private companion object { init { System.loadLibrary("voicelab") } }
}
