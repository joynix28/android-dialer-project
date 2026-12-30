// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Console

/**
 * Administrator of the device, for one thing: Android does not put such an app to sleep, and no longer offers
 * to force it to stop. It asks for no power at all, see res/xml/device_admin.xml: it can neither lock the
 * phone nor erase it. Asked for by the user, and given back with the same switch.
 */
class Admin : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) = Console.add("app", "administrator: on")
    override fun onDisabled(context: Context, intent: Intent) = Console.add("app", "administrator: off")

    companion object {
        private fun me(ctx: Context) = ComponentName(ctx, Admin::class.java)
        private fun manager(ctx: Context) = ctx.getSystemService(DevicePolicyManager::class.java)

        fun active(ctx: Context): Boolean = runCatching { manager(ctx)?.isAdminActive(me(ctx)) == true }.getOrDefault(false)

        /** Android's own question. */
        fun question(ctx: Context): Intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, me(ctx)).putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, ctx.getString(R.string.admin_why))

        /** Through Shizuku, without the question that Android refuses to apps installed by hand. @return true when it is on. */
        suspend fun byShizuku(ctx: Context): Boolean {
            val s = Health.helper(ctx) ?: return false
            val said = runCatching { s.setUp("admin") }.getOrElse { it.message.orEmpty() }
            Console.add("app", "administrator through Shizuku: ${said.ifEmpty { "done" }}")
            return active(ctx)
        }

        fun leave(ctx: Context) { runCatching { manager(ctx)?.removeActiveAdmin(me(ctx)) } }
    }
}
