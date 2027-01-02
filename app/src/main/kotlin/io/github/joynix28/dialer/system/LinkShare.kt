// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import dev.lyo.callrec.userservice.Friends
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.assistant.Pcm
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.telecom.CallManager
import io.github.joynix28.dialer.voice.VoiceCall
import io.github.joynix28.mark.Mine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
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
            if (extras == null) return null
            if (extras.containsKey("began")) Mine.say(extras.getLong("began"))
            // In an ordinary call it speaks in place of the microphone: the mute button is told to it from here.
            if (extras.containsKey("speaks")) CallManager.spokenFor(extras.getBoolean("speaks"), extras.getBoolean("was"))
            return Bundle().apply {
                putBoolean("recording", runCatching { Graph.recorder.ui.value.busy }.getOrDefault(false))
                CallManager.lentMuted?.let { putBoolean("muted", it) }
            }
        }
        // The same voice has to carry that mark in our own calls: written here, where the line already is. Asked again and again while it is wanted.
        if (method == "sign") return sign(ctx, extras ?: return null)
        if (method != "link") return null
        // With our own name from here on: what is asked next is ours to ask.
        val token = Binder.clearCallingIdentity()
        try {
            val s = runBlocking { withTimeoutOrNull(9_000) { Health.helper(ctx) } }
            Logbook.add("link", if (s == null) "asked for by another app, not there" else "lent to another app")
            return Bundle().apply { putBinder("service", s?.asBinder()) }
        } finally { Binder.restoreCallingIdentity(token) }
    }

    private fun sign(ctx: Context, x: Bundle): Bundle? {
        val token = Binder.clearCallingIdentity()
        try {
            @Suppress("DEPRECATION") x.getParcelable<ParcelFileDescriptor>("say")?.let { fd ->
                // A sentence of a minute at most, 16 kHz.
                val b = ParcelFileDescriptor.AutoCloseInputStream(fd).use { i -> val o = java.io.ByteArrayOutputStream(); val some = ByteArray(16_384); while (o.size() < 1_920_000) { val n = i.read(some); if (n < 0) break; o.write(some, 0, n) }; o.toByteArray() }
                VoiceCall.say(Pcm.shorts(b.copyOf(b.size / 2 * 2)))
            }
            val said = runBlocking { withTimeoutOrNull(2_000) { withContext(Dispatchers.Main) { VoiceCall.sign(ctx, x.getString("what") ?: "ask", x.getBoolean("strong"), x.getBoolean("begin")) } } } ?: "wait" // Busy drawing the call: that is no refusal.
            return Bundle().apply { putString("state", said); putString("info", VoiceCall.info()); putBoolean("sure", VoiceCall.sure); putBoolean("recording", runCatching { Graph.recorder.ui.value.busy }.getOrDefault(false)) }
        } finally { Binder.restoreCallingIdentity(token) }
    }

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, selectionArgs: Array<String>?, sortOrder: String?) = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0
}
