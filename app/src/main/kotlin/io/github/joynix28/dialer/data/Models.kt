// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

import io.github.joynix28.dialer.core.TextSearch

data class PhoneItem(val number: String, val label: String, val primary: Boolean = false)

data class Contact(
    val id: Long,
    val lookupKey: String,
    val name: String,
    /** Small picture, for lists. */
    val photoUri: String?,
    val starred: Boolean,
    val phones: List<PhoneItem>,
    val company: String = "",
    /** Best picture the address book has, for tiles and calls. */
    val largePhotoUri: String? = photoUri,
    /** Every entry of the address book shown as this one person, its own first. */
    val ids: List<Long> = listOf(id),
    val origins: Set<Origin.Kind> = emptySet(),
    /** What puts it in its place in the list. */
    val sortName: String = name,
) {
    val section: String get() = TextSearch.section(sortName)
    val mainNumber: String? get() = (phones.firstOrNull { it.primary } ?: phones.firstOrNull())?.number
}

/** A label of the address book ("Family") and the contacts wearing it. */
data class PeopleGroup(val id: Long, val title: String, val members: Set<Long>)

/** What the call screen and the log need to know about a number. */
data class Caller(
    val contactId: Long,
    val name: String,
    val photoUri: String?,
    val label: String,
    val starred: Boolean,
    /** Ringtone chosen for this person alone. */
    val ringtone: String? = null,
)
