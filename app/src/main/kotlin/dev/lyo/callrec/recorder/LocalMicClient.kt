// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.recorder

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.os.ParcelFileDescriptor
import dev.lyo.callrec.aidl.IRecorderService
import dev.lyo.callrec.core.L
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Last-resort transport: the app's own microphone, without Shizuku or ADB.
 *
 * Android never gives an ordinary app the other person's voice, so this hears the
 * user, plus the caller when the loudspeaker is on. Reports a "degraded" bypass so
 * the controller does not learn from it: its failures say nothing about Shizuku.
 *
 * Not in Androcord.
 */
class LocalMicClient(private val ctx: Context) : RecorderClient {
    private val local = MicService()
    private val _health = MutableStateFlow<DaemonHealth>(DaemonHealth.NoPermission)
    override val health: StateFlow<DaemonHealth> = _health
    private val _service = MutableStateFlow<IRecorderService?>(null)
    override val service: StateFlow<IRecorderService?> = _service

    override fun recompute() {
        val ok = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        _service.value = if (ok) local else null
        _health.value = if (ok) DaemonHealth.Bound(local) else DaemonHealth.NoPermission
    }

    override fun attach() = recompute()
    override fun detach() = Unit
    override fun bind() = recompute()
    override fun refresh() = recompute()
    override fun unbind(remove: Boolean) = local.stop()
    override suspend fun verifyHealth() = recompute()
    override suspend fun requestPermission(): Boolean {
        recompute()
        return _service.value != null
    }

    private class MicService : IRecorderService.Stub() {
        private val running = AtomicBoolean(false)
        @Volatile private var record: AudioRecord? = null
        @Volatile private var error: String? = null

        override fun getVersion(): Int = 1
        override fun getBypassHealth(): Int = DEGRADED
        override fun getState(): Int = if (running.get()) 3 else 0
        override fun getLastError(): String? = error

        /** Call audio needs a privileged process: every dual strategy ends here. */
        override fun startDualRecord(
            uplinkSource: Int, downlinkSource: Int, sampleRate: Int,
            uplinkFd: ParcelFileDescriptor, downlinkFd: ParcelFileDescriptor,
        ): Int = 0

        @SuppressLint("MissingPermission") // checked by recompute() before the service is exposed
        // The assistant needs Shizuku: this transport only carries recordings.
        override fun bridgeProbe(): Int = 0
        override fun startBridge(sampleRate: Int, way: Int, heard: ParcelFileDescriptor, spoken: ParcelFileDescriptor): Int { runCatching { heard.close() }; runCatching { spoken.close() }; return 0 }
        override fun flushBridge() = Unit
        override fun stopBridge() = Unit
        override fun bridgeInfo(): String? = null
        override fun bridgeUplink(): Int = -1
        override fun silenceCall(on: Boolean) = Unit
        override fun startRing(sound: ParcelFileDescriptor, rate: Int, volume: Float): Boolean { runCatching { sound.close() }; return false }
        override fun setRing(volume: Float) = Unit
        override fun stopRing() = Unit
        override fun ringInfo(): String = ""
        override fun ringHeard(session: Int): String = ""
        override fun startBoost(db: Int, device: Int, owner: android.os.IBinder): Int = 0
        override fun openBoost(on: Boolean) = Unit
        override fun boostPeak(): Int = -1
        override fun stopBoost() = Unit
        override fun boostInfo(): String? = null
        override fun startEar(source: Int, sampleRate: Int, pcmFd: ParcelFileDescriptor): Int { runCatching { pcmFd.close() }; return 0 }
        override fun stopEar() = Unit
        override fun hearApps(on: Boolean): Boolean = false
        override fun appInCall(): String = ""
        override fun hearInfo(): String = ""
        override fun armSwap(on: Boolean): Boolean = false
        override fun swapApp(): String = ""
        override fun startSwap(voice: ParcelFileDescriptor): Boolean { runCatching { voice.close() }; return false }
        override fun stopSwap() = Unit
        override fun swapInfo(): String = ""
        override fun emergency(): Int = -1
        override fun lend(app: String, ticket: String, port: Int, word: String): Boolean = false
        override fun setUp(what: String): String = "no shizuku"
        override fun restrictedSettings(): String = ""
        override fun getImsSetting(subId: Int, what: Int): Int = -1
        override fun setImsSetting(subId: Int, what: Int, on: Boolean): Boolean = false

        override fun startSingleRecord(source: Int, sampleRate: Int, channelMask: Int, pcmFd: ParcelFileDescriptor): Int {
            if (!running.compareAndSet(false, true)) return 0
            val rec = runCatching {
                val min = AudioRecord.getMinBufferSize(sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
                check(min > 0) { "getMinBufferSize=$min" }
                AudioRecord(source, sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT, maxOf(min * 2, sampleRate / 2))
            }.onFailure { error = it.message }.getOrNull()
            if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
                rec?.release()
                running.set(false)
                return 0
            }
            // The controller closes its copy as soon as this returns.
            val out = runCatching { ParcelFileDescriptor.dup(pcmFd.fileDescriptor) }.getOrNull()
            if (out == null) { rec.release(); running.set(false); return 0 }
            record = rec
            Thread({ pump(rec, out) }, "local-mic").apply { isDaemon = true; start() }
            return 1
        }

        private fun pump(rec: AudioRecord, fd: ParcelFileDescriptor) {
            val buf = ByteArray(4 * 1024)
            try {
                rec.startRecording()
                FileOutputStream(fd.fileDescriptor).use { out ->
                    while (running.get()) {
                        val n = rec.read(buf, 0, buf.size)
                        if (n < 0) { error = "read=$n"; break }
                        if (n > 0) out.write(buf, 0, n)
                    }
                }
            } catch (t: Throwable) {
                error = t.message
                L.w("LocalMic", "pump ended: ${t.message}")
            } finally {
                runCatching { rec.stop() }
                rec.release()
                runCatching { fd.close() }
                record = null
                running.set(false)
            }
        }

        override fun stop() {
            running.set(false)
            // Give the pump time to let go of the microphone before the next strategy opens it.
            var waited = 0
            while (record != null && waited < 600) { Thread.sleep(20); waited += 20 }
        }
    }

    private companion object { const val DEGRADED = 1 }
}
