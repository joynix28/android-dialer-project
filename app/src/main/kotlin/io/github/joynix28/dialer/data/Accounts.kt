// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

import java.io.ByteArrayOutputStream
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.accounts.Account
import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds
import io.github.joynix28.dialer.core.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Where contacts are kept. A contact saved in a Google account is sent to Google by Android
 * itself, and comes back on every device of that account: the app needs no password and no key.
 */
class Accounts(private val ctx: Context, private val settings: Settings, private val contacts: Contacts) {
    private val resolver = ctx.contentResolver

    companion object {
        const val GOOGLE = "com.google"

        fun key(a: Account?): String = if (a == null) "" else a.type + "|" + a.name
    }

    data class Place(val account: Account?, val count: Int) {
        val google: Boolean get() = account?.type == GOOGLE
    }

    /** Google accounts this app may see. Android hides them until the user picks one, see [chooser]. */
    private fun google(): List<Account> = runCatching { AccountManager.get(ctx).getAccountsByType(GOOGLE).toList() }.getOrDefault(emptyList())

    /** Every place holding contacts, Google first, then the phone itself. */
    suspend fun places(): List<Place> = withContext(Dispatchers.IO) {
        val counts = HashMap<Account?, Int>()
        google().forEach { counts[it] = 0 }
        if (contacts.canRead) runCatching {
            resolver.query(
                ContactsContract.RawContacts.CONTENT_URI, arrayOf(ContactsContract.RawContacts.ACCOUNT_NAME, ContactsContract.RawContacts.ACCOUNT_TYPE),
                "${ContactsContract.RawContacts.DELETED}=0", null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val a = local(c.getString(0), c.getString(1))
                    if (a == null || contacts.isWritable(a.type)) counts[a] = (counts[a] ?: 0) + 1
                }
            }
        }
        counts.map { Place(it.key, it.value) }.sortedWith(compareByDescending<Place> { it.google }.thenByDescending { it.account != null }.thenByDescending { it.count })
    }

    /** Null for the phone's own storage, which manufacturers name in many ways. */
    private fun local(name: String?, type: String?): Account? {
        if (name.isNullOrBlank() || type.isNullOrBlank()) return null
        val t = type.lowercase()
        val phone = listOf("vnd.sec.contact.phone", "com.android.localphone", "com.oppo.contacts.device", "com.coloros.contacts.device", "com.android.huawei.phone", "com.hihonor.contacts.device", "asus.local.phone", "com.local.contacts", "local_contacts", "device")
        return if (t in phone) null else Account(name, type)
    }

    /** Account that receives new contacts: the user's choice, else the first Google one, else the phone. */
    suspend fun chosen(): Account? {
        val all = places().mapNotNull { it.account }
        val wanted = settings.saveAccount.value
        if (wanted == PHONE) return null
        return all.firstOrNull { key(it) == wanted } ?: all.firstOrNull { it.type == GOOGLE } ?: all.firstOrNull()
    }

    fun choose(a: Account?) { settings.saveAccount.value = if (a == null) PHONE else key(a) }

    /** System page where the user shows this app one of the Google accounts, or adds one. */
    @Suppress("DEPRECATION")
    fun chooser(): Intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        AccountManager.newChooseAccountIntent(null, null, arrayOf(GOOGLE), null, null, null, null)
    } else {
        AccountManager.newChooseAccountIntent(null, null, arrayOf(GOOGLE), false, null, null, null, null)
    }

    fun syncOn(a: Account): Boolean = runCatching { ContentResolver.getMasterSyncAutomatically() && ContentResolver.getSyncAutomatically(a, ContactsContract.AUTHORITY) }.getOrDefault(true)

    /** Asks Android to exchange contacts with the account now. */
    fun sync(a: Account): Boolean = runCatching {
        ContentResolver.setSyncAutomatically(a, ContactsContract.AUTHORITY, true)
        ContentResolver.requestSync(
            a, ContactsContract.AUTHORITY,
            Bundle().apply { putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true); putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true) },
        )
    }.isSuccess

    fun syncing(a: Account): Boolean = runCatching { ContentResolver.isSyncActive(a, ContactsContract.AUTHORITY) || ContentResolver.isSyncPending(a, ContactsContract.AUTHORITY) }.getOrDefault(false)

    /**
     * Copies the contacts that only exist on this phone into [target], then removes the originals
     * one by one, each only after its copy is written.
     * @return contacts moved.
     */
    suspend fun moveFromPhone(target: Account, onStep: (Int) -> Unit = {}): Int = withContext(Dispatchers.IO) {
        val ids = ArrayList<Long>()
        resolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            arrayOf(ContactsContract.RawContacts._ID, ContactsContract.RawContacts.ACCOUNT_NAME, ContactsContract.RawContacts.ACCOUNT_TYPE, ContactsContract.RawContacts.RAW_CONTACT_IS_READ_ONLY),
            "${ContactsContract.RawContacts.DELETED}=0", null, null,
        )?.use { c -> while (c.moveToNext()) if (local(c.getString(1), c.getString(2)) == null && c.getInt(3) == 0) ids += c.getLong(0) }
        var done = 0
        for (id in ids) {
            if (runCatching { copy(id, target) }.getOrDefault(false)) {
                runCatching { resolver.delete(ContactsContract.RawContacts.CONTENT_URI.buildUpon().appendPath(id.toString()).build(), null, null) }
                onStep(++done)
            }
        }
        done
    }

    private fun copy(raw: Long, target: Account): Boolean {
        val columns = (1..15).map { "data$it" }.toTypedArray()
        val ops = ArrayList<ContentProviderOperation>()
        ops += ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
            .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, target.name).withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, target.type).build()
        resolver.query(
            ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data.MIMETYPE, ContactsContract.Data.IS_PRIMARY) + columns,
            "${ContactsContract.Data.RAW_CONTACT_ID}=?", arrayOf(raw.toString()), null,
        )?.use { c ->
            while (c.moveToNext()) {
                val mime = c.getString(0) ?: continue
                // Groups belong to an account: their numbers mean nothing in another one.
                if (mime == CommonDataKinds.GroupMembership.CONTENT_ITEM_TYPE) continue
                val b = ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE, mime).withValue(ContactsContract.Data.IS_PRIMARY, c.getInt(1))
                for (i in columns.indices) {
                    // The number of a stored picture, not the picture: the provider makes a new one.
                    if (mime == CommonDataKinds.Photo.CONTENT_ITEM_TYPE && i == 13) continue
                    if (c.isNull(i + 2)) continue
                    if (c.getType(i + 2) == android.database.Cursor.FIELD_TYPE_BLOB) b.withValue(columns[i], c.getBlob(i + 2)) else b.withValue(columns[i], c.getString(i + 2))
                }
                ops += b.build()
            }
        }
        return ops.size > 1 && resolver.applyBatch(ContactsContract.AUTHORITY, ops).firstOrNull()?.uri != null
    }

    // --- Files

    /** Every contact in one .vcf, written by Android's own exporter. @return number of contacts. */
    suspend fun export(target: Uri): Int = withContext(Dispatchers.IO) {
        val keys = ArrayList<String>()
        resolver.query(ContactsContract.Contacts.CONTENT_URI, arrayOf(ContactsContract.Contacts.LOOKUP_KEY), null, null, null)?.use { c -> while (c.moveToNext()) c.getString(0)?.let { keys += it } }
        resolver.openOutputStream(target, "wt")?.use { out ->
            // Some address books hold thousands of people: small batches keep each request short.
            for (part in keys.chunked(50)) {
                val u = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_MULTI_VCARD_URI, Uri.encode(part.joinToString(":")))
                resolver.openAssetFileDescriptor(u, "r")?.use { d -> d.createInputStream().use { it.copyTo(out) } }
            }
        } ?: error("no stream")
        keys.size
    }

    /** @return number of contacts added. */
    suspend fun import(source: Uri): Int = withContext(Dispatchers.IO) {
        val text = resolver.openInputStream(source)?.use { it.readBytes() } ?: error("empty")
        val account = chosen()
        var n = 0
        for (card in VCards.parse(text)) if (runCatching { add(card, account) }.getOrDefault(false)) n++
        contacts.forgetCallers()
        n
    }

    private fun add(v: VCard, account: Account?): Boolean {
        if (v.empty) return false
        val ops = ArrayList<ContentProviderOperation>()
        ops += ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
            .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, account?.name).withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, account?.type).build()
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
        resolver.applyBatch(ContactsContract.AUTHORITY, ops)
        return true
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

private const val PHONE = "phone"
