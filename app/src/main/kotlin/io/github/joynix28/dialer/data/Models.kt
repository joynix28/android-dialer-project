// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

import io.github.joynix28.dialer.core.TextSearch

data class PhoneItem(val number: String, val label: String, val primary: Boolean = false)

data class Contact(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val photoUri: String?,
    val starred: Boolean,
    val phones: List<PhoneItem>,
) {
    val section: String get() = TextSearch.section(name)
    val mainNumber: String? get() = (phones.firstOrNull { it.primary } ?: phones.firstOrNull())?.number
}

/** What the call screen and the log need to know about a number. */
data class Caller(
    val contactId: Long,
    val name: String,
    val photoUri: String?,
    val label: String,
    val starred: Boolean,
)
