// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import dev.lyo.callrec.aidl.IRecorderService
import io.github.joynix28.dialer.assistant.Bridge
import io.github.joynix28.dialer.assistant.Pcm
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.voicelab.NativeMic
import java.io.File
import java.io.FileInputStream

/** One open microphone at 16 kHz. [read] fills the array or says it is over with a number below one. */
internal class Ear(val name: String, private val reader: (ShortArray) -> Int, private val closer: () -> Unit) : AutoCloseable {
    fun read(x: ShortArray): Int = reader(x)
    override fun close() { runCatching(closer) }
}

/** Perfect zeros: a muted microphone, or one that Android gave to somebody else. The quietest room is never that quiet. */
internal fun dead(x: ShortArray): Boolean = x.count { it.toInt() != 0 } <= x.size / 10

/**
 * An ear that is open before the line is ours. What the user says while it changes hands is kept, and goes out right after: nobody
 * loses their first words to it.
 */
internal class Early(private val ear: Ear, /** Each block as it comes. */ private val also: (ShortArray) -> Unit = {}) : AutoCloseable {
    private val kept = ArrayDeque<ShortArray>()
    private val lock = java.lang.Object()
    @Volatile private var over = false

    init {
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
            while (!over) {
                val x = ShortArray(320)
                if (runCatching { ear.read(x) }.getOrDefault(-1) < 1) break
                also(x)
                synchronized(lock) { kept.addLast(x); while (kept.size > 100) kept.removeFirst(); lock.notifyAll() }
            }
            synchronized(lock) { over = true; lock.notifyAll() }
        }, "ear-early").apply { isDaemon = true; start() }
    }

    /** The line is being taken from now on: what came before went out by the real microphone. */
    fun cut() = synchronized(lock) { kept.clear() }

    /** With the microphone off the line, this one still hears. Blocking, [ms] at most. */
    fun hears(ms: Long): Boolean {
        val end = SystemClock.elapsedRealtime() + ms
        synchronized(lock) {
            while (true) {
                while (kept.isNotEmpty() && dead(kept.first())) kept.removeFirst()
                if (kept.count { !dead(it) } >= 5) return true
                val left = end - SystemClock.elapsedRealtime()
                if (over || left <= 0) return false
                lock.wait(left)
            }
        }
        @Suppress("UNREACHABLE_CODE") return false
    }

    /** As an ordinary one, from what was kept on. */
    fun ear() = Ear(ear.name, ::read, ::close)

    private fun read(x: ShortArray): Int {
        var got = 0
        synchronized(lock) {
            while (got < x.size) {
                while (kept.isEmpty() && !over) lock.wait(1_000)
                val f = kept.removeFirstOrNull() ?: return -1
                val n = minOf(f.size, x.size - got)
                f.copyInto(x, got, 0, n); got += n
                if (n < f.size) kept.addFirst(f.copyOfRange(n, f.size))
            }
        }
        return got
    }

    override fun close() { over = true; synchronized(lock) { lock.notifyAll() }; ear.close() }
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
    /** See RecorderService.translating. */
    private const val TRANSLATED = 10_000
    private val snapdragon = Build.HARDWARE == "qcom" || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && Build.SOC_MANUFACTURER in setOf("QTI", "Qualcomm")
    private const val CALL = 7; private const val RAW = 9; private const val PERFORMANCE = 10; private const val HOTWORD = 1999

    /** Without the noise of the room: perfectly silent while nobody speaks, perhaps. */
    fun cleaned(name: String): Boolean = (name.removePrefix("shell-").toIntOrNull() ?: 0) >= TRANSLATED

    /** What an ear is called, and how it opens. */
    fun all(service: IRecorderService?): List<Pair<String, () -> Ear>> = (if (snapdragon) listOf(shell(service, TRANSLATED + PLAIN), shell(service, TRANSLATED + RECOGNITION)) else emptyList()) + listOf(
        direct(RECOGNITION, true), direct(RAW, true), direct(PERFORMANCE, true), direct(RECOGNITION, false),
        plain(RAW), plain(PERFORMANCE), plain(CAMERA), plain(CALL), plain(RECOGNITION),
        shell(service, HOTWORD), shell(service, RAW), shell(service, PLAIN), shell(service, UPLINK),
    )

    /**
     * For a microphone that is open. Android silences the captures of an ordinary app during a call: first those of the part that Shizuku
     * runs, the one prepared for a voice before the bare ones. Blocking. @param first was good last time.
     */
    fun open(ctx: Context, service: IRecorderService, first: String): Ear? {
        standIn(ctx)?.let { return it }
        return pick(listOf(shell(service, CALL), shell(service, RECOGNITION), plain(CALL), plain(RECOGNITION), shell(service, RAW), shell(service, PLAIN)).sortedByDescending { it.first == first })
    }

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
    private fun shell(service: IRecorderService?, source: Int) = "shell-$source".let { n ->
        n to {
            val p = ParcelFileDescriptor.createPipe()
            val ok = runCatching { service!!.startEar(source, RATE, p[1]) }.getOrDefault(0)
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
            }) { runCatching { service!!.stopEar() }; p[0].close() }
        }
    }

    /** Of the last one that was listened to, for the journal: a muted one and a quiet one are not the same. */
    private var loudest = 0

    /** A muted microphone gives perfect zeros; the quietest room does not. Blocking, a third of a second at most. */
    fun hears(e: Ear): Boolean {
        val x = ShortArray(640)
        var alive = 0
        loudest = 0
        for (i in 0 until 9) {
            if (e.read(x) < 1) return false
            if (i >= 3) for (s in x) loudest = maxOf(loudest, kotlin.math.abs(s.toInt()))
            // The first blocks may come from before the mute.
            if (i >= 3 && !dead(x) && ++alive >= 2) return true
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

    /** The one that was good last time, without asking whether it hears. */
    fun early(ctx: Context, service: IRecorderService, name: String): Early? = (standIn(ctx) ?: all(service).firstOrNull { it.first == name }?.second?.runCatching { invoke() }?.getOrNull())?.let(::Early)

    /** An emulator can be told to have the driver of some phones, where the usual mute of a call silences every capture there is. */
    fun strict(ctx: Context): Boolean = Build.HARDWARE == "ranchu" && File(ctx.filesDir, "strict").exists()

    /** An emulator hears nothing: a test leaves a voice in a file, see tools/device/deep.py. It comes at the pace of a microphone. */
    fun standIn(ctx: Context): Ear? {
        if (Build.HARDWARE != "ranchu") return null
        val all = File(ctx.filesDir, "voice.pcm").takeIf { it.exists() }?.let { Pcm.shorts(it.readBytes()) } ?: return null
        var at = 0; var next = SystemClock.elapsedRealtime()
        return Ear("file", { x -> for (i in x.indices) x[i] = all[(at + i) % all.size]; at += x.size; next += x.size * 1000L / RATE; Thread.sleep((next - SystemClock.elapsedRealtime()).coerceAtLeast(0)); x.size }) {}
    }

    /**
     * Opens the first one that hears although the microphone is off. @param first tried before the others. @param until then the search is
     * given up, and when it is no longer [going]. @param skip known not to hear. @param silent told of each that does not.
     */
    fun find(service: IRecorderService, first: String, until: Long = Long.MAX_VALUE, skip: Set<String> = emptySet(), going: () -> Boolean = { true }, silent: (String) -> Unit = {}): Ear? {
        return pick(all(service).filter { it.first !in skip || it.first == first }.sortedByDescending { it.first == first }, until, going, silent)
    }

    private fun pick(list: List<Pair<String, () -> Ear>>, until: Long = Long.MAX_VALUE, going: () -> Boolean = { true }, silent: (String) -> Unit = {}): Ear? {
        val tried = StringBuilder()
        for ((name, open) in list) {
            if (SystemClock.elapsedRealtime() > until || !going()) { tried.append(" no time left"); break }
            val e = runCatching(open).getOrNull()
            if (e == null) { silent(name); tried.append(' ').append(name).append("=refused"); continue }
            val ok = runCatching { hears(e) }.getOrDefault(false)
            // The mute was lifted in the middle of it: what was heard says nothing.
            if (!going()) { tried.append(" given up"); e.close(); break }
            tried.append(' ').append(e.name).append(if (ok) "=hears" else "=silent").append('/').append(loudest)
            if (ok) { Journal.add("voice", "ears:$tried"); return e }
            silent(name)
            e.close()
        }
        Journal.add("voice", "ears:$tried")
        return null
    }
}
