// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import dev.lyo.callrec.aidl.IRecorderService
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.Executors

/** The app's end of the two pipes laid by the privileged service, see CallBridge in the userservice module. */
internal class Bridge(private val service: IRecorderService) {
    private var ears: ParcelFileDescriptor? = null
    private var mouth: ParcelFileDescriptor? = null
    private var out: FileOutputStream? = null
    private val writer = Executors.newSingleThreadExecutor()

    /** When the last word said so far will have been heard, on the elapsed-time clock. */
    @Volatile var until = 0L
        private set

    /** Blocking. True only when the voice really goes to the modem: elsewhere it would come out of the loudspeaker. */
    fun open(): Boolean {
        val heard = ParcelFileDescriptor.createPipe()
        val spoken = ParcelFileDescriptor.createPipe()
        ears = heard[0]
        mouth = spoken[1]
        out = FileOutputStream(spoken[1].fileDescriptor)
        val r = runCatching { service.startBridge(RATE, heard[1], spoken[0]) }.getOrDefault(0)
        heard[1].close()
        spoken[0].close()
        // Bits: 1 hearing, 2 speaking, 8 speaking confirmed on the modem. Some phones do not name the route at all.
        val route = runCatching { service.bridgeInfo() }.getOrNull().orEmpty()
        val ok = r and 3 == 3 && (r and 8 != 0 || "out=null" in route)
        if (!ok) close()
        return ok
    }

    /** Blocking until the call ends. */
    fun listen(onFrame: (ShortArray) -> Unit) {
        val fd = ears ?: return
        val b = ByteArray(FRAME * 2)
        runCatching {
            FileInputStream(fd.fileDescriptor).use { i ->
                while (true) {
                    var got = 0
                    while (got < b.size) { val n = i.read(b, got, b.size - got); if (n < 0) return; got += n }
                    onFrame(Pcm.shorts(b))
                }
            }
        }
    }

    fun say(pcm: ShortArray) {
        if (pcm.isEmpty()) return
        val now = SystemClock.elapsedRealtime()
        until = maxOf(until, now) + pcm.size * 1000L / RATE
        // Whole frames only: the other side reads them so.
        val b = Pcm.bytes(if (pcm.size % FRAME == 0) pcm else pcm.copyOf((pcm.size / FRAME + 1) * FRAME))
        runCatching { writer.execute { runCatching { out?.write(b) } } }
    }

    fun flush() { until = SystemClock.elapsedRealtime(); runCatching { service.flushBridge() } }

    fun close() {
        writer.shutdownNow()
        runCatching { service.stopBridge() }
        runCatching { out?.close() }
        runCatching { mouth?.close() }
        runCatching { ears?.close() }
        ears = null; mouth = null; out = null
    }

    companion object {
        const val RATE = 16_000
        const val FRAME = RATE / 50
    }
}
