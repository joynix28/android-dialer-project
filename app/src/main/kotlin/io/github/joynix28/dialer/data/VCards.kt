// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.Base64

class VCard(
    val name: String, val given: String?, val family: String?, val phones: List<Pair<String, Kind>>, val emails: List<Pair<String, Kind>>,
    val company: String, val note: String, val address: String, val birthday: String, val photo: ByteArray?,
) {
    enum class Kind { MOBILE, HOME, WORK }
    val empty: Boolean get() = name.isBlank() && phones.isEmpty() && emails.isEmpty()
}

/** Reads .vcf files, versions 2.1 to 4.0, as written by phones, Google, iCloud and Outlook, and writes version 3.0. Pure code. */
object VCards {

    fun write(v: VCard): String = buildString {
        fun esc(t: String) = t.replace("\\", "\\\\").replace("\r", "").replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;")
        // Lines of 75 bytes at most, the next one begins with a space. A letter is never cut in two.
        fun put(l: String) {
            var used = 0
            for (c in l.codePoints().toArray()) {
                val t = String(Character.toChars(c))
                val size = t.toByteArray().size
                if (used + size > 74) { append("\r\n "); used = 1 }
                append(t); used += size
            }
            append("\r\n")
        }
        fun type(k: VCard.Kind) = when (k) { VCard.Kind.MOBILE -> "CELL"; VCard.Kind.HOME -> "HOME"; VCard.Kind.WORK -> "WORK" }
        put("BEGIN:VCARD")
        put("VERSION:3.0")
        put("N:" + esc(v.family.orEmpty()) + ";" + esc(v.given ?: if (v.family == null) v.name else "") + ";;;")
        put("FN:" + esc(v.name))
        v.phones.forEach { (n, k) -> put("TEL;TYPE=" + type(k) + ":" + esc(n)) }
        v.emails.forEach { (n, k) -> put("EMAIL;TYPE=" + (if (k == VCard.Kind.WORK) "WORK" else "HOME") + ":" + esc(n)) }
        if (v.company.isNotBlank()) put("ORG:" + esc(v.company))
        if (v.address.isNotBlank()) put("ADR;TYPE=HOME:;;" + esc(v.address) + ";;;;")
        if (v.birthday.isNotBlank()) put("BDAY:" + v.birthday)
        if (v.note.isNotBlank()) put("NOTE:" + esc(v.note))
        v.photo?.let { put("PHOTO;ENCODING=b;TYPE=JPEG:" + Base64.getEncoder().encodeToString(it)) }
        put("END:VCARD")
    }

    private class Line(val name: String, val params: Map<String, String>, val value: String)

    fun parse(bytes: ByteArray): List<VCard> {
        val out = ArrayList<VCard>()
        var card: ArrayList<Line>? = null
        for (raw in unfold(String(bytes, Charsets.UTF_8).removePrefix("\uFEFF"))) {
            val l = line(raw) ?: continue
            when {
                l.name == "BEGIN" && l.value.equals("VCARD", true) -> card = ArrayList()
                l.name == "END" && l.value.equals("VCARD", true) -> { card?.let { out += build(it) }; card = null }
                else -> card?.add(l)
            }
        }
        return out
    }

    /** Long lines continue on the next one, after a space; quoted-printable ones after a final "=". */
    private fun unfold(text: String): List<String> {
        val out = ArrayList<String>()
        var soft = false
        for (l in text.split("\r\n", "\n", "\r")) {
            when {
                soft -> out[out.lastIndex] = out.last().dropLast(1) + l
                (l.startsWith(" ") || l.startsWith("\t")) && out.isNotEmpty() -> out[out.lastIndex] = out.last() + l.drop(1)
                else -> out += l
            }
            soft = out.isNotEmpty() && out.last().endsWith("=") && "QUOTED-PRINTABLE" in out.last().substringBefore(':').uppercase()
        }
        return out
    }

    private fun line(raw: String): Line? {
        val colon = raw.indexOf(':').takeIf { it > 0 } ?: return null
        val head = raw.substring(0, colon).split(';')
        val params = HashMap<String, String>()
        head.drop(1).forEach { p ->
            // 2.1 writes "TEL;CELL:", later versions "TEL;TYPE=CELL:".
            val k = p.substringBefore('=', "TYPE").uppercase()
            val v = p.substringAfter('=').trim('"').uppercase()
            params[k] = params[k]?.let { "$it,$v" } ?: v
        }
        var value = raw.substring(colon + 1)
        val quoted = params["ENCODING"] == "QUOTED-PRINTABLE" || params["TYPE"]?.contains("QUOTED-PRINTABLE") == true
        if (quoted) value = unquote(value, runCatching { Charset.forName(params["CHARSET"] ?: "UTF-8") }.getOrDefault(Charsets.UTF_8))
        // Apple prefixes grouped lines: "item1.TEL".
        return Line(head[0].substringAfterLast('.').trim().uppercase(), params, value)
    }

    private fun unquote(s: String, cs: Charset): String {
        val out = ByteArrayOutputStream(s.length)
        var i = 0
        while (i < s.length) {
            val hex = if (s[i] == '=' && i + 2 <= s.lastIndex) s.substring(i + 1, i + 3).toIntOrNull(16) else null
            if (hex != null) { out.write(hex); i += 3 } else { out.write(s[i].toString().toByteArray(cs)); i++ }
        }
        return String(out.toByteArray(), cs)
    }

    /** Splits on unescaped separators, then removes the escapes. */
    private fun fields(v: String, sep: Char = ';'): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var i = 0
        while (i < v.length) {
            val c = v[i]
            when {
                c == '\\' && i + 1 < v.length -> { sb.append(if (v[i + 1] == 'n' || v[i + 1] == 'N') '\n' else v[i + 1]); i++ }
                c == sep -> { out += sb.toString().trim(); sb.setLength(0) }
                else -> sb.append(c)
            }
            i++
        }
        out += sb.toString().trim()
        return out
    }

    private fun text(v: String): String = fields(v, '\u0000').first()

    private fun kind(p: Map<String, String>): VCard.Kind {
        val t = p["TYPE"].orEmpty()
        return when { "WORK" in t -> VCard.Kind.WORK; "HOME" in t && "CELL" !in t -> VCard.Kind.HOME; else -> VCard.Kind.MOBILE }
    }

    private fun build(l: List<Line>): VCard {
        val n = l.firstOrNull { it.name == "N" }?.let { fields(it.value) }
        val given = n?.getOrNull(1)?.takeIf { it.isNotEmpty() }
        val family = n?.getOrNull(0)?.takeIf { it.isNotEmpty() }
        val company = l.firstOrNull { it.name == "ORG" }?.let { fields(it.value).first() }.orEmpty()
        val full = l.firstOrNull { it.name == "FN" }?.let { text(it.value) }.orEmpty().ifBlank { listOfNotNull(given, family).joinToString(" ") }.ifBlank { company }
        val bday = l.firstOrNull { it.name == "BDAY" }?.value?.trim().orEmpty().substringBefore('T')
        return VCard(
            name = full, given = given, family = family,
            phones = l.filter { it.name == "TEL" }.map { text(it.value).removePrefix("tel:").trim() to kind(it.params) }.filter { it.first.isNotEmpty() }.distinctBy { it.first },
            emails = l.filter { it.name == "EMAIL" }.map { text(it.value).trim() to kind(it.params) }.filter { it.first.isNotEmpty() }.distinctBy { it.first },
            company = company,
            note = l.firstOrNull { it.name == "NOTE" }?.let { text(it.value) }.orEmpty(),
            address = l.firstOrNull { it.name == "ADR" }?.let { fields(it.value).filter { f -> f.isNotEmpty() }.joinToString("\n") }.orEmpty(),
            // "19900512" and "1990-05-12" are the same day; "--0512" has no year.
            birthday = when {
                Regex("\\d{8}").matches(bday) -> bday.take(4) + "-" + bday.substring(4, 6) + "-" + bday.substring(6)
                Regex("--\\d{4}").matches(bday) -> "--" + bday.substring(2, 4) + "-" + bday.substring(4)
                Regex("\\d{4}-\\d{2}-\\d{2}|--\\d{2}-\\d{2}").matches(bday) -> bday
                else -> ""
            },
            photo = l.firstOrNull { it.name == "PHOTO" }?.let { p ->
                val data = if (p.value.startsWith("data:")) p.value.substringAfter("base64,", "") else if ("://" in p.value.take(12)) "" else p.value
                runCatching { Base64.getMimeDecoder().decode(data.trim()) }.getOrNull()?.takeIf { it.size > 100 }
            },
        )
    }
}
