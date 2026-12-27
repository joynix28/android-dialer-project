// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

import kotlinx.coroutines.flow.combine
import android.Manifest
import android.accounts.Account
import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds
import android.util.LruCache
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.TextSearch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

data class DetailItem(val dataId: Long, val kind: Kind, val value: String, val label: String, val type: Int) {
    enum class Kind { PHONE, EMAIL, ADDRESS, WEBSITE, EVENT, NOTE, COMPANY, NICKNAME, RELATION }
}

/** A call or message offered by another app for this contact ("Appel WhatsApp +33…"). */
data class AppAction(val dataId: Long, val mimeType: String, val label: String, val accountType: String)

data class ContactDetail(
    val id: Long,
    val lookupKey: String,
    val name: String,
    val photoUri: String?,
    val starred: Boolean,
    val ringtone: String?,
    val items: List<DetailItem>,
    val apps: List<AppAction>,
    /** Raw contact that receives edits; null when every source is read-only. */
    val rawContactId: Long?,
) {
    val phones: List<DetailItem> get() = items.filter { it.kind == DetailItem.Kind.PHONE }
    val uri: Uri get() = ContactsContract.Contacts.getLookupUri(id, lookupKey)
}

/** Editable form. A null [dataId] is a new row; a blank value deletes an existing one. */
data class ContactDraft(
    val contactId: Long? = null,
    val rawContactId: Long? = null,
    val firstName: String = "",
    val lastName: String = "",
    val company: String = "",
    val note: String = "",
    val phones: List<Field> = listOf(Field(null, "", CommonDataKinds.Phone.TYPE_MOBILE)),
    val emails: List<Field> = emptyList(),
    val address: Field? = null,
    val birthday: Field? = null,
    val photo: Uri? = null,
    val removePhoto: Boolean = false,
) {
    data class Field(val dataId: Long?, val value: String, val type: Int)
}

@OptIn(FlowPreview::class)
class Contacts(private val ctx: Context, private val scope: CoroutineScope, private val sims: Sims) {
    private val resolver = ctx.contentResolver
    private val cache = LruCache<String, CacheEntry>(400)

    private class CacheEntry(val caller: Caller?, val at: Long = android.os.SystemClock.elapsedRealtime())

    val canRead: Boolean get() = canReadNow()

    private val access = MutableStateFlow(canReadNow())

    /** Call after a permission prompt: observers registered without access never fire. */
    fun recheckAccess() { access.value = canReadNow() }

    private fun canReadNow() = ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private val languages = MutableStateFlow(0)

    /** "Mobile" and "Home" are read in the language of the moment. */
    fun languageChanged() { cache.evictAll(); languages.value++ }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val changes = combine(access, languages) { allowed, _ -> allowed }.flatMapLatest { allowed -> observe(allowed) }

    private fun observe(allowed: Boolean) = callbackFlow {
        val obs = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                cache.evictAll()
                trySend(Unit)
            }
        }
        send(Unit)
        if (allowed) runCatching { resolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, obs) }
        awaitClose { resolver.unregisterContentObserver(obs) }
    }

    /** Null while loading. */
    val all: StateFlow<List<Contact>?> = changes.debounce(150).conflate()
        .map { load() }
        .flowOn(Dispatchers.IO)
        .stateIn(scope, SharingStarted.WhileSubscribed(10_000), null)

    /** Labels of the address book with their members, without the technical ones. */
    val groups: StateFlow<List<PeopleGroup>> = changes.debounce(400).conflate()
        .map { groupsNow() }
        .flowOn(Dispatchers.IO)
        .stateIn(scope, SharingStarted.WhileSubscribed(10_000), emptyList())

    /** Blocking. */
    fun groupsNow(): List<PeopleGroup> {
        if (!canRead) return emptyList()
        val members = HashMap<Long, HashSet<Long>>()
        query(
            ContactsContract.Data.CONTENT_URI, arrayOf(CommonDataKinds.GroupMembership.GROUP_ROW_ID, ContactsContract.Data.CONTACT_ID),
            "${ContactsContract.Data.MIMETYPE}=?", arrayOf(CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE),
        ) { c -> members.getOrPut(c.getLong(0)) { HashSet() } += c.getLong(1) }
        val out = ArrayList<PeopleGroup>()
        query(
            ContactsContract.Groups.CONTENT_URI, arrayOf(ContactsContract.Groups._ID, ContactsContract.Groups.TITLE, ContactsContract.Groups.AUTO_ADD, ContactsContract.Groups.FAVORITES),
            "${ContactsContract.Groups.DELETED}=0", null, ContactsContract.Groups.TITLE,
        ) { c ->
            val title = c.getString(1).orEmpty().trim()
            // "My Contacts" and "Starred in Android" hold everybody or repeat the star.
            val technical = c.getInt(2) != 0 || c.getInt(3) != 0 || title.isEmpty() || title in setOf("My Contacts", "Starred in Android")
            val m = members[c.getLong(0)].orEmpty()
            if (!technical && m.isNotEmpty()) out += PeopleGroup(c.getLong(0), title.removePrefix("System Group: "), m)
        }
        return out
    }

    /** Groups of one contact. Blocking. */
    fun groupsOf(contactId: Long): Set<Long> {
        val out = HashSet<Long>()
        query(
            ContactsContract.Data.CONTENT_URI, arrayOf(CommonDataKinds.GroupMembership.GROUP_ROW_ID),
            "${ContactsContract.Data.MIMETYPE}=? AND ${ContactsContract.Data.CONTACT_ID}=?", arrayOf(CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE, contactId.toString()),
        ) { out += it.getLong(0) }
        return out
    }

    private fun load(): List<Contact> {
        if (!canRead) return emptyList()
        val phones = HashMap<Long, MutableList<PhoneItem>>()
        val iso = sims.countryIso
        query(
            CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                CommonDataKinds.Phone.CONTACT_ID, CommonDataKinds.Phone.NUMBER, CommonDataKinds.Phone.TYPE,
                CommonDataKinds.Phone.LABEL, CommonDataKinds.Phone.IS_SUPER_PRIMARY,
            ),
        ) { c ->
            val number = c.getString(1) ?: return@query
            val list = phones.getOrPut(c.getLong(0)) { ArrayList(2) }
            // The same number often comes back once per synced account.
            if (list.none { PhoneNumbers.same(it.number, number, iso) }) {
                list += PhoneItem(number, phoneLabel(c.getInt(2), c.getString(3)), c.getInt(4) != 0)
            }
        }
        val companies = HashMap<Long, String>()
        query(
            ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data.CONTACT_ID, CommonDataKinds.Organization.COMPANY),
            "${ContactsContract.Data.MIMETYPE}=?", arrayOf(CommonDataKinds.Organization.CONTENT_ITEM_TYPE),
        ) { c -> c.getString(1)?.takeIf { it.isNotBlank() }?.let { companies.putIfAbsent(c.getLong(0), it) } }
        val out = ArrayList<Contact>()
        query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(
                ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.Contacts.PHOTO_THUMBNAIL_URI, ContactsContract.Contacts.STARRED, ContactsContract.Contacts.PHOTO_URI,
            ),
            sort = ContactsContract.Contacts.SORT_KEY_PRIMARY,
        ) { c ->
            val id = c.getLong(0)
            val items = phones[id].orEmpty()
            val name = c.getString(2) ?: items.firstOrNull()?.number ?: return@query
            out += Contact(id, c.getString(1).orEmpty(), name, c.getString(3), c.getInt(4) != 0, items, companies[id].orEmpty(), c.getString(5))
        }
        // Providers put accented and non-Latin names in odd places: group by our own section letter.
        return out.sortedWith(compareBy<Contact> { it.section == "#" }.thenBy { TextSearch.fold(it.name) })
    }

    private inline fun query(
        uri: Uri, columns: Array<String>, where: String? = null, args: Array<String>? = null, sort: String? = null, read: (Cursor) -> Unit,
    ) {
        runCatching { resolver.query(uri, columns, where, args, sort) }.getOrNull()?.use { c -> while (c.moveToNext()) read(c) }
    }

    fun phoneLabel(type: Int, custom: String?): String =
        CommonDataKinds.Phone.getTypeLabel(ctx.resources, type, custom.orEmpty()).toString()

    // --- Caller ID

    /** Blocking and cached. Null when the number is not a contact. */
    fun callerNow(number: String?): Caller? {
        if (number.isNullOrBlank() || !canRead) return null
        // Contacts also change while no screen of ours is watching them.
        cache.get(number)?.takeIf { android.os.SystemClock.elapsedRealtime() - it.at < CACHE_MS }?.let { return it.caller }
        var found: Caller? = null
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        query(
            uri,
            arrayOf(
                ContactsContract.PhoneLookup.CONTACT_ID, ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.PHOTO_URI,
                ContactsContract.PhoneLookup.TYPE, ContactsContract.PhoneLookup.LABEL, ContactsContract.PhoneLookup.STARRED,
                ContactsContract.PhoneLookup.CUSTOM_RINGTONE,
            ),
        ) { c ->
            if (found == null) {
                found = Caller(
                    contactId = c.getLong(0), name = c.getString(1) ?: number, photoUri = c.getString(2),
                    label = phoneLabel(c.getInt(3), c.getString(4)), starred = c.getInt(5) != 0, ringtone = c.getString(6),
                )
            }
        }
        if (found == null) found = looseLookup(number)
        cache.put(number, CacheEntry(found))
        return found
    }

    /**
     * Android compares numbers with the rules of the country it believes to be in. Abroad, or without a
     * network, it misses "+33 6…" saved as "06…". This compares them with the country of the SIM instead.
     */
    private fun looseLookup(number: String): Caller? {
        val tail = PhoneNumbers.digits(number).takeLast(7)
        if (tail.length < 7) return null
        val iso = sims.countryIso
        var found: Caller? = null
        query(
            CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                CommonDataKinds.Phone.CONTACT_ID, CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY, CommonDataKinds.Phone.PHOTO_URI,
                CommonDataKinds.Phone.TYPE, CommonDataKinds.Phone.LABEL, CommonDataKinds.Phone.STARRED, CommonDataKinds.Phone.NUMBER,
                CommonDataKinds.Phone.CUSTOM_RINGTONE,
            ),
            // The digits in order, whatever stands between them: "06 39 98 12 40", "06.39.98.12.40".
            "${CommonDataKinds.Phone.NUMBER} LIKE ?", arrayOf("%" + tail.toList().joinToString("%")),
        ) { c ->
            if (found == null && PhoneNumbers.same(c.getString(6), number, iso)) {
                found = Caller(
                    contactId = c.getLong(0), name = c.getString(1) ?: number, photoUri = c.getString(2),
                    label = phoneLabel(c.getInt(3), c.getString(4)), starred = c.getInt(5) != 0, ringtone = c.getString(7),
                )
            }
        }
        return found
    }

    fun forgetCallers() = cache.evictAll()

    suspend fun caller(number: String?): Caller? = withContext(Dispatchers.IO) { callerNow(number) }

    // --- Detail

    suspend fun detail(id: Long): ContactDetail? = withContext(Dispatchers.IO) {
        if (!canRead) return@withContext null
        var head: ContactDetail? = null
        query(
            ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id),
            arrayOf(
                ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.Contacts.PHOTO_URI, ContactsContract.Contacts.STARRED, ContactsContract.Contacts.CUSTOM_RINGTONE,
            ),
        ) { c ->
            head = ContactDetail(
                c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getString(3), c.getInt(4) != 0, c.getString(5),
                emptyList(), emptyList(), null,
            )
        }
        val base = head ?: return@withContext null
        val types = HashMap<Long, String?>()
        var raw: Long? = null
        query(
            ContactsContract.RawContacts.CONTENT_URI, arrayOf(ContactsContract.RawContacts._ID, ContactsContract.RawContacts.ACCOUNT_TYPE),
            "${ContactsContract.RawContacts.CONTACT_ID}=? AND ${ContactsContract.RawContacts.DELETED}=0", arrayOf(id.toString()),
        ) { c ->
            types[c.getLong(0)] = c.getString(1)
            if (raw == null && isWritable(c.getString(1))) raw = c.getLong(0)
        }
        val items = ArrayList<DetailItem>()
        val apps = ArrayList<AppAction>()
        val iso = sims.countryIso
        query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(
                ContactsContract.Data._ID, ContactsContract.Data.MIMETYPE, ContactsContract.Data.DATA1, ContactsContract.Data.DATA2,
                ContactsContract.Data.DATA3, ContactsContract.Data.DATA4, ContactsContract.Data.RAW_CONTACT_ID,
            ),
            "${ContactsContract.Data.CONTACT_ID}=?", arrayOf(id.toString()),
        ) { c ->
            val dataId = c.getLong(0)
            val mime = c.getString(1).orEmpty()
            val d1 = c.getString(2).orEmpty()
            val type = c.getInt(3)
            val custom = c.getString(4)
            fun add(kind: DetailItem.Kind, value: String, label: String) {
                if (value.isBlank()) return
                val dup = items.any { it.kind == kind && (it.value == value || (kind == DetailItem.Kind.PHONE && PhoneNumbers.same(it.value, value, iso))) }
                if (!dup) items += DetailItem(dataId, kind, value, label, type)
            }
            when (mime) {
                CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> add(DetailItem.Kind.PHONE, d1, phoneLabel(type, custom))
                CommonDataKinds.Email.CONTENT_ITEM_TYPE ->
                    add(DetailItem.Kind.EMAIL, d1, CommonDataKinds.Email.getTypeLabel(ctx.resources, type, custom.orEmpty()).toString())
                CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE ->
                    add(DetailItem.Kind.ADDRESS, d1, CommonDataKinds.StructuredPostal.getTypeLabel(ctx.resources, type, custom.orEmpty()).toString())
                CommonDataKinds.Website.CONTENT_ITEM_TYPE -> add(DetailItem.Kind.WEBSITE, d1, "")
                CommonDataKinds.Event.CONTENT_ITEM_TYPE ->
                    add(DetailItem.Kind.EVENT, d1, CommonDataKinds.Event.getTypeLabel(ctx.resources, type, custom.orEmpty()).toString())
                CommonDataKinds.Note.CONTENT_ITEM_TYPE -> add(DetailItem.Kind.NOTE, d1, "")
                CommonDataKinds.Nickname.CONTENT_ITEM_TYPE -> add(DetailItem.Kind.NICKNAME, d1, "")
                CommonDataKinds.Relation.CONTENT_ITEM_TYPE ->
                    add(DetailItem.Kind.RELATION, d1, CommonDataKinds.Relation.getTypeLabel(ctx.resources, type, custom.orEmpty()).toString())
                CommonDataKinds.Organization.CONTENT_ITEM_TYPE ->
                    add(DetailItem.Kind.COMPANY, listOf(d1, c.getString(5).orEmpty()).filter { it.isNotBlank() }.joinToString(" · "), "")
                else -> if (!mime.startsWith("vnd.android.cursor.item/") || mime.startsWith("vnd.android.cursor.item/vnd.")) {
                    // Rows written by messaging apps: DATA3 is the text they want shown.
                    val label = custom?.takeIf { it.isNotBlank() } ?: return@query
                    if (apps.none { it.label == label && it.mimeType == mime }) apps += AppAction(dataId, mime, label, types[c.getLong(6)].orEmpty())
                }
            }
        }
        base.copy(items = items.sortedBy { it.kind.ordinal }, apps = apps, rawContactId = raw)
    }

    /** Messaging apps own read-only raw contacts. */
    fun isWritable(type: String?): Boolean =
        type == null || listOf("whatsapp", "telegram", "thoughtcrime", "viber", "wechat", "skype", "threema", "facebook").none { it in type }

    suspend fun draft(id: Long): ContactDraft? = withContext(Dispatchers.IO) {
        val d = detail(id) ?: return@withContext null
        var first = ""
        var last = ""
        var company = ""
        query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data.MIMETYPE, ContactsContract.Data.DATA1, ContactsContract.Data.DATA2, ContactsContract.Data.DATA3),
            "${ContactsContract.Data.RAW_CONTACT_ID}=?", arrayOf((d.rawContactId ?: -1).toString()),
        ) { c ->
            when (c.getString(0)) {
                CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> { first = c.getString(2).orEmpty(); last = c.getString(3).orEmpty() }
                CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> company = c.getString(1).orEmpty()
            }
        }
        if (first.isBlank() && last.isBlank()) first = d.name
        fun fields(k: DetailItem.Kind) = d.items.filter { it.kind == k }.map { ContactDraft.Field(it.dataId, it.value, it.type) }
        ContactDraft(
            contactId = id, rawContactId = d.rawContactId, firstName = first, lastName = last, company = company,
            note = d.items.firstOrNull { it.kind == DetailItem.Kind.NOTE }?.value.orEmpty(),
            phones = fields(DetailItem.Kind.PHONE).ifEmpty { listOf(ContactDraft.Field(null, "", CommonDataKinds.Phone.TYPE_MOBILE)) },
            emails = fields(DetailItem.Kind.EMAIL),
            address = fields(DetailItem.Kind.ADDRESS).firstOrNull(),
            birthday = d.items.firstOrNull { it.kind == DetailItem.Kind.EVENT && it.type == CommonDataKinds.Event.TYPE_BIRTHDAY }
                ?.let { ContactDraft.Field(it.dataId, it.value, it.type) },
        )
    }

    /** What the address book answered to the last refused change, in its own words. Never a name or a number. */
    @Volatile var refusal: String = ""
        private set

    /**
     * Writes a new contact. The first operation, the contact itself, is added here: [ops] refer to it as number 0.
     *
     * It goes where the phone keeps new contacts. Since Android 16 a phone whose place for new contacts is an
     * online account refuses those meant for its own memory, so the app names no place. Other places are only
     * tried when that fails.
     * @return its row, or null when every place refused.
     */
    fun insert(ops: List<ContentProviderOperation>): Uri? {
        val here: ContentProviderOperation.Builder.() -> Unit = { }
        val online = accounts().map<Account, ContentProviderOperation.Builder.() -> Unit> { a -> { withValue(ContactsContract.RawContacts.ACCOUNT_NAME, a.name); withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, a.type) } }
        val phone: ContentProviderOperation.Builder.() -> Unit = { withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null); withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null) }
        // A phone that never chose would keep the contact for itself: the account that holds the others is what people expect.
        val places = if (placeChosen()) listOf(here) + online + phone else online + here + phone
        places.forEachIndexed { i, place ->
            val first = ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                // Some address books of Xiaomi crash on a row without any value.
                .withValue(ContactsContract.RawContacts.AGGREGATION_MODE, ContactsContract.RawContacts.AGGREGATION_MODE_DEFAULT).apply(place).build()
            val r = runCatching { resolver.applyBatch(ContactsContract.AUTHORITY, ArrayList<ContentProviderOperation>(ops.size + 1).apply { add(first); addAll(ops) }) }
            val row = r.getOrNull()?.firstOrNull()?.uri
            if (row != null) { if (i > 0) Journal.add("contacts", "saved in place $i of ${places.size}"); return row }
            refused(r.exceptionOrNull(), "place $i of ${places.size}")
        }
        return null
    }

    private fun refused(t: Throwable?, where: String) {
        refusal = Journal.clean(t?.let { it.javaClass.simpleName + ": " + it.message }.orEmpty().ifBlank { "no answer" })
        Journal.add("contacts", "refused, $where: $refusal")
    }

    /** Android 16 and later: the user, or the maker of the phone, said where new contacts go. */
    private fun placeChosen(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA && runCatching {
        ContactsContract.RawContacts.DefaultAccount.getDefaultAccountForNewContacts(resolver).state != ContactsContract.RawContacts.DefaultAccount.DefaultAccountAndState.DEFAULT_ACCOUNT_STATE_NOT_SET
    }.getOrDefault(false)

    /** Online accounts, Google first, then those that hold the most contacts. */
    private fun accounts(): List<Account> {
        val out = HashMap<Account, Int>()
        runCatching { AccountManager.get(ctx).getAccountsByType(GOOGLE) }.getOrNull()?.forEach { out[it] = 0 }
        query(
            ContactsContract.RawContacts.CONTENT_URI, arrayOf(ContactsContract.RawContacts.ACCOUNT_NAME, ContactsContract.RawContacts.ACCOUNT_TYPE),
            "${ContactsContract.RawContacts.DELETED}=0",
        ) { c ->
            val name = c.getString(0)
            val type = c.getString(1)
            // Makers name the phone's own memory in many ways; Google and Exchange are what is left.
            if (!name.isNullOrBlank() && type != null && (type == GOOGLE || "exchange" in type)) out.merge(Account(name, type), 1, Int::plus)
        }
        return out.entries.sortedWith(compareByDescending<Map.Entry<Account, Int>> { it.key.type == GOOGLE }.thenByDescending { it.value }).map { it.key }
    }

    /** One person as written in a .vcf file. Blocking. */
    fun card(id: Long): VCard? {
        var name = ""
        var given: String? = null
        var family: String? = null
        var company = ""
        var note = ""
        var address = ""
        var birthday = ""
        val phones = ArrayList<Pair<String, VCard.Kind>>()
        val emails = ArrayList<Pair<String, VCard.Kind>>()
        query(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id), arrayOf(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)) { name = it.getString(0).orEmpty() }
        query(
            ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data.MIMETYPE, ContactsContract.Data.DATA1, ContactsContract.Data.DATA2, ContactsContract.Data.DATA3),
            "${ContactsContract.Data.CONTACT_ID}=?", arrayOf(id.toString()),
        ) { c ->
            val v = c.getString(1).orEmpty()
            val type = c.getInt(2)
            when (c.getString(0)) {
                CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE -> { given = given ?: c.getString(2); family = family ?: c.getString(3) }
                CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> phones += v to when (type) { CommonDataKinds.Phone.TYPE_HOME -> VCard.Kind.HOME; CommonDataKinds.Phone.TYPE_WORK -> VCard.Kind.WORK; else -> VCard.Kind.MOBILE }
                CommonDataKinds.Email.CONTENT_ITEM_TYPE -> emails += v to if (type == CommonDataKinds.Email.TYPE_WORK) VCard.Kind.WORK else VCard.Kind.HOME
                CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> company = company.ifBlank { v }
                CommonDataKinds.Note.CONTENT_ITEM_TYPE -> note = note.ifBlank { v }
                CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE -> address = address.ifBlank { v }
                CommonDataKinds.Event.CONTENT_ITEM_TYPE -> if (type == CommonDataKinds.Event.TYPE_BIRTHDAY) birthday = birthday.ifBlank { v }
            }
        }
        val photo = runCatching { ContactsContract.Contacts.openContactPhotoInputStream(resolver, ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id), true)?.use { it.readBytes() } }.getOrNull()
        return VCard(name, given, family, phones.filter { it.first.isNotBlank() }.distinctBy { it.first }, emails.filter { it.first.isNotBlank() }.distinctBy { it.first }, company, note, address, birthday, photo)
    }

    /** @return the contact id, or null when the address book refused the change, see [refusal]. */
    suspend fun save(d: ContactDraft): Long? = withContext(Dispatchers.IO) {
        val ops = ArrayList<ContentProviderOperation>()
        val raw = d.rawContactId
        fun insert(mime: String, vararg values: Pair<String, Any?>) {
            val b = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
            if (raw == null) b.withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0) else b.withValue(ContactsContract.Data.RAW_CONTACT_ID, raw)
            b.withValue(ContactsContract.Data.MIMETYPE, mime)
            for ((k, v) in values) b.withValue(k, v)
            ops += b.build()
        }
        /** One row per raw contact: name, company, note. */
        fun single(mime: String, empty: Boolean, vararg values: Pair<String, Any?>) {
            if (raw != null) {
                val where = "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?"
                val args = arrayOf(raw.toString(), mime)
                var exists = false
                query(ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data._ID), where, args) { exists = true }
                if (exists) {
                    ops += if (empty) ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI).withSelection(where, args).build()
                    else ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI).withSelection(where, args)
                        .apply { for ((k, v) in values) withValue(k, v) }.build()
                    return
                }
            }
            if (!empty) insert(mime, *values)
        }
        fun many(mime: String, fields: List<ContactDraft.Field>) {
            for (f in fields) when {
                f.dataId != null && f.value.isBlank() ->
                    ops += ContentProviderOperation.newDelete(ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, f.dataId)).build()
                f.dataId != null ->
                    ops += ContentProviderOperation.newUpdate(ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, f.dataId))
                        .withValue(ContactsContract.Data.DATA1, f.value.trim()).withValue(ContactsContract.Data.DATA2, f.type).build()
                f.value.isNotBlank() -> insert(mime, ContactsContract.Data.DATA1 to f.value.trim(), ContactsContract.Data.DATA2 to f.type)
            }
        }
        val first = d.firstName.trim()
        val last = d.lastName.trim()
        single(
            CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE, first.isEmpty() && last.isEmpty(),
            CommonDataKinds.StructuredName.GIVEN_NAME to first, CommonDataKinds.StructuredName.FAMILY_NAME to last,
            CommonDataKinds.StructuredName.DISPLAY_NAME to listOf(first, last).filter { it.isNotEmpty() }.joinToString(" "),
        )
        single(
            CommonDataKinds.Organization.CONTENT_ITEM_TYPE, d.company.isBlank(),
            CommonDataKinds.Organization.COMPANY to d.company.trim(), CommonDataKinds.Organization.TYPE to CommonDataKinds.Organization.TYPE_WORK,
        )
        single(CommonDataKinds.Note.CONTENT_ITEM_TYPE, d.note.isBlank(), CommonDataKinds.Note.NOTE to d.note.trim())
        many(CommonDataKinds.Phone.CONTENT_ITEM_TYPE, d.phones)
        many(CommonDataKinds.Email.CONTENT_ITEM_TYPE, d.emails)
        many(CommonDataKinds.StructuredPostal.CONTENT_ITEM_TYPE, listOfNotNull(d.address))
        many(CommonDataKinds.Event.CONTENT_ITEM_TYPE, listOfNotNull(d.birthday))
        val photo = d.photo?.let { runCatching { photoBytes(it) }.getOrNull() }
        if (photo != null || d.removePhoto) {
            single(CommonDataKinds.Photo.CONTENT_ITEM_TYPE, photo == null, CommonDataKinds.Photo.PHOTO to photo, ContactsContract.Data.IS_SUPER_PRIMARY to 1)
        }
        val rawId = if (raw == null) ContentUris.parseId(this@Contacts.insert(ops) ?: return@withContext null) else {
            if (ops.isNotEmpty()) runCatching { resolver.applyBatch(ContactsContract.AUTHORITY, ops) }.onFailure { refused(it, "change"); return@withContext null }
            raw
        }
        cache.evictAll()
        var contactId: Long? = d.contactId
        query(
            ContentUris.withAppendedId(ContactsContract.RawContacts.CONTENT_URI, rawId), arrayOf(ContactsContract.RawContacts.CONTACT_ID),
        ) { contactId = it.getLong(0) }
        contactId
    }

    /** 720 px square JPEG: the largest size the contacts provider keeps. */
    private fun photoBytes(uri: Uri): ByteArray {
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { dec, info, _ ->
            val side = minOf(info.size.width, info.size.height)
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = minOf(1f, PHOTO_PX.toFloat() / side)
            dec.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
        }
        val side = minOf(bmp.width, bmp.height)
        val sq = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
        return ByteArrayOutputStream().also { sq.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    /** Replaces or removes the picture. @return false when every source of this contact is read-only. */
    suspend fun setPhoto(id: Long, jpeg: ByteArray?): Boolean = withContext(Dispatchers.IO) {
        val raw = detail(id)?.rawContactId ?: return@withContext false
        val where = "${ContactsContract.Data.RAW_CONTACT_ID}=? AND ${ContactsContract.Data.MIMETYPE}=?"
        val args = arrayOf(raw.toString(), CommonDataKinds.Photo.CONTENT_ITEM_TYPE)
        var exists = false
        query(ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data._ID), where, args) { exists = true }
        val op = when {
            jpeg == null -> ContentProviderOperation.newDelete(ContactsContract.Data.CONTENT_URI).withSelection(where, args)
            exists -> ContentProviderOperation.newUpdate(ContactsContract.Data.CONTENT_URI).withSelection(where, args).withValue(CommonDataKinds.Photo.PHOTO, jpeg)
            else -> ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValue(ContactsContract.Data.RAW_CONTACT_ID, raw)
                .withValue(ContactsContract.Data.MIMETYPE, CommonDataKinds.Photo.CONTENT_ITEM_TYPE).withValue(CommonDataKinds.Photo.PHOTO, jpeg)
                .withValue(ContactsContract.Data.IS_SUPER_PRIMARY, 1)
        }
        runCatching { resolver.applyBatch(ContactsContract.AUTHORITY, arrayListOf(op.build())) }.isSuccess.also {
            cache.evictAll()
            io.github.joynix28.dialer.system.Avatars.forget()
        }
    }

    suspend fun delete(detail: ContactDetail): Boolean = withContext(Dispatchers.IO) {
        runCatching { resolver.delete(detail.uri, null, null) }.getOrDefault(0) > 0
    }

    suspend fun star(id: Long, starred: Boolean) = update(id, ContactsContract.Contacts.STARRED, if (starred) 1 else 0)

    suspend fun ringtone(id: Long, uri: String?) = update(id, ContactsContract.Contacts.CUSTOM_RINGTONE, uri)

    private suspend fun update(id: Long, column: String, value: Any?): Boolean = withContext(Dispatchers.IO) {
        val op = ContentProviderOperation.newUpdate(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)).withValue(column, value).build()
        runCatching { resolver.applyBatch(ContactsContract.AUTHORITY, arrayListOf(op)) }.isSuccess.also { cache.evictAll() }
    }

    companion object {
        const val GOOGLE = "com.google"
        private const val PHOTO_PX = 720
        private const val CACHE_MS = 60_000L
    }
}
