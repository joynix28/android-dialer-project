// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.shield

import android.app.PendingIntent
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** On the home screen: one touch, on or off. */
class Button : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = ids.forEach { manager.updateAppWidget(it, draw(context)) }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == TURN) Shield.turn(context.applicationContext, !Shield.on.value) else super.onReceive(context, intent)
    }

    companion object {
        private const val TURN = "turn"

        private fun draw(ctx: Context) = RemoteViews(ctx.packageName, R.layout.button).apply {
            val on = Shield.on.value; val n = Shield.now.value
            val bad = on && (n.step == Step.NO_LINK || n.step == Step.NO_WAY)
            setInt(R.id.card, "setBackgroundResource", if (bad) R.drawable.card_bad else if (on) R.drawable.card_on else R.drawable.card_off)
            setTextViewText(R.id.text, ctx.getString(if (on) Guard.title(if (n.step == Step.OFF) Now(Step.LINKING) else n) else R.string.s_off))
            setOnClickPendingIntent(R.id.card, PendingIntent.getBroadcast(ctx, 3, Intent(ctx, Button::class.java).setAction(TURN), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }

        fun refresh(ctx: Context) { val m = AppWidgetManager.getInstance(ctx) ?: return; val who = ComponentName(ctx, Button::class.java); if (m.getAppWidgetIds(who).isNotEmpty()) m.updateAppWidget(who, draw(ctx)) }
        fun place(ctx: Context) { val m = AppWidgetManager.getInstance(ctx); if (m.isRequestPinAppWidgetSupported) m.requestPinAppWidget(ComponentName(ctx, Button::class.java), null, null) }
    }
}

/** Asks for no power at all. An app that is administrator is not removed by one wrong touch, and some phones leave it alone in the background. */
class Admin : DeviceAdminReceiver() {
    companion object {
        private fun who(ctx: Context) = ComponentName(ctx, Admin::class.java)
        fun active(ctx: Context) = ctx.getSystemService(DevicePolicyManager::class.java).isAdminActive(who(ctx))
        fun leave(ctx: Context) = ctx.getSystemService(DevicePolicyManager::class.java).removeActiveAdmin(who(ctx))
        fun ask(ctx: Context): Intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, who(ctx)).putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, ctx.getString(R.string.admin_text))
    }
}
