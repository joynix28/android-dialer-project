// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ai

import android.os.SystemClock
import androidx.annotation.StringRes
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.system.Net
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject

/** What went wrong, in words the user can act on. [detail] is the service's own sentence. */
class AiException(val kind: Kind, val detail: String = "") : IOException(kind.name + " " + detail) {
    enum class Kind(@StringRes val text: Int) {
        /** Nothing was entered. */
        NONE(R.string.ai_err_none),
        KEY(R.string.ai_err_key), QUOTA(R.string.ai_err_quota), SIZE(R.string.ai_err_size), NETWORK(R.string.ai_err_network), SLOW(R.string.ai_err_slow),
        REGION(R.string.ai_err_region), /** Too many people at once: it passes. */ BUSY(R.string.ai_err_busy), SERVICE(R.string.ai_err_service), ANSWER(R.string.ai_err_answer), /** The user does without the internet. */ OFFLINE(R.string.net_stopped_text), /** The one on the phone. */ EAR(R.string.ear_err), SILENCE(R.string.ai_err_silence), FILE(R.string.ai_err_file),
    }

    /** Worth asking again in a few minutes. */
    val passing: Boolean get() = kind == Kind.BUSY || kind == Kind.QUOTA || kind == Kind.SLOW || kind == Kind.NETWORK

    companion object {
        fun of(t: Throwable): AiException = t as? AiException ?: when (t) {
            is Net.Closed -> AiException(Kind.OFFLINE)
            is SocketTimeoutException -> AiException(Kind.SLOW)
            is IOException -> AiException(Kind.NETWORK, t.message.orEmpty())
            else -> AiException(Kind.ANSWER, t.message.orEmpty())
        }
    }
}

/** The moment by which an answer must be there, carried along by the coroutine that waits for it. */
internal class Deadline(private val at: Long) : AbstractCoroutineContextElement(Deadline) {
    fun left(): Int = (at - SystemClock.elapsedRealtime()).coerceIn(0, 600_000).toInt()

    companion object Key : CoroutineContext.Key<Deadline> {
        fun after(ms: Long) = Deadline(SystemClock.elapsedRealtime() + ms)
    }
}

/** Blocking HTTPS, without a library: a few requests a day do not deserve one. */
internal object Http {
    class Reply(val body: String, private val c: HttpURLConnection) { fun header(name: String): String? = c.getHeaderField(name) }

    fun send(method: String, url: String, headers: Map<String, String>, type: String? = null, length: Long = -1, body: ((java.io.OutputStream) -> Unit)? = null, timeoutMs: Int = 90_000, keep: Boolean = true): Reply {
        val t0 = SystemClock.elapsedRealtime()
        // Host and last word only: some addresses hold an account.
        val what = method + " " + url.substringAfter("//").substringBefore('/') + " …" + url.substringBefore('?').takeLastWhile { it != '/' }
        val c = Net.open(url, keep = keep)
        val done = Net.watch { c.disconnect() }
        try {
            c.requestMethod = method
            c.connectTimeout = 12_000
            c.readTimeout = timeoutMs.coerceAtLeast(1_000)
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                if (type != null) c.setRequestProperty("Content-Type", type)
                if (length >= 0) c.setFixedLengthStreamingMode(length) else c.setChunkedStreamingMode(0)
                c.outputStream.use(body)
            }
            val code = c.responseCode
            val text = (if (code < 400) c.inputStream else c.errorStream)?.use { it.text() }.orEmpty()
            Journal.add("http", "$what $code, ${SystemClock.elapsedRealtime() - t0} ms, sent ${length.coerceAtLeast(0) / 1024} KB" + if (code >= 400) ", " + reason(text) else "")
            if (code >= 400) throw failure(code, reason(text))
            return Reply(text, c)
        } catch (e: IOException) {
            if (e !is AiException) Journal.add("http", "$what failed after ${SystemClock.elapsedRealtime() - t0} ms: ${e.javaClass.simpleName} ${e.message.orEmpty()}", true)
            throw e
        } finally {
            done(); c.disconnect()
        }
    }

    /** An answer that comes piece by piece: [open], then [next] until null. [close], from any thread, lets go of whoever waits in either. */
    class Events(private val url: String, private val headers: Map<String, String>, private val body: JSONObject, private val timeoutMs: Int) : AutoCloseable {
        private val t0 = SystemClock.elapsedRealtime()
        private val what = "POST " + url.substringAfter("//").substringBefore('/') + " …" + url.substringBefore('?').takeLastWhile { it != '/' }
        private val c = Net.open(url, keep = true)
        private val done = Net.watch { c.disconnect() }
        private var lines: java.io.BufferedReader? = null
        private var count = 0

        /** Blocking. */
        fun open() {
            try {
                c.requestMethod = "POST"
                c.connectTimeout = 6_000
                c.readTimeout = timeoutMs.coerceAtLeast(1_000)
                headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                c.setRequestProperty("Content-Type", "application/json")
                c.doOutput = true
                val b = body.toString().toByteArray()
                c.setFixedLengthStreamingMode(b.size)
                c.outputStream.use { it.write(b) }
                val code = c.responseCode
                if (code >= 400) {
                    val why = reason(c.errorStream?.use { it.text() }.orEmpty())
                    Journal.add("http", "$what $code, ${SystemClock.elapsedRealtime() - t0} ms, $why")
                    throw failure(code, why)
                }
                lines = c.inputStream.bufferedReader()
            } catch (e: IOException) {
                if (e !is AiException) Journal.add("http", "$what failed after ${SystemClock.elapsedRealtime() - t0} ms: ${e.javaClass.simpleName} ${e.message.orEmpty()}", true)
                throw e
            }
        }

        /** Blocking. */
        fun next(): JSONObject? {
            while (true) {
                val l = lines?.readLine() ?: return null
                if (!l.startsWith("data:")) continue
                if (count++ == 0) Journal.add("http", "$what 200, first piece after ${SystemClock.elapsedRealtime() - t0} ms")
                return parse(l.substring(5).trim())
            }
        }

        override fun close() { done(); c.disconnect() }
    }

    /** Google answers 400, not 401, to a wrong key and to a country it does not serve. */
    private fun failure(code: Int, why: String) = AiException(
        when {
            "location is not supported" in why -> AiException.Kind.REGION
            code == 401 || code == 403 || "API key" in why -> AiException.Kind.KEY
            code == 429 -> AiException.Kind.QUOTA
            code == 413 -> AiException.Kind.SIZE
            code in 500..599 -> AiException.Kind.BUSY
            else -> AiException.Kind.SERVICE
        },
        "$code $why".trim(),
    )

    fun json(url: String, headers: Map<String, String>, body: JSONObject, timeoutMs: Int = 90_000): JSONObject {
        val b = body.toString().toByteArray()
        return parse(send("POST", url, headers, "application/json", b.size.toLong(), { it.write(b) }, timeoutMs).body)
    }

    fun parse(s: String): JSONObject = runCatching { JSONObject(s) }.getOrElse { throw AiException(AiException.Kind.ANSWER, s.take(120)) }

    /** One file and a few fields, as browsers send forms. */
    /**
     * A file, piece by piece. @param on goes on from what an earlier try left in [f]. @param told how much of it is there, each time a hundredth more is.
     */
    suspend fun download(url: String, f: File, size: Long, on: Boolean = false, told: (Float) -> Unit) {
        val had = if (on) f.length() else 0
        Net.use(url) { c ->
            c.connectTimeout = 15_000; c.readTimeout = 30_000
            if (had > 0) c.setRequestProperty("Range", "bytes=$had-")
            val code = c.responseCode
            // Nothing after its last byte: it was whole.
            if (had > 0 && code == 416) return
            if (code != 200 && code != 206) throw IOException("HTTP $code")
            val from = if (code == 206) had else 0
            val all = c.contentLengthLong.takeIf { it > 0 }?.plus(from) ?: size
            var got = from
            var last = -1
            c.inputStream.use { i -> FileOutputStream(f, from > 0).use { o ->
                val b = ByteArray(64 * 1024)
                while (true) {
                    val n = i.read(b); if (n < 0) break
                    currentCoroutineContext().ensureActive()
                    o.write(b, 0, n); got += n
                    val pc = if (all > 0) (got * 100 / all).toInt() else 0
                    if (pc != last) { last = pc; told(pc / 100f) }
                }
            } }
            if (all > 0 && got != all) throw IOException("$got of $all bytes")
        }
    }

    fun form(url: String, headers: Map<String, String>, fields: Map<String, String>, fileName: String, mime: String, bytes: ByteArray, timeoutMs: Int = 90_000): JSONObject {
        val edge = "----joynix" + java.lang.Long.toHexString(System.nanoTime())
        val head = ByteArrayOutputStream()
        fields.forEach { (k, v) -> head.write("--$edge\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n$v\r\n".toByteArray()) }
        head.write("--$edge\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\nContent-Type: $mime\r\n\r\n".toByteArray())
        val tail = "\r\n--$edge--\r\n".toByteArray()
        return parse(send("POST", url, headers, "multipart/form-data; boundary=$edge", head.size().toLong() + bytes.size + tail.size, { o -> head.writeTo(o); o.write(bytes); o.write(tail) }, timeoutMs).body)
    }

    private fun InputStream.text(): String = bufferedReader().readText()

    /** Google, OpenAI-style and Cloudflare errors all hold a sentence somewhere. */
    private fun reason(body: String): String = runCatching {
        val o = JSONObject(body.trim().removePrefix("[").removeSuffix("]"))
        o.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() } ?: o.optJSONArray("errors")?.optJSONObject(0)?.optString("message").orEmpty()
    }.getOrDefault("").ifBlank { body.take(120) }.take(220)
}
