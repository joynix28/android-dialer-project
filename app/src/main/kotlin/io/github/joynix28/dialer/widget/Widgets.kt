// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.Locales
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.core.RecordMode
import io.github.joynix28.dialer.data.CallEntry
import io.github.joynix28.dialer.data.CallGrouping
import io.github.joynix28.dialer.data.CallKind
import io.github.joynix28.dialer.data.Recording
import io.github.joynix28.dialer.desk.MessagePlayer
import io.github.joynix28.dialer.system.Avatars
import io.github.joynix28.dialer.system.DeadMode
import io.github.joynix28.dialer.system.Reminders
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.system.Tiles
import io.github.joynix28.dialer.ui.MainActivity
import io.github.joynix28.dialer.ui.PlaceCallActivity
import io.github.joynix28.dialer.ui.ShizukuCheckActivity
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

private fun call(ctx: Context, code: Int, number: String): PendingIntent = PendingIntent.getActivity(ctx, code, PlaceCallActivity.intent(ctx, number), FLAGS)
private fun open(ctx: Context, code: Int, target: String): PendingIntent = PendingIntent.getActivity(ctx, code, MainActivity.intent(ctx, target), FLAGS)
private fun check(ctx: Context): PendingIntent = PendingIntent.getActivity(ctx, 707, ShizukuCheckActivity.intent(ctx), FLAGS)
private fun act(ctx: Context, code: Int, what: String): PendingIntent = PendingIntent.getBroadcast(ctx, code, Intent(ctx, WidgetActions::class.java).setAction(what), FLAGS)

/** What only concerns the home screen of this phone. */
internal fun widgetStore(ctx: Context) = ctx.getSharedPreferences("widgets", Context.MODE_PRIVATE)

private fun name(ctx: Context, e: CallEntry): String =
    if (e.hidden) ctx.getString(R.string.hidden_number) else Graph.contacts.callerNow(e.number)?.name ?: e.cachedName?.takeIf { it.isNotBlank() } ?: Labels.number(e.number)

/** Home-screen widgets. Rows are added as nested views: no list service to keep alive. */
abstract class BaseWidget : AppWidgetProvider() {
    /** @param id -1 for the picture shown in the app. */
    abstract suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews

    suspend fun draw(base: Context, id: Int, w: Int, h: Int): RemoteViews {
        val ctx = Locales.own(base)
        val skin = Skin(ctx)
        val root = RemoteViews(ctx.packageName, R.layout.w_card)
        skin.back(root)
        root.removeAllViews(R.id.w_body)
        root.addView(R.id.w_body, build(ctx, skin, id, w, h))
        return root
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = render(context, manager, ids)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = render(context, manager, intArrayOf(id))

    private fun render(ctx: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val pending = goAsync()
        Graph.scope.launch(Dispatchers.IO) {
            try {
                for (id in ids) {
                    val o = manager.getAppWidgetOptions(id)
                    val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 250
                    val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 150
                    runCatching { manager.updateAppWidget(id, draw(ctx, id, w, h)) }
                }
            } finally {
                pending?.finish()
            }
        }
    }

    protected fun view(ctx: Context, layout: Int) = RemoteViews(ctx.packageName, layout)

    /** One subject, small or wide: a disc, a name, a word about its state. */
    protected fun single(ctx: Context, skin: Skin, w: Int, h: Int, icon: Int, title: String, text: String?, on: Boolean = false, hue: Int? = null, touch: PendingIntent, button: Pair<String, PendingIntent>? = null): RemoteViews {
        val wide = w >= 125
        return view(ctx, if (wide) R.layout.w_wide else R.layout.w_tile).apply {
            skin.round(this, icon, on, hue)
            setTextViewText(R.id.w_title, title)
            skin.ink(this, R.id.w_title)
            setTextViewText(R.id.w_text, text.orEmpty())
            skin.ink(this, R.id.w_text, skin.text2)
            setViewVisibility(R.id.w_text, if (text == null || !wide && h < 88) View.GONE else View.VISIBLE)
            if (!wide) setViewVisibility(R.id.w_title, if (h < 66) View.GONE else View.VISIBLE)
            setOnClickPendingIntent(R.id.w_touch, touch)
            setContentDescription(R.id.w_touch, listOfNotNull(title, text).joinToString(", "))
            if (wide) {
                setViewVisibility(R.id.w_button, if (button == null) View.GONE else View.VISIBLE)
                if (button != null) { setTextViewText(R.id.w_button, button.first); skin.ink(this, R.id.w_button, skin.strong); setOnClickPendingIntent(R.id.w_button, button.second) }
            }
        }
    }

    protected fun list(ctx: Context, skin: Skin, title: String, icon: Int, label: String, open: PendingIntent, press: PendingIntent, empty: String?, rows: List<RemoteViews>) = view(ctx, R.layout.w_list).apply {
        setTextViewText(R.id.w_title, title)
        skin.ink(this, R.id.w_title)
        setOnClickPendingIntent(R.id.w_title, open)
        skin.round(this, icon)
        setContentDescription(R.id.w_round, label)
        setOnClickPendingIntent(R.id.w_round, press)
        setViewVisibility(R.id.w_empty, if (empty != null) View.VISIBLE else View.GONE)
        setTextViewText(R.id.w_empty, empty.orEmpty())
        skin.ink(this, R.id.w_empty, skin.text2)
        removeAllViews(R.id.rows)
        rows.forEach { addView(R.id.rows, it) }
    }

    protected fun line(ctx: Context, skin: Skin, icon: Int, kind: String?, tint: Ink, title: String, text: String, touch: PendingIntent?) = view(ctx, R.layout.w_line).apply {
        setImageViewResource(R.id.w_icon, icon)
        skin.tint(this, R.id.w_icon, tint)
        if (kind != null) setContentDescription(R.id.w_icon, kind)
        setTextViewText(R.id.w_title, title)
        skin.ink(this, R.id.w_title)
        setTextViewText(R.id.w_text, text)
        skin.ink(this, R.id.w_text, skin.text2)
        if (touch != null) setOnClickPendingIntent(R.id.line, touch)
    }

    /** @param switch says aloud whether it is on. */
    protected class Cell(@DrawableRes val icon: Int, @StringRes val label: Int, val on: Boolean, val hue: Int?, val touch: PendingIntent, val switch: Boolean = true)

    protected fun grid(ctx: Context, skin: Skin, rows: List<List<Cell>>): RemoteViews {
        val root = view(ctx, R.layout.w_grid)
        root.removeAllViews(R.id.rows)
        rows.forEach { l ->
            val row = view(ctx, R.layout.widget_row)
            l.forEach { c ->
                row.addView(R.id.row, view(ctx, R.layout.w_cell).apply {
                    skin.round(this, c.icon, c.on, c.hue)
                    setTextViewText(R.id.w_title, ctx.getString(c.label))
                    skin.ink(this, R.id.w_title)
                    setOnClickPendingIntent(R.id.w_touch, c.touch)
                    setContentDescription(R.id.w_touch, ctx.getString(c.label) + if (c.switch) ", " + state(ctx, c.on) else "")
                })
            }
            root.addView(R.id.rows, row)
        }
        return root
    }

    /** Somebody to call in one touch. */
    protected class Face(val name: String, val photo: String?, val number: String)

    protected fun faces(ctx: Context, skin: Skin, all: List<Face>, columns: Int, code: Int): RemoteViews {
        val root = view(ctx, R.layout.w_grid)
        root.removeAllViews(R.id.rows)
        all.chunked(columns).forEachIndexed { r, l ->
            val row = view(ctx, R.layout.widget_row)
            l.forEachIndexed { i, c ->
                row.addView(R.id.row, view(ctx, R.layout.w_star).apply {
                    setImageViewBitmap(R.id.w_photo, Avatars.bitmap(ctx, c.name, c.photo, Avatars.WIDGET_PX))
                    setTextViewText(R.id.w_title, c.name.substringBefore(' '))
                    skin.ink(this, R.id.w_title)
                    setContentDescription(R.id.w_touch, ctx.getString(R.string.call_someone, c.name))
                    setOnClickPendingIntent(R.id.w_touch, call(ctx, code + r * 10 + i, c.number))
                })
            }
            // Empty cells keep the last line aligned with the others.
            repeat(columns - l.size) { row.addView(R.id.row, view(ctx, R.layout.widget_spacer)) }
            root.addView(R.id.rows, row)
        }
        return root
    }

    protected fun state(ctx: Context, on: Boolean) = ctx.getString(if (on) R.string.on else R.string.off)
}

/** Every call refused, or not: one touch. */
class DeadWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val on = Graph.settings.deadNow
        val until = Graph.settings.deadUntil.value.toLongOrNull()
        val text = if (on && until != null) ctx.getString(R.string.dead_until_short, Labels.time(ctx, until)) else if (on) ctx.getString(R.string.dead_on_text) else ctx.getString(if (w >= 125) R.string.dead_off_text else R.string.off)
        return single(ctx, skin, w, h, R.drawable.ic_offline, ctx.getString(R.string.dead_mode), text, on, Skin.RED, act(ctx, 700, WidgetActions.DEAD), ctx.getString(R.string.w_choices) to open(ctx, 701, MainActivity.TARGET_DEAD))
    }
}

class BusyWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val on = Graph.settings.busyMode.value
        return single(ctx, skin, w, h, R.drawable.ic_busy, ctx.getString(R.string.busy_mode), state(ctx, on), on, touch = act(ctx, 702, WidgetActions.BUSY))
    }
}

class RecordWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val on = recording()
        // The rules about recording are read and accepted in the app first.
        val touch = if (Graph.settings.recordConsentSeen.value) act(ctx, 703, WidgetActions.RECORD) else open(ctx, 704, MainActivity.TARGET_RECORDING_SET)
        return single(ctx, skin, w, h, R.drawable.ic_record, ctx.getString(R.string.auto_record), state(ctx, on), on, touch = touch)
    }

    companion object {
        fun recording() = Graph.settings.recordConsentSeen.value && Graph.settings.recordMode.value.let { it != RecordMode.OFF && it != RecordMode.MANUAL }
    }
}

class ProtectionWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val on = Graph.settings.spamEnabled.value
        val since = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
        val week = Graph.db.filtered.first().count { it.dateMillis > since }
        val text = if (!on) ctx.getString(R.string.off_f) else if (week == 0) ctx.getString(R.string.on_f) else ctx.resources.getQuantityString(R.plurals.filtered_week, week, week)
        val toggle = act(ctx, 705, WidgetActions.PROTECTION)
        return single(
            ctx, skin, w, h, R.drawable.ic_shield, ctx.getString(R.string.protection), text, on, touch = if (w >= 125) open(ctx, 706, MainActivity.TARGET_PROTECTION) else toggle,
            button = ctx.getString(if (on) R.string.turn_off else R.string.turn_on) to toggle,
        )
    }
}

/** The switchboard: one touch starts or stops it, the button says whether anybody is there. */
class DeskWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val s = Graph.settings
        val on = s.desk.value
        val now = Graph.desk.ui.value
        val text = if (!on) ctx.getString(if (w >= 125) R.string.desk_off_short else R.string.off) else if (now.callId != null) Labels.desk(ctx, now) else ctx.getString(if (s.deskAway.value) R.string.desk_away_short else R.string.desk_on_short)
        // What it does to every call is read and accepted in the app first.
        val touch = if (s.deskConsentSeen.value) act(ctx, 730, WidgetActions.DESK) else open(ctx, 731, MainActivity.TARGET_DESK)
        return single(
            ctx, skin, w, h, R.drawable.ic_desk, ctx.getString(R.string.desk), text, on, touch = touch,
            button = if (on) ctx.getString(if (s.deskAway.value) R.string.desk_here else R.string.desk_away) to act(ctx, 732, WidgetActions.AWAY) else null,
        )
    }
}

/** There, or away: then nobody rings, and every caller may leave a message. */
class AwayWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val s = Graph.settings
        val away = s.desk.value && s.deskAway.value
        val small = w < 125
        val text = ctx.getString(if (!s.desk.value) (if (small) R.string.off else R.string.desk_off_short) else if (away) (if (small) R.string.w_away_small else R.string.desk_away_short) else if (small) R.string.w_here_small else R.string.desk_on_short)
        return single(
            ctx, skin, w, h, if (away) R.drawable.ic_bedtime else R.drawable.ic_work, ctx.getString(if (away) R.string.desk_away else R.string.desk_here), text, away, Skin.RED,
            if (s.desk.value) act(ctx, 732, WidgetActions.AWAY) else open(ctx, 731, MainActivity.TARGET_DESK),
        )
    }
}

/** What callers left, the newest first; the round button plays the first one nobody has heard. */
class MessagesWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val all = Graph.desk.messages.now()
        val fresh = all.filter { Graph.desk.messages.unheard(it.callId) }
        val page = open(ctx, 733, MainActivity.TARGET_MESSAGES)
        val next = fresh.lastOrNull() ?: all.firstOrNull()
        fun play(r: Recording) = PendingIntent.getForegroundService(ctx, 734, MessagePlayer.intent(ctx, r.callId, MessagePlayer.PLAY), FLAGS)
        val title = if (fresh.isEmpty()) ctx.getString(R.string.desk_messages) else ctx.resources.getQuantityString(R.plurals.desk_messages_new, fresh.size, fresh.size)
        fun who(r: Recording) = r.name ?: Labels.number(r.number).ifBlank { ctx.getString(R.string.hidden_number) }
        if (h < 110) return single(
            ctx, skin, w, h, R.drawable.ic_voicemail, title, if (next == null) ctx.getString(R.string.desk_messages_none) else who(next) + ", " + Labels.clock(next.durationMs / 1000), fresh.isNotEmpty(), touch = page,
            button = next?.let { ctx.getString(R.string.desk_play) to play(it) },
        )
        val rows = all.take(((h - 56) / 52).coerceIn(1, 8)).mapIndexed { i, r ->
            val new = r in fresh
            line(
                ctx, skin, if (new) R.drawable.ic_voicemail else R.drawable.ic_check, null, if (new) skin.strong else skin.text2, who(r), Labels.shortDate(ctx, r.startedAt) + ", " + Labels.clock(r.durationMs / 1000),
                PendingIntent.getActivity(ctx, 740 + i, MainActivity.message(ctx, r.callId), FLAGS),
            )
        }
        return list(ctx, skin, title, R.drawable.ic_play_arrow, ctx.getString(R.string.desk_play), page, next?.let(::play) ?: page, if (rows.isEmpty()) ctx.getString(R.string.desk_messages_none) else null, rows)
            .apply { setViewVisibility(R.id.w_round, if (next == null) View.GONE else View.VISIBLE) }
    }
}

class KeypadWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int) =
        single(ctx, skin, w, h, R.drawable.ic_dialpad, ctx.getString(R.string.keypad), null, true, touch = open(ctx, 601, MainActivity.TARGET_KEYPAD))
}

/** Does Shizuku answer? One touch checks, and opens it when it does not, see ShizukuCheckActivity. */
class ShizukuWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val st = ShizukuWatch.state(ctx, if (id < 0) 0 else 1_200)
        val now = Labels.time(ctx, System.currentTimeMillis())
        val ready = st == ShizukuWatch.State.READY
        val fix = when (st) {
            ShizukuWatch.State.READY -> null
            ShizukuWatch.State.STOPPED, ShizukuWatch.State.OWN_OFF -> ctx.getString(R.string.w_start)
            ShizukuWatch.State.NOT_INSTALLED -> ctx.getString(R.string.w_install)
            ShizukuWatch.State.NOT_ALLOWED -> ctx.getString(R.string.allow)
            ShizukuWatch.State.NO_LINK -> ctx.getString(R.string.test)
        }
        val text = ctx.getString(st.brief) + if (w >= 125) ", " + ctx.getString(R.string.w_checked_at, now) else ""
        return single(
            ctx, skin, w, h, if (ready) R.drawable.ic_bolt else R.drawable.ic_warning, ctx.getString(if (ShizukuWatch.own) R.string.own_short else R.string.shizuku), text, true, if (ready) Skin.GREEN else Skin.RED, check(ctx),
            fix?.let { it to check(ctx) },
        )
    }
}

/** The last calls nobody answered. */
class MissedWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val missed = Graph.callLogs.missed()
        val last = missed.firstOrNull()
        val text = if (last == null) ctx.getString(R.string.w_missed_none) else name(ctx, last) + ", " + Labels.shortDate(ctx, last.dateMillis)
        val title = if (missed.isEmpty()) ctx.getString(R.string.filter_missed) else ctx.resources.getQuantityString(R.plurals.missed_calls, missed.size, missed.size)
        return single(
            ctx, skin, w, h, R.drawable.ic_call_missed, title, text, missed.isNotEmpty(), Skin.RED, open(ctx, 709, MainActivity.TARGET_MISSED),
            last?.takeIf { !it.hidden }?.let { ctx.getString(R.string.call_back) to call(ctx, 710, it.number) },
        )
    }
}

/** Every switch in one place. */
class PanelWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val s = Graph.settings
        val shizuku = ShizukuWatch.state(ctx, if (id < 0) 0 else 800) == ShizukuWatch.State.READY
        val cells = listOf(
            Cell(R.drawable.ic_offline, R.string.dead_mode, s.deadNow, Skin.RED, act(ctx, 700, WidgetActions.DEAD)),
            Cell(R.drawable.ic_busy, R.string.w_busy_short, s.busyMode.value, null, act(ctx, 702, WidgetActions.BUSY)),
            Cell(R.drawable.ic_shield, R.string.protection, s.spamEnabled.value, null, act(ctx, 705, WidgetActions.PROTECTION)),
            Cell(R.drawable.ic_record, R.string.w_record_short, RecordWidget.recording(), null, if (s.recordConsentSeen.value) act(ctx, 703, WidgetActions.RECORD) else open(ctx, 704, MainActivity.TARGET_RECORDING_SET)),
            Cell(R.drawable.ic_bolt, if (ShizukuWatch.own) R.string.own_short else R.string.shizuku, true, if (shizuku) Skin.GREEN else Skin.RED, check(ctx)),
            Cell(R.drawable.ic_dialpad, R.string.keypad, false, null, open(ctx, 601, MainActivity.TARGET_KEYPAD)),
            Cell(R.drawable.ic_tab_contacts, R.string.tab_contacts, false, null, open(ctx, 711, MainActivity.TARGET_CONTACTS)),
            Cell(R.drawable.ic_notes, R.string.w_listen, false, null, open(ctx, 712, MainActivity.TARGET_RECORDINGS)),
        )
        return grid(ctx, skin, cells.chunked(4).take((h / 84).coerceIn(1, 2)))
    }
}

/** The pages one opens most, without any switch. */
class ShortcutsWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews = grid(
        ctx, skin, listOf(listOf(
            Cell(R.drawable.ic_dialpad, R.string.keypad, true, Skin.GREEN, open(ctx, 601, MainActivity.TARGET_KEYPAD), false),
            Cell(R.drawable.ic_tab_calls, R.string.tab_calls, false, null, open(ctx, 600, MainActivity.TARGET_RECENTS), false),
            Cell(R.drawable.ic_tab_contacts, R.string.tab_contacts, false, null, open(ctx, 711, MainActivity.TARGET_CONTACTS), false),
            Cell(R.drawable.ic_star, R.string.tab_favourites, false, null, open(ctx, 500, MainActivity.TARGET_FAVOURITES), false),
            Cell(R.drawable.ic_notes, R.string.w_listen, false, null, open(ctx, 712, MainActivity.TARGET_RECORDINGS), false),
        ).take((w / 62).coerceIn(2, 5))),
    )
}

/** One tap to call a favourite. */
class FavouritesWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val columns = (w / 74).coerceIn(2, 6)
        val rows = (h / 92).coerceIn(1, 4)
        val fav = withTimeoutOrNull(5_000) { Graph.contacts.all.filterNotNull().first() }.orEmpty().filter { it.starred && it.mainNumber != null }.take(columns * rows)
        if (fav.isEmpty()) return single(ctx, skin, 250, h, R.drawable.ic_star, ctx.getString(R.string.tab_favourites), ctx.getString(R.string.w_favourites_none), touch = open(ctx, 500, MainActivity.TARGET_FAVOURITES))
        return faces(ctx, skin, fav.map { Face(it.name, it.photoUri, it.mainNumber.orEmpty()) }, columns, 510)
    }
}

/** The people the user talks to most, found out from the last calls: nobody to choose, and it follows life. */
class OftenWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val columns = (w / 74).coerceIn(2, 6)
        val max = columns * (h / 92).coerceIn(1, 4)
        val known = Graph.callLogs.recent(400).filter { !it.hidden && it.kind != CallKind.BLOCKED && it.kind != CallKind.REJECTED }.groupBy { PhoneNumbers.key(it.number, Graph.sims.countryIso) }.values
            .sortedByDescending { it.size }.asSequence().mapNotNull { l -> Graph.contacts.callerNow(l.first().number)?.let { it.contactId to Face(it.name, it.photoUri, l.first().number) } }.distinctBy { it.first }.map { it.second }.take(max).toList()
        if (known.isEmpty()) return single(ctx, skin, 250, h, R.drawable.ic_group, ctx.getString(R.string.w_often), ctx.getString(R.string.w_often_none), touch = open(ctx, 600, MainActivity.TARGET_RECENTS))
        return faces(ctx, skin, known, columns, 560)
    }
}

/** Looks like a search field, opens the one of the contacts; the keypad beside it. */
class SearchWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int) = single(
        ctx, skin, w.coerceAtLeast(125), 60, R.drawable.ic_search, ctx.getString(R.string.keypad_hint), null, touch = open(ctx, 711, MainActivity.TARGET_CONTACTS),
        button = if (w >= 200) ctx.getString(R.string.keypad) to open(ctx, 601, MainActivity.TARGET_KEYPAD) else null,
    )
}

/** What happened and what is left to do, each line leading there. */
class TodayWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val zone = ZoneId.systemDefault()
        val since = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        val calls = Graph.callLogs.recent(200).filter { it.dateMillis >= since }
        val missed = Graph.callLogs.missed()
        val unheard = Graph.desk.messages.now().filter { Graph.desk.messages.unheard(it.callId) }
        val next = Reminders.all(ctx).minByOrNull { it.at }
        val filtered = Graph.db.filtered.first().count { it.dateMillis >= since }
        val red = Ink(0xFFD04545.toInt(), 0xFFFF8A80.toInt())
        // What asks for something comes first: a small widget only shows the top.
        val rows = buildList {
            missed.firstOrNull()?.let { add(line(ctx, skin, R.drawable.ic_call_missed, null, if (skin.plain) red else skin.strong, ctx.resources.getQuantityString(R.plurals.missed_calls, missed.size, missed.size), name(ctx, it) + ", " + Labels.shortDate(ctx, it.dateMillis), open(ctx, 709, MainActivity.TARGET_MISSED))) }
            if (unheard.isNotEmpty()) add(line(ctx, skin, R.drawable.ic_voicemail, null, skin.strong, ctx.resources.getQuantityString(R.plurals.desk_messages_new, unheard.size, unheard.size), unheard.first().let { it.name ?: Labels.number(it.number) }.ifBlank { ctx.getString(R.string.hidden_number) }, open(ctx, 733, MainActivity.TARGET_MESSAGES)))
            next?.let { add(line(ctx, skin, R.drawable.ic_schedule, null, skin.strong, ctx.getString(R.string.call_someone, Graph.contacts.callerNow(it.number)?.name ?: it.name ?: Labels.number(it.number)), Labels.shortDate(ctx, it.at), call(ctx, 649, it.number))) }
            add(line(ctx, skin, R.drawable.ic_tab_calls, null, skin.strong, "${calls.size} ${ctx.getString(R.string.w_calls)}, ${calls.sumOf { it.durationSec } / 60} ${ctx.getString(R.string.w_minutes)}", if (missed.isEmpty()) ctx.getString(R.string.w_missed_none) else ctx.getString(R.string.today), open(ctx, 600, MainActivity.TARGET_RECENTS)))
            if (Graph.settings.spamEnabled.value) add(line(ctx, skin, R.drawable.ic_shield, null, skin.strong, ctx.getString(R.string.protection), if (filtered == 0) ctx.getString(R.string.on_f) else "$filtered ${ctx.getString(R.string.w_filtered)}", open(ctx, 706, MainActivity.TARGET_PROTECTION)))
        }
        return list(ctx, skin, ctx.getString(R.string.w_today), R.drawable.ic_dialpad, ctx.getString(R.string.keypad), open(ctx, 600, MainActivity.TARGET_RECENTS), open(ctx, 601, MainActivity.TARGET_KEYPAD), null, rows.take(((h - 56) / 52).coerceIn(1, 5)))
    }
}

/** Seven days, seven bars. */
class ChartWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val first = today.minusDays(6)
        val calls = Graph.callLogs.recent(500).groupingBy { java.time.Instant.ofEpochMilli(it.dateMillis).atZone(zone).toLocalDate() }.eachCount()
        val days = (0L..6L).map { first.plusDays(it) }
        val counts = days.map { calls[it] ?: 0 }
        val letters = days.map { it.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW_STANDALONE, ctx.resources.configuration.locales[0]) }
        return view(ctx, R.layout.w_chart).apply {
            setTextViewText(R.id.w_title, ctx.getString(R.string.w_chart))
            skin.ink(this, R.id.w_title)
            setTextViewText(R.id.w_text, "${counts.sum()} ${ctx.getString(R.string.w_calls)}")
            skin.ink(this, R.id.w_text, skin.text2)
            setImageViewBitmap(R.id.w_photo, bars(counts, letters, w - 28, (h - 76).coerceAtLeast(40)))
            skin.tint(this, R.id.w_photo, skin.strong)
            setOnClickPendingIntent(R.id.w_touch, open(ctx, 600, MainActivity.TARGET_RECENTS))
            setContentDescription(R.id.w_touch, ctx.getString(R.string.w_chart) + ", " + days.zip(counts).joinToString(", ") { (d, n) -> d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, ctx.resources.configuration.locales[0]) + " $n" })
        }
    }

    /** In white: the widget gives the colour, one by day and one by night. */
    private fun bars(counts: List<Int>, letters: List<String>, w: Int, h: Int): Bitmap {
        val k = 2.5f
        val b = Bitmap.createBitmap((w.coerceIn(80, 420) * k).toInt(), (h.coerceIn(40, 260) * k).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Skin.WHITE; textAlign = Paint.Align.CENTER; textSize = 12 * k }
        val slot = b.width / counts.size.toFloat()
        val floor = b.height - 18 * k
        val top = counts.max().coerceAtLeast(1)
        counts.forEachIndexed { i, n ->
            val x = slot * (i + 0.5f)
            val wide = minOf(slot * 0.62f, 26 * k)
            p.alpha = if (i == counts.lastIndex) 255 else 150
            val high = maxOf(4 * k, (floor - 16 * k) * n / top)
            c.drawRoundRect(x - wide / 2, floor - high, x + wide / 2, floor, minOf(wide / 2, 8 * k), minOf(wide / 2, 8 * k), p)
            if (n > 0) c.drawText(n.toString(), x, floor - high - 4 * k, p)
            c.drawText(letters[i], x, b.height - 4 * k, p)
        }
        return b
    }
}

/** The last recordings, one touch away. */
class ListenWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val page = open(ctx, 712, MainActivity.TARGET_RECORDINGS)
        val rows = Graph.db.recordingsNow().take(((h - 56) / 52).coerceIn(1, 8)).map { r ->
            line(ctx, skin, if (r.incoming) R.drawable.ic_call_received else R.drawable.ic_call_made, null, skin.strong, r.name ?: Labels.number(r.number).ifBlank { ctx.getString(R.string.hidden_number) }, Labels.shortDate(ctx, r.startedAt) + ", " + Labels.clock(r.durationMs / 1000), page)
        }
        return list(ctx, skin, ctx.getString(R.string.recordings), R.drawable.ic_play_arrow, ctx.getString(R.string.w_listen), page, page, if (rows.isEmpty()) ctx.getString(R.string.w_listen_none) else null, rows)
    }
}

/** One person, chosen when the widget is placed. */
class PersonWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val p = Chosen.read(ctx, id) ?: if (id < 0) Graph.contacts.all.value.orEmpty().firstOrNull { it.mainNumber != null }?.let { Chosen(it.id, it.mainNumber.orEmpty(), it.name) } else null
        val setup = PendingIntent.getActivity(ctx, 0x4000 + id, PersonWidgetSetup.intent(ctx, id), FLAGS)
        if (p == null) return single(ctx, skin, w, h, R.drawable.ic_person_add, ctx.getString(R.string.choose), null, touch = setup)
        val c = Graph.contacts.all.value?.firstOrNull { it.id == p.contactId }
        val name = c?.name ?: p.name
        // Wide enough for a card: when the last call was, and a message instead of a call.
        if (w >= 180) return view(ctx, R.layout.w_wide).apply {
            setInt(R.id.w_disc, "setImageAlpha", 0)
            setViewPadding(R.id.w_icon, 0, 0, 0, 0)
            setImageViewBitmap(R.id.w_icon, Avatars.bitmap(ctx, name, c?.photoUri, Avatars.WIDGET_PX))
            setTextViewText(R.id.w_title, name)
            skin.ink(this, R.id.w_title)
            val key = PhoneNumbers.key(p.number, Graph.sims.countryIso)
            setTextViewText(R.id.w_text, Graph.callLogs.recent(200).firstOrNull { !it.hidden && PhoneNumbers.key(it.number, Graph.sims.countryIso) == key }?.let { Labels.shortDate(ctx, it.dateMillis) } ?: Labels.number(p.number))
            skin.ink(this, R.id.w_text, skin.text2)
            setViewVisibility(R.id.w_button, View.VISIBLE)
            setTextViewText(R.id.w_button, ctx.getString(R.string.message))
            skin.ink(this, R.id.w_button, skin.strong)
            setOnClickPendingIntent(R.id.w_button, PendingIntent.getActivity(ctx, 0x6000 + id, Intent(Intent.ACTION_SENDTO, android.net.Uri.fromParts("smsto", p.number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS))
            setContentDescription(R.id.w_touch, ctx.getString(R.string.call_someone, name))
            setOnClickPendingIntent(R.id.w_touch, call(ctx, 0x5000 + id, p.number))
        }
        return view(ctx, R.layout.w_person).apply {
            setImageViewBitmap(R.id.w_photo, Avatars.bitmap(ctx, name, c?.largePhotoUri ?: c?.photoUri, 320))
            setTextViewText(R.id.w_title, name.substringBefore(' '))
            skin.ink(this, R.id.w_title)
            setViewVisibility(R.id.w_title, if (h < 62) View.GONE else View.VISIBLE)
            setContentDescription(R.id.w_touch, ctx.getString(R.string.call_someone, name))
            setOnClickPendingIntent(R.id.w_touch, call(ctx, 0x5000 + id, p.number))
        }
    }

    override fun onDeleted(context: Context, ids: IntArray) = ids.forEach { Chosen.forget(context, it) }

    data class Chosen(val contactId: Long, val number: String, val name: String) {
        fun save(ctx: Context, id: Int) = widgetStore(ctx).edit().putString("person_$id", "$contactId|$number|$name").apply()

        companion object {
            fun read(ctx: Context, id: Int): Chosen? = widgetStore(ctx).getString("person_$id", null)?.split('|', limit = 3)?.takeIf { it.size == 3 }?.let { Chosen(it[0].toLongOrNull() ?: -1, it[1], it[2]) }
            fun forget(ctx: Context, id: Int) = widgetStore(ctx).edit().remove("person_$id").apply()
        }
    }
}

/** Last calls, with a shortcut to the keypad. */
class RecentsWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val max = ((h - 56) / 52).coerceIn(1, 8)
        val calls = CallGrouping.group(Graph.callLogs.recent(40), Graph.sims.countryIso, true) { 0L }.take(max)
        val rows = calls.mapIndexed { i, g ->
            val e = g.first
            val lost = e.kind == CallKind.MISSED || e.kind == CallKind.REJECTED || e.kind == CallKind.BLOCKED
            val icon = when (e.kind) {
                CallKind.OUTGOING -> R.drawable.ic_call_made
                CallKind.MISSED, CallKind.REJECTED -> R.drawable.ic_call_missed
                CallKind.BLOCKED -> R.drawable.ic_block
                else -> R.drawable.ic_call_received
            }
            val n = name(ctx, e)
            line(ctx, skin, icon, ctx.getString(Labels.kind(e.kind)), if (lost) Ink(0xFFD04545.toInt(), 0xFFFF8A80.toInt()) else skin.strong, if (g.count > 1) "$n (${g.count})" else n, Labels.shortDate(ctx, e.dateMillis), if (e.hidden) null else call(ctx, 610 + i, e.number))
        }
        return list(
            ctx, skin, ctx.getString(R.string.tab_calls), R.drawable.ic_dialpad, ctx.getString(R.string.keypad), open(ctx, 600, MainActivity.TARGET_RECENTS), open(ctx, 601, MainActivity.TARGET_KEYPAD),
            if (rows.isEmpty()) ctx.getString(R.string.calls_empty_title) else null, rows,
        )
    }
}

/** People to call back, and when. */
class RemindersWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val rows = Reminders.all(ctx).take(((h - 56) / 52).coerceIn(1, 8)).mapIndexed { i, r ->
            line(ctx, skin, R.drawable.ic_schedule, null, skin.strong, Graph.contacts.callerNow(r.number)?.name ?: r.name ?: Labels.number(r.number), Labels.shortDate(ctx, r.at), call(ctx, 640 + i, r.number))
        }
        val recents = open(ctx, 600, MainActivity.TARGET_RECENTS)
        return list(
            ctx, skin, ctx.getString(R.string.w_reminders), R.drawable.ic_tab_calls, ctx.getString(R.string.tab_calls), recents, recents, if (rows.isEmpty()) ctx.getString(R.string.w_reminders_none) else null, rows,
        )
    }
}

/** The last call put in writing. */
class SummaryWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val s = Graph.db.summariesNow().firstOrNull()
            ?: return single(ctx, skin, 250, h, R.drawable.ic_ai, ctx.getString(R.string.w_summary), ctx.getString(R.string.w_summary_none), touch = open(ctx, 713, MainActivity.TARGET_AI))
        return view(ctx, R.layout.w_summary).apply {
            skin.round(this, if (s.assistant) R.drawable.ic_assistant else R.drawable.ic_ai)
            setTextViewText(R.id.w_title, s.name ?: Labels.number(s.number).ifBlank { ctx.getString(R.string.hidden_number) })
            skin.ink(this, R.id.w_title)
            setTextViewText(R.id.w_date, Labels.dayAndTime(ctx, s.startedAt))
            skin.ink(this, R.id.w_date, skin.text2)
            setTextViewText(R.id.w_text, listOf(s.title, s.text).filter { it.isNotBlank() }.joinToString("\n"))
            setInt(R.id.w_text, "setMaxLines", ((h - 74) / 20).coerceIn(1, 14))
            skin.ink(this, R.id.w_text)
            setOnClickPendingIntent(R.id.w_touch, PendingIntent.getActivity(ctx, 714, MainActivity.summary(ctx, s.callId), FLAGS))
        }
    }
}

/** The week in three or four numbers. */
class FiguresWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews {
        val zone = ZoneId.systemDefault()
        val since = LocalDate.now(zone).minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
        val calls = Graph.callLogs.recent(500).filter { it.dateMillis >= since }
        val filtered = Graph.db.filtered.first().count { it.dateMillis >= since }
        val figures = listOf(
            calls.size.toString() to R.string.w_calls, (calls.sumOf { it.durationSec } / 60).toString() to R.string.w_minutes,
            calls.count { it.kind == CallKind.MISSED }.toString() to R.string.w_missed, filtered.toString() to R.string.w_filtered,
        )
        val root = view(ctx, R.layout.w_figures)
        root.removeAllViews(R.id.row)
        figures.take((w / 64).coerceIn(2, 4)).forEach { (n, label) ->
            root.addView(R.id.row, view(ctx, R.layout.w_figure).apply {
                setTextViewText(R.id.w_title, n)
                skin.ink(this, R.id.w_title, skin.strong)
                setTextViewText(R.id.w_text, ctx.getString(label))
                skin.ink(this, R.id.w_text, skin.text2)
            })
        }
        root.setOnClickPendingIntent(R.id.row, open(ctx, 600, MainActivity.TARGET_RECENTS))
        return root
    }
}

/** A whole keypad on the home screen: the number is written there, and called from there. */
class DialerWidget : BaseWidget() {
    override suspend fun build(ctx: Context, skin: Skin, id: Int, w: Int, h: Int): RemoteViews = view(ctx, R.layout.w_dialer).apply {
        skin.ink(this, R.id.w_title)
        skin.tint(this, R.id.w_delete, skin.text2)
        skin.round(this, R.drawable.ic_call, true, Skin.GREEN)
        setContentDescription(R.id.w_round, ctx.getString(R.string.call))
        setOnClickPendingIntent(R.id.w_delete, act(ctx, 720, WidgetActions.KEY + "<"))
        number(ctx, this)
        removeAllViews(R.id.rows)
        listOf("123", "456", "789", "*0#").forEach { l ->
            val row = view(ctx, R.layout.widget_row)
            l.forEach { k ->
                row.addView(R.id.row, view(ctx, R.layout.w_key).apply {
                    setTextViewText(R.id.w_title, k.toString())
                    skin.ink(this, R.id.w_title)
                    setOnClickPendingIntent(R.id.w_title, act(ctx, 721 + "0123456789*#".indexOf(k), WidgetActions.KEY + k))
                })
            }
            addView(R.id.rows, row)
        }
    }

    companion object {
        /** Only the number and its button change at each key: the rest is left as it is. */
        fun number(ctx: Context, v: RemoteViews) {
            val raw = widgetStore(ctx).getString("typed", "").orEmpty()
            v.setTextViewText(R.id.w_title, if (raw.isEmpty()) "" else PhoneNumbers.typed(raw, Graph.sims.countryIso))
            v.setOnClickPendingIntent(R.id.w_round, if (raw.isEmpty()) open(ctx, 601, MainActivity.TARGET_KEYPAD) else call(ctx, 719, raw))
        }

        fun press(ctx: Context, k: Char) {
            val old = widgetStore(ctx).getString("typed", "").orEmpty()
            val now = if (k == '<') old.dropLast(1) else if (old == "0" && k == '0') "+" else (old + k).take(32)
            widgetStore(ctx).edit().putString("typed", now).apply()
            val m = AppWidgetManager.getInstance(ctx) ?: return
            val ids = m.getAppWidgetIds(ComponentName(ctx, DialerWidget::class.java))
            if (ids.isNotEmpty()) m.partiallyUpdateAppWidget(ids, RemoteViews(ctx.packageName, R.layout.w_card).apply { number(ctx, this) })
        }
    }
}

/** Touches on switches and keys. */
class WidgetActions : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val s = Graph.settings
        val a = intent.action.orEmpty()
        if (!a.startsWith(KEY)) Logbook.add("widget", "touched: $a")
        when {
            a.startsWith(KEY) -> { a.lastOrNull()?.let { DialerWidget.press(context, it) }; return }
            a == DEAD -> { DeadMode.toggle(context.applicationContext); return }
            a == BUSY -> s.busyMode.value = !s.busyMode.value
            a == PROTECTION -> s.spamEnabled.value = !s.spamEnabled.value
            // Never on without what it means having been read.
            a == DESK -> if (s.deskConsentSeen.value) { s.desk.value = !s.desk.value; if (s.desk.value) Graph.desk.prepare() }
            a == AWAY -> s.deskAway.value = !s.deskAway.value
            a == RECORD -> if (s.recordConsentSeen.value) s.recordMode.value = if (RecordWidget.recording()) RecordMode.MANUAL else RecordMode.ALL
        }
        Widgets.refresh(context)
        Tiles.refresh(context)
    }

    companion object {
        const val DEAD = "w.dead"
        const val BUSY = "w.busy"
        const val PROTECTION = "w.protection"
        const val RECORD = "w.record"
        const val DESK = "w.desk"
        const val AWAY = "w.away"
        const val KEY = "w.key."
    }
}

/** Every widget, for the page that shows them. [w] and [h] in dp: the size of its picture there. */
enum class WidgetKind(val type: Class<out BaseWidget>, val make: () -> BaseWidget, @StringRes val title: Int, @StringRes val text: Int, val w: Int, val h: Int) {
    DEAD(DeadWidget::class.java, ::DeadWidget, R.string.dead_mode, R.string.w_dead_text, 96, 104),
    SHIZUKU(ShizukuWidget::class.java, ::ShizukuWidget, R.string.shizuku, R.string.w_shizuku_text, 96, 104),
    TODAY(TodayWidget::class.java, ::TodayWidget, R.string.w_today, R.string.w_today_text, 320, 166),
    PANEL(PanelWidget::class.java, ::PanelWidget, R.string.w_panel, R.string.w_panel_text, 320, 172),
    SEARCH(SearchWidget::class.java, ::SearchWidget, R.string.w_search, R.string.w_search_text, 320, 62),
    SHORTCUTS(ShortcutsWidget::class.java, ::ShortcutsWidget, R.string.w_shortcuts, R.string.w_shortcuts_text, 320, 92),
    OFTEN(OftenWidget::class.java, ::OftenWidget, R.string.w_often, R.string.w_often_text, 320, 104),
    CHART(ChartWidget::class.java, ::ChartWidget, R.string.w_chart, R.string.w_chart_text, 320, 172),
    DESK(DeskWidget::class.java, ::DeskWidget, R.string.desk, R.string.w_desk_text, 260, 76),
    MESSAGES(MessagesWidget::class.java, ::MessagesWidget, R.string.desk_messages, R.string.w_messages_text, 320, 166),
    LISTEN(ListenWidget::class.java, ::ListenWidget, R.string.recordings, R.string.w_listen_text, 320, 166),
    AWAY(AwayWidget::class.java, ::AwayWidget, R.string.w_away, R.string.w_away_text, 96, 104),
    DIALER(DialerWidget::class.java, ::DialerWidget, R.string.w_dialer, R.string.w_dialer_text, 280, 290),
    FAVOURITES(FavouritesWidget::class.java, ::FavouritesWidget, R.string.tab_favourites, R.string.widget_favourites_text, 320, 104),
    PERSON(PersonWidget::class.java, ::PersonWidget, R.string.w_person, R.string.w_person_text, 96, 104),
    RECENTS(RecentsWidget::class.java, ::RecentsWidget, R.string.tab_calls, R.string.widget_recents_text, 320, 216),
    MISSED(MissedWidget::class.java, ::MissedWidget, R.string.filter_missed, R.string.w_missed_text, 260, 76),
    PROTECTION(ProtectionWidget::class.java, ::ProtectionWidget, R.string.protection, R.string.w_protection_text, 260, 76),
    SUMMARY(SummaryWidget::class.java, ::SummaryWidget, R.string.w_summary, R.string.w_summary_text, 320, 150),
    REMINDERS(RemindersWidget::class.java, ::RemindersWidget, R.string.w_reminders, R.string.w_reminders_text, 320, 166),
    FIGURES(FiguresWidget::class.java, ::FiguresWidget, R.string.w_figures, R.string.w_figures_text, 320, 84),
    KEYPAD(KeypadWidget::class.java, ::KeypadWidget, R.string.keypad, R.string.w_keypad_text, 96, 104),
    RECORD(RecordWidget::class.java, ::RecordWidget, R.string.auto_record, R.string.w_record_text, 96, 104),
    BUSY(BusyWidget::class.java, ::BusyWidget, R.string.busy_mode, R.string.w_busy_text, 96, 104),
}

object Widgets {
    fun refresh(ctx: Context) {
        val m = AppWidgetManager.getInstance(ctx) ?: return
        for (k in WidgetKind.entries) {
            val ids = runCatching { m.getAppWidgetIds(ComponentName(ctx, k.type)) }.getOrNull() ?: continue
            if (ids.isNotEmpty()) ctx.sendBroadcast(Intent(ctx, k.type).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
        }
    }

    fun count(ctx: Context, k: WidgetKind): Int = runCatching { AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, k.type)).size }.getOrDefault(0)

    /** Asks the home screen to place it. False: this one does not know how, the user does it by hand. */
    fun place(ctx: Context, k: WidgetKind): Boolean = runCatching {
        val m = AppWidgetManager.getInstance(ctx)
        m.isRequestPinAppWidgetSupported && m.requestPinAppWidget(ComponentName(ctx, k.type), null, null)
    }.getOrDefault(false)
}
