// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.recording

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import io.github.joynix28.dialer.assistant.Pcm
import io.github.joynix28.dialer.desk.Resampler
import java.io.File

/** Any sound file the phone can open, as bare samples. */
internal object SoundFile {
    /** An address for [read], of a recording in the app or in the folder of the user. */
    fun uri(path: String): Uri = if (path.startsWith("content:")) Uri.parse(path) else Uri.fromFile(File(path))

    /**
     * Blocking. Handed over as it comes, a long call would not fit in memory.
     * @param to samples a second. @param sides the two channels of a stereo file each on their own, else everything in one.
     * @param give returns false when it has enough. @return false when there is no sound in it. Throws when it does not open.
     */
    fun read(ctx: Context, uri: Uri, to: Int, sides: Boolean = false, give: (Array<ShortArray>) -> Boolean): Boolean {
        val x = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            x.setDataSource(ctx, uri, null)
            val track = (0 until x.trackCount).firstOrNull { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return false
            x.selectTrack(track)
            val f = x.getTrackFormat(track)
            val c = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME) ?: return false).also { codec = it }
            c.configure(f, null, null, 0)
            c.start()
            var rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var coding = AudioFormat.ENCODING_PCM_16BIT
            var fit: List<Resampler>? = null
            val info = MediaCodec.BufferInfo()
            var fed = false
            var idle = 0
            var more = true
            while (more && idle < 400) {
                if (!fed) {
                    val i = c.dequeueInputBuffer(5_000)
                    if (i >= 0) {
                        val n = x.readSampleData(c.getInputBuffer(i)!!, 0)
                        if (n < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true } else { c.queueInputBuffer(i, 0, n, x.sampleTime, 0); x.advance() }
                    }
                }
                val o = c.dequeueOutputBuffer(info, 5_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val g = c.outputFormat
                    rate = g.getInteger(MediaFormat.KEY_SAMPLE_RATE); channels = g.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (g.containsKey(MediaFormat.KEY_PCM_ENCODING)) coding = g.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    fit = null
                } else if (o >= 0) {
                    idle = 0
                    val b = c.getOutputBuffer(o)
                    if (b != null && info.size > 0) {
                        val bytes = ByteArray(info.size)
                        b.position(info.offset); b.get(bytes)
                        val apart = sides && channels == 2
                        val r = fit ?: List(if (apart) 2 else 1) { Resampler(rate, to) }.also { fit = it }
                        val now = if (apart) Pcm.split(Pcm.samples(bytes, coding, 1)) else arrayOf(Pcm.samples(bytes, coding, channels))
                        val out = Array(now.size) { r[it].push(now[it]) }
                        if (out[0].isNotEmpty()) more = give(out)
                    }
                    c.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                } else idle++
            }
            if (more) fit?.let { l -> Array(l.size) { l[it].end() } }?.let { if (it[0].isNotEmpty()) give(it) }
            return true
        } finally {
            codec?.let { runCatching { it.stop() }; it.release() }
            x.release()
        }
    }
}
