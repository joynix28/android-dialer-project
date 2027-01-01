// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.ParcelFileDescriptor
import dev.lyo.callrec.aidl.IRecorderService
import io.github.joynix28.dialer.assistant.Bridge
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.voicelab.NativeMic
import java.io.FileInputStream

/** One open microphone at 16 kHz. [read] fills the array or says it is over with a number below one. */
internal class Ear(val name: String, private val reader: (ShortArray) -> Int, private val closer: () -> Unit) : AutoCloseable {
    fun read(x: ShortArray): Int = reader(x)
    override fun close() { runCatching(closer) }
}

/**
 * The ordinary mute of a call is the only thing that keeps the true voice off the line on every phone,
 * but it silences the captures of the microphone too. Most of them: depending on the phone, some path
 * still hears. These are the paths, the quickest first; which one works is found by listening.
 */
@SuppressLint("MissingPermission") // asked before the button works
internal object Ears {
    private const val RATE = 16_000
    private const val PLAIN = 1; private const val UPLINK = 2; private const val CAMERA = 5; private const val RECOGNITION = 6
    private const val CALL = 7; private const val RAW = 9; private const val PERFORMANCE = 10; private const val HOTWORD = 1999

    /** What an ear is called, and how it opens. */
    fun all(service: IRecorderService): List<Pair<String, () -> Ear>> = listOf(
        direct(RECOGNITION, true), direct(RAW, true), direct(PERFORMANCE, true), direct(RECOGNITION, false),
        plain(RAW), plain(PERFORMANCE), plain(CAMERA), plain(CALL), plain(RECOGNITION),
        shell(service, HOTWORD), shell(service, RAW), shell(service, PLAIN), shell(service, UPLINK),
    )

    fun ordinary(): Ear = plain(RECOGNITION).second()

    private fun direct(preset: Int, alone: Boolean) = "direct-$preset${if (alone) "a" else ""}".let { n -> n to { NativeMic(preset, alone).let { m -> Ear("$n/${m.kind}", m::read, m::close) } } }

    private fun plain(source: Int) = "app-$source".let { n ->
        n to {
            val r = AudioRecord(source, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(RATE / 5 * 2, AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)))
            if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); error("refused") }
            val help = listOfNotNull(runCatching { AcousticEchoCanceler.create(r.audioSessionId)?.apply { enabled = true } }.getOrNull(), runCatching { NoiseSuppressor.create(r.audioSessionId)?.apply { enabled = true } }.getOrNull())
            r.startRecording()
            Ear(n, { x -> var got = 0; while (got < x.size) { val k = r.read(x, got, x.size - got, AudioRecord.READ_BLOCKING); if (k <= 0) return@Ear -1; got += k }; got }) { help.forEach { runCatching { it.release() } }; runCatching { r.stop() }; r.release() }
        }
    }

    /** Through the part of the app that Shizuku runs: it may open what an app may not. */
    private fun shell(service: IRecorderService, source: Int) = "shell-$source".let { n ->
        n to {
            val p = ParcelFileDescriptor.createPipe()
            val ok = runCatching { service.startEar(source, RATE, p[1]) }.getOrDefault(0)
            p[1].close()
            if (ok != 1) { p[0].close(); error("refused") }
            val i = FileInputStream(p[0].fileDescriptor)
            Ear(n, { x ->
                val b = ByteArray(x.size * 2)
                var got = 0
                var idle = 0
                while (got < b.size) {
                    // Asked first: a source that never answers must not hold the call.
                    if (i.available() <= 0) { if (++idle > 100) return@Ear -1; Thread.sleep(10); continue }
                    idle = 0
                    val k = i.read(b, got, b.size - got); if (k <= 0) return@Ear -1; got += k
                }
                for (s in x.indices) x[s] = ((b[s * 2 + 1].toInt() shl 8) or (b[s * 2].toInt() and 0xFF)).toShort()
                x.size
            }) { runCatching { service.stopEar() }; p[0].close() }
        }
    }

    /** A muted microphone gives perfect zeros; the quietest room does not. Blocking, a third of a second at most. */
    fun hears(e: Ear): Boolean {
        val x = ShortArray(640)
        var alive = 0
        for (i in 0 until 9) {
            if (e.read(x) < 1) return false
            // The first blocks may come from before the mute.
            if (i >= 3 && x.count { it.toInt() != 0 } > x.size / 10 && ++alive >= 2) return true
        }
        return false
    }

    /** What is said into the call comes back in this ear: it would feed on itself for ever. A short soft tone tells. */
    fun echoes(b: Bridge, e: Ear): Boolean {
        val f = 2 * Math.PI * 1_000 / RATE
        b.say(ShortArray(RATE * 2 / 5) { (1_500 * Math.sin(f * it)).toInt().toShort() })
        val x = ShortArray(640)
        var most = 0.0
        for (i in 0 until 20) {
            if (e.read(x) < 1) return true
            var re = 0.0; var im = 0.0; var all = 1.0
            x.forEachIndexed { k, v -> re += v * Math.cos(f * k); im += v * Math.sin(f * k); all += v.toDouble() * v }
            // Share of the sound that is this very tone.
            if (all / x.size > 400) most = maxOf(most, (re * re + im * im) * 2 / (x.size * all))
        }
        Journal.add("voice", "${e.name}: tone back at ${(most * 100).toInt()} %")
        return most > 0.6
    }

    /** Opens the first one that hears although the microphone is off. @param first tried before the others. @param until then the search is given up. */
    fun find(service: IRecorderService, first: String, until: Long): Ear? {
        val tried = StringBuilder()
        for ((name, open) in all(service).sortedByDescending { it.first == first }) {
            if (android.os.SystemClock.elapsedRealtime() > until) { tried.append(" no time left"); break }
            val e = runCatching(open).getOrNull()
            if (e == null) { tried.append(' ').append(name).append("=refused"); continue }
            val ok = runCatching { hears(e) }.getOrDefault(false)
            tried.append(' ').append(e.name).append(if (ok) "=hears" else "=silent")
            if (ok) { Journal.add("voice", "ears:$tried"); return e }
            e.close()
        }
        Journal.add("voice", "ears:$tried")
        return null
    }
}
