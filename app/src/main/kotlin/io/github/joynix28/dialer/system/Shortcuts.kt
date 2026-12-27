// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.content.Context
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.data.Contact
import io.github.joynix28.dialer.ui.MainActivity
import io.github.joynix28.dialer.ui.PlaceCallActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Long-press menu of the app icon: two favourites, then keypad and new contact. */
object Shortcuts {
    suspend fun publish(ctx: Context) = withContext(Dispatchers.IO) {
        val sm = ctx.getSystemService(ShortcutManager::class.java) ?: return@withContext
        val fav = withTimeoutOrNull(5_000) { Graph.contacts.all.filterNotNull().first() }.orEmpty()
            .filter { it.starred && it.mainNumber != null }.take(2)
        val list = fav.map { contact(ctx, it) } + listOf(
            fixed(ctx, "keypad", R.string.keypad, R.mipmap.shortcut_dialpad, MainActivity.TARGET_KEYPAD),
            fixed(ctx, "new_contact", R.string.new_contact, R.mipmap.shortcut_person_add, MainActivity.TARGET_NEW_CONTACT),
        )
        runCatching { sm.dynamicShortcuts = list.take(sm.maxShortcutCountPerActivity) }
    }

    private fun contact(ctx: Context, c: Contact): ShortcutInfo =
        ShortcutInfo.Builder(ctx, "call_${c.id}")
            .setShortLabel(c.name)
            .setIcon(Icon.createWithBitmap(Avatars.bitmap(ctx, c.name, c.photoUri, Avatars.NOTIFICATION_PX)))
            .setIntent(PlaceCallActivity.intent(ctx, c.mainNumber.orEmpty()))
            .build()

    private fun fixed(ctx: Context, id: String, label: Int, icon: Int, target: String): ShortcutInfo =
        ShortcutInfo.Builder(ctx, id)
            .setShortLabel(ctx.getString(label))
            .setIcon(Icon.createWithResource(ctx, icon))
            .setIntent(MainActivity.intent(ctx, target))
            .build()

    /** Puts a direct-call icon for [name] on the home screen. */
    fun pin(ctx: Context, name: String, number: String, photoUri: String?): Boolean {
        val sm = ctx.getSystemService(ShortcutManager::class.java) ?: return false
        if (!sm.isRequestPinShortcutSupported) return false
        val info = ShortcutInfo.Builder(ctx, "pin_$number")
            .setShortLabel(name)
            .setIcon(Icon.createWithBitmap(Avatars.bitmap(ctx, name, photoUri, Avatars.NOTIFICATION_PX)))
            .setIntent(PlaceCallActivity.intent(ctx, number))
            .build()
        return runCatching { sm.requestPinShortcut(info, null) }.getOrDefault(false)
    }
}
