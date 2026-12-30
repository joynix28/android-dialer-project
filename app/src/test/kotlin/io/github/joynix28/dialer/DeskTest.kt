// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import io.github.joynix28.dialer.desk.Bed
import io.github.joynix28.dialer.desk.DeskKeys
import io.github.joynix28.dialer.desk.DeskNumber
import io.github.joynix28.dialer.desk.DeskNumber.Kind
import io.github.joynix28.dialer.desk.DeskOutside
import io.github.joynix28.dialer.desk.DeskPlan
import io.github.joynix28.dialer.desk.DeskPlay
import io.github.joynix28.dialer.desk.DeskRules
import io.github.joynix28.dialer.desk.DeskRules.Start
import io.github.joynix28.dialer.desk.DeskScript
import io.github.joynix28.dialer.desk.DeskSlot
import io.github.joynix28.dialer.desk.DeskSound
import io.github.joynix28.dialer.desk.DeskTalk
import io.github.joynix28.dialer.desk.DeskTalk.Event
import io.github.joynix28.dialer.desk.DeskTalk.State
import io.github.joynix28.dialer.desk.DeskWait
import io.github.joynix28.dialer.desk.DeskWho
import io.github.joynix28.dialer.desk.KeyEar
import io.github.joynix28.dialer.desk.KeyNames
import io.github.joynix28.dialer.desk.Keys
import io.github.joynix28.dialer.desk.Levels
import io.github.joynix28.dialer.desk.Resampler
import io.github.joynix28.dialer.desk.Say
import io.github.joynix28.dialer.desk.Tunes
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeskTest {
    private val iso = "FR"
    private val stranger = DeskRules.Facts("+33612345678", hidden = false, contact = false, starred = false, line = 1, day = 0, minute = 600, iso = iso)
    private val friend = stranger.copy(contact = true)
    private val hidden = stranger.copy(number = "", hidden = true)

    // --- Whose calls, and when

    @Test fun whose() {
        fun who(w: DeskWho) = listOf(stranger, friend, hidden).map { DeskRules.choose(listOf(DeskPlan(who = w, only = listOf(DeskNumber(Kind.ONE, "06 12 34 56 78")))), it) != null }
        assertEquals(listOf(true, true, true), who(DeskWho.EVERYONE)); assertEquals(listOf(true, false, true), who(DeskWho.STRANGERS)); assertEquals(listOf(false, true, false), who(DeskWho.CONTACTS))
        assertEquals(listOf(false, false, true), who(DeskWho.HIDDEN)); assertEquals(listOf(true, true, false), who(DeskWho.LISTED))
    }

    @Test fun exceptions() {
        val p = DeskPlan(except = listOf(DeskNumber(Kind.PREFIX, "0612")), sparesStars = true)
        assertNull(DeskRules.choose(listOf(p), stranger)); assertNotNull(DeskRules.choose(listOf(p), stranger.copy(number = "0711111111")))
        assertNull(DeskRules.choose(listOf(p), stranger.copy(number = "0711111111", starred = true))); assertNotNull(DeskRules.choose(listOf(p), hidden))
        assertNull(DeskRules.choose(listOf(DeskPlan(on = false)), stranger))
    }

    @Test fun numbers() {
        fun m(n: DeskNumber, vararg t: String) = t.map { n.matches(it, iso) }
        assertEquals(listOf(true, true, true, false), m(DeskNumber(Kind.ONE, "0612345678"), "+33612345678", "0033612345678", "06 12 34 56 78", "0612345679"))
        assertEquals(listOf(true, true, false), m(DeskNumber(Kind.PREFIX, "+33 1 62"), "0162000000", "+33162123456", "0163000000"))
        val r = DeskNumber(Kind.RANGE, "0141000000", "01 41 00 00 99")
        assertEquals(listOf(true, true, true, false, false), m(r, "0141000000", "+33141000050", "0141000099", "0141000100", "0140999999"))
        assertTrue(r.valid(iso)); assertFalse(DeskNumber(Kind.RANGE, "0141000000", "014100").valid(iso)); assertFalse(DeskNumber(Kind.PREFIX, "0").valid(iso))
        // One digit too many: not a range, in any country, and it holds nobody.
        for (c in listOf("FR", "US", "DE")) { val x = DeskNumber(Kind.RANGE, "0141000000", "90141000000"); assertFalse(c, x.valid(c)); assertFalse(c, x.matches("0199004530", c)) }
        // Written in two ways, still the same numbers.
        val w = DeskNumber(Kind.RANGE, "+33141000000", "0141000099"); assertTrue(w.valid(iso)); assertTrue(w.matches("0141000050", iso)); assertFalse(w.matches("0141000100", iso))
        // The other way round is the same range.
        assertTrue(DeskNumber(Kind.RANGE, "0141000099", "0141000000").matches("0141000050", iso))
    }

    @Test fun hours() {
        val p = DeskPlan(days = 0b0011111, from = 9 * 60, until = 18 * 60, outside = DeskOutside.MESSAGE)
        fun at(day: Int, h: Int, x: DeskPlan = p, absent: Boolean = false) = DeskRules.choose(listOf(x), stranger.copy(day = day, minute = h * 60), absent)?.start
        assertEquals(Start.WELCOME, at(0, 9)); assertEquals(Start.CLOSED, at(0, 18)); assertEquals(Start.CLOSED, at(6, 10)); assertNull(at(6, 10, p.copy(outside = DeskOutside.RING)))
        assertEquals(Start.AWAY, at(0, 9, absent = true)); assertEquals(Start.CLOSED, at(0, 20, absent = true)); assertEquals(Start.AWAY, at(0, 9, p.copy(rings = false)))
        // Friday night goes on until Saturday morning, Saturday night does not exist.
        val night = DeskPlan(days = 0b0011111, from = 22 * 60, until = 6 * 60)
        assertEquals(listOf(true, true, false, false, false), listOf(4 to 23, 5 to 3, 5 to 23, 6 to 3, 0 to 3).map { (d, h) -> night.open(d, h * 60) })
        assertTrue(night.open(1, 3 * 60)); assertFalse(night.open(1, 12 * 60))
    }

    @Test fun theClosestWins() {
        val all = DeskPlan(1); val me = DeskPlan(2, who = DeskWho.LISTED, only = listOf(DeskNumber(Kind.ONE, "0612345678"))); val strangers = DeskPlan(3, who = DeskWho.STRANGERS)
        fun id(l: List<DeskPlan>, f: DeskRules.Facts = stranger) = DeskRules.choose(l, f)?.plan?.id
        assertEquals(2, id(listOf(all, me, strangers))); assertEquals(3, id(listOf(all, strangers))); assertEquals(1, id(listOf(all, strangers), friend)); assertEquals(1, id(listOf(all, DeskPlan(4))))
        // Open counts more than closed, a time of its own more than any time.
        val day = DeskPlan(5, from = 540, until = 1080, outside = DeskOutside.MESSAGE); val evening = DeskPlan(6, from = 1080, until = 1320)
        assertEquals(6, id(listOf(day, evening), stranger.copy(minute = 1100))); assertEquals(5, id(listOf(all, day))); assertEquals(1, id(listOf(all, day), stranger.copy(minute = 1200)))
        // The other SIM card.
        assertNull(id(listOf(all.copy(line = 2)))); assertEquals(1, id(listOf(all.copy(line = 1)))); assertEquals(1, id(listOf(all.copy(line = 2)), stranger.copy(line = 0)))
    }

    @Test fun keptInWriting() {
        val p = DeskPlan(
            7, "Pro & co = 100 %", false, DeskWho.LISTED, listOf(DeskNumber(Kind.ONE, "+33612345678", name = "Léa, « la » chef; 2"), DeskNumber(Kind.RANGE, "0141000000", "0141000099")), listOf(DeskNumber(Kind.PREFIX, "0162")), true, 2, 0b1000001, 540, 1110,
            DeskOutside.MESSAGE, "DRS Info", mapOf("WELCOME.fr" to DeskSound.Words("Bonjour,\nbienvenue : 1 & 2"), "AWAY.fr" to DeskSound.Clip("a1.pcm", 3_200, "accueil: final.mp3"), "MUSIC" to DeskSound.Tune("canon"), "BYE.fr" to DeskSound.None), false, 800, false, 40, DeskWait.TONE, false, 60, false,
        )
        assertEquals(p, DeskPlan.read(p.write())); assertFalse('\n' in p.write()); assertEquals("id=1", DeskPlan().write()); assertEquals(DeskPlan(), DeskPlan.read("id=1&later=3&who=NOBODY")); assertNull(DeskPlan.read("rubbish"))
        assertEquals(setOf("a1.pcm"), p.files)
        // A sentence stays in its language, a file is for everybody.
        assertEquals(DeskSound.Own, p.sound(DeskSlot.WELCOME, "en", "fr")); assertEquals("a1.pcm", (p.sound(DeskSlot.AWAY, "en", "fr") as DeskSound.Clip).file)
        assertEquals(DeskSound.Tune("canon"), p.sound(DeskSlot.MUSIC, "en", "fr")); assertEquals(DeskSound.None, p.sound(DeskSlot.BYE, "de", "fr"))
        assertTrue("WELCOME.fr" !in p.with(DeskSlot.WELCOME, "fr", "fr", listOf(DeskSound.Own)).sounds)
    }

    @Test fun severalSounds() {
        val jingle = DeskSound.Clip("a1.pcm", 3_000, "jingle"); val mine = DeskSound.Words("Bienvenue"); val end = DeskSound.Clip("a2.pcm", 900, "")
        val p = DeskPlan().with(DeskSlot.WELCOME, "fr", "fr", listOf(jingle, mine, end)).with(DeskSlot.MUSIC, "", "", listOf(DeskSound.Own, DeskSound.Tune("canon"), jingle))
        assertEquals(p, DeskPlan.read(p.write())); assertEquals(listOf(jingle, mine, end), p.list(DeskSlot.WELCOME, "fr", "fr")); assertEquals(3, p.list(DeskSlot.MUSIC, "", "").size); assertEquals(setOf("a1.pcm", "a2.pcm"), p.files)
        // Somebody who speaks another language hears the jingle too, and the app's own words between.
        assertEquals(listOf(jingle, DeskSound.Own, end), p.list(DeskSlot.WELCOME, "en", "fr"))
        // Fewer of them, silence alone, and back to the beginning. In another language "the app's own" has to be said.
        assertEquals(listOf(jingle), p.with(DeskSlot.WELCOME, "fr", "fr", listOf(jingle)).list(DeskSlot.WELCOME, "fr", "fr"))
        p.with(DeskSlot.WELCOME, "fr", "fr", listOf(DeskSound.None)).let { assertTrue(it.silent(DeskSlot.WELCOME, "en", "fr")) }
        assertEquals(DeskPlan(), DeskPlan().with(DeskSlot.WELCOME, "fr", "fr", listOf(mine, end)).with(DeskSlot.WELCOME, "fr", "fr", listOf(DeskSound.Own)))
        assertEquals(listOf(DeskSound.Own), p.with(DeskSlot.WELCOME, "en", "fr", listOf(DeskSound.Own)).list(DeskSlot.WELCOME, "en", "fr")); assertEquals(DeskPlan.MOST_PARTS, p.with(DeskSlot.MUSIC, "", "", List(30) { jingle }).list(DeskSlot.MUSIC, "", "").size)
        // How it is played, and by which keys.
        val q = p.with(DeskSlot.AWAY, DeskPlay(3, 2_500, -6)).copy(press = DeskKeys('*', '2', '3', '#'), shuffle = true, behind = 40, holdSec = 30, burstSec = 20, restSec = 40, quietSec = 0, afterSec = 10, ringSec = 600, pauseMs = 120_000)
        assertEquals(q, DeskPlan.read(q.write())); assertEquals(DeskPlay(), q.play(DeskSlot.WELCOME)); assertEquals(p.plays, q.with(DeskSlot.AWAY, DeskPlay()).plays)
        assertEquals(DeskPlay(20, 60_000, 9), DeskPlay.read("900:99999999:50")); assertEquals(DeskKeys('#', '1'), DeskPlan.read("id=1&press=A")!!.press)
    }

    // --- Sound

    private val rate = DeskTalk.RATE
    private fun frames(s: ShortArray) = (0 until s.size / DeskTalk.FRAME).map { s.copyOfRange(it * DeskTalk.FRAME, (it + 1) * DeskTalk.FRAME) }
    private fun keys(s: ShortArray): String = KeyEar(rate).let { e -> frames(s).mapNotNull { e.add(it) }.joinToString("") }
    private fun noise(ms: Int, level: Double, seed: Int = 1) = Random(seed).let { r -> ShortArray(rate / 1000 * ms) { ((r.nextDouble() * 2 - 1) * level).toInt().toShort() } }
    private fun plus(a: ShortArray, b: ShortArray) = ShortArray(a.size) { (a[it] + b.getOrElse(it) { 0 }).coerceIn(-32_768, 32_767).toShort() }

    /** Something like a voice: a buzz whose pitch slides, coloured by three resonances, in syllables. */
    private fun voice(ms: Int, seed: Int = 3, level: Double = 5_000.0): ShortArray {
        val r = Random(seed)
        val o = DoubleArray(rate / 1000 * ms)
        var phase = 0.0
        var at = 0
        while (at < o.size) {
            val n = minOf(o.size - at, rate / 1000 * r.nextInt(120, 320))
            val f0 = r.nextDouble(85.0, 260.0); val f1 = f0 * r.nextDouble(0.85, 1.18)
            val formants = listOf(r.nextDouble(300.0, 850.0), r.nextDouble(900.0, 2_300.0), r.nextDouble(2_300.0, 3_200.0))
            for (i in 0 until n) {
                val t = i.toDouble() / n
                val f = f0 + (f1 - f0) * t
                phase += 2 * PI * f / rate
                var x = 0.0
                for (h in 1..30) { val hz = f * h; if (hz > 7_000) break; x += sin(phase * h) * formants.withIndex().sumOf { (k, c) -> (1.0 - k * 0.3) / (1 + ((hz - c) / 90).let { it * it }) } }
                o[at + i] = x * sin(PI * t)
            }
            at += n + rate / 1000 * r.nextInt(10, 90)
        }
        val top = o.maxOf { abs(it) }
        return ShortArray(o.size) { (o[it] / top * level).toInt().toShort() }
    }

    @Test fun everyKeyIsHeard() {
        val pad = "123456789*0#"
        val gap = ShortArray(rate / 10)
        assertEquals(pad, keys(pad.map { Keys.tone(it, rate, 120) + gap }.reduce { a, b -> a + b }))
        // Short, faint, twisted by the line, in a noisy place.
        assertEquals("#1", keys(gap + Keys.tone('#', rate, 80) + gap + Keys.tone('1', rate, 90) + gap))
        assertEquals("#", keys(plus(gap + Keys.tone('#', rate, 200, 0.02) + gap, noise(400, 150.0))))
        assertEquals("1", keys(plus(gap + Keys.tone('1', rate, 200) + gap, noise(400, 2_000.0))))
        // Held for two seconds: one touch. Twice the same: two.
        assertEquals("#", keys(gap + Keys.tone('#', rate, 2_000) + gap)); assertEquals("11", keys(Keys.tone('1', rate, 100) + ShortArray(rate * 8 / 100) + Keys.tone('1', rate, 100) + gap))
        // One of the two notes weaker, as some networks deliver it.
        val a = Keys.tone('#', rate, 200); val weak = ShortArray(a.size) { i -> (a[i] - (sin(2 * PI * 1477 * i / rate) * 0.22 * 32_767 * 0.6)).toInt().toShort() }
        assertEquals("#", keys(gap + weak + gap))
        // A quick finger, wherever the press falls between two pieces of sound; and a generator that is a little off its height.
        for (at in 0 until 320 step 40) for (ms in listOf(45, 60, 80, 150)) for (key in "#1*") if (ms >= 60 || key != '1') assertEquals("$key $ms ms at $at", "$key", keys(ShortArray(rate / 5 + at) + Keys.tone(key, rate, ms, 0.05) + gap + gap))
        fun off(by: Double) = ShortArray(rate / 10) { i -> ((sin(2 * PI * 941 * by * i / rate) + sin(2 * PI * 1477 * by * i / rate)) * 4_000).toInt().toShort() }
        assertEquals("#", keys(gap + off(1.013) + gap)); assertEquals("#", keys(gap + off(0.987) + gap)); assertEquals("", keys(gap + off(1.05) + gap))
        // A hole in the middle of a press does not make two of it; and what was heard is told, for the logs.
        val t = Keys.tone('#', rate, 200, 0.1); for (i in t.size / 2 until t.size / 2 + rate / 50) t[i] = 0
        assertEquals("#", keys(gap + t + gap + gap))
        val said = ArrayList<KeyEar.Heard>(); KeyEar(rate).let { e -> e.over = { said += it }; frames(gap + Keys.tone('#', rate, 100) + gap + gap).forEach { e.add(it) } }
        assertTrue(said.single().run { key == '#' && sure && ms in 80..140 && share > 90 && db in -20..-8 })
    }

    @Test fun aKeyByItsName() {
        for ((line, key) in listOf(
            "D/ImsPhoneCallTracker( 2643): [0] onCallSessionDtmfReceived digit=#" to '#', "I/Telephony( 2643): TelephonyConnection: onReceivedDtmfDigit: digit=1" to '1',
            "D/ImsCall( 2643): callSessionDtmfReceived :: digit = '#'" to '#', "D/QImsService( 1900): ImsSenderRxr : [UNSL]< UNSOL_INCOMING_DTMF_START dtmf: # callId: 1" to '#',
            "I/RTP( 900): received DTMF event 11, duration 160" to '#', "I/RTP( 900): received telephone-event dtmf, event=1" to '1', "D/ims( 900): onDtmfReceived: digit = *" to '*',
        )) assertEquals(line, key, KeyNames.find(line))
        // What this phone sends, what is about something else, and figures that are no key.
        for (line in listOf(
            "D/Telecom( 2240): Call: playDtmfTone digit=1", "D/RILJ( 2643): [0213]> DTMF_START # [PHONE0]", "I/ImsPhoneCallTracker( 2643): sendDtmf digit=#", "D/Foo( 1): received digit=#", "D/Ims( 1): onDtmfReceived at 12:30:11.200",
            "D/Ims( 1): received dtmf duration=160 volume=10", "I/AudioPolicy( 602): getOutputForAttr DTMF stream rx 1",
        )) assertNull(line, KeyNames.find(line))
        assertEquals("D/x(99): from 9999999999 digit=#", KeyNames.shape("D/x(12): from 0612345678 digit=#"))
    }

    @Test fun aVoiceIsNoKey() {
        assertEquals("", keys(noise(5_000, 6_000.0)))
        for (seed in 1..40) assertEquals("voice $seed", "", keys(voice(6_000, seed)))
        for (t in Tunes.all) assertEquals(t, "", keys(Tunes.make(t, rate)))
        assertEquals("", keys(Tunes.beep(rate) + Tunes.ringing("FR", rate) + Tunes.ringing("US", rate) + Tunes.ringing("GB", rate)))
    }

    @Test fun loudness() {
        val quiet = voice(3_000, level = 600.0); val loud = voice(3_000, level = 20_000.0)
        assertEquals(Levels.VOICE, Levels.of(Levels.even(quiet, rate, Levels.VOICE, 30.0), rate)!!, 0.6); assertEquals(Levels.VOICE, Levels.of(Levels.even(loud, rate, Levels.VOICE), rate)!!, 0.6)
        assertNull(Levels.of(ShortArray(rate), rate)); assertEquals(0, Levels.trim(ShortArray(rate), rate).size)
        val t = Levels.trim(ShortArray(rate) + quiet + ShortArray(rate * 2), rate)
        assertTrue(t.size in quiet.size - rate / 5..quiet.size + rate / 5)
        assertTrue(abs(Levels.soft(90_000.0).toInt()) < 32_767); assertEquals(1_000, Levels.soft(1_000.0).toInt()); assertEquals(-Levels.soft(30_000.0), Levels.soft(-30_000.0).toInt())
    }

    private fun power(s: ShortArray, hz: Double, r: Int): Double { var a = 0.0; var b = 0.0; s.forEachIndexed { i, v -> a += v * sin(2 * PI * hz * i / r); b += v * kotlin.math.cos(2 * PI * hz * i / r) }; return sqrt(a * a + b * b) * 2 / s.size }

    @Test fun anotherRate() {
        fun through(hz: Double, from: Int): ShortArray {
            val s = ShortArray(from * 2) { (sin(2 * PI * hz * it / from) * 10_000).toInt().toShort() }
            val r = Resampler(from, rate)
            var o = ShortArray(0)
            var i = 0
            // In pieces of any size.
            while (i < s.size) { val n = minOf(1_153, s.size - i); o += r.push(s.copyOfRange(i, i + n)); i += n }
            return o + r.end()
        }
        for (from in listOf(44_100, 48_000, 22_050, 8_000)) {
            val o = through(1_000.0, from)
            assertEquals(2.0 * rate, o.size.toDouble(), 40.0)
            assertEquals("$from", 10_000.0, power(o.copyOfRange(rate / 2, rate * 3 / 2), 1_000.0, rate), 250.0)
        }
        // Above what the line carries: gone, and not turned into something else.
        val o = through(11_000.0, 44_100).copyOfRange(rate / 2, rate * 3 / 2)
        assertTrue(sqrt(o.sumOf { it.toDouble() * it } / o.size) < 60)
        assertEquals(3, Resampler(rate, rate).push(shortArrayOf(1, 2, 3)).size)
    }

    @Test fun music() {
        for (t in Tunes.all) {
            val s = Tunes.make(t, rate)
            assertTrue(t, s.size in 40 * rate..75 * rate); assertEquals(t, Levels.MUSIC, Levels.of(s, rate)!!, 0.7)
            assertTrue(t, s.maxOf { abs(it.toInt()) } < 24_000)
            // The end runs into the beginning: no jump larger than any other in the piece.
            val jump = abs(s.last() - s.first()); assertTrue("$t $jump", jump <= (1 until s.size).maxOf { abs(s[it] - s[it - 1]) })
        }
        assertEquals(5 * rate, Tunes.ringing("FR", rate).size); assertEquals(rate * 45 / 100, Tunes.beep(rate).size)
    }

    // --- What a caller goes through

    private fun tone(hz: Double, ms: Int, level: Double = 5_000.0) = ShortArray(rate / 1000 * ms) { (sin(2 * PI * hz * it / rate) * level).toInt().toShort() }
    private val script = DeskScript(Start.WELCOME, Say(tone(500.0, 2_000)), Say(tone(600.0, 1_500)), Say(tone(700.0, 1_200)), Say(tone(800.0, 1_000)), Say(Tunes.beep(rate)), Say(tone(550.0, 900)), Say(tone(650.0, 800)), Bed(tone(300.0, 3_000, 2_000.0)), null, pauseMs = 800, ringMs = 5_000, messageMs = 20_000)

    private inner class Call(s: DeskScript) {
        val events = ArrayList<Event>()
        val states = ArrayList<State>()
        val out = ArrayList<ShortArray?>()
        lateinit var t: DeskTalk
        init { t = DeskTalk(s) { events += it; if (it == Event.MOVED) states += t.state } }
        val ms get() = out.size * 20
        fun run(ms: Int, heard: ShortArray? = null) { val f = heard?.let(::frames); for (i in 0 until ms / 20) { out += t.next(); if (f != null) t.hear(f.getOrElse(i) { ShortArray(DeskTalk.FRAME) }) } }
        /** Until the state is there. */
        fun to(s: State, most: Int = 60_000) { val end = ms + most; while (t.state != s && ms < end) run(20, ShortArray(DeskTalk.FRAME)); assertEquals(s, t.state) }
        fun said(from: Int, hz: Double) = power(ShortArray(rate / 5) { i -> out.getOrNull(from / 20 + i / DeskTalk.FRAME)?.get(i % DeskTalk.FRAME) ?: 0 }, hz, rate)
    }

    @Test fun welcomedThenRinging() {
        val c = Call(script)
        c.to(State.PAUSE)
        assertEquals(1_100 + 2_000, c.ms, 60)
        // The music draws back while somebody speaks.
        assertTrue(c.said(800, 300.0) > 1_500); assertTrue(c.said(2_000, 300.0) in 300.0..700.0); assertTrue(c.said(2_000, 500.0) > 4_000)
        val end = c.ms
        c.to(State.RINGING)
        assertEquals(end + 800, c.ms, 40); assertEquals(listOf(Event.RING), c.events.filter { it != Event.MOVED })
        c.run(2_000)
        assertTrue(c.said(c.ms - 400, 300.0) > 1_700)
        c.t.answer()
        assertEquals(listOf(Event.RING, Event.QUIET), c.events.filter { it != Event.MOVED }); assertEquals(State.TAKEN, c.t.state)
        assertNull(c.t.next()); assertNull(c.t.finish())
    }

    private fun assertEquals(a: Int, b: Int, d: Int) = assertTrue("$a and $b", abs(a - b) <= d)

    @Test fun aMessageBegunAgain() {
        val c = Call(script)
        c.to(State.RINGING); val r = c.ms; c.to(State.AWAY); assertEquals(r + 5_000, c.ms, 40)
        c.to(State.MESSAGE)
        assertEquals(listOf(State.WELCOME, State.PAUSE, State.RINGING, State.AWAY, State.BEEP, State.MESSAGE), c.states)
        // Nothing is played while the caller speaks.
        val first = voice(4_000)
        c.run(4_000, first); assertTrue(c.out.takeLast(100).all { it == null })
        c.run(200, Keys.tone('#', rate, 200))
        assertEquals(State.AGAIN, c.t.state)
        c.run(300, Keys.tone('1', rate, 200)); assertEquals(State.BEEP, c.t.state)
        c.to(State.MESSAGE)
        c.run(2_000, voice(2_000, 9)); c.run(200, Keys.tone('#', rate, 200))
        assertEquals(State.AGAIN, c.t.state)
        c.to(State.OVER)
        assertEquals(Event.HANG_UP, c.events.last()); assertEquals(State.BYE, c.states[c.states.size - 2])
        val m = c.t.finish()!!.sound()
        // The second one, without the key.
        assertTrue("${m.size}", m.size in rate * 14 / 10..rate * 25 / 10); assertEquals("", keys(m)); assertEquals(Levels.VOICE, Levels.of(m, rate)!!, 1.0)
    }

    @Test fun aKeyHoweverItComes() {
        // By its name, while nothing of it is heard.
        val c = Call(script); c.to(State.MESSAGE); c.run(2_000, voice(2_000)); c.t.key('#'); assertEquals(State.AGAIN, c.t.state)
        // The same touch, heard a moment later, is not a second one; and 1 begins again.
        c.run(300, Keys.tone('#', rate, 300)); assertEquals(State.AGAIN, c.t.state); c.t.key('1'); assertEquals(State.BEEP, c.t.state)
        c.to(State.MESSAGE); c.run(2_000, voice(2_000, 5)); c.run(60, Keys.tone('#', rate, 60)); c.run(60); assertEquals(State.AGAIN, c.t.state)
        // Another one, on purpose: enough.
        c.run(1_500, ShortArray(rate * 3 / 2)); c.run(100, Keys.tone('#', rate, 100)); assertEquals(State.BYE, c.t.state)
        // Somebody who knows the announcement goes straight to the beep, and no other key does anything there.
        val d = Call(script); d.to(State.AWAY); d.run(300); d.run(100, Keys.tone('1', rate, 100)); d.run(200); assertEquals(State.AWAY, d.t.state); d.run(100, Keys.tone('#', rate, 100)); d.run(20); assertEquals(State.BEEP, d.t.state)
        d.to(State.MESSAGE); d.run(1_500, voice(1_500)); d.run(100, Keys.tone('0', rate, 100)); d.run(200, voice(200)); assertEquals(State.MESSAGE, d.t.state)
        // While it greets and rings, keys are nobody's business.
        val e = Call(script); e.run(1_000); e.t.key('#'); e.run(500, Keys.tone('#', rate, 200)); assertEquals(State.WELCOME, e.t.state)
        val said = ArrayList<String>(); val f = DeskTalk(script, { said += it }); repeat(600) { f.next() }; frames(ShortArray(rate / 10) + Keys.tone('#', rate, 120) + Keys.tone('5', rate, 120) + ShortArray(rate / 5)).forEach { f.hear(it) }
        assertEquals(2, said.size); assertTrue(said[0], said[0].startsWith("a key heard: #, ")); assertTrue(said[1], said[1].startsWith("a key heard: a figure, "))
    }

    @Test fun hungUpInTheMiddle() {
        val c = Call(script); c.to(State.MESSAGE); c.run(3_000, voice(3_000)); val m = c.t.finish()
        assertNotNull(m); assertEquals(State.OVER, c.t.state); assertFalse(Event.HANG_UP in c.events)
        // Begun again and then given up: the first one stays.
        val d = Call(script); d.to(State.MESSAGE); d.run(3_000, voice(3_000)); d.run(200, Keys.tone('#', rate, 200)); d.run(300, Keys.tone('1', rate, 200)); d.to(State.MESSAGE); d.run(400)
        assertTrue(d.t.finish()!!.sound().size > rate * 2)
        // While it still greets or rings: nothing to keep, and the phone falls silent.
        val e = Call(script); e.to(State.RINGING); assertNull(e.t.finish()); assertEquals(listOf(Event.RING, Event.QUIET), e.events.filter { it != Event.MOVED })
    }

    @Test fun nobodySpeaks() {
        val c = Call(script); c.to(State.MESSAGE); val t = c.ms; c.to(State.BYE); assertEquals(t + 300 + 9_000, c.ms, 60); c.to(State.OVER); assertNull(c.t.finish())
        // Silence after the last word ends it, too long a message is cut.
        val d = Call(script); d.to(State.MESSAGE); d.run(2_000, voice(2_000)); val u = d.ms; d.to(State.AGAIN); assertEquals(u + 6_000, d.ms, 700); assertTrue(d.t.finish()!!.sound().size < rate * 3)
        val e = Call(script); e.to(State.MESSAGE); e.run(20_300, voice(20_300)); assertEquals(State.AGAIN, e.t.state)
        // A line on which nothing arrives does not wait for ever.
        val f = Call(script); while (f.t.state != State.MESSAGE) f.run(20); f.run(21_600); assertEquals(State.BYE, f.t.state)
    }

    @Test fun refused() {
        val c = Call(script); c.to(State.RINGING); c.t.refuse(); assertEquals(State.BUSY, c.t.state); assertEquals(Event.MOVED, c.events.last()); assertTrue(Event.QUIET in c.events)
        val t = c.ms; c.run(1_600); assertTrue(c.said(t + 1_000, 700.0) > 4_000); assertTrue(c.said(t + 1_000, 300.0) < 100)
        c.to(State.MESSAGE); c.t.refuse(); assertEquals(State.MESSAGE, c.t.state)
    }

    @Test fun straightToTheMessage() {
        fun with(start: Start, message: Boolean = true, keys: Boolean = true) = DeskScript(start, script.welcome, script.away, script.busy, script.closed, script.beep, script.again, script.bye, script.music, null, message = message, keys = DeskKeys().takeIf { keys })
        val c = Call(with(Start.CLOSED)); c.run(1_000); assertEquals(State.CLOSED, c.t.state); assertTrue(c.said(500, 800.0) > 4_000); assertTrue(c.said(500, 300.0) < 100); c.to(State.MESSAGE); assertFalse(Event.RING in c.events)
        // No message wanted: told, and that is all.
        val d = Call(with(Start.AWAY, message = false)); d.to(State.OVER); assertEquals(listOf(State.AWAY, State.OVER), d.states); assertEquals(Event.HANG_UP, d.events.last())
        // Without keys, # is a sound like any other.
        val e = Call(with(Start.AWAY, keys = false)); e.to(State.MESSAGE); e.run(1_000, voice(1_000)); e.run(200, Keys.tone('#', rate, 200)); assertEquals(State.MESSAGE, e.t.state); e.to(State.BYE)
    }

    /** The same call, with other wishes. */
    private fun with(hold: Say? = null, holdMs: Int = 0, pauseMs: Int = 800, ringMs: Int = 5_000, burstMs: Int = 0, restMs: Int = 0, keys: DeskKeys? = DeskKeys(), welcome: Say? = script.welcome, music: Bed? = script.music, quietMs: Int = 6_000, messageMs: Int = 20_000) =
        DeskScript(Start.WELCOME, welcome, script.away, script.busy, script.closed, script.beep, script.again, script.bye, music, null, hold = hold, holdMs = holdMs, leave = Say(tone(900.0, 700)), pauseMs = pauseMs, ringMs = ringMs, burstMs = burstMs, restMs = restMs, keys = keys, quietMs = quietMs, messageMs = messageMs)

    @Test fun wordsThatComeLate() {
        // The music plays, the welcome is said the moment it is there; what is silent on purpose is not waited for.
        val x = with(welcome = null).apply { making += listOf(DeskSlot.WELCOME, DeskSlot.BYE) }; val c = Call(x); c.run(4_000); assertEquals(State.WELCOME, c.t.state); assertTrue(c.said(2_000, 300.0) > 1_700)
        x.welcome = Say(tone(500.0, 1_000)); x.making -= DeskSlot.WELCOME; c.run(800); assertTrue(c.said(4_500, 500.0) > 4_000); c.to(State.PAUSE); assertEquals(5_300, c.ms, 80); c.to(State.MESSAGE)
        // Never made: on without it after a while.
        val d = Call(with(welcome = null).apply { making += DeskSlot.WELCOME }); d.to(State.PAUSE); assertEquals(9_000, d.ms, 60)
        val e = Call(with(welcome = null)); e.to(State.PAUSE); assertTrue(e.ms < 100)
    }

    @Test fun saidSeveralTimes() {
        // Two sounds in a row, three times, a second apart; the music comes back for a long silence only.
        val s = Say(listOf(tone(500.0, 400), tone(700.0, 400)), 3, 1_000); assertEquals((400 + 300 + 400) * 3 + 2_000, s.ms)
        val c = Call(with(welcome = s)); c.to(State.PAUSE); assertEquals(1_100 + s.ms, c.ms, 80)
        for (n in 0..2) { val at = 1_100 + n * 2_100; assertTrue(c.said(at + 120, 500.0) > 4_000); assertTrue(c.said(at + 820, 700.0) > 4_000); assertTrue(c.said(at + 820, 500.0) < 100) }
        assertTrue(c.said(1_100 + 1_100 + 600, 300.0) < 700)
        val far = Call(with(welcome = Say(listOf(tone(500.0, 400)), 2, 5_000))); far.to(State.PAUSE); assertTrue(far.said(1_100 + 400 + 3_000, 300.0) > 1_700); assertTrue(far.said(1_100 + 400 + 5_000 + 100, 300.0) < 700)
    }

    @Test fun pleaseHold() {
        // It comes back every four seconds while they wait and while the phone rings, and never into the end.
        val c = Call(with(Say(tone(900.0, 1_000)), 4_000, 6_000, 12_000)); c.to(State.PAUSE); val at = c.ms; c.to(State.AWAY); assertEquals(at + 18_000, c.ms, 60)
        val heard = (at until c.ms step 200).filter { c.said(it, 900.0) > 3_000 }.map { (it - at) / 1_000 }.distinct()
        assertEquals(listOf(4, 5, 9, 10, 15), heard.filter { it != 14 && it != 16 }); assertTrue(c.said(at + 2_000, 300.0) > 1_700)
    }

    @Test fun ringsByTurns() {
        val c = Call(with(pauseMs = 200, ringMs = 10_000, burstMs = 2_000, restMs = 1_000)); c.to(State.AWAY)
        assertEquals(listOf(Event.RING, Event.REST, Event.MORE, Event.REST, Event.MORE, Event.REST, Event.MORE, Event.QUIET), c.events.filter { it != Event.MOVED })
    }

    @Test fun otherKeys() {
        val keys = DeskKeys('*', '2', '3', '0')
        // No wish to wait: told how to leave a message, without the announcement for nobody there.
        val c = Call(with(keys = keys, ringMs = 60_000)); c.to(State.RINGING); c.run(100, Keys.tone('#', rate, 100)); assertEquals(State.RINGING, c.t.state); c.run(100, Keys.tone('0', rate, 100)); c.run(60); assertEquals(State.AWAY, c.t.state); assertTrue(Event.QUIET in c.events)
        val at = c.ms; c.run(1_200); assertTrue(c.said(at + 700, 900.0) > 3_000); assertTrue(c.said(at + 700, 600.0) < 100)
        // Ended with a star, heard again, begun again.
        c.to(State.MESSAGE); c.run(3_000, voice(3_000)); c.run(160, Keys.tone('*', rate, 160)); c.run(40); assertEquals(State.AGAIN, c.t.state)
        c.run(1_300); c.run(160, Keys.tone('3', rate, 160)); c.run(40); assertEquals(State.HEAR, c.t.state); val h = c.ms; c.to(State.AGAIN); assertTrue("${c.ms - h}", c.ms - h in 2_000..4_200)
        assertTrue((h until c.ms step 20).count { i -> c.out[i / 20]?.any { abs(it.toInt()) > 1_000 } == true } > 40)
        c.run(1_300); c.run(160, Keys.tone('2', rate, 160)); c.run(40); assertEquals(State.BEEP, c.t.state)
        // No key at all for beginning again or hearing: thanked at once. Silence never ends it when the user says so.
        val d = Call(with(keys = DeskKeys('#', DeskKeys.NONE))); d.to(State.MESSAGE); d.run(2_000, voice(2_000)); d.run(160, Keys.tone('#', rate, 160)); d.run(40); assertEquals(State.BYE, d.t.state)
        val e = Call(with(quietMs = 0, messageMs = 30_000)); e.to(State.MESSAGE); e.run(1_000, voice(1_000)); e.run(20_000, ShortArray(rate * 20)); assertEquals(State.MESSAGE, e.t.state); e.to(State.AGAIN)
    }

    @Test fun onePieceAfterTheOther() {
        val c = Call(with(welcome = null, pauseMs = 20_000, music = Bed(listOf(java.nio.ShortBuffer.wrap(tone(300.0, 2_000, 2_000.0)), java.nio.ShortBuffer.wrap(tone(420.0, 1_000, 2_000.0))), 0.5f))); c.run(7_000)
        for ((at, hz) in listOf(1_200 to 300.0, 2_300 to 420.0, 3_600 to 300.0, 5_400 to 420.0, 6_400 to 300.0)) { assertTrue("$at", c.said(at, hz) in 800.0..1_100.0); assertTrue("$at", c.said(at, 720 - hz) < 60) }
        // Whoever rehearses does not wait for the end.
        val d = Call(with(pauseMs = 600_000, ringMs = 600_000)); d.run(500); val seen = ArrayList<State>(); repeat(5) { d.t.pass(); d.run(20); seen += d.t.state }; assertEquals(listOf(State.PAUSE, State.RINGING, State.AWAY, State.BEEP, State.BEEP), seen)
    }

    @Test fun nothingButSilence() {
        val bare = DeskScript(Start.WELCOME, null, null, null, null, Say(Tunes.beep(rate)), null, null, null, Bed(Tunes.ringing("FR", rate)), pauseMs = 0, ringMs = 6_000)
        val c = Call(bare); c.run(200); assertEquals(State.RINGING, c.t.state)
        c.run(1_000); assertTrue(c.said(c.ms - 300, 440.0) > 3_000)
        c.to(State.MESSAGE); c.run(1_000, voice(1_000)); c.run(200, Keys.tone('#', rate, 200)); c.to(State.OVER); assertNotNull(c.t.finish())
        // The far-away ringing takes the place of the music.
        val d = Call(DeskScript(Start.WELCOME, script.welcome, script.away, null, null, script.beep, null, null, script.music, Bed(Tunes.ringing("FR", rate)))); d.to(State.RINGING); d.run(1_200)
        assertTrue(d.said(d.ms - 300, 440.0) > 3_000); assertTrue(d.said(d.ms - 300, 300.0) < 100)
    }
}
