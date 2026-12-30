// SPDX-License-Identifier: GPL-3.0-or-later
import io.github.joynix28.mark.*
import java.io.File
// Bench mark in out start | Bench find files...
fun main(a: Array<String>) {
    if (a[0] == "mark") {
        val b = File(a[1]).readBytes(); val s = ShortArray(b.size / 2) { ((b[2 * it + 1].toInt() shl 8) or (b[2 * it].toInt() and 255)).toShort() }
        val m = Marker(a[3].toFloat(), a.getOrElse(5) { "0" }.toFloat()); m.write(ShortArray(a[4].toInt())); if (a.size > 5) m.open(); val x = s + ShortArray(512); m.write(x)
        val o = ByteArray(s.size * 2); for (i in s.indices) { val v = x[i + 512].toInt(); o[2 * i] = v.toByte(); o[2 * i + 1] = (v shr 8).toByte() }; File(a[2]).writeBytes(o)
    } else for (f in a.drop(1)) {
        val b = File(f).readBytes(); val d = Finder(); var at = -1.0; var i = 0; val t = System.nanoTime(); val c = ByteArray(6400)
        while (i < b.size) { val n = minOf(1600, b.size - i); System.arraycopy(b, i, c, 0, n); if (d.hear(c, n) && at < 0) at = (i + n) / 32000.0; i += n }
        println("$f\t$at\t${d.best}\t${d.score}\t${(System.nanoTime() - t) / 1000000}\t${b.size / 32000}\t${d.most}\t${d.brief}\t${d.first}\t${d.doubt}")
    }
}
