// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

import io.github.joynix28.dialer.core.PhoneNumbers

/**
 * Entries that look like one person. [sure]: nothing speaks against it, joining them all at once is safe.
 * The others are shown one by one: a couple shares a landline, a father and a son share a name.
 */
data class Proposal(val people: List<Contact>, val why: Why, val sure: Boolean) {
    enum class Why { NAME, NUMBER, EMAIL, NAMESAKE, SPELLING }
    /** Stays the same whatever the order. */
    val key: String get() = people.flatMap { it.ids }.sorted().joinToString("-")
}

/** Finds people entered several times. Pure code. */
object Merge {
    /** More people than that behind one number or address: a switchboard, a family, not one person. */
    private const val CROWD = 4

    fun words(name: String): List<String> = Twins.plain(name).split(' ').filter { it.isNotEmpty() }

    /** "Jean Dupont", "J. Dupont", "Jean" or a bare number may be one person; "Marie Dupont" is another. */
    fun fits(a: String, b: String): Boolean {
        if (a.none(Char::isLetter) || b.none(Char::isLetter)) return true
        val (short, long) = listOf(words(a), words(b)).sortedBy { it.size }
        val left = long.toMutableList()
        var whole = 0
        // Whole words first, so that an initial does not take the place of one.
        for (w in short.sortedByDescending { it.length }) {
            val hit = left.firstOrNull { it == w } ?: left.firstOrNull { (w.length == 1 || it.length == 1) && it.first() == w.first() } ?: return false
            if (hit == w && w.length > 1) whole++
            left.remove(hit)
        }
        return whole > 0
    }

    /** One letter added, missing, changed or swapped with its neighbour, never the first one of a word: "Pierre" and "Tierre" are not a slip. */
    fun near(a: String, b: String): Boolean {
        if (a == b || kotlin.math.abs(a.length - b.length) > 1) return false
        if (a.filter(Char::isDigit) != b.filter(Char::isDigit)) return false
        if (a.split(' ').map { it.firstOrNull() } != b.split(' ').map { it.firstOrNull() }) return false
        val i = a.commonPrefixWith(b).length
        val x = a.substring(i); val y = b.substring(i)
        return when {
            x.length == y.length -> x.drop(1) == y.drop(1) || x.length > 1 && x[0] == y[1] && x[1] == y[0] && x.drop(2) == y.drop(2)
            x.length > y.length -> x.drop(1) == y
            else -> y.drop(1) == x
        }
    }

    /**
     * @param mails addresses of each entry. @param apart pairs the user, or Android, keeps as two people.
     * @return the sure ones first.
     */
    fun find(all: List<Contact>, mails: Map<Long, List<String>>, apart: Set<Pair<Long, Long>>, iso: String): List<Proposal> {
        val sure = ArrayList<Proposal>()
        var left = all
        // Joining two entries can bring a third one in: twice is enough in any real address book.
        for (why in listOf(Proposal.Why.NAME, Proposal.Why.NUMBER, Proposal.Why.EMAIL, Proposal.Why.NUMBER)) {
            val groups = when (why) {
                Proposal.Why.NAME -> Twins.groups(left, iso, apart)
                Proposal.Why.NUMBER -> byNumber(left, iso).mapNotNull { agree(it, apart) }
                else -> byMail(left, mails).mapNotNull { agree(it, apart) }
            }
            for (g in disjoint(groups)) {
                val ids = g.mapTo(HashSet()) { it.id }
                val one = Twins.join(g, iso)
                // An entry already put in a group takes its group along.
                val old = sure.filter { p -> p.people.any { x -> g.any { x.id in it.ids } } }
                sure.removeAll(old)
                val people = (old.flatMap { it.people } + g.filter { c -> old.none { o -> o.people.any { it.id in c.ids } } }).distinctBy { it.id }
                sure += Proposal(people, old.firstOrNull()?.why ?: why, true)
                left = left.mapNotNull { if (it.id == g.first().id) one else if (it.id in ids) null else it }
            }
        }
        val doubt = LinkedHashMap<String, Proposal>()
        fun ask(g: List<Contact>, why: Proposal.Why) {
            // Those told apart leave; what remains must still be worth asking.
            val l = ArrayList<Contact>()
            g.forEach { c -> if (l.none { split(it, c, apart) }) l += c }
            val ids = l.mapTo(HashSet()) { it.id }
            // Already asked, alone or with more people.
            if (l.size in 2..CROWD && doubt.values.none { p -> p.people.mapTo(HashSet()) { it.id }.containsAll(ids) }) Proposal(l, why, false).let { doubt[it.key] = it }
        }
        byNumber(left, iso).forEach { ask(it, Proposal.Why.NUMBER) }
        byMail(left, mails).forEach { ask(it, Proposal.Why.EMAIL) }
        // One first name alone says nothing.
        left.filter { words(it.name).size > 1 }.groupBy { Twins.plain(it.name) }.values.filter { it.size > 1 }.forEach { ask(it, Proposal.Why.NAMESAKE) }
        spelling(left).forEach { ask(it, Proposal.Why.SPELLING) }
        val place = all.withIndex().associate { (i, c) -> c.id to i }
        return sure.sortedBy { place[it.people.first().id] } + doubt.values.sortedBy { place[it.people.first().id] }
    }

    /**
     * A picture given to one entry shows on the others of the same person: same number, names that fit.
     * For the lists only, nothing is written.
     */
    fun lend(all: List<Contact>, iso: String): List<Contact> {
        if (all.none { it.photoUri == null } || all.none { it.photoUri != null }) return all
        val from = HashMap<Long, Contact>()
        byNumber(all, iso).forEach { g ->
            if (g.size > CROWD) return@forEach
            g.filter { it.photoUri == null }.forEach { c -> g.firstOrNull { it.photoUri != null && fits(it.name, c.name) }?.let { from.putIfAbsent(c.id, it) } }
        }
        return if (from.isEmpty()) all else all.map { c -> from[c.id]?.let { c.copy(photoUri = it.photoUri, largePhotoUri = it.largePhotoUri) } ?: c }
    }

    /** The name to keep: the fullest one, then the one written with care. */
    fun best(people: List<Contact>): Contact = people.maxWith(
        compareBy<Contact> { c -> if (c.name.any(Char::isLetter)) 1 else 0 }.thenBy { words(it.name).count { w -> w.length > 1 } }
            .thenBy { c -> if (c.name.any(Char::isUpperCase) && c.name.any(Char::isLowerCase)) 1 else 0 }.thenBy { c -> c.name.count { it.code > 127 } }
            .thenBy { if (it.photoUri != null) 1 else 0 }.thenBy { it.phones.size },
    )

    fun split(a: Contact, b: Contact, apart: Set<Pair<Long, Long>>): Boolean = apart.isNotEmpty() && a.ids.any { x -> b.ids.any { y -> minOf(x, y) to maxOf(x, y) in apart } }

    /** Every name fits every other one, and nobody was told apart. */
    private fun agree(g: List<Contact>, apart: Set<Pair<Long, Long>>): List<Contact>? =
        g.takeIf { l -> l.size in 2..CROWD && l.indices.all { i -> (i + 1 until l.size).all { j -> fits(l[i].name, l[j].name) && !split(l[i], l[j], apart) } } }

    private fun byNumber(all: List<Contact>, iso: String): List<List<Contact>> {
        val near = HashMap<String, MutableList<Pair<String, Contact>>>()
        all.forEach { c -> c.phones.forEach { p -> PhoneNumbers.digits(p.number).takeIf { it.length >= 6 }?.let { d -> near.getOrPut(d.takeLast(6)) { ArrayList(1) } += p.number to c } } }
        val out = LinkedHashMap<List<Long>, List<Contact>>()
        for (l in near.values) if (l.size > 1) for ((n, _) in l) {
            val g = l.filter { PhoneNumbers.same(it.first, n, iso) }.map { it.second }.distinctBy { it.id }
            if (g.size > 1) out[g.map { it.id }.sorted()] = g
        }
        return out.values.toList()
    }

    private fun byMail(all: List<Contact>, mails: Map<Long, List<String>>): List<List<Contact>> {
        val l = LinkedHashMap<String, MutableList<Contact>>()
        all.forEach { c -> c.ids.flatMap { mails[it].orEmpty() }.map { it.trim().lowercase() }.filter { '@' in it }.distinct().forEach { l.getOrPut(it) { ArrayList(1) } += c } }
        return l.values.filter { it.size > 1 }
    }

    /** Names that become the same with one letter taken out are the only ones worth comparing. */
    private fun spelling(all: List<Contact>): List<List<Contact>> {
        val names = all.filter { words(it.name).size > 1 }.groupBy { Twins.plain(it.name) }.filterKeys { it.length >= 8 }
        val hints = HashMap<String, MutableList<String>>()
        names.keys.forEach { n -> hints.getOrPut(n) { ArrayList(1) } += n; n.indices.mapTo(HashSet()) { n.removeRange(it, it + 1) }.forEach { hints.getOrPut(it) { ArrayList(1) } += n } }
        val pairs = LinkedHashSet<Pair<String, String>>()
        for (l in hints.values) for (i in l.indices) for (j in i + 1 until l.size) if (near(l[i], l[j])) pairs += minOf(l[i], l[j]) to maxOf(l[i], l[j])
        return pairs.map { (a, b) -> names.getValue(a) + names.getValue(b) }
    }

    /** One entry in two groups: the first group wins, the other one is looked at again afterwards. */
    private fun disjoint(groups: List<List<Contact>>): List<List<Contact>> { val used = HashSet<Long>(); return groups.filter { g -> g.none { it.id in used }.also { if (it) g.forEach { c -> used += c.id } } } }
}
