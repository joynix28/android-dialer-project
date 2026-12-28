// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.TextSearch

/** Where the address book keeps a contact. */
data class Origin(val kind: Kind, /** Address of the account, name of the SIM card or of the app. */ val name: String = "") {
    enum class Kind { PHONE, GOOGLE, SIM, MAKER, WORK, APP, OTHER }

    companion object {
        private val sim = Regex("(^|[^a-z])[eu]?sim([^a-z]|$)")
        private val apps = mapOf(
            "whatsapp.w4b" to "WhatsApp Business", "whatsapp" to "WhatsApp", "telegram" to "Telegram", "thoughtcrime" to "Signal", "viber" to "Viber", "wechat" to "WeChat", "tencent.mm" to "WeChat",
            "skype" to "Skype", "threema" to "Threema", "facebook" to "Facebook", "linkedin" to "LinkedIn", "duo" to "Google Meet", "tachyon" to "Google Meet",
        )
        private val makers = mapOf("xiaomi" to "Xiaomi", "samsung" to "Samsung", "osp.app" to "Samsung", "huawei" to "Huawei", "hihonor" to "Honor", "oppo" to "Oppo", "heytap" to "Oppo", "vivo" to "Vivo", "oneplus" to "OnePlus")

        /**
         * Makers name the phone's own memory and the SIM cards in many ways.
         * @param sims account types Android itself gives to SIM cards. @param local account type it gives to the phone.
         */
        fun of(type: String?, account: String?, sims: Set<String> = emptySet(), local: String? = null): Origin {
            val t = type?.lowercase().orEmpty()
            val name = account.orEmpty()
            if (type in sims || t.isNotEmpty() && sim.containsMatchIn(t)) return Origin(Kind.SIM, name.takeUnless { it == type || it.contains('.') }.orEmpty())
            if (t.isEmpty() || type == local) return Origin(Kind.PHONE)
            if (t == "com.google") return Origin(Kind.GOOGLE, name)
            apps.entries.firstOrNull { it.key in t }?.let { return Origin(Kind.APP, it.value) }
            if (listOf("local", "phone", "device", "unactivated", "default").any { it in t }) return Origin(Kind.PHONE)
            if ("exchange" in t || "outlook" in t || "microsoft" in t || "eas" in t.split('.')) return Origin(Kind.WORK, name)
            makers.entries.firstOrNull { it.key in t }?.let { return Origin(Kind.MAKER, if ('@' in name) name else it.value) }
            return Origin(Kind.OTHER, name)
        }
    }
}

/**
 * The same person kept twice: once by Google, once by the phone or the SIM card. Android joins most of
 * them by itself, not all. The lists show them once; the address book is left as it is. Pure code.
 */
object Twins {
    /** Same name, whatever the capitals and accents, and nothing against it: a number in common, or one side without any. */
    fun same(a: Contact, b: Contact, iso: String): Boolean = plain(a.name).let { it.isNotEmpty() && it == plain(b.name) } &&
        (a.phones.isEmpty() || b.phones.isEmpty() || a.phones.any { p -> b.phones.any { PhoneNumbers.same(p.number, it.number, iso) } })

    fun plain(name: String): String = TextSearch.fold(name).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.sorted().joinToString(" ")

    /** Groups of two or more, in the order of the list. @param apart pairs that are known to be two people. */
    fun groups(all: List<Contact>, iso: String, apart: Set<Pair<Long, Long>> = emptySet()): List<List<Contact>> = all.groupBy { plain(it.name) }.values.filter { it.size > 1 }.flatMap { l ->
        val out = ArrayList<MutableList<Contact>>()
        // Two people called alike, each with their own number, stay two; one without a number joins nobody then.
        val (with, without) = l.partition { it.phones.isNotEmpty() }
        with.forEach { c -> out.filter { g -> g.any { same(it, c, iso) } }.let { hits -> if (hits.isEmpty()) out += mutableListOf(c) else { hits.first() += c; hits.drop(1).forEach { hits.first() += it; out.remove(it) } } } }
        if (out.size <= 1) { if (out.isEmpty()) out += ArrayList<Contact>(); out.first() += without }
        out.filter { g -> g.size > 1 && (apart.isEmpty() || g.indices.none { i -> (i + 1 until g.size).any { Merge.split(g[i], g[it], apart) } }) }
    }

    fun join(l: List<Contact>, iso: String): Contact {
        // The one with a picture speaks for all of them.
        val head = l.firstOrNull { it.photoUri != null } ?: l.maxBy { it.phones.size }
        val phones = ArrayList<PhoneItem>()
        (listOf(head) + l).forEach { c -> c.phones.forEach { p -> if (phones.none { PhoneNumbers.same(it.number, p.number, iso) }) phones += p } }
        return head.copy(
            phones = phones, starred = l.any { it.starred }, company = l.firstNotNullOfOrNull { c -> c.company.takeIf { it.isNotBlank() } }.orEmpty(),
            ids = (head.ids + l.flatMap { it.ids }).distinct(), origins = l.flatMap { it.origins }.toSet(),
        )
    }

    /** The list with each person once. */
    fun once(all: List<Contact>, iso: String, apart: Set<Pair<Long, Long>> = emptySet()): List<Contact> {
        val groups = groups(all, iso, apart)
        if (groups.isEmpty()) return all
        val place = HashMap<Long, Contact>()
        val gone = HashSet<Long>()
        groups.forEach { g -> val j = join(g, iso); place[g.first().id] = j; g.drop(1).forEach { gone += it.id } }
        return all.mapNotNull { c -> if (c.id in gone) null else place[c.id] ?: c }
    }
}
