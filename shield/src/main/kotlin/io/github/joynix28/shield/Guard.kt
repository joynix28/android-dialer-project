// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.shield

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.lyo.callrec.aidl.IRecorderService
import io.github.joynix28.dialer.core.Journal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Waits for calls, in plain sight. Android announces them all in the same way: by the mode of the phone. */
class Guard : Service() {
    private val mode = MutableStateFlow(AudioManager.MODE_NORMAL)
    /** The call that begins was coming in. */
    @Volatile private var rang = false
    private val listener = AudioManager.OnModeChangedListener { m -> mode.value = m; if (m == AudioManager.MODE_RINGTONE) { rang = true; ringing() } else if (m == AudioManager.MODE_NORMAL) rang = false }
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private var work: Job? = null
    private var shown: Job? = null
    /** For this call, whatever the settings say. */
    private val byHand = MutableStateFlow(0)
    private val turns = MutableStateFlow(0)
    @Volatile private var deaf = false
    /** What the user touched while the phone app has the line: told to it at once. */
    @Volatile private var wish: String? = null
    private val poke = Channel<Unit>(Channel.CONFLATED)
    private fun wish(what: String) { wish = what; poke.trySend(Unit) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW))
        if (Shield.now.value.step == Step.OFF) Shield.now.value = Now(Step.LINKING)
        foreground(Shield.now.value)
        audio.addOnModeChangedListener(mainExecutor, listener)
        mode.value = audio.mode
        shown = Shield.scope.launch(Dispatchers.Main) { Shield.now.collectLatest { foreground(it); Button.refresh(this@Guard); TileService.requestListeningState(this@Guard, android.content.ComponentName(this@Guard, Tile::class.java)) } }
        // Our own redirection of a call is still that call.
        work = Shield.scope.launch { combine(mode, byHand, turns) { m, h, t -> Triple(kind(m), h, t) }.distinctUntilChanged()
            // The mode falls back for an instant when the sound of a call moves, or when a way into it is given up: that is no end.
            .debounce { (k) -> if (k == Kind.NONE && began != 0L) 1_500L else 0L }.distinctUntilChanged().collectLatest { (k, h) -> runCatching { follow(k, h) }.onFailure { if (it is CancellationException) throw it; Journal.add("guard", "${it.javaClass.simpleName} ${it.message}", true); Shield.now.value = Now(Step.NO_WAY) } } }
    }

    private enum class Kind { NONE, APP, CALL }
    private fun kind(m: Int) = when (m) { AudioManager.MODE_IN_COMMUNICATION, 6 -> Kind.APP; AudioManager.MODE_IN_CALL, 5 -> Kind.CALL; else -> Kind.NONE }

    private var began = 0L
    @Volatile private var line: Line? = null
    /** Said once a call, by itself. */
    private var told = false

    /** The first moment is when the other person says hello: a breath later. */
    private fun tell(l: Line) { line = l; if (Shield.say.value && !told) Shield.scope.launch { Shield.now.first { it.step == Step.ON }; if (line !== l || told) return@launch; told = true; delay(1_200); l.say() } }

    private suspend fun follow(kind: Kind, hand: Int) {
        if (kind == Kind.NONE) {
            // The mode falls back for an instant when the sound of a call moves.
            if (byHand.value != 0) byHand.value = 0
            line = null; told = false
            if (began != 0L) { val lasted = SystemClock.elapsedRealtime() - began; began = 0; if (!Shield.auto.value && lasted > 6_000) { Shield.turn(this, false); return } }
            wait()
            return
        }
        if (began == 0L) began = SystemClock.elapsedRealtime()
        if (hand < 0) { Shield.now.value = Now(Step.LEFT_ALONE); if (kind == Kind.CALL) Shell.sign(this, "off"); return }
        if (kind == Kind.CALL) {
            // The rule for the calls of other apps is nothing to an ordinary one, whose microphone is the real one: see VoiceSwap.
            Shell.now?.let { s -> Shell.within(1_500) { s.armSwap(false) } }
            if (phone(hand > 0)) return
        }
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { Shield.now.value = Now(Step.NO_WAY); return }
        val s = Shell.soon(this) ?: run { Shield.now.value = Now(Step.NO_LINK); return }
        if (kind == Kind.APP) app(s) else call(s, hand > 0)
    }

    /** Ready for the next one: the rule for the calls of other apps has to be there before they begin. */
    private suspend fun wait() {
        var missed = 0
        while (kotlin.coroutines.coroutineContext.isActive) {
            val s = Shell.soon(this)
            // Never for longer than that: a call that begins has to find us free.
            val ok = s != null && Shell.within(8_000) { s.widenSwap(false); s.armSwap(true) }.getOrDefault(false)
            if (s != null && !ok) Journal.add("app", "not armed: ${Shell.within(2_000) { s.swapInfo() }.getOrDefault("")}", true)
            Shield.now.value = Now(if (s == null) Step.NO_LINK else Step.WAITING, sure = ok)
            // Lost, it is opened again at once.
            if (s != null) { missed = 0; withTimeoutOrNull(60_000) { Shell.by.first { it == null } }; if (Shell.by.value == null) delay(400) }
            // After a restart the phone app may itself have to wait for a Wi-Fi: often at first, then without draining the battery.
            else delay(if (++missed < 12) 20_000 else 120_000)
        }
    }

    private suspend fun app(s: IRecorderService) {
        Shield.now.value = Now(Step.OPENING)
        runCatching { s.armSwap(true) }
        val line = Line(this, s).also(::tell)
        while (true) {
            // The app opens its microphone when somebody answers, and again each time the sound moves.
            var who = ""; var turns = 0
            while (who.isEmpty()) {
                who = runCatching { s.swapApp() }.getOrDefault("").removePrefix("!")
                if (who.isEmpty()) delay(60)
                // A few apps call with an ordinary microphone.
                if (who.isEmpty() && ++turns % 25 == 0) runCatching { s.swapOther().takeIf { it.isNotEmpty() && !it.startsWith("io.github.joynix28.phone") }?.let { Journal.add("app", "$it calls with an ordinary microphone, widened ${s.widenSwap(true)}") } }
            }
            if (!line.app(who)) { Shield.now.value = Now(Step.NO_WAY, who); return }
            Shield.now.value = Now(Step.OPENING, who)
            runCatching { s.armSwap(true) }
        }
    }

    /** Asked while it still rings, the phone app has the signal in the very first words. */
    private fun ringing() {
        if (Shield.unheard(this)) return
        Shield.scope.launch { var n = 0; while (mode.value == AudioManager.MODE_RINGTONE && Shield.on.value && n++ < 60) { val a = Shell.sign(this@Guard); if (a == null && Shell.phoneVersion(this@Guard) < SIGNS || a?.state == "none" && n > 2) break; delay(2_000) } }
    }

    /**
     * The phone app of the same hand makes this call. It has the line, the microphone and the recording in hand already: it writes the signal
     * itself, and is only asked to. With two apps on one line, the other person heard neither.
     * @return false when this call is none of its business.
     */
    private suspend fun phone(asked: Boolean): Boolean {
        val charge = Shell.inCharge(this)
        if (Shell.phoneApp(this) == null) return false
        wish = null
        if (charge && !asked && Shield.unheard(this)) { Journal.add("call", "nobody heard the user last time: left alone"); Shield.now.value = Now(Step.NO_WAY, why = R.string.t_unheard); return true }
        var begin = asked; var none = 0; var was = ""; var since = 0L
        while (true) {
            val what = wish ?: "ask"; wish = null
            val a = if (what == "say") Shell.sign(this, say = Spoken.sound(this)) else Shell.sign(this, what, begin)
            if (a != null && a.state != "wait") begin = false
            if (a == null) {
                if (!charge) return false
                // One from before: the real microphone stays where it is, and it is said what to do.
                if (Shell.phoneVersion(this) < SIGNS) { Journal.add("call", "the phone app is too old: ${Shell.phoneVersion(this)}", true); Shield.now.value = Now(Step.NO_WAY, why = R.string.t_phone_old); return true }
                // It has other things to do as a call begins. What was asked for is asked again.
                if (what != "ask") wish = wish ?: what
                delay(300); continue
            }
            if (a.state == "wait") { if (what != "ask") wish = wish ?: what; delay(200); continue }
            // A call that begins takes a moment to reach it. One that it does not know is made by somebody else.
            if (a.state == "none") { if (++none > if (charge) 20 else 4) return false; delay(200); continue }
            none = 0
            if (a.state != was) { was = a.state; since = SystemClock.elapsedRealtime(); Journal.add("call", "the phone app: ${a.state}, ${if (a.recording) "recording" else "not recording"}, ${a.info}") }
            Shield.now.value = when (a.state) {
                "on" -> Now(Step.ON, sure = a.sure, blind = !a.sure)
                "opening" -> Now(Step.OPENING)
                "ringing" -> Now(Step.RINGING)
                "deaf" -> Now(Step.NO_WAY, why = R.string.t_unheard)
                "busy" -> Now(Step.LEFT_ALONE, why = R.string.t_busy)
                "two", "held" -> Now(Step.LEFT_ALONE, why = R.string.t_two)
                "emergency" -> Now(Step.LEFT_ALONE)
                "no link" -> Now(Step.NO_LINK, why = R.string.t_phone_link)
                "off" -> if (what == "deaf") Now(Step.NO_WAY, why = R.string.t_unheard) else Now(Step.LEFT_ALONE)
                else -> Now(Step.NO_WAY)
            }
            if (a.state == "deaf" || what == "deaf") { Journal.add("call", "nobody heard the user: the real microphone is back, ${a.info}", true); Shield.unheard(this, true); return true }
            val on = a.state == "on"
            // Asked for, and no complaint for a while: by itself again.
            if (on && asked && SystemClock.elapsedRealtime() - since > 15_000) Shield.unheard(this, false)
            // The refusal said aloud, when the user wants it: a breath after the other person says hello.
            if (on && Shield.say.value && !told) { told = true; withTimeoutOrNull(1_200) { poke.receive() }; if (wish == null) wish = "say"; continue }
            withTimeoutOrNull(if (on) 2_000L else 500L) { poke.receive() }
        }
    }

    private suspend fun call(s: IRecorderService, asked: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) { Shield.now.value = Now(Step.NO_WAY); return }
        // Somebody who calls is no emergency service being called: a moment is enough. Before a call that begins here, Android gets the time to know.
        delay(if (rang) 200 else 1_200)
        when (runCatching { s.emergency() }.getOrDefault(-1)) {
            1 -> { Shield.now.value = Now(Step.LEFT_ALONE); return }
            // The phone does not say who is called: only when the user asks, who knows.
            -1 -> if (!asked) { Shield.now.value = Now(Step.LEFT_ALONE); return }
        }
        val line = Line(this, s).also(::tell)
        deaf = false
        // Nothing of the line before somebody is there to listen: it does not open any sooner, and the microphone is the user's.
        var known = answered(s)
        if (known == 1) { Shield.now.value = Now(Step.RINGING); while (line.inCall() && known == 1) { delay(300); known = answered(s) } }
        val good = line.good()?.first
        val list = line.order(asked)
        Journal.add("call", "answered=$known, good $good, ${list.size} ways left${if (asked) ", asked for" else ""}")
        // While a way is tried nobody hears the user. By itself: a few seconds of a call at most, in pieces. The rest is for the next call.
        var silent = 0L; var tries = 0; var i = 0; var again = 0
        while (i < list.size && line.inCall() && silent < (if (asked) 30_000 else PATIENCE) && (asked || tries < 4)) {
            val w = list[i]
            Shield.now.value = Now(Step.OPENING)
            val t0 = SystemClock.elapsedRealtime()
            val went = line.call(w, if (asked) 9_000 else PATIENCE) { deaf }
            Journal.add("call", "way $w: $went after ${SystemClock.elapsedRealtime() - t0} ms")
            tries++
            when (went) {
                Line.Went.OVER -> { Shield.failed = 0; if (!line.inCall()) return; break }
                Line.Went.AGAIN -> { if (++again > 5) break; if (SystemClock.elapsedRealtime() - t0 > 5_000) { silent = 0; tries = 0 }; delay(300); continue }
                // Their voice comes before the signal: by itself, nothing more is tried in this call.
                Line.Went.SILENT -> {
                    silent += SystemClock.elapsedRealtime() - t0
                    // Said by the user: at once. Measured, of the good one: it may have been a silence of theirs, once.
                    if (w != good || deaf || ++Shield.failed >= 2) drop(w, good)
                    if (deaf || !asked) break
                    i++
                }
                Line.Went.REFUSED -> {
                    silent += SystemClock.elapsedRealtime() - t0
                    // The good one may be refused once by chance. Three calls in a row are no chance.
                    if (w == good) { if (again++ == 0) { Shield.now.value = Now(Step.NO_WAY); delay(1_500); continue }; if (++Shield.failed >= 3) drop(w, good) } else if (known == 2) drop(w, good)
                    i++
                }
            }
            // Between two of them the user is heard.
            if (i < list.size) { Shield.now.value = Now(Step.NO_WAY); delay(1_200) }
        }
        deaf = false
        if (line.inCall()) Shield.now.value = Now(Step.NO_WAY)
    }

    private fun drop(way: Int, good: Int?) { Shield.bad += way; if (way == good) { Shield.good = null; Shield.failed = 0 } }

    private suspend fun answered(s: IRecorderService): Int = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { s.answered() }.getOrDefault(-1) }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            PROTECT -> byHand.value = maxOf(byHand.value, 0) + 1
            SOUND -> line?.swapSound() ?: wish("sound")
            SAY -> line?.let { l -> Shield.scope.launch { l.say() } } ?: wish("say")
            AGAIN -> { if (kind(mode.value) == Kind.NONE) Shield.now.value = Now(Step.LINKING); turns.value++ }
            LEAVE -> byHand.value = -1
            DEAF -> { deaf = true; wish("deaf") }
            STOP -> { Shield.turn(this, false); return START_NOT_STICKY }
        }
        return START_STICKY
    }

    private fun foreground(n: Now) {
        val note = note(n)
        runCatching { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, note) }
            .onFailure { Journal.add("guard", "${it.javaClass.simpleName} ${it.message}", true) }
    }

    private fun note(n: Now): Notification {
        fun act(label: Int, what: String) = NotificationCompat.Action(0, getString(label), PendingIntent.getService(this, what.hashCode(), Intent(this, Guard::class.java).setAction(what), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        val b = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_shield).setContentTitle(getString(title(n))).setContentText(text(this, n)).setOngoing(true).setSilent(true).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, Main::class.java), PendingIntent.FLAG_IMMUTABLE)).setColor(getColor(R.color.ground))
        when (n.step) {
            Step.ON -> { if (n.app.isEmpty()) b.addAction(act(R.string.sound, SOUND))
                // Three fit: once the signal is known to be on the line, they do hear.
                if (n.app.isEmpty() && !n.sure) b.addAction(act(R.string.deaf, DEAF)) else b.addAction(act(R.string.say_now, SAY))
                b.addAction(act(R.string.leave, LEAVE)) }
            Step.RINGING, Step.OPENING -> b.addAction(act(R.string.leave, LEAVE))
            Step.LEFT_ALONE, Step.NO_WAY -> b.addAction(act(R.string.protect_this, PROTECT))
            else -> b.addAction(act(R.string.stop, STOP))
        }
        return b.build()
    }

    override fun onDestroy() {
        runCatching { audio.removeOnModeChangedListener(listener) }
        shown?.cancel()
        val w = work
        val ctx = applicationContext
        Shield.scope.launch { w?.cancel(); w?.join(); Shell.sign(ctx, "off"); Shell.close(ctx); Shield.now.value = Now(); Button.refresh(ctx) }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "guard"
        /** From this version on the phone app writes the signal in its own calls, and has its mute button back afterwards. */
        private const val SIGNS = 11_402L
        /** Of silence, for one call, when nobody asked for anything. */
        private const val PATIENCE = 3_500L
        private const val PROTECT = "protect"; private const val LEAVE = "leave"; private const val DEAF = "deaf"; private const val STOP = "stop"; private const val AGAIN = "again"; private const val SAY = "say"; private const val SOUND = "sound"

        fun start(ctx: Context) { runCatching { ctx.startForegroundService(Intent(ctx, Guard::class.java)) }.onFailure { Journal.add("guard", "${it.javaClass.simpleName} ${it.message}", true) } }
        /** The link changed: from the beginning. */
        fun again(ctx: Context) { if (Shield.on.value) runCatching { ctx.startForegroundService(Intent(ctx, Guard::class.java).setAction(AGAIN)) } }
        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, Guard::class.java)) }
        fun say(ctx: Context) { runCatching { ctx.startForegroundService(Intent(ctx, Guard::class.java).setAction(SAY)) } }
        fun protect(ctx: Context) { runCatching { ctx.startForegroundService(Intent(ctx, Guard::class.java).setAction(PROTECT)) } }

        fun title(n: Now): Int = when (n.step) {
            Step.OFF -> R.string.s_off; Step.NO_LINK -> R.string.s_no_link; Step.LINKING -> R.string.s_linking; Step.WAITING -> R.string.s_waiting; Step.RINGING -> R.string.s_ringing; Step.OPENING -> R.string.s_opening
            Step.ON -> R.string.s_on; Step.NO_WAY -> R.string.s_no_way; Step.LEFT_ALONE -> R.string.s_alone
        }

        fun text(ctx: Context, n: Now): String = if (n.why != 0) ctx.getString(n.why) else when (n.step) {
            Step.OFF -> ctx.getString(R.string.t_off); Step.NO_LINK -> ctx.getString(R.string.t_no_link); Step.LINKING -> ctx.getString(R.string.t_linking)
            Step.WAITING -> ctx.getString(if (n.sure) R.string.t_waiting else R.string.t_waiting_calls); Step.RINGING -> ctx.getString(R.string.t_ringing); Step.OPENING -> ctx.getString(R.string.t_opening)
            Step.ON -> if (n.app.isEmpty()) ctx.getString(if (n.sure) R.string.t_on_sure else if (n.blind) R.string.t_on_blind else R.string.t_on) else ctx.getString(R.string.t_on_app, runCatching { ctx.packageManager.run { getApplicationLabel(getApplicationInfo(n.app, 0)).toString() } }.getOrDefault(n.app))
            Step.NO_WAY -> ctx.getString(if (n.app.isEmpty()) R.string.t_no_way else R.string.t_no_way_app); Step.LEFT_ALONE -> ctx.getString(R.string.t_alone)
        }
    }
}

class Boot : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { if (Shield.on.value) Guard.start(context) }
}

/** One touch: every call, or none. */
class Tile : TileService() {
    override fun onStartListening() { show() }
    override fun onClick() { Shield.turn(this, !Shield.on.value); show() }
    private fun show() {
        val t = qsTile ?: return
        t.state = if (Shield.on.value) android.service.quicksettings.Tile.STATE_ACTIVE else android.service.quicksettings.Tile.STATE_INACTIVE
        t.subtitle = getString(Guard.title(Shield.now.value)); t.updateTile()
    }
}
