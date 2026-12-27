// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ai

import androidx.annotation.StringRes
import io.github.joynix28.dialer.R
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** What went wrong, in words the user can act on. [detail] is the service's own sentence. */
class AiException(val kind: Kind, val detail: String = "") : IOException(kind.name + " " + detail) {
    enum class Kind(@StringRes val text: Int) {
        KEY(R.string.ai_err_key), QUOTA(R.string.ai_err_quota), SIZE(R.string.ai_err_size), NETWORK(R.string.ai_err_network), SERVICE(R.string.ai_err_service), ANSWER(R.string.ai_err_answer)
    }

    companion object {
        fun of(t: Throwable): AiException = t as? AiException ?: if (t is IOException) AiException(Kind.NETWORK, t.message.orEmpty()) else AiException(Kind.ANSWER, t.message.orEmpty())
    }
}

/** Blocking HTTPS, without a library: a few requests a day do not deserve one. */
internal object Http {
    class Reply(val body: String, private val c: HttpURLConnection) { fun header(name: String): String? = c.getHeaderField(name) }

    fun send(method: String, url: String, headers: Map<String, String>, type: String? = null, length: Long = -1, body: ((java.io.OutputStream) -> Unit)? = null, timeoutMs: Int = 90_000): Reply {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = timeoutMs
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                if (type != null) c.setRequestProperty("Content-Type", type)
                if (length >= 0) c.setFixedLengthStreamingMode(length) else c.setChunkedStreamingMode(0)
                c.outputStream.use(body)
            }
            val code = c.responseCode
            val text = (if (code < 400) c.inputStream else c.errorStream)?.use { it.text() }.orEmpty()
            if (code >= 400) throw AiException(
                when (code) { 401, 403 -> AiException.Kind.KEY; 429 -> AiException.Kind.QUOTA; 413 -> AiException.Kind.SIZE; else -> AiException.Kind.SERVICE },
                "$code " + reason(text),
            )
            return Reply(text, c)
        } finally {
            c.disconnect()
        }
    }

    fun json(url: String, headers: Map<String, String>, body: JSONObject): JSONObject {
        val b = body.toString().toByteArray()
        return parse(send("POST", url, headers, "application/json", b.size.toLong(), { it.write(b) }).body)
    }

    fun parse(s: String): JSONObject = runCatching { JSONObject(s) }.getOrElse { throw AiException(AiException.Kind.ANSWER, s.take(120)) }

    /** One file and a few fields, as browsers send forms. */
    fun form(url: String, headers: Map<String, String>, fields: Map<String, String>, fileName: String, mime: String, bytes: ByteArray): JSONObject {
        val edge = "----joynix" + java.lang.Long.toHexString(System.nanoTime())
        val head = ByteArrayOutputStream()
        fields.forEach { (k, v) -> head.write("--$edge\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n$v\r\n".toByteArray()) }
        head.write("--$edge\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\nContent-Type: $mime\r\n\r\n".toByteArray())
        val tail = "\r\n--$edge--\r\n".toByteArray()
        return parse(send("POST", url, headers, "multipart/form-data; boundary=$edge", head.size().toLong() + bytes.size + tail.size, { o -> head.writeTo(o); o.write(bytes); o.write(tail) }).body)
    }

    private fun InputStream.text(): String = bufferedReader().readText()

    /** Google, OpenAI-style and Cloudflare errors all hold a sentence somewhere. */
    private fun reason(body: String): String = runCatching {
        val o = JSONObject(body.trim().removePrefix("[").removeSuffix("]"))
        o.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() } ?: o.optJSONArray("errors")?.optJSONObject(0)?.optString("message").orEmpty()
    }.getOrDefault("").ifBlank { body.take(120) }.take(220)
}
