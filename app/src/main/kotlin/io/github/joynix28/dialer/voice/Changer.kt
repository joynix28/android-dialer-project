// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.voice

import io.github.joynix28.voicelab.NativeVoice
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** From 24 to 16 kHz, without the whistle that skipping samples would add. */
internal class Down {
    private val past = FloatArray(TAPS)
    private var at = 0
    private var phase = 0

    fun push(x: FloatArray): ShortArray {
        val out = ShortArray(x.size * 2 / 3 + 2)
        var n = 0
        for (v in x) {
            past[at] = v; at = (at + 1) % TAPS
            // Two moments wanted for every three received: at 0 and at 1.5.
            when (phase) {
                0 -> out[n++] = read(0)
                1 -> Unit
                else -> out[n++] = read(1)
            }
            phase = (phase + 1) % 3
        }
        return out.copyOf(n)
    }

    private fun read(half: Int): Short {
        var s = 0f
        val h = FIR[half]
        for (k in 0 until TAPS) s += h[k] * past[(at - 1 - k + 2 * TAPS) % TAPS]
        return (s * 32_767f).toInt().coerceIn(-32_768, 32_767).toShort()
    }

    private companion object {
        const val TAPS = 32
        /** The same filter read on the samples and half-way between them. Cut at 7.2 kHz. */
        val FIR = Array(2) { half ->
            FloatArray(TAPS) { k ->
                val t = k - (TAPS - 1) / 2.0 - half * 0.5
                val fc = 2 * 7_200.0 / 24_000
                val s = if (t == 0.0) fc else sin(PI * fc * t) / (PI * t)
                (s * (0.54 + 0.46 * cos(2 * PI * t / (TAPS + 1)))).toFloat()
            }.let { f -> val sum = f.sum(); FloatArray(TAPS) { f[it] / sum } }
        }
    }
}

/** A voice in, another voice out, both at 16 kHz. Not from two threads at once. */
internal class Changer(private val voices: Voices) : Turner {
    private var voice = voices.picked.value
    private var engine = NativeVoice(voices.folder.path, voice.speaker)
    private val down = Down()

    /** @param x a multiple of 160 samples. */
    override fun push(x: ShortArray): ShortArray {
        val want = voices.picked.value
        if (want != voice) { val next = NativeVoice(voices.folder.path, want.speaker); engine.close(); engine = next; voice = want }
        return down.push(engine.push(FloatArray(x.size) { x[it] / 32_768f }, voices.pitch()))
    }

    override fun close() = engine.close()
}
