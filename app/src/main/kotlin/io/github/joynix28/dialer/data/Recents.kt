// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.spam.SpamPacks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/** One line of the call list, ready to draw. */
data class CallRow(
    val group: CallGroup,
    val contactId: Long?,
    val name: String?,
    val photoUri: String?,
    val label: String,
    /** Regulator range the number belongs to, for people who are not contacts. */
    val packId: String?,
) {
    val entry: CallEntry get() = group.first
    val key: Long get() = group.key
}

/** Call log joined with the address book, so names and photos are always current. */
class Recents(scope: CoroutineScope, logs: CallLogs, contacts: Contacts, private val sims: Sims) {

    /** Null while loading. */
    val rows: StateFlow<List<CallRow>?> = combine(logs.groups, contacts.all) { groups, people ->
        groups?.let { join(it, people) }
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.WhileSubscribed(10_000), null)

    private fun join(groups: List<CallGroup>, people: List<Contact>?): List<CallRow> {
        val iso = sims.countryIso
        val index = HashMap<String, Pair<Contact, PhoneItem>>()
        people?.forEach { c -> c.phones.forEach { p -> index.putIfAbsent(PhoneNumbers.key(p.number, iso), c to p) } }
        return groups.map { g ->
            val e = g.first
            val hit = if (e.hidden) null else index[PhoneNumbers.key(e.number, iso)]
            CallRow(
                group = g,
                contactId = hit?.first?.id,
                // Until contacts are loaded the name stored with the call avoids a flash of numbers.
                name = hit?.first?.name ?: if (people == null) e.cachedName?.takeIf { it.isNotBlank() } else null,
                photoUri = hit?.first?.photoUri,
                label = hit?.second?.label.orEmpty(),
                packId = if (hit == null && !e.hidden) SpamPacks.find(e.number, iso)?.id else null,
            )
        }
    }
}
