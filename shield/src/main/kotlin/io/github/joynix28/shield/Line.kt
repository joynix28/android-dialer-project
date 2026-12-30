// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.shield

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import dev.lyo.callrec.aidl.IRecorderService
import io.github.joynix28.dialer.assistant.Bridge
import io.github.joynix28.dialer.assistant.EchoGate
import io.github.joynix28.dialer.assistant.Pcm
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.telecom.RouteKind
import io.github.joynix28.dialer.voice.Ear
import io.github.joynix28.dialer.voice.Ears
import io.github.joynix28.mark.Finder
import io.github.joynix28.mark.Marker
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/** The user's voice on its way out of the phone: taken from the microphone, marked, and handed to the call in its place. */
internal class Line(private val ctx: Context, private val service: IRecorderService) {
    private val audio = ctx.getSystemService(AudioManager::class.java)

    // --- Calls of other apps

    /** Lasts as long as [app] is in its call. @return false when it never heard us: its voice left as it was. */
    suspend fun app(app: String): Boolean {
        var heard = false
        val p = ParcelFileDescriptor.createPipe()
        val ear = withContext(Dispatchers.IO) { trial() ?: listOf(CALL, RECOGNITION, MIC).firstNotNullOfOrNull { open(it) } }
        if (ear == null) { Journal.add("app", "no microphone", true); p.forEach { it.close() }; return false }
        val ok = runCatching { service.startSwap(p[0]) }.getOrDefault(false)
        p[0].close()
        if (!ok) { Journal.add("app", "refused: ${info()}", true); ear.close(); p[1].close(); return false }
        Journal.add("app", "$app, through ${ear.name}, ${info()}")
        try {
            coroutineScope {
                val talk = launch(Dispatchers.IO) { runInterruptible { FileOutputStream(p[1].fileDescriptor).use { out -> mark(ear) { out.write(Pcm.bytes(it)) } } } }
                var gone = 0; var other = 0
                while (isActive && talk.isActive && gone < 8) {
                    delay(250)
                    val who = runCatching { service.swapApp() }.getOrDefault("")
                    gone = if (who.isEmpty()) gone + 1 else 0
                    if (who.startsWith("!")) { if (!heard) Journal.add("app", "it hears us"); heard = true; other = 0; Shield.now.value = Now(Step.ON, app, sure = true) }
                    // It says it records from the real microphone. Said, but the voice goes on: to stop it by mistake would leave silence.
                    else if (who.isNotEmpty() && ++other == 12) { Journal.add("app", "it seems to listen to another microphone, ${info()}", true); heard = false; Shield.now.value = Now(Step.NO_WAY, app) }
                }
                talk.cancel()
            }
        } catch (e: CancellationException) { throw e } catch (t: Throwable) { Journal.add("app", "${t.javaClass.simpleName} ${t.message}", true) } finally {
            withContext(NonCancellable + Dispatchers.IO) { runCatching { service.stopSwap() }; ear.close(); runCatching { p[1].close() }; Journal.add("app", "over, ${info()}") }
        }
        return heard
    }

    private fun info() = runCatching { service.swapInfo() }.getOrDefault("")

    // --- Ordinary calls

    /** Ways into a call, see CallBridge: first those that keep the true voice off the line for certain. */
    private val ways = listOf(110, 100, 111, 101, 102, 103, 1010, 1000, 1012, 1002, 10, 0, 11, 1, 12, 2, 13, 3)

    /**
     * Lasts as long as the call, or until [again] says that the other person hears nothing.
     * @param out ways that were tried and not good; the one that just failed is added.
     * @return false when none is left.
     */
    suspend fun call(out: MutableSet<Int>, again: () -> Boolean): Boolean {
        val good = Shield.good
        var bridge: Bridge? = null; var ear: Ear? = null; var way = 0
        try {
            withContext(Dispatchers.IO) {
                for (w in ways.filter { it !in out }.sortedByDescending { it == good?.first }) {
                    if (!isActive || !inCall()) return@withContext
                    val b = Bridge(ctx, service).apply { solo = true }
                    if (!b.open(w)) { out += w; continue }
                    val muted = w % 1000 >= 100
                    if (muted) delay(300) else unmute()
                    val e = trial() ?: Ears.find(service, good?.second.orEmpty())?.let { x -> if (x.name.startsWith("shell-2") && Ears.echoes(b, x)) { x.close(); null } else x }
                    if (e == null) { Journal.add("call", "way $w: nobody hears", true); b.close(); out += w; continue }
                    bridge = b; ear = e; way = w
                    return@withContext
                }
            }
            val b = bridge ?: return false; val e = ear ?: return false
            Journal.add("call", "way $way through ${e.name}, ${b.info()}")
            // What comes out of the phone must not go back as if the user had said it, nor their words come back from the other phone.
            val here = EchoGate(30); val there = EchoGate(60)
            b.shape = { f -> there.own(f); if (there.echoing) for (i in f.indices) f[i] = (f[i] / 12).toShort() }
            b.hearOn(route(), false, false)
            val t0 = SystemClock.elapsedRealtime()
            coroutineScope {
                val listen = launch(Dispatchers.IO) { b.listen { here.reference(it) } }
                var most = 0
                val talk = launch(Dispatchers.IO) {
                    runInterruptible {
                        mark(e, gate = { f -> if (!here.own(f)) f.fill(0) }) { f ->
                            most = maxOf(most, f.maxOf { kotlin.math.abs(it.toInt()) })
                            if (b.until - SystemClock.elapsedRealtime() > 400) b.flush()
                            there.reference(f); b.say(f)
                        }
                    }
                }
                Shield.now.value = Now(Step.ON)
                // What leaves for the network, listened to like the other phone will hear it.
                val proof = launch(Dispatchers.IO) { runInterruptible { prove(t0) { Shield.now.value = Now(Step.ON, sure = true) } } }
                var on = route(); var checked = false
                while (isActive && listen.isActive && talk.isActive && inCall() && !again()) {
                    delay(250)
                    route().let { if (it != on) { on = it; b.hearOn(it, false, false) } }
                    // The user has spoken, and nothing left the phone: this way leads nowhere.
                    if (!checked && most > 2_500) {
                        checked = true
                        val left = withContext(Dispatchers.IO) { b.uplink() }
                        Journal.add("call", "way $way: loudest sound out $left, ${b.info()}")
                        if (left in 0..30) { out += way; break }
                    }
                }
                // Before anything waits for them: both only end once the line is given back.
                withContext(NonCancellable + Dispatchers.IO) { b.close() }
                talk.cancel(); listen.cancel(); proof.cancel(); runCatching { service.stop() }
            }
            // Half a minute and no complaint: tried first next time.
            if (again()) out += way else if (SystemClock.elapsedRealtime() - t0 > 30_000 && way !in out) Shield.good = way to e.name.substringBefore('/')
            return true
        } finally { withContext(NonCancellable + Dispatchers.IO) { bridge?.close(); ear?.close(); unmute() } }
    }

    /** Heard by the other person from the moment it is set. A new array each time: the same sentence may be said again. */
    @Volatile private var said: ShortArray? = null
    suspend fun say() { Spoken.sound(ctx)?.let { said = it.copyOf(); Journal.add("spoken", "${it.size / Bridge.RATE} s, ${Shield.tongue.value}") } }

    private fun prove(t0: Long, yes: () -> Unit) {
        val p = ParcelFileDescriptor.createPipe()
        val ok = runCatching { service.startSingleRecord(2 /* VOICE_UPLINK */, Bridge.RATE, 16 /* mono */, p[1]) }.onFailure { Journal.add("proof", "${it.javaClass.simpleName} ${it.message}") }.getOrDefault(0)
        p[1].close()
        if (ok != 1) { Journal.add("proof", "this phone does not let the line be listened to"); p[0].close(); return }
        val f = Finder(); val b = ByteArray(6_400); var n = 0; var top = 0
        runCatching {
            java.io.DataInputStream(java.io.FileInputStream(p[0].fileDescriptor)).use { i ->
                while (!Thread.currentThread().isInterrupted && !f.found) {
                    i.readFully(b); f.hear(b, b.size); top = maxOf(top, Pcm.shorts(b).maxOf { kotlin.math.abs(it.toInt()) })
                    if (++n % 50 == 0) Journal.add("proof", "after ${n / 5} s: loudest $top, best ${"%.1f".format(f.best)}")
                }
            }
        }
        if (f.found) { Journal.add("proof", "the signal is on the line, ${(SystemClock.elapsedRealtime() - t0) / 1000} s after the beginning"); yes() }
        runCatching { service.stop() }
    }

    fun inCall() = audio.mode.let { it == AudioManager.MODE_IN_CALL || it == 5 /* MODE_CALL_REDIRECT, our own */ }

    private fun unmute() { runCatching { if (audio.isMicrophoneMute) audio.isMicrophoneMute = false } }

    private fun route(): RouteKind = when (audio.communicationDevice?.type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> RouteKind.SPEAKER
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> RouteKind.EARPIECE
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET -> RouteKind.BLUETOOTH
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET -> RouteKind.WIRED
        else -> RouteKind.EARPIECE
    }

    // --- The voice

    /** Blocking, until interrupted or the microphone ends. Frames of 20 ms. */
    private fun mark(ear: Ear, gate: (ShortArray) -> Unit = {}, to: (ShortArray) -> Unit) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        // Said in place of the user, whole and loud; they speak right after.
        var words = said; var at = 0
        val marker = Marker(if (Shield.strong.value) 4f else 2.5f)
        // A little ahead: what comes late once must not leave a hole.
        repeat(4) { to(ShortArray(Bridge.FRAME)) }
        val t0 = SystemClock.elapsedRealtime(); var made = 0L; var least = Long.MAX_VALUE; var turns = 0; var lost = 0L
        while (!Thread.currentThread().isInterrupted) {
            // Behind the clock for a whole second: that much will never come.
            least = minOf(least, (SystemClock.elapsedRealtime() - t0) * Bridge.RATE / 1000 - made)
            if (++turns % 50 == 0) { if (least > 640) { marker.skip(least.toInt()); made += least; lost += least }; least = Long.MAX_VALUE; if (turns % 1_500 == 0) Journal.add("voice", "lost ${lost * 1000 / Bridge.RATE} ms in ${turns / 50} s") }
            made += Bridge.FRAME
            val f = ShortArray(Bridge.FRAME)
            if (ear.read(f) < 1) { Journal.add("voice", "${ear.name} ended", true); return }
            gate(f)
            if (words !== said) { words = said; at = 0 }
            words?.let { w -> if (at < w.size) { for (i in f.indices) f[i] = if (at + i < w.size) w[at + i] else 0; at += f.size } }
            marker.write(f); to(f)
        }
    }

    private fun open(source: Int): Ear? = Ears.all(service).firstOrNull { it.first == "shell-$source" }?.second?.runCatching { invoke() }?.getOrNull() ?: shell(source)

    private fun shell(source: Int): Ear? {
        val p = ParcelFileDescriptor.createPipe()
        val ok = runCatching { service.startEar(source, Bridge.RATE, p[1]) }.getOrDefault(0); p[1].close()
        if (ok != 1) { p[0].close(); return null }
        val i = java.io.DataInputStream(java.io.FileInputStream(p[0].fileDescriptor))
        return Ear("shell-$source", { x -> val b = ByteArray(x.size * 2); runCatching { i.readFully(b); Pcm.shorts(b).copyInto(x); x.size }.getOrDefault(-1) }) { runCatching { service.stopEar() }; p[0].close() }
    }

    /** On the emulator nobody speaks: a voice in a file, at the pace of a microphone. */
    private fun trial(): Ear? {
        if (!BuildConfig.DEBUG) return null
        val f = File(ctx.getExternalFilesDir(null), "voice.raw").takeIf { it.exists() } ?: return null
        val all = Pcm.shorts(f.readBytes()); var at = 0; var next = SystemClock.elapsedRealtime()
        return Ear("file", { x -> for (i in x.indices) x[i] = all[(at + i) % all.size]; at += x.size; next += x.size * 1000L / Bridge.RATE; Thread.sleep((next - SystemClock.elapsedRealtime()).coerceAtLeast(0)); x.size }) {}
    }

    private companion object { const val MIC = 1; const val RECOGNITION = 6; const val CALL = 7 }
}
