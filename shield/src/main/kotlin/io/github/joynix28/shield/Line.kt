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
import io.github.joynix28.mark.Mine
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import io.github.joynix28.mark.Marker
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
        val ok = runCatching { service.startSwap(p[0]) }.getOrDefault(false)
        p[0].close()
        if (!ok) { Journal.add("app", "refused: ${info()}", true); p[1].close(); return false }
        val own = Own()
        try {
            coroutineScope {
                // The signal goes first: the microphone joins as soon as it is open.
                val talk = launch(Dispatchers.IO) { runInterruptible { FileOutputStream(p[1].fileDescriptor).use { out -> mark(own) { out.write(Pcm.bytes(it)) } } } }
                val ear = withContext(Dispatchers.IO) { (trial() ?: listOf(CALL, RECOGNITION, MIC).firstNotNullOfOrNull { open(it) }).also { own.ear = it } }
                if (ear == null) { Journal.add("app", "no microphone", true); talk.cancel(); return@coroutineScope }
                Journal.add("app", "$app, through ${ear.name}, ${info()}")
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
            withContext(NonCancellable + Dispatchers.IO) { runCatching { service.stopSwap() }; own.ear?.close(); runCatching { p[1].close() }; Journal.add("app", "over, ${info()}") }
        }
        return heard
    }

    private fun info() = runCatching { service.swapInfo() }.getOrDefault("")

    // --- Ordinary calls

    /** Ways into a call, see CallBridge: first those that keep the true voice off the line for certain. */
    private val ways = listOf(110, 100, 111, 101, 102, 103, 1010, 1000, 1012, 1002, 10, 0, 11, 1, 12, 2, 13, 3)

    /** How a try ended. Whichever it is, the microphone is the user's again. */
    enum class Went { /** The call is over, or was protected until then. */ OVER, /** To be opened again, the same way. */ AGAIN, /** The phone does not open it. */ REFUSED, /** Open, and nobody heard. */ SILENT }

    private val xiaomi = android.os.Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")

    /** In the order to try them: the one that was good, then those that are not known to lead nowhere. */
    fun order(all: Boolean): List<Int> {
        // On a Xiaomi 15 those that end in 0 are refused, each after more than a second: those that end in 1 are not.
        val good = good()?.first; val bad = if (all) emptySet() else Shield.bad
        return ways.filter { it !in bad || it == good }.sortedWith(compareByDescending<Int> { it == good }.thenBy { xiaomi && it % 10 == 0 }.thenBy { xiaomi && it == 111 })
    }
    /** The usual mute and nothing more: the driver's own switch might silence the ear that hears through it, see RecorderService.translating. */
    fun good(): Pair<Int, String>? = Shield.good ?: if (xiaomi && 101 !in Shield.bad) 101 to "" else null

    /**
     * One way, for as long as the call lasts, or until [deaf] says that the other person hears nothing.
     * @param patience for the search of a microphone: meanwhile nobody hears the user.
     */
    suspend fun call(way: Int, patience: Long, deaf: () -> Boolean): Went {
        if (!inCall()) return Went.OVER
        val b = Bridge(ctx, service).apply { solo = true }
        // Our own shutting of it is not the user's.
        val was = runCatching { audio.isMicrophoneMute }.getOrDefault(false)
        var open = false
        try {
            // Ten thousand more leaves the earpiece to the phone, see CallBridge.
            withContext(Dispatchers.IO) { open = b.open(way + if (Shield.native.value) 10_000 else 0) && !refused() }
            return if (open) through(b, way, was, good()?.takeIf { it.first == way }?.second.orEmpty(), patience, deaf) else Went.REFUSED
        } finally {
            // Even when all of this is given up halfway: a line left open keeps the microphone of the phone shut until the end of the call.
            withContext(NonCancellable + Dispatchers.IO) { b.close(); giveBack(was) }
        }
    }

    /** The user is heard again. Asked until it is so: some phones are slow to let go. */
    private fun giveBack(was: Boolean) {
        if (was) return
        for (i in 0 until 8) { if (!runCatching { audio.isMicrophoneMute }.getOrDefault(false)) { if (i > 0) Journal.add("call", "microphone given back after ${i * 150} ms"); return }; unmute(); Thread.sleep(150) }
        Journal.add("call", "the microphone stays shut", true)
    }

    private suspend fun through(b: Bridge, way: Int, was: Boolean, first: String, patience: Long, deaf: () -> Boolean): Went {
        val own = Own()
        val t0 = SystemClock.elapsedRealtime()
        var went = Went.SILENT
        try {
            // What comes out of the phone must not go back as if the user had said it, nor their words come back from the other phone.
            val here = EchoGate(30, if (route() == RouteKind.SPEAKER) 0.6f else 0.2f); val there = EchoGate(60)
            b.shape = { f -> there.own(f); if (there.echoing) for (i in f.indices) f[i] = (f[i] / 12).toShort() }
            val native = Shield.native.value
            fun hear() = b.hearOn(route(), Shield.native.value, Shield.nativeLoud.value)
            hear()
            aloud = { b.aloud }
            coroutineScope {
                val listen = launch(Dispatchers.IO) { b.listen { here.reference(it) } }
                var most = 0
                // The signal goes first, while the microphones are still being tried.
                val talk = launch(Dispatchers.IO) {
                    runInterruptible {
                        mark(own, speaks = true, was = was, gate = { f -> if (!here.own(f)) f.fill(0) }) { f ->
                            if (own.ear != null) most = maxOf(most, f.maxOf { kotlin.math.abs(it.toInt()) })
                            if (b.until - SystemClock.elapsedRealtime() > 400) b.flush()
                            there.reference(f); b.say(f)
                        }
                    }
                }
                var proof: Job? = null
                try {
                    val e = withContext(Dispatchers.IO) {
                        if (way % 1000 >= 100) delay(300) else unmute()
                        (trial() ?: Ears.find(service, first, t0 + patience)?.let { x -> if (x.name.startsWith("shell-2") && Ears.echoes(b, x)) { x.close(); null } else x }).also { own.ear = it }
                    }
                    if (e == null) Journal.add("call", "way $way: nobody hears, after ${SystemClock.elapsedRealtime() - t0} ms", true)
                    else {
                        Journal.add("call", "way $way through ${e.name}, after ${SystemClock.elapsedRealtime() - t0} ms, ${b.info()}")
                        Shield.now.value = Now(Step.ON)
                        // What leaves for the network, listened to like the other phone will hear it.
                        proof = launch(Dispatchers.IO) { runInterruptible { prove(t0) { Shield.good = way to e.name.substringBefore('/'); Shield.now.value = Now(Step.ON, sure = true) } } }
                        fun now() = Triple(route(), Shield.native.value, Shield.nativeLoud.value)
                        var on = now(); var checked = false
                        went = Went.OVER
                        while (isActive && inCall()) {
                            if (deaf()) { went = Went.SILENT; break }
                            // The line fell, or the microphone ended, and the call goes on.
                            if (!listen.isActive || !talk.isActive) { went = Went.AGAIN; break }
                            delay(250)
                            now().let { if (it != on) { on = it; hear() } }
                            // Without the redirection the earpiece was turned down as the line opened: once more, then.
                            if (!b.redirected && Shield.native.value != native) { went = Went.AGAIN; break }
                            // The user has spoken, and nothing left the phone: this way leads nowhere.
                            if (!checked && most > 2_500) {
                                checked = true
                                val left = withContext(Dispatchers.IO) { b.uplink() }
                                Journal.add("call", "way $way: loudest sound out $left, ${b.info()}")
                                if (left in 0..30) { went = Went.SILENT; break }
                            }
                        }
                        // A few seconds and no complaint: tried first next time.
                        if (went != Went.SILENT && SystemClock.elapsedRealtime() - t0 > 8_000) Shield.good = way to e.name.substringBefore('/')
                    }
                } finally {
                    // Before anything waits for them, and also when all of this is given up halfway: both only end once the line is given back.
                    withContext(NonCancellable) {
                        withContext(Dispatchers.IO) { b.close(); runCatching { service.stop() } }
                        talk.cancel(); listen.cancel(); proof?.cancel()
                    }
                }
            }
            return went
        } finally { aloud = null; withContext(NonCancellable + Dispatchers.IO) { b.close(); own.ear?.close(); unmute(); Shell.tell(ctx, null, speaks = false) } }
    }

    /** For the tests: a phone that lets nothing into its calls. */
    private fun refused() = BuildConfig.DEBUG && File(ctx.getExternalFilesDir(null), "refuse").exists()

    @Volatile private var aloud: (() -> Boolean)? = null

    /** The user hears the other person twice, or not at all: whichever it is, the other choice is the right one. */
    fun swapSound() {
        val here = aloud?.invoke() ?: return
        val loud = route() == RouteKind.SPEAKER
        Journal.add("call", "heard twice or not at all: ${if (here) "left to the phone" else "played here"}, ${route()}")
        if (loud) Shield.nativeLoud(here) else Shield.native(here)
    }

    /** The microphone of the user, once there is one. */
    private class Own { @Volatile var ear: Ear? = null }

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
    private fun mark(own: Own, speaks: Boolean? = null, was: Boolean = false, gate: (ShortArray) -> Unit = {}, to: (ShortArray) -> Unit) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        // Said in place of the user, whole and loud; they speak right after.
        var words = said; var at = 0
        // Nothing is added to the voice, unless the user asked for it: then a breath while nobody speaks.
        val marker = Marker(if (Shield.strong.value) 5f else 3f, if (Shield.strong.value) 12f else 0f).apply { open(); repeat(3) { move() } }
        val told = AtomicBoolean(); var records = false; val muted = AtomicReference<Boolean?>(null); var next = 25 + (0..5).random() // Each move makes the other phone begin again: not before it had the time to find the first place.
        // The phone app on this very phone has to know this voice as its owner's.
        fun tell() {
            val began = marker.began(Mine.clock())
            if (told.compareAndSet(false, true)) Shield.scope.launch(Dispatchers.IO) { try { Shell.tell(ctx, began, speaks, was).let { t -> records = t.recording; if (muted.getAndSet(t.muted) != t.muted) Journal.add("voice", "the mute button: ${t.muted}") } } finally { told.set(false) } }
        }
        tell()
        // A little ahead: what comes late once must not leave a hole.
        repeat(4) { to(ShortArray(Bridge.FRAME)) }
        val t0 = SystemClock.elapsedRealtime(); var made = 0L; var least = Long.MAX_VALUE; var turns = 0; var lost = 0L
        while (!Thread.currentThread().isInterrupted) {
            // Behind the clock for a whole second: that much will never come.
            least = minOf(least, (SystemClock.elapsedRealtime() - t0) * Bridge.RATE / 1000 - made)
            if (++turns % 50 == 0) { if (least > 640) { marker.skip(least.toInt()); made += least; lost += least }; least = Long.MAX_VALUE; if (turns % 1_500 == 0) Journal.add("voice", "lost ${lost * 1000 / Bridge.RATE} ms in ${turns / 50} s") }
            if (turns % 50 == 0 && (turns % 150 == 0 || records && turns / 50 >= next)) {
                // Two of us may be at the same place by chance: not for long, while this phone records.
                if (records && turns / 50 >= next) { marker.move(); next = turns / 50 + 30 + (0..10).random() }
                tell()
            } else if (speaks != null && turns % 15 == 0) tell() // Whoever touches the mute button wants it now.
            made += Bridge.FRAME
            val f = ShortArray(Bridge.FRAME)
            val ear = own.ear
            if (ear == null) (t0 + made * 1000 / Bridge.RATE - SystemClock.elapsedRealtime()).let { if (it > 0) Thread.sleep(it) }
            else { if (ear.read(f) < 1) { Journal.add("voice", "${ear.name} ended", true); return }; gate(f) }
            if (muted.get() == true) f.fill(0)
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
