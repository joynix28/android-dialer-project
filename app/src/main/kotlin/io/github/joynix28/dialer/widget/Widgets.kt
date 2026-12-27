// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.data.CallGrouping
import io.github.joynix28.dialer.data.CallKind
import io.github.joynix28.dialer.system.Avatars
import io.github.joynix28.dialer.ui.MainActivity
import io.github.joynix28.dialer.ui.PlaceCallActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Home-screen widgets. Rows are added as nested views: no list service to keep alive. */
abstract class BaseWidget : AppWidgetProvider() {
    protected abstract suspend fun build(ctx: Context, widthDp: Int, heightDp: Int): RemoteViews

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = render(context, manager, ids)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        render(context, manager, intArrayOf(id))

    private fun render(ctx: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val pending = goAsync()
        Graph.scope.launch(Dispatchers.IO) {
            try {
                for (id in ids) {
                    val o = manager.getAppWidgetOptions(id)
                    val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
                    val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 150)
                    runCatching { manager.updateAppWidget(id, build(ctx, w, h)) }
                }
            } finally {
                pending?.finish()
            }
        }
    }

    protected fun callIntent(ctx: Context, code: Int, number: String): PendingIntent = PendingIntent.getActivity(
        ctx, code, PlaceCallActivity.intent(ctx, number), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    protected fun openIntent(ctx: Context, code: Int, target: String): PendingIntent = PendingIntent.getActivity(
        ctx, code, MainActivity.intent(ctx, target), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

/** One tap to call a favourite. */
class FavouritesWidget : BaseWidget() {
    override suspend fun build(ctx: Context, widthDp: Int, heightDp: Int): RemoteViews {
        val root = RemoteViews(ctx.packageName, R.layout.widget_favourites)
        val columns = (widthDp / CELL_W).coerceIn(2, 5)
        val rows = (heightDp / CELL_H).coerceIn(1, 3)
        val fav = withTimeoutOrNull(5_000) { Graph.contacts.all.filterNotNull().first() }.orEmpty()
            .filter { it.starred && it.mainNumber != null }.take(columns * rows)
        root.removeAllViews(R.id.rows)
        root.setViewVisibility(R.id.empty, if (fav.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE)
        root.setOnClickPendingIntent(R.id.empty, openIntent(ctx, 500, MainActivity.TARGET_FAVOURITES))
        fav.chunked(columns).forEachIndexed { r, line ->
            val row = RemoteViews(ctx.packageName, R.layout.widget_row)
            line.forEachIndexed { i, c ->
                val cell = RemoteViews(ctx.packageName, R.layout.widget_favourite_cell)
                cell.setImageViewBitmap(R.id.photo, Avatars.bitmap(ctx, c.name, c.photoUri, Avatars.WIDGET_PX))
                cell.setTextViewText(R.id.name, c.name.substringBefore(' '))
                cell.setContentDescription(R.id.cell, ctx.getString(R.string.call_someone, c.name))
                cell.setOnClickPendingIntent(R.id.cell, callIntent(ctx, 510 + r * 10 + i, c.mainNumber.orEmpty()))
                row.addView(R.id.row, cell)
            }
            // Empty cells keep the last line aligned with the others.
            repeat(columns - line.size) { row.addView(R.id.row, RemoteViews(ctx.packageName, R.layout.widget_spacer)) }
            root.addView(R.id.rows, row)
        }
        return root
    }

    private companion object { const val CELL_W = 76; const val CELL_H = 92 }
}

/** Last calls, with a shortcut to the keypad. */
class RecentsWidget : BaseWidget() {
    override suspend fun build(ctx: Context, widthDp: Int, heightDp: Int): RemoteViews {
        val root = RemoteViews(ctx.packageName, R.layout.widget_recents)
        val max = ((heightDp - 56) / 52).coerceIn(1, 7)
        val calls = CallGrouping.group(Graph.callLogs.recent(40), Graph.sims.countryIso, true) { 0L }.take(max)
        root.setOnClickPendingIntent(R.id.header, openIntent(ctx, 600, MainActivity.TARGET_RECENTS))
        root.setOnClickPendingIntent(R.id.keypad, openIntent(ctx, 601, MainActivity.TARGET_KEYPAD))
        root.removeAllViews(R.id.rows)
        root.setViewVisibility(R.id.empty, if (calls.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE)
        calls.forEachIndexed { i, g ->
            val e = g.first
            val row = RemoteViews(ctx.packageName, R.layout.widget_recent_row)
            val name = if (e.hidden) ctx.getString(R.string.hidden_number)
            else Graph.contacts.callerNow(e.number)?.name ?: Labels.number(e.number)
            row.setTextViewText(R.id.name, if (g.count > 1) "$name (${g.count})" else name)
            row.setTextViewText(R.id.time, Labels.shortDate(ctx, e.dateMillis))
            row.setImageViewResource(
                R.id.kind,
                when (e.kind) {
                    CallKind.OUTGOING -> R.drawable.ic_call_made
                    CallKind.MISSED, CallKind.REJECTED -> R.drawable.ic_call_missed
                    CallKind.BLOCKED -> R.drawable.ic_block
                    else -> R.drawable.ic_call_received
                },
            )
            row.setContentDescription(R.id.kind, ctx.getString(Labels.kind(e.kind)))
            if (!e.hidden) row.setOnClickPendingIntent(R.id.line, callIntent(ctx, 610 + i, e.number))
            root.addView(R.id.rows, row)
        }
        return root
    }
}

object Widgets {
    fun refresh(ctx: Context) {
        val m = AppWidgetManager.getInstance(ctx) ?: return
        for (cls in listOf(FavouritesWidget::class.java, RecentsWidget::class.java)) {
            val ids = m.getAppWidgetIds(ComponentName(ctx, cls))
            if (ids.isNotEmpty()) {
                ctx.sendBroadcast(
                    Intent(ctx, cls).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
                )
            }
        }
    }
}
