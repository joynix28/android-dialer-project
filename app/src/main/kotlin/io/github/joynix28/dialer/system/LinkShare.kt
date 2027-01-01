// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import dev.lyo.callrec.userservice.Friends
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.mark.Mine
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/** Another app signed by the same hand may ask for the privileged service, however this one reached it. */
class LinkShare : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = context ?: return null
        val who = Binder.getCallingUid()
        val same = ctx.packageManager.checkSignatures(who, Process.myUid()) == PackageManager.SIGNATURE_MATCH
        // A friend signs with its own key: it may ask for the link, and only that.
        if (!same && (method != "link" || Friends.of(ctx.packageManager, who) == null)) return null
        // The voice of this phone's owner carries a mark that is meant for others.
        if (method == "voice") {
            Mine.say(extras?.getLong("began") ?: return null)
            return Bundle().apply { putBoolean("recording", runCatching { Graph.recorder.ui.value.busy }.getOrDefault(false)) }
        }
        if (method != "link") return null
        // With our own name from here on: what is asked next is ours to ask.
        val token = Binder.clearCallingIdentity()
        try {
            val s = runBlocking { withTimeoutOrNull(9_000) { Health.helper(ctx) } }
            Logbook.add("link", if (s == null) "asked for by another app, not there" else "lent to another app")
            return Bundle().apply { putBinder("service", s?.asBinder()) }
        } finally { Binder.restoreCallingIdentity(token) }
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0
}
