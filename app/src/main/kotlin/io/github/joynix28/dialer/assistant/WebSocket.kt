// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.assistant

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** Frames of RFC 6455, client side. Pure code, tested on its own. */
internal object Frames {
    const val TEXT = 1
    const val BINARY = 2
    const val CLOSE = 8
    const val PING = 9
    const val PONG = 10

    class Frame(val op: Int, val last: Boolean, val data: ByteArray)

    /** Everything a client sends must be masked. */
    fun write(out: OutputStream, op: Int, data: ByteArray, mask: ByteArray) {
        out.write(0x80 or op)
        when {
            data.size < 126 -> out.write(0x80 or data.size)
            data.size < 65536 -> { out.write(0x80 or 126); out.write(data.size shr 8); out.write(data.size) }
            else -> { out.write(0x80 or 127); for (i in 7 downTo 0) out.write((data.size.toLong() shr (8 * i)).toInt()) }
        }
        out.write(mask)
        out.write(ByteArray(data.size) { (data[it].toInt() xor mask[it and 3].toInt()).toByte() })
    }

    fun read(input: InputStream, max: Int = 32 shl 20): Frame {
        val a = input.must()
        val b = input.must()
        var n = (b and 0x7F).toLong()
        if (n == 126L) n = (input.must().toLong() shl 8) or input.must().toLong()
        else if (n == 127L) { n = 0; repeat(8) { n = (n shl 8) or input.must().toLong() } }
        if (n < 0 || n > max) throw IOException("frame of $n bytes")
        val mask = if (b and 0x80 != 0) ByteArray(4) { input.must().toByte() } else null
        val data = ByteArray(n.toInt())
        var got = 0
        while (got < data.size) { val r = input.read(data, got, data.size - got); if (r < 0) throw EOFException(); got += r }
        if (mask != null) for (i in data.indices) data[i] = (data[i].toInt() xor mask[i and 3].toInt()).toByte()
        return Frame(a and 0x0F, a and 0x80 != 0, data)
    }

    private fun InputStream.must(): Int = read().also { if (it < 0) throw EOFException() }

    fun accept(key: String): String =
        Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()))
}

/** A small encrypted WebSocket client. Blocking; [read] on one thread, [send] from any. */
internal class WebSocket private constructor(private val socket: SSLSocket, private val input: InputStream, private val out: OutputStream) {
    private val random = SecureRandom()
    @Volatile var closed = false
        private set

    /** How long [read] waits; 0 for ever. */
    fun patience(ms: Int) { runCatching { socket.soTimeout = ms } }

    fun send(text: String) = frame(Frames.TEXT, text.toByteArray())

    @Synchronized private fun frame(op: Int, data: ByteArray) {
        if (closed) return
        Frames.write(out, op, data, ByteArray(4).also { random.nextBytes(it) })
        out.flush()
    }

    /** Next whole message as text, null once the other side is done. Some services send text in binary frames. */
    fun read(): String? {
        val whole = ByteArrayOutputStream()
        while (true) {
            val f = try { Frames.read(input) } catch (e: IOException) { if (closed) return null else throw e }
            when (f.op) {
                Frames.CLOSE -> {
                    val code = if (f.data.size >= 2) ((f.data[0].toInt() and 0xFF) shl 8) or (f.data[1].toInt() and 0xFF) else 1000
                    val why = if (f.data.size > 2) String(f.data, 2, f.data.size - 2) else ""
                    close()
                    if (code != 1000 && code != 1001) throw IOException("$code $why")
                    return null
                }
                Frames.PING -> frame(Frames.PONG, f.data)
                Frames.PONG -> Unit
                else -> { whole.write(f.data); if (f.last) return whole.toString("UTF-8") }
            }
        }
    }

    fun close() {
        if (closed) return
        runCatching { frame(Frames.CLOSE, byteArrayOf(3, 0xE8.toByte())) }
        closed = true
        runCatching { socket.close() }
    }

    companion object {
        fun connect(url: String, headers: Map<String, String> = emptyMap(), timeoutMs: Int = 10_000): WebSocket {
            val u = URI(url)
            require(u.scheme == "wss")
            val port = if (u.port > 0) u.port else 443
            val s = SSLSocketFactory.getDefault().createSocket() as SSLSocket
            try {
                s.connect(java.net.InetSocketAddress(u.host, port), timeoutMs)
                s.soTimeout = timeoutMs
                s.tcpNoDelay = true
                s.sslParameters = s.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS"; serverNames = listOf(javax.net.ssl.SNIHostName(u.host)) }
                s.startHandshake()
                // The socket factory alone does not check the name in the certificate on every Android version.
                if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(u.host, s.session)) throw IOException("certificate")
                val key = Base64.getEncoder().encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) })
                val out = BufferedOutputStream(s.outputStream, 32 shl 10)
                val path = u.rawPath.ifEmpty { "/" } + (u.rawQuery?.let { "?$it" } ?: "")
                out.write(buildString {
                    append("GET $path HTTP/1.1\r\nHost: ${u.host}\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\n")
                    headers.forEach { (k, v) -> append("$k: $v\r\n") }
                    append("\r\n")
                }.toByteArray())
                out.flush()
                val input = BufferedInputStream(s.inputStream, 64 shl 10)
                val status = line(input)
                var accepted = ""
                while (true) { val l = line(input); if (l.isEmpty()) break; if (l.startsWith("Sec-WebSocket-Accept:", true)) accepted = l.substringAfter(':').trim() }
                if (" 101" !in status || accepted != Frames.accept(key)) throw IOException(status)
                s.soTimeout = 0
                return WebSocket(s, input, out)
            } catch (t: Throwable) { runCatching { s.close() }; throw t }
        }

        private fun line(i: InputStream): String {
            val b = StringBuilder()
            while (true) { val c = i.read(); if (c < 0) throw EOFException(); if (c == '\n'.code) return b.toString().trimEnd('\r'); b.append(c.toChar()); if (b.length > 8192) throw IOException("header") }
        }
    }
}
