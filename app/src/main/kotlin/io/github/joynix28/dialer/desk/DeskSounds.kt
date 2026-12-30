// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.desk

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.ai.AiClient
import io.github.joynix28.dialer.assistant.Pcm
import io.github.joynix28.dialer.assistant.Tongues
import io.github.joynix28.dialer.assistant.Voice
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.core.Settings
import io.github.joynix28.dialer.core.Speaker
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Everything the switchboard plays, kept ready on the phone: the sentences already spoken, the music already worked
 * out, the files of the user already brought to the rate of the line. While somebody waits nothing is left to do.
 */
internal class DeskSounds(private val ctx: Context, private val scope: CoroutineScope, private val settings: Settings) {
    private val dir: File get() = File(ctx.filesDir, "desk").apply { mkdirs() }
    /** Two of them: one that takes its time to prepare, and one for a caller who must not wait behind it. */
    private val wish = Voice.Wish("desk:", { l -> settings.deskVoices.value.firstOrNull { it.startsWith(l.language + "=") }?.substringAfter('=') }, { settings.deskSpeed.value }, { settings.deskPitch.value })
    private val studio by lazy { Voice(ctx, wish) }
    private val live by lazy { Voice(ctx, wish) }
    private val studioLock = Mutex()
    private val liveLock = Mutex()
    private val making = Mutex()

    private val _state = MutableStateFlow(State.IDLE)
    /** Of the sentences to be spoken in advance, for the page. */
    val state: StateFlow<State> = _state
    enum class State { IDLE, WORKING, READY, NO_VOICE }

    // --- Files: bare samples at the rate of the line

    fun read(f: File): ShortArray? = if (f.length() < 2) null else runCatching { Pcm.shorts(f.readBytes()) }.getOrNull()
    private fun clip(c: DeskSound.Clip): ShortArray? = read(File(dir, c.file))
    /** The same, left where it is: an hour of music takes no memory. */
    private fun map(f: File): ShortBuffer? = if (f.length() < 2) null else runCatching {
        FileInputStream(f).use { it.channel.map(FileChannel.MapMode.READ_ONLY, 0, f.length() / 2 * 2).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer() }
    }.getOrNull()

    /** Under another name first: a file cut short must never be taken for a whole one. */
    private fun write(f: File, s: ShortArray) {
        val t = File(f.path + ".new")
        FileOutputStream(t).use { it.write(Pcm.bytes(s)) }
        if (!t.renameTo(f)) t.delete()
    }

    fun keep(s: ShortArray, name: String): DeskSound.Clip {
        val f = "a" + java.lang.Long.toString(System.currentTimeMillis(), 36) + ".pcm"
        write(File(dir, f), s)
        return DeskSound.Clip(f, s.size * 1000L / RATE, name.replace(':', ' ').take(80))
    }

    /** Files no reception uses any more, and sentences not said for a month. */
    fun sweep(plans: List<DeskPlan>) {
        val used = plans.flatMap { it.files }.toSet()
        val now = System.currentTimeMillis()
        dir.listFiles().orEmpty().forEach { f ->
            // One that was just made may not have been saved with its reception yet.
            val old = now - f.lastModified()
            if (f.name.startsWith("a") && f.name !in used && old > 3_600_000L || f.name.startsWith("say-") && old > 30 * 24 * 3_600_000L || f.name.endsWith(".new") && old > 3_600_000L) f.delete()
        }
    }

    // --- Words

    /** What is said, and in which language it really is: the app speaks seven. @param direct nobody was greeted before. */
    fun words(p: DeskPlan, slot: DeskSlot, direct: Boolean, language: String): Pair<String, String> {
        val (c, l) = Tongues.words(ctx, language)
        val who = p.business.trim()
        val hello = if (!direct) null else if (who.isEmpty()) c.getString(R.string.desk_say_hello) else c.getString(R.string.desk_say_hello_name, who)
        fun key(k: Char) = when (k) { '#' -> c.getString(R.string.desk_say_hash); '*' -> c.getString(R.string.desk_say_star); else -> k.toString() }
        fun told(k: Char, text: Int) = if (p.keys && k != DeskKeys.NONE) c.getString(text, key(k)) else null
        val leave = if (!p.message) c.getString(R.string.desk_say_later) else told(p.press.end, R.string.desk_say_leave_keys) ?: c.getString(R.string.desk_say_leave)
        val skip = if (p.message && p.rings) told(p.press.skip, R.string.desk_say_skip) else null
        val t = if (p.id == DeskPlan.HOLD) c.getString(if (slot == DeskSlot.WELCOME) R.string.hold_say_first else R.string.hold_say_again) else when (slot) {
            DeskSlot.WELCOME -> listOfNotNull(if (who.isEmpty()) c.getString(R.string.desk_say_welcome) else c.getString(R.string.desk_say_welcome_name, who), skip).joinToString(" ")
            DeskSlot.HOLD -> listOfNotNull(c.getString(R.string.desk_say_hold), skip).joinToString(" ")
            DeskSlot.LEAVE -> leave
            DeskSlot.AWAY -> listOfNotNull(hello, c.getString(R.string.desk_say_away), leave).joinToString(" ")
            DeskSlot.BUSY -> listOf(c.getString(R.string.desk_say_busy), leave).joinToString(" ")
            DeskSlot.CLOSED -> listOfNotNull(hello, c.getString(R.string.desk_say_closed), leave).joinToString(" ")
            DeskSlot.AGAIN -> listOfNotNull(c.getString(R.string.desk_say_saved), told(p.press.hear, R.string.desk_say_hear), told(p.press.again, R.string.desk_say_again), c.getString(R.string.desk_say_or_hang)).joinToString(" ")
            DeskSlot.BYE -> c.getString(R.string.desk_say_bye)
            DeskSlot.MUSIC, DeskSlot.BEEP -> ""
        }
        return t to l
    }

    private val byService: Boolean get() = settings.deskSpeaker.value == Speaker.AI && AiClient.ready(Graph.keys.counts.value)

    private fun spoken(text: String, locale: Locale, service: Boolean): File {
        val key = listOf(text, locale.toLanguageTag(), if (service) settings.assistantVoice.value.id else Voice.signature(locale, wish.name)).joinToString("|")
        return File(dir, "say-" + MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).take(10).joinToString("") { "%02x".format(it) } + ".pcm")
    }

    /** @param patient nobody is on the line: the service of the user has time to answer. */
    private suspend fun speech(text: String, language: String, patient: Boolean): ShortArray? {
        if (text.isBlank()) return null
        val locale = Tongues.locale(ctx, language)
        val service = byService
        read(spoken(text, locale, service))?.let { return it }
        if (!patient && service) read(spoken(text, locale, false))?.let { return it }
        val voice = if (patient) studio else live
        return (if (patient) studioLock else liveLock).withLock {
            read(spoken(text, locale, service))?.let { return@withLock it }
            val t0 = SystemClock.elapsedRealtime()
            val borrowed = service && patient && voice.keep(text, locale)
            val (s, rate) = voice.say(text, locale, keep = borrowed) ?: return@withLock null
            val o = shape(s, rate, false)
            Logbook.add("desk", "a sentence of ${text.length} letters spoken in ${locale.toLanguageTag()} by the ${if (borrowed) "service" else "phone"}, ${o.size / 16} ms of it, in ${SystemClock.elapsedRealtime() - t0} ms")
            if (voice.whole) write(spoken(text, locale, borrowed), o)
            o
        }
    }

    /** To the rate and the loudness of the line. */
    private fun shape(s: ShortArray, rate: Int, music: Boolean): ShortArray {
        val x = if (rate == RATE) s else Resampler(rate, RATE).let { r -> r.push(s) + r.end() }
        return Levels.fade(Levels.even(if (music) x else Levels.trim(x, RATE, 80), RATE, if (music) Levels.MUSIC else Levels.VOICE), RATE)
    }

    private suspend fun tune(id: String): ShortBuffer = making.withLock {
        // The number changes with the music itself.
        val f = File(ctx.cacheDir, "tune1-$id.pcm")
        map(f) ?: withContext(Dispatchers.Default) { Tunes.make(if (id in Tunes.all) id else Tunes.all[0], RATE) }.let { s -> runCatching { write(f, s) }; map(f) ?: ShortBuffer.wrap(s) }
    }

    /** One part of what is heard there. Null: nothing, or nobody can say it. */
    private suspend fun part(p: DeskPlan, slot: DeskSlot, s: DeskSound, direct: Boolean, language: String, patient: Boolean): ShortArray? {
        suspend fun own(): ShortArray? {
            if (slot == DeskSlot.BEEP) return Tunes.beep(RATE)
            val (t, l) = words(p, slot, direct, language)
            // No voice on this phone for that language: better the usual one than nothing.
            return speech(t, l, patient) ?: words(p, slot, direct, Tongues.known(ctx).first()).takeIf { it.second != l }?.let { speech(it.first, it.second, patient) }
        }
        return when (s) {
            DeskSound.Own, is DeskSound.Tune -> own()
            DeskSound.None -> null
            is DeskSound.Words -> speech(s.text, language, patient)
            // Not there any more, after a new phone for instance: the app's own takes its place.
            is DeskSound.Clip -> clip(s) ?: own()
        }
    }

    /** All that is said there, as often as the user wants. Null: nothing is to be heard, or nobody can say it. */
    suspend fun say(p: DeskPlan, slot: DeskSlot, direct: Boolean, language: String, patient: Boolean = false): Say? = withContext(Dispatchers.IO) {
        val how = p.play(slot)
        Say.of(p.list(slot, language, Tongues.known(ctx).first()).mapNotNull { part(p, slot, it, direct, language, patient) }.map { Levels.louder(it, how.db) }, how.times, how.gapMs)
    }

    /** One sound of it alone, to be heard before it is chosen. */
    suspend fun one(p: DeskPlan, slot: DeskSlot, s: DeskSound, direct: Boolean, language: String): Say? = withContext(Dispatchers.IO) { part(p, slot, s, direct, language, true)?.let { Say.of(listOf(Levels.louder(it, p.play(slot).db))) } }

    /** The music, one piece after the other. */
    suspend fun bed(p: DeskPlan, l: List<DeskSound> = p.list(DeskSlot.MUSIC, "", "")): Bed? = withContext(Dispatchers.IO) {
        val all = l.mapNotNull { s ->
            when (s) {
                DeskSound.None, is DeskSound.Words -> null
                is DeskSound.Tune -> tune(s.id)
                is DeskSound.Clip -> map(File(dir, s.file)) ?: tune(Tunes.all[0])
                DeskSound.Own -> tune(Tunes.all[0])
            }
        }
        Bed.of(if (p.shuffle) all.shuffled() else all, Levels.factor(p.play(DeskSlot.MUSIC).db).toFloat())
    }

    /** All that one caller may need, the first of it first; what is not ready yet follows while the call goes on. */
    suspend fun script(p: DeskPlan, start: DeskRules.Start, language: String): DeskScript {
        val direct = start != DeskRules.Start.WELCOME
        val s = DeskScript(
            start, pauseMs = p.pauseMs, ringMs = p.ringSec * 1_000, burstMs = p.burstSec * 1_000, restMs = p.restSec * 1_000, holdMs = p.holdSec * 1_000, message = p.message, messageMs = p.messageSec * 1_000, quietMs = p.quietSec * 1_000,
            keys = p.press.takeIf { p.keys }, under = p.under, behind = p.behind / 100f, silentRing = p.wait == DeskWait.SILENCE,
        )
        if (!direct) {
            s.music = bed(p)
            if (p.wait == DeskWait.TONE || p.wait == DeskWait.MUSIC && s.music == null) s.ringing = Bed(Tunes.ringing(Graph.sims.countryIso, RATE))
        }
        s.beep = say(p, DeskSlot.BEEP, direct, language)
        // In the order in which they may be needed. The caller has the music already, and nobody waits for the last of them.
        val first = if (direct) (if (start == DeskRules.Start.CLOSED) DeskSlot.CLOSED else DeskSlot.AWAY) else DeskSlot.WELCOME
        fill(s, p, direct, language, listOf(first) + listOf(DeskSlot.LEAVE, DeskSlot.HOLD, DeskSlot.AWAY, DeskSlot.BUSY, DeskSlot.AGAIN, DeskSlot.BYE).filter { it != first && needed(p, it) && (!direct || it == DeskSlot.AGAIN || it == DeskSlot.BYE) })
        return s
    }

    /** Puts the words in while the call goes on, one after the other. */
    private fun fill(s: DeskScript, p: DeskPlan, direct: Boolean, language: String, slots: List<DeskSlot>) {
        s.making += slots
        scope.launch {
            for (k in slots) {
                val w = runCatching { say(p, k, direct, language) }.onFailure { Logbook.bad("desk", "the sound $k", it) }.getOrNull()
                when (k) {
                    DeskSlot.WELCOME -> s.welcome = w; DeskSlot.HOLD -> s.hold = w; DeskSlot.LEAVE -> s.leave = w; DeskSlot.AWAY -> s.away = w; DeskSlot.BUSY -> s.busy = w; DeskSlot.CLOSED -> s.closed = w
                    DeskSlot.AGAIN -> s.again = w; DeskSlot.BYE -> s.bye = w; DeskSlot.MUSIC, DeskSlot.BEEP -> Unit
                }
                s.making -= k
            }
        }
    }

    /** For somebody put on hold: music without end, and what is said over it. */
    suspend fun waiting(p: DeskPlan, language: String): DeskScript = DeskScript(
        DeskRules.Start.WELCOME, music = bed(p),
        holdMs = p.holdSec * 1_000, under = p.under, behind = p.behind / 100f, pauseMs = 1_000_000_000, message = false, keys = null,
    ).also { fill(it, p, false, language, listOf(DeskSlot.WELCOME, DeskSlot.HOLD).filter { k -> needed(p, k) }) }

    /** Everything spoken in advance, in every language the user expects. */
    suspend fun prepare(plans: List<DeskPlan>, keep: List<DeskPlan>) {
        _state.value = State.WORKING
        var silent = false
        runCatching {
            // The user may have given the phone another voice since: everything is said again in it.
            if (!byService) studioLock.withLock { Tongues.known(ctx).forEach { studio.look(Tongues.locale(ctx, it)) } }
            for (p in plans.filter { it.on }) for (l in Tongues.known(ctx).map { Tongues.words(ctx, it).second to it }.distinctBy { it.first }.map { it.second }) {
                for (slot in DeskSlot.entries.filter { it.words && needed(p, it) }) for (direct in listOf(false, true)) {
                    // Only these two are also heard by somebody who was not greeted before.
                    if (direct && slot != DeskSlot.AWAY && slot != DeskSlot.CLOSED || !direct && slot == DeskSlot.CLOSED) continue
                    if (say(p, slot, direct, l, true) == null && !p.silent(slot, l, Tongues.known(ctx).first())) silent = true
                }
                bed(p)
            }
            sweep(keep)
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; Logbook.bad("desk", "sounds not prepared", it); silent = true }
        // An engine kept awake for nothing holds memory.
        studioLock.withLock { studio.close() }
        _state.value = if (silent) State.NO_VOICE else State.READY
        Logbook.add("desk", "sounds ready${if (silent) ", some without a voice" else ""}")
    }

    /** Something this reception will ever say. */
    fun needed(p: DeskPlan, slot: DeskSlot): Boolean = if (p.id == DeskPlan.HOLD) slot == DeskSlot.WELCOME || slot == DeskSlot.MUSIC || slot == DeskSlot.HOLD && p.holdSec > 0 else when (slot) {
        DeskSlot.WELCOME, DeskSlot.MUSIC, DeskSlot.BUSY -> p.rings
        DeskSlot.HOLD -> p.rings && p.holdSec > 0
        DeskSlot.LEAVE -> p.rings && p.message && p.keys && p.press.skip != DeskKeys.NONE
        DeskSlot.AWAY -> true
        DeskSlot.CLOSED -> !p.always && p.outside == DeskOutside.MESSAGE
        DeskSlot.BEEP, DeskSlot.BYE -> p.message
        DeskSlot.AGAIN -> p.message && p.keys && (p.press.again != DeskKeys.NONE || p.press.hear != DeskKeys.NONE)
    }

    /** Voices that live on this phone for a language, by their own name; and the one that speaks now. */
    suspend fun voices(language: String): Pair<List<String>, String?> = studioLock.withLock { studio.voices(Tongues.locale(ctx, language)) }

    /** How one of them would say it, at the pace the user chose. */
    suspend fun sample(text: String, language: String, voice: String): Say? = withContext(Dispatchers.IO) {
        val v = Voice(ctx, Voice.Wish("try:", { voice }, { settings.deskSpeed.value }, { settings.deskPitch.value }))
        try { v.say(text, Tongues.locale(ctx, language))?.let { (s, rate) -> Say.of(listOf(shape(s, rate, false))) } } finally { v.close() }
    }

    // --- Files of the user

    /** Blocking work, a few seconds for a long piece. Null: this file holds no sound the phone can read. */
    suspend fun bring(uri: Uri, name: String, music: Boolean): DeskSound.Clip? = withContext(Dispatchers.IO) {
        val t0 = SystemClock.elapsedRealtime()
        val raw = runCatching { decode(uri) }.onFailure { Logbook.bad("desk", "a file could not be read", it) }.getOrNull() ?: return@withContext null
        val s = shape(raw, RATE, music)
        if (s.size < RATE / 4) return@withContext null
        Logbook.add("desk", "a file of ${s.size / RATE} s brought in, in ${SystemClock.elapsedRealtime() - t0} ms")
        keep(s, name)
    }

    /** The first moments of a ringtone as bare samples, for the part that holds the line, see RingOver. Blocking. Null: it does not open. */
    fun ringtone(uri: Uri): File? = runCatching {
        val f = File(ctx.cacheDir, "ring-" + Integer.toHexString(uri.toString().hashCode()) + ".pcm")
        // The same address may be another sound tomorrow.
        if (f.length() < 2 || System.currentTimeMillis() - f.lastModified() > 24 * 3_600_000L) write(f, decode(uri, RING_RATE, 40)?.takeIf { it.size > RING_RATE / 4 } ?: return null)
        f.takeIf { it.length() > 2 }
    }.onFailure { Logbook.bad("ring", "this ringtone could not be read", it) }.getOrNull()

    /** One channel, at the rate of the line. The first ten minutes are plenty for anybody who waits. */
    private fun decode(uri: Uri, to: Int = RATE, mostS: Int = MOST_S): ShortArray? {
        val x = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            x.setDataSource(ctx, uri, null)
            val track = (0 until x.trackCount).firstOrNull { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
            x.selectTrack(track)
            val f = x.getTrackFormat(track)
            val c = MediaCodec.createDecoderByType(f.getString(MediaFormat.KEY_MIME) ?: return null).also { codec = it }
            c.configure(f, null, null, 0)
            c.start()
            var rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var coding = AudioFormat.ENCODING_PCM_16BIT
            var fit: Resampler? = null
            val out = ArrayList<ShortArray>()
            var got = 0
            val info = MediaCodec.BufferInfo()
            var fed = false
            var idle = 0
            while (got < mostS * to && idle < 400) {
                if (!fed) {
                    val i = c.dequeueInputBuffer(5_000)
                    if (i >= 0) {
                        val n = x.readSampleData(c.getInputBuffer(i)!!, 0)
                        if (n < 0) { c.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true } else { c.queueInputBuffer(i, 0, n, x.sampleTime, 0); x.advance() }
                    }
                }
                val o = c.dequeueOutputBuffer(info, 5_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val g = c.outputFormat
                    rate = g.getInteger(MediaFormat.KEY_SAMPLE_RATE); channels = g.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (g.containsKey(MediaFormat.KEY_PCM_ENCODING)) coding = g.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    fit = null
                } else if (o >= 0) {
                    idle = 0
                    val b = c.getOutputBuffer(o)
                    if (b != null && info.size > 0) {
                        val bytes = ByteArray(info.size)
                        b.position(info.offset); b.get(bytes)
                        val r = fit ?: Resampler(rate, to).also { fit = it }
                        r.push(Pcm.samples(bytes, coding, channels)).let { if (it.isNotEmpty()) { out += it; got += it.size } }
                    }
                    c.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                } else idle++
            }
            fit?.end()?.let { if (it.isNotEmpty()) { out += it; got += it.size } }
            val all = ShortArray(got)
            var i = 0
            for (s in out) { s.copyInto(all, i); i += s.size }
            return all
        } finally {
            codec?.let { runCatching { it.stop() }; it.release() }
            x.release()
        }
    }

    companion object { private const val RATE = DeskTalk.RATE; private const val MOST_S = 600; const val RING_RATE = 44_100 }
}
