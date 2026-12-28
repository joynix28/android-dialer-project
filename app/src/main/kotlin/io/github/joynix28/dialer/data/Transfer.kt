// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

import android.accounts.Account
import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds
import android.provider.Settings
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.PhoneNumbers
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Contacts in and out: what Google keeps for the accounts of this phone, and one .vcf file with
 * everybody. No account to choose: a new contact goes where the phone keeps them, see [Contacts.insert].
 */
class Transfer(private val ctx: Context, private val contacts: Contacts, private val sims: Sims) {
    private val resolver = ctx.contentResolver

    /** Android shows these to an app allowed to read the contacts; those already holding some are found either way. */
    fun google(): List<Account> {
        val out = LinkedHashSet<Account>()
        runCatching { AccountManager.get(ctx).getAccountsByType(Contacts.GOOGLE) }.getOrNull()?.forEach { out += it }
        if (contacts.canRead) runCatching {
            resolver.query(
                ContactsContract.RawContacts.CONTENT_URI, arrayOf(ContactsContract.RawContacts.ACCOUNT_NAME),
                "${ContactsContract.RawContacts.ACCOUNT_TYPE}=? AND ${ContactsContract.RawContacts.DELETED}=0", arrayOf(Contacts.GOOGLE), null,
            )?.use { c -> while (c.moveToNext()) c.getString(0)?.takeIf { it.isNotBlank() }?.let { out += Account(it, Contacts.GOOGLE) } }
        }
        return out.toList()
    }

    /** Asks Android to bring the contacts of these accounts, now and from now on. */
    fun bring(accounts: List<Account>) = accounts.forEachIndexed { i, a ->
        runCatching {
            ContentResolver.setSyncAutomatically(a, ContactsContract.AUTHORITY, true)
            ContentResolver.requestSync(a, ContactsContract.AUTHORITY, Bundle().apply { putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true); putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true) })
        }.onFailure { Journal.add("contacts", "Google account ${i + 1} of ${accounts.size}: ${it.javaClass.simpleName} ${it.message}") }
    }

    fun busy(accounts: List<Account>): Boolean = accounts.any { a ->
        runCatching { ContentResolver.isSyncActive(a, ContactsContract.AUTHORITY) || ContentResolver.isSyncPending(a, ContactsContract.AUTHORITY) }.getOrDefault(false)
    }

    /** Blocking. */
    fun count(): Int = runCatching { resolver.query(ContactsContract.Contacts.CONTENT_URI, arrayOf(ContactsContract.Contacts._ID), null, null, null)?.use { it.count } }.getOrNull() ?: 0

    /** Android's own page to add an account: the app never sees a password. */
    fun addAccount(): Intent = Intent(Settings.ACTION_ADD_ACCOUNT).putExtra(Settings.EXTRA_ACCOUNT_TYPES, arrayOf(Contacts.GOOGLE))

    // --- From an account to the phone itself

    data class Copied(val added: Int, val already: Int, val refused: Int)

    /** Entries of the address book held by Google accounts, and those of them the phone already has. */
    private fun held(): Pair<List<Long>, Set<Long>> {
        val google = LinkedHashSet<Long>()
        val phone = HashSet<Long>()
        resolver.query(
            ContactsContract.RawContacts.CONTENT_URI, arrayOf(ContactsContract.RawContacts.CONTACT_ID, ContactsContract.RawContacts.ACCOUNT_TYPE, ContactsContract.RawContacts.ACCOUNT_NAME),
            "${ContactsContract.RawContacts.DELETED}=0", null, null,
        )?.use { c ->
            while (c.moveToNext()) when (contacts.origin(c.getString(1), c.getString(2)).kind) {
                Origin.Kind.GOOGLE -> google += c.getLong(0)
                Origin.Kind.PHONE -> phone += c.getLong(0)
                else -> Unit
            }
        }
        return google.toList() to phone
    }

    /** How many people only live in a Google account. Blocking. */
    fun onlyGoogle(): Int = runCatching { held().let { (g, p) -> val twins = twinsOf(p); g.count { it !in twins } } }.getOrDefault(0)

    /** These entries, and those shown as the same person. */
    private fun twinsOf(ids: Set<Long>): Set<Long> = ids + contacts.all.value.orEmpty().filter { c -> c.ids.size > 1 && c.ids.any { it in ids } }.flatMap { it.ids }

    /**
     * Writes every Google contact a second time, in the phone's own memory: they stay when the account
     * leaves. Can be asked again, those already there are left alone. The lists go on showing each person once.
     */
    suspend fun copyToPhone(progress: (Int, Int) -> Unit): Copied {
        val was = online() ?: return copy(progress)
        // This phone refuses contacts in its own memory while an online account is the place for new ones.
        val helper = io.github.joynix28.dialer.system.Health.helper(ctx) ?: return copy(progress)
        val held = io.github.joynix28.dialer.Graph.settings.heldPlace
        held.value = was
        val said = withContext(Dispatchers.IO) { runCatching { helper.setUp("contacts-phone") }.getOrElse { it.message.orEmpty() } }
        Journal.add("contacts", "place opened: " + said.ifEmpty { "yes" })
        return try { copy(progress) } finally { withContext(NonCancellable) { giveBack() } }
    }

    /** The place for new contacts as the user had it. Also called at start, in case the app was stopped on the way. */
    suspend fun giveBack() {
        val held = io.github.joynix28.dialer.Graph.settings.heldPlace
        if (held.value.isEmpty()) return
        val helper = io.github.joynix28.dialer.system.Health.helper(ctx) ?: return
        val said = withContext(Dispatchers.IO) { runCatching { helper.setUp("contacts-back:" + held.value) }.getOrElse { it.message ?: "error" } }
        Journal.add("contacts", "place given back: " + said.ifEmpty { "yes" })
        if (said.isEmpty()) held.value = ""
    }

    /** The online account Android puts new contacts in, null when it is the phone or nobody chose. */
    private fun online(): String? = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) null else runCatching {
        val d = ContactsContract.RawContacts.DefaultAccount.getDefaultAccountForNewContacts(resolver)
        d.account?.takeIf { d.state != ContactsContract.RawContacts.DefaultAccount.DefaultAccountAndState.DEFAULT_ACCOUNT_STATE_LOCAL }?.let { "${d.state}:${it.name}:${it.type}" }
    }.getOrNull()

    private suspend fun copy(progress: (Int, Int) -> Unit): Copied = withContext(Dispatchers.IO) {
        val (google, phone) = held()
        val twins = twinsOf(phone)
        val todo = google.filter { it !in twins }
        var added = 0
        var refused = 0
        todo.forEachIndexed { i, id ->
            progress(i, todo.size)
            val card = contacts.card(id)?.takeIf { !it.empty } ?: return@forEachIndexed
            if (add(card, phone = true)) added++ else refused++
            // The phone does not want any: no need to ask it a thousand times.
            if (added == 0 && refused >= 5) { contacts.forgetCallers(); return@withContext Copied(0, google.size - todo.size, todo.size) }
        }
        contacts.forgetCallers()
        Journal.add("contacts", "copied $added of ${todo.size} to the phone, $refused refused")
        Copied(added, google.size - todo.size, refused)
    }

    // --- The SIM card

    /**
     * People written on the SIM cards that no list shows: many phones only read the card when asked.
     * Those already known by their number are left out. Blocking.
     */
    fun onSim(): List<VCard> {
        if (!contacts.canRead) return emptyList()
        val subs = runCatching { sims.list().map { it.subId }.filter { it >= 0 } }.getOrDefault(emptyList())
        val places = subs.flatMap { listOf("content://icc/adn/subId/$it", "content://com.android.simphonebook/subid/$it/adn") } + "content://icc/adn"
        val known = contacts.all.value.orEmpty().flatMap { c -> c.phones.map { it.number } }.groupBy { PhoneNumbers.digits(it).takeLast(6) }
        val out = LinkedHashMap<String, VCard>()
        for (p in places) runCatching {
            resolver.query(Uri.parse(p), null, null, null, null)?.use { c ->
                val name = c.columnNames.indexOfFirst { it.equals("name", true) || it.equals("tag", true) }
                val number = c.columnNames.indexOfFirst { it.equals("number", true) || it.equals("phone_number", true) }
                val mail = c.columnNames.indexOfFirst { it.equals("emails", true) }
                while (number >= 0 && c.moveToNext()) {
                    val n = c.getString(number).orEmpty().trim()
                    val d = PhoneNumbers.digits(n)
                    if (d.length < 3 || known[d.takeLast(6)].orEmpty().any { PhoneNumbers.same(it, n, sims.countryIso) }) continue
                    val mails = (if (mail >= 0) c.getString(mail) else null).orEmpty().split(',').map { it.trim() }.filter { '@' in it }.map { it to VCard.Kind.HOME }
                    // The unused ends of a name on a card are filled with odd characters.
                    val who = (if (name >= 0) c.getString(name) else null).orEmpty().filter { !it.isISOControl() && it != '\uFFFF' && it != '\uFFFD' }.trim()
                    out.putIfAbsent(d.takeLast(9), VCard(who.ifBlank { n }, null, null, listOf(n to VCard.Kind.MOBILE), mails, "", "", "", "", null))
                }
            }
        }
        return out.values.toList()
    }

    /** From the card to where the phone keeps its contacts. The card is left as it is. @return how many. */
    suspend fun fromSim(): Int = withContext(Dispatchers.IO) {
        val n = onSim().count { runCatching { add(it) }.getOrDefault(false) }
        contacts.forgetCallers()
        Journal.add("contacts", "$n read from the SIM card")
        n
    }

    // --- Files

    /** Everybody in one .vcf. @return number of people really in the file. */
    suspend fun export(target: Uri): Int = withContext(Dispatchers.IO) {
        val people = ArrayList<Pair<Long, String>>()
        resolver.query(ContactsContract.Contacts.CONTENT_URI, arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY), null, null, null)
            ?.use { c -> while (c.moveToNext()) people += c.getLong(0) to c.getString(1).orEmpty() }
        var n = 0
        var own = 0
        resolver.openOutputStream(target, "wt")?.use { out ->
            // Some address books hold thousands of people: small batches keep each request short.
            for (part in people.chunked(50)) {
                val all = written(part)
                if (all != null && cards(all) == part.size) { out.write(all); n += part.size; continue }
                // One person Android cannot write must not cost the forty-nine others.
                for (p in part) {
                    val one = written(listOf(p))?.takeIf { cards(it) == 1 } ?: contacts.card(p.first)?.takeIf { !it.empty }?.let { own++; VCards.write(it).toByteArray() } ?: continue
                    out.write(one); n++
                }
            }
        } ?: error("no stream")
        Journal.add("contacts", "exported $n of ${people.size}, $own written by the app")
        n
    }

    /** Android's own exporter, null when it gives up. */
    private fun written(people: List<Pair<Long, String>>): ByteArray? = runCatching {
        val u = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_MULTI_VCARD_URI, Uri.encode(people.joinToString(":") { it.second }))
        resolver.openAssetFileDescriptor(u, "r")?.use { d -> d.createInputStream().use { it.readBytes() } }
    }.getOrNull()

    private fun cards(b: ByteArray): Int = Regex("(?m)^BEGIN:VCARD", RegexOption.IGNORE_CASE).findAll(String(b, Charsets.UTF_8)).count()

    data class Imported(val added: Int, val total: Int)

    suspend fun import(source: Uri): Imported = withContext(Dispatchers.IO) {
        val text = resolver.openInputStream(source)?.use { it.readBytes() } ?: error("empty")
        val cards = VCards.parse(text).filter { !it.empty }
        var n = 0
        for (v in cards) if (runCatching { add(v) }.getOrDefault(false)) n++
        contacts.forgetCallers()
        Journal.add("contacts", "imported $n of ${cards.size}")
        Imported(n, cards.size)
    }

    private fun add(v: VCard, phone: Boolean = false): Boolean {
        val ops = ArrayList<ContentProviderOperation>()
        fun row(mime: String, vararg values: Pair<String, Any?>) {
            val b = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0).withValue(ContactsContract.Data.MIMETYPE, mime)
            for ((k, x) in values) if (x != null) b.withValue(k, x)
            ops += b.build()
        }
        row(
            CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE, CommonDataKinds.StructuredName.DISPLAY_NAME to v.name,
            CommonDataKinds.StructuredName.GIVEN_NAME to v.given, CommonDataKinds.StructuredName.FAMILY_NAME to v.family,
        )
        v.phones.forEach { (n, t) ->
            row(
                CommonDataKinds.Phone.CONTENT_ITEM_TYPE, CommonDataKinds.Phone.NUMBER to n,
                CommonDataKinds.Phone.TYPE to when (t) { VCard.Kind.HOME -> CommonDataKinds.Phone.TYPE_HOME; VCard.Kind.WORK -> CommonDataKinds.Phone.TYPE_WORK; else -> CommonDataKinds.Phone.TYPE_MOBILE },
            )
        }
        v.emails.forEach { (n, t) ->
            row(CommonDataKinds.Email.CONTENT_ITEM_TYPE, CommonDataKinds.Email.ADDRESS to n, CommonDataKinds.Email.TYPE to if (t == VCard.Kind.WORK) CommonDataKinds.Email.TYPE_WORK else CommonDataKinds.Email.TYPE_HOME)
        }
        if (v.company.isNotBlank()) row(CommonDataKinds.Organization.CONTENT_ITEM_TYPE, CommonDataKinds.Organization.COMPANY to v.company)
        if (v.note.isNotBlank()) row(CommonDataKinds.Note.CONTENT_ITEM_TYPE, CommonDataKinds.Note.NOTE to v.note)
        if (v.address.isNotBlank()) row(CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE, CommonDataKinds.StructuredPostal.FORMATTED_ADDRESS to v.address)
        if (v.birthday.isNotBlank()) row(CommonDataKinds.Event.CONTENT_ITEM_TYPE, CommonDataKinds.Event.START_DATE to v.birthday, CommonDataKinds.Event.TYPE to CommonDataKinds.Event.TYPE_BIRTHDAY)
        v.photo?.let { fit(it) }?.let { row(CommonDataKinds.Photo.CONTENT_ITEM_TYPE, CommonDataKinds.Photo.PHOTO to it) }
        return (if (phone) contacts.insertInPhone(ops) else contacts.insert(ops)) != null
    }

    /** Android passes a whole contact in one message of a megabyte at most. */
    private fun fit(photo: ByteArray): ByteArray? {
        if (photo.size < 400_000) return photo
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(photo, 0, photo.size, o)
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 720) s *= 2
        val b = BitmapFactory.decodeByteArray(photo, 0, photo.size, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray().takeIf { it.size < 700_000 }
    }
}
