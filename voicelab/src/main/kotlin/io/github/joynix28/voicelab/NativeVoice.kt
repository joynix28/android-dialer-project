// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.voicelab

/** One voice being put on. Mono, 16 kHz in, 24 kHz out, blocks of a multiple of 160 samples. Loading takes a moment: never on the main thread. */
class NativeVoice(folder: String, speaker: Int) : AutoCloseable {
    private external fun create(path: String, speaker: Int): Long
    private external fun process(handle: Long, input: FloatArray, pitch: Int): FloatArray
    private external fun destroy(handle: Long)
    private var handle = create(folder, speaker)

    /** @param pitch semitones, -12 to 12. */
    @Synchronized fun push(x: FloatArray, pitch: Int): FloatArray { check(handle != 0L); return process(handle, x, pitch) }
    @Synchronized override fun close() { val h = handle; handle = 0; if (h != 0L) destroy(h) }

    private companion object { init { System.loadLibrary("voicelab") } }
}
