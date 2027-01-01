// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.telecom

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.CallEndpoint
import android.telecom.DisconnectCause
import android.telecom.InCallService
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Logbook
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.data.Caller
import io.github.joynix28.dialer.recording.RecordedCall
import io.github.joynix28.dialer.spam.SpamVerdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Single source of truth for calls. Wraps Telecom's [Call] objects and publishes
 * immutable snapshots. Main thread only, like the Telecom callbacks feeding it.
 */
object CallManager {

    private class Track(val id: String) {
        var caller: Caller? = null
        var verdict: SpamVerdict? = null
        var wasActive = false
        var recordingChecked = false
        var everRang = false
        /** What the screens are told instead of the truth, as long as the switchboard has the call. */
        var held: CallPhase? = null
        var greeted = false
        /** When the user came to a call that was answered before them. */
        var since = 0L
    }

    private val main = Handler(Looper.getMainLooper())
    private val tracked = LinkedHashMap<Call, Track>()
    private var nextId = 1
    private var service: InCallService? = null
    private var audio = AudioUi()
    private var canAdd = true
    private var endpoints: List<CallEndpoint> = emptyList()
    private var recordedId: String? = null
    private var lastSaid = ""

    private val _ui = MutableStateFlow(CallsUi())
    val ui: StateFlow<CallsUi> = _ui

    /** Digits still to be sent after a "wait" mark, when the network asks for a go-ahead. */
    private val _postDial = MutableStateFlow<Pair<String, String>?>(null)
    val postDial: StateFlow<Pair<String, String>?> = _postDial

    private val _summaryWanted = MutableStateFlow(false)
    /** The user asked for a summary of the call in progress. */
    val summaryWanted: StateFlow<Boolean> = _summaryWanted
    /** Started for the summary, not by the user: ends with it. */
    private var recordingForSummary = false

    private val clearEnded = Runnable { _ui.value = _ui.value.copy(ended = null) }

    private val callback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) = publish()
        override fun onDetailsChanged(call: Call, details: Call.Details) = publish()
        override fun onParentChanged(call: Call, parent: Call?) = publish()
        override fun onChildrenChanged(call: Call, children: MutableList<Call>?) = publish()
        override fun onConferenceableCallsChanged(call: Call, conferenceableCalls: MutableList<Call>?) = publish()
        override fun onCannedTextResponsesLoaded(call: Call, cannedTextResponses: MutableList<String>?) = publish()
        override fun onPostDialWait(call: Call, remainingPostDialSequence: String?) {
            val id = tracked[call]?.id ?: return
            _postDial.value = id to remainingPostDialSequence.orEmpty()
        }
    }

    // --- Fed by InCall

    fun attach(s: InCallService) { service = s }

    fun detach(s: InCallService) {
        if (service !== s) return
        // A busy phone hears that it is let go before it hears that the call is over.
        tracked.keys.filter { phaseOf(it) == CallPhase.ENDED }.forEach(::remove)
        Logbook.add("call", "Android let go of the call service, ${tracked.size} left")
        service = null
        tracked.keys.forEach { runCatching { it.unregisterCallback(callback) } }
        tracked.clear()
        audio = AudioUi()
        forgetSound()
        _postDial.value = null
        stopRecording()
        publish()
    }

    /** @return the name of this call from now on. */
    fun add(call: Call): String {
        val t = Track((nextId++).toString())
        if (tracked.isEmpty()) forgetSound()
        tracked[call] = t
        Logbook.add("call", "${t.id}: there, ${phaseOf(call)}, ${tracked.size} in all")
        call.registerCallback(callback, main)
        main.removeCallbacks(clearEnded)
        val number = numberOf(call)
        t.verdict = Graph.spam.lastVerdict(number)
        // Known before anybody looks: not a moment of ringing on any screen.
        if (phaseOf(call) == CallPhase.RINGING && Graph.desk.expects(number)) { t.held = CallPhase.DESK; t.greeted = true }
        publish()
        help(toUi(call, t))
        Graph.scope.launch {
            val caller = Graph.contacts.caller(number)
            withContext(Dispatchers.Main) {
                if (tracked[call] === t) { t.caller = caller; Logbook.add("call", "${t.id}: ${if (caller == null) "not a contact" else "a contact"}"); publish() }
            }
        }
        return t.id
    }

    fun remove(call: Call) {
        val t = tracked.remove(call) ?: return
        call.unregisterCallback(callback)
        if (_postDial.value?.first == t.id) _postDial.value = null
        if (recordedId == t.id) stopRecording()
        // Nobody came to the phone: missed, however long the switchboard kept the caller.
        val gone = toUi(call, t).copy(phase = CallPhase.ENDED).let { if (t.held != null && t.held != CallPhase.HOLDING) it.copy(missed = true, connectedAt = 0) else it }
        Logbook.add("call", "${t.id}: gone, cause ${call.details.disconnectCause?.code} ${call.details.disconnectCause?.reason.orEmpty()}, ${if (gone.connectedAt > 0) "talked for ${(System.currentTimeMillis() - gone.connectedAt) / 1000} s" else "never answered"}")
        help(gone)
        if (tracked.isEmpty()) forgetSound()
        publish(if (tracked.isEmpty() && call.parent == null) gone else null)
        if (tracked.isEmpty()) main.postDelayed(clearEnded, ENDED_VISIBLE_MS)
    }

    /** From the first to the last moment of a call for help, and for a while after it, see core/Rescue.kt. */
    private fun help(c: UiCall) { if (c.emergency && !c.incoming) Graph.settings.helpAt.value = System.currentTimeMillis().toString() }

    fun onCanAdd(v: Boolean) { canAdd = v; publish() }

    @Suppress("DEPRECATION")
    fun onAudioState(s: CallAudioState?) {
        if (s == null || Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val routes = buildList {
            val m = s.supportedRouteMask
            if (m and CallAudioState.ROUTE_EARPIECE != 0) add(AudioRoute(RouteKind.EARPIECE, "", "r${CallAudioState.ROUTE_EARPIECE}"))
            if (m and CallAudioState.ROUTE_SPEAKER != 0) add(AudioRoute(RouteKind.SPEAKER, "", "r${CallAudioState.ROUTE_SPEAKER}"))
            if (m and CallAudioState.ROUTE_WIRED_HEADSET != 0) add(AudioRoute(RouteKind.WIRED, "", "r${CallAudioState.ROUTE_WIRED_HEADSET}"))
            if (m and CallAudioState.ROUTE_BLUETOOTH != 0) {
                val name = runCatching { s.activeBluetoothDevice?.name }.getOrNull().orEmpty()
                add(AudioRoute(bluetoothKind(name), name, "r${CallAudioState.ROUTE_BLUETOOTH}"))
            }
        }
        val before = audio
        audio = AudioUi(s.isMuted, routes.firstOrNull { it.key == "r${s.route}" }, routes)
        if (before != audio) Logbook.add("sound", "Android: on ${audio.route?.kind}, of ${routes.joinToString { it.kind.name }}, microphone ${if (s.isMuted) "shut" else "open"}")
        if (before.routes.map { it.kind } != routes.map { it.kind }) outputs(before.routes)
        if (!same(before.route, audio.route)) settle()
        publish()
    }

    // Android 14 replaced the route mask with named endpoints.
    fun onMute(muted: Boolean) { Logbook.add("sound", "Android: microphone ${if (muted) "shut" else "open"}"); audio = audio.copy(muted = muted); publish() }

    fun onEndpoints(list: List<CallEndpoint>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val before = audio.routes
        endpoints = list
        audio = audio.copy(routes = list.map { route(it) })
        Logbook.add("sound", "Android: can go to ${audio.routes.joinToString { it.kind.name }}")
        outputs(before)
        publish()
    }

    fun onEndpoint(e: CallEndpoint) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val before = audio.route
        audio = audio.copy(route = route(e))
        Logbook.add("sound", "Android: on ${audio.route?.kind}")
        if (!same(before, audio.route)) settle()
        publish()
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun route(e: CallEndpoint) = AudioRoute(
        kind = when (e.endpointType) {
            CallEndpoint.TYPE_EARPIECE -> RouteKind.EARPIECE
            CallEndpoint.TYPE_SPEAKER -> RouteKind.SPEAKER
            CallEndpoint.TYPE_WIRED_HEADSET -> RouteKind.WIRED
            CallEndpoint.TYPE_BLUETOOTH -> bluetoothKind(e.endpointName.toString())
            CallEndpoint.TYPE_STREAMING -> RouteKind.STREAMING
            else -> RouteKind.UNKNOWN
        },
        name = e.endpointName.toString(),
        key = e.identifier.toString(),
    )

    /** A car and a hearing aid are Bluetooth too, but nobody calls them that. */
    @android.annotation.SuppressLint("MissingPermission") // refused: plain Bluetooth
    private fun bluetoothKind(name: String): RouteKind = runCatching {
        val d = Graph.app.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter?.bondedDevices?.firstOrNull { it.name == name }
        when (d?.bluetoothClass?.deviceClass) { 0x0420, 0x0408 -> RouteKind.CAR; 0x0428, 0x0940 -> RouteKind.HEARING; else -> RouteKind.BLUETOOTH }
    }.getOrDefault(RouteKind.BLUETOOTH)

    /** Tied to a car for calls: they ring there, and are answered with its buttons. Not on the main thread. */
    fun inCar(ctx: android.content.Context): Boolean = runCatching {
        ctx.getSystemService(android.app.UiModeManager::class.java)?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_CAR ||
            ctx.getSystemService(android.media.AudioManager::class.java)?.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
                .any { it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO && bluetoothKind(it.productName?.toString().orEmpty()) == RouteKind.CAR }
    }.getOrDefault(false)

    // --- Snapshot

    @Suppress("DEPRECATION")
    private fun stateOf(call: Call): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) call.details.state else call.state

    private fun phaseOf(call: Call): CallPhase = when (stateOf(call)) {
        Call.STATE_SELECT_PHONE_ACCOUNT -> CallPhase.PICK_SIM
        Call.STATE_RINGING, Call.STATE_SIMULATED_RINGING -> CallPhase.RINGING
        Call.STATE_ACTIVE, Call.STATE_AUDIO_PROCESSING -> CallPhase.ACTIVE
        Call.STATE_HOLDING -> CallPhase.HOLDING
        Call.STATE_DISCONNECTING -> CallPhase.ENDING
        Call.STATE_DISCONNECTED -> CallPhase.ENDED
        else -> CallPhase.DIALING
    }

    private fun numberOf(call: Call): String {
        val d = call.details
        if (d.handlePresentation != TelecomManager.PRESENTATION_ALLOWED) return ""
        // The number typed by the user, not the relay some carriers substitute.
        return (d.gatewayInfo?.originalAddress ?: d.handle)?.schemeSpecificPart.orEmpty()
    }

    private fun toUi(call: Call, t: Track): UiCall {
        val d = call.details
        val number = numberOf(call)
        val real = phaseOf(call)
        val phase = t.held?.takeIf { real.live } ?: real
        val conf = d.hasProperty(Call.Details.PROPERTY_CONFERENCE)
        val cause: DisconnectCause? = d.disconnectCause
        // Android 9 does not say which way a call goes: one that rang came in.
        val incoming = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) t.everRang else d.callDirection == Call.Details.DIRECTION_INCOMING || (d.callDirection == Call.Details.DIRECTION_UNKNOWN && t.everRang)
        return UiCall(
            id = t.id,
            phase = phase,
            number = number,
            hidden = number.isBlank() && !conf,
            incoming = incoming,
            caller = t.caller,
            networkName = d.callerDisplayName?.takeIf { it.isNotBlank() && d.callerDisplayNamePresentation == TelecomManager.PRESENTATION_ALLOWED && it != number },
            verdict = t.verdict,
            simId = d.accountHandle?.id,
            connectedAt = if (t.since > 0) t.since else d.connectTimeMillis,
            conference = conf,
            children = call.children.orEmpty().mapNotNull { c -> tracked[c]?.let { toUi(c, it) } },
            canHold = d.can(Call.Details.CAPABILITY_HOLD) || phase == CallPhase.HOLDING || phase == CallPhase.ACTIVE && Graph.settings.holdSound.value && Graph.assistant.proven(),
            canMerge = d.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) || call.conferenceableCalls.orEmpty().isNotEmpty(),
            canSwapConference = d.can(Call.Details.CAPABILITY_SWAP_CONFERENCE),
            canSplit = d.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE),
            // Only a call that was not answered can be refused with a message.
            canReplyByText = d.can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT) && t.held == null,
            // Their microphone is not on the line then.
            canMute = (d.can(Call.Details.CAPABILITY_MUTE) || phase == CallPhase.DIALING) && t.held != CallPhase.HOLDING,
            video = VideoProfile.isVideo(d.videoState),
            hd = d.hasProperty(Call.Details.PROPERTY_HIGH_DEF_AUDIO),
            wifi = d.hasProperty(Call.Details.PROPERTY_WIFI),
            emergency = d.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL) || Placer.isEmergency(number),
            endReason = cause?.label?.toString()?.takeIf { it.isNotBlank() },
            missed = cause?.code == DisconnectCause.MISSED,
            simChoices = if (phase == CallPhase.PICK_SIM) accountChoices(call) else emptyList(),
            connected = real == CallPhase.ACTIVE,
            greeted = t.greeted,
        )
    }

    @Suppress("DEPRECATION")
    private fun accountChoices(call: Call): List<PhoneAccountHandle> {
        val extras = call.details.intentExtras ?: call.details.extras
        val given = runCatching { extras?.getParcelableArrayList<PhoneAccountHandle>(Call.AVAILABLE_PHONE_ACCOUNTS) }.getOrNull()
        return given?.takeIf { it.isNotEmpty() } ?: Graph.sims.list().map { it.handle }
    }

    private fun publish(ended: UiCall? = _ui.value.ended) {
        val list = ArrayList<UiCall>()
        for ((call, t) in tracked) {
            val phase = phaseOf(call)
            if (phase == CallPhase.RINGING) t.everRang = true
            if (phase == CallPhase.ACTIVE) t.wasActive = true
            if (call.parent == null) list += toUi(call, t)
        }
        val said = list.joinToString { c -> "${c.id} ${c.phase}" + (if (c.conference) " conference" else "") + if (c.phase == CallPhase.ACTIVE) listOfNotNull(if (c.hd) "HD" else null, if (c.wifi) "Wi-Fi" else null).joinToString("") { " $it" } else "" }
        if (said != lastSaid) { lastSaid = said; if (said.isNotEmpty()) Logbook.add("call", said) }
        _ui.value = CallsUi(list, shown, canAdd, if (list.isEmpty()) ended else null)
        autoRecord(list)
        Graph.assistant.follow(list)
        Graph.text.follow(list)
        Graph.desk.follow(list)
        Graph.holdLine.follow(list)
    }

    // --- The switchboard, see desk/Desk.kt. Main thread.

    /** @param phase what the screens are told about this call from now on. */
    fun hold(id: String, phase: CallPhase) {
        val t = tracked.values.firstOrNull { it.id == id } ?: return
        t.greeted = true
        if (t.held != phase) { t.held = phase; publish() }
    }

    /** On hold for the user, while the network knows nothing of it: see desk/HoldLine.kt. */
    fun pause(id: String, on: Boolean) { tracked.values.firstOrNull { it.id == id }?.let { t -> if (on) t.held = CallPhase.HOLDING else if (t.held == CallPhase.HOLDING) t.held = null; publish() } }
    fun holdByNetwork(id: String) { find(id)?.let { if (phaseOf(it) == CallPhase.ACTIVE) it.hold() } }

    /** The switchboard does not take it after all. */
    fun letRing(id: String) { tracked.values.firstOrNull { it.id == id }?.let { it.held = null; it.greeted = false; publish() } }

    /** The user is on the line: from here on it is a call like any other, and its time begins now. */
    fun release(id: String) {
        val t = tracked.values.firstOrNull { it.id == id } ?: return
        if (t.held == null) return
        t.held = null
        t.since = System.currentTimeMillis()
        publish()
    }

    /** Greeted and waiting: now the phone rings. */
    fun ringFor(id: String) {
        hold(id, CallPhase.RINGING)
        (service as? InCall)?.let { s -> _ui.value.calls.firstOrNull { it.id == id }?.let { s.present(it) } }
    }

    /** A long wait: the phone does not ring all the time. */
    fun rest(on: Boolean) { (service as? InCall)?.rest(on) }

    /** Answered for the network only. */
    fun pickUp(id: String) { Logbook.add("call", "$id: answered by the switchboard"); find(id)?.answer(VideoProfile.STATE_AUDIO_ONLY) }

    /** Something outside of the calls changed what may be done with them. */
    fun again() = publish()

    // --- Recording

    private fun autoRecord(calls: List<UiCall>) {
        val c = calls.firstOrNull { it.phase == CallPhase.ACTIVE } ?: return
        val t = tracked.values.firstOrNull { it.id == c.id } ?: return
        // The assistant writes everything down by itself. The switchboard still holds the line for a moment after the user picked up.
        if (t.recordingChecked || c.emergency || Graph.assistant.ui.value.active || Graph.desk.busy) return
        t.recordingChecked = true
        if (Graph.recorder.shouldRecord(c.number, c.caller != null, Graph.sims.countryIso)) startRecording(c, auto = true)
    }

    private fun startRecording(c: UiCall, auto: Boolean = false) {
        recordedId = c.id
        Graph.recorder.start(RecordedCall(c.number, c.name, c.incoming, id = c.id), auto)
    }

    private fun stopRecording(byHand: Boolean = false) {
        if (recordedId == null && !Graph.recorder.ui.value.busy) return
        recordedId = null
        recordingForSummary = false
        Graph.recorder.stop(_summaryWanted.value, byHand)
        _summaryWanted.value = false
    }

    fun wantSummary(on: Boolean) {
        val busy = Graph.recorder.ui.value.busy
        if (on && !busy) {
            val c = _ui.value.calls.firstOrNull { it.phase == CallPhase.ACTIVE && !it.emergency } ?: return
            recordingForSummary = true
            startRecording(c)
        }
        _summaryWanted.value = on
        if (!on && busy && recordingForSummary) stopRecording()
    }

    fun toggleRecording() {
        if (Graph.recorder.ui.value.busy) stopRecording(byHand = true)
        else _ui.value.calls.firstOrNull { it.phase == CallPhase.ACTIVE && !it.emergency }?.let { startRecording(it) }
    }

    // --- Commands

    private fun find(id: String?): Call? = tracked.entries.firstOrNull { it.value.id == id }?.key
    private fun first(p: CallPhase): Call? = tracked.keys.firstOrNull { it.parent == null && phaseOf(it) == p }

    /** The one meant is with the switchboard: it was answered already, and is not Android's business. */
    private fun atDesk(id: String?): Boolean = Graph.desk.active && (id == Graph.desk.callId || id == null && first(CallPhase.RINGING) == null)

    /** @param quiet the assistant or a typed voice speaks for the user. */
    fun answer(id: String? = null, quiet: Boolean = false) {
        if (atDesk(id)) { Graph.desk.answer(quiet); return }
        // Another one is taken: whoever is with the switchboard cannot be left there alone.
        if (Graph.desk.active) Graph.desk.leave()
        val c = find(id) ?: first(CallPhase.RINGING) ?: run { Logbook.bad("call", "nothing to answer"); return }
        Logbook.add("call", "${tracked[c]?.id}: answered here")
        c.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun decline(id: String? = null, message: String? = null) {
        if (atDesk(id)) { Graph.desk.refuse(); return }
        val c = find(id) ?: first(CallPhase.RINGING) ?: run { Logbook.bad("call", "nothing to refuse"); return }
        Logbook.add("call", "${tracked[c]?.id}: refused here${if (message != null) ", with a message" else ""}")
        c.reject(message != null, message)
    }

    fun hangUp(id: String? = null) {
        val c = find(id) ?: _ui.value.primary?.let { find(it.id) } ?: run { Logbook.bad("call", "nothing to hang up"); return }
        Logbook.add("call", "${tracked[c]?.id}: hung up here")
        if (phaseOf(c) == CallPhase.RINGING) c.reject(false, null) else c.disconnect()
    }

    fun toggleHold(id: String? = null) {
        val c = find(id) ?: first(CallPhase.ACTIVE) ?: first(CallPhase.HOLDING) ?: return
        val u = _ui.value.calls.firstOrNull { it.id == tracked[c]?.id }
        if (u != null && Graph.holdLine.callId.value == u.id) { Graph.holdLine.stop(); return }
        if (u != null && Graph.holdLine.offered(u)) { Logbook.add("call", "${u.id}: put on hold, with a sound of the app"); Graph.holdLine.start(u); return }
        Logbook.add("call", "${tracked[c]?.id}: ${if (phaseOf(c) == CallPhase.HOLDING) "taken up again" else "put on hold"}")
        if (phaseOf(c) == CallPhase.HOLDING) c.unhold() else c.hold()
    }

    fun swap() {
        val active = first(CallPhase.ACTIVE)
        val held = first(CallPhase.HOLDING)
        Logbook.add("call", "the two calls change places")
        when {
            // Telecom holds the active line itself when the other one resumes.
            held != null -> held.unhold()
            active != null && active.details.can(Call.Details.CAPABILITY_SWAP_CONFERENCE) -> active.swapConference()
        }
    }

    fun merge() {
        val c = first(CallPhase.ACTIVE) ?: first(CallPhase.HOLDING) ?: return
        val other = c.conferenceableCalls.orEmpty().firstOrNull()
        Logbook.add("call", "joined into one")
        if (other != null) c.conference(other)
        else if (c.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE)) c.mergeConference()
    }

    fun split(id: String) { find(id)?.splitFromConference() }

    /** Not null while a changed voice speaks for the user: the real microphone is shut then, and the mute button is about that voice. Main thread. */
    @Volatile var silent: Boolean? = null
        set(v) { if (field != v) { field = v; publish() } }

    /** Protector takes the real microphone off the line and speaks in its place: the button is about that voice then, as with [silent]. */
    private var lent = false
    /** Shut by the button when it was last given back, and when: it may be taken again at once, by another way. */
    private var left = 0L
    private val unlent = Runnable { lend(false, false) }

    /** Any thread, several times a second while it speaks: left without news, the microphone is Android's again. @param was it was shut before. */
    fun spokenFor(on: Boolean, was: Boolean) { main.post { lend(on, was) } }

    private fun lend(on: Boolean, was: Boolean) {
        if (on) {
            if (tracked.isEmpty() || !lent && silent != null) return
            main.removeCallbacks(unlent)
            if (!lent) Logbook.add("sound", "Protector speaks for the user, microphone ${if (was) "shut" else "open"}")
            lent = true
            if (silent == null) silent = was || left != 0L && android.os.SystemClock.elapsedRealtime() - left < 10_000
            left = 0
            main.postDelayed(unlent, 5_000)
        } else if (lent) {
            main.removeCallbacks(unlent)
            lent = false
            val shut = silent == true
            silent = null
            Logbook.add("sound", "the microphone is given back, ${if (shut) "shut" else "open"}")
            if (shut && tracked.isNotEmpty()) left = android.os.SystemClock.elapsedRealtime()
            if (tracked.isNotEmpty()) service?.setMuted(shut)
        }
    }

    /** What Protector has to do with the voice, null when it is not asked. */
    val lentMuted: Boolean? get() = if (lent) silent == true else null

    fun setMuted(muted: Boolean) {
        Logbook.add("sound", "microphone: ${if (muted) "shut" else "open"} asked for${if (silent != null) ", of the changed voice" else ""}")
        left = 0
        if (silent != null) silent = muted else service?.setMuted(muted)
    }

    // --- Where the sound goes

    /**
     * Where the user wants it, from the touch on: the buttons show this, not what Android has got round to, which
     * takes a second on some phones. A second touch then means the contrary, as it should. Kept a moment after
     * Android has obeyed: an earlier request may still be on its way. Null: as Android says.
     */
    private var wish: AudioRoute? = null
    private var asks = 0
    /**
     * Set while the app plays the other person itself, see Bridge: told where to, at once. Only the owner of the
     * mode of a call may move its sound, and that is the part Shizuku runs then: Android keeps the request, and
     * obeys it once the line is given back, long after the user changed their mind.
     */
    private var player: ((RouteKind?, Boolean) -> Unit)? = null
    private var alone = false
    private var taker: Any? = null

    private val shown: AudioUi get() = audio.copy(route = wish ?: audio.route, muted = silent ?: audio.muted)
    private fun same(a: AudioRoute?, b: AudioRoute?) = a != null && b != null && a.kind == b.kind && (a.key == b.key || a.name == b.name || a.kind == RouteKind.SPEAKER || a.kind == RouteKind.EARPIECE)

    /**
     * The app plays the call from now on. Main thread.
     * @param alone Android cannot move its sound meanwhile. @param to where, and whether the user has just asked for it.
     * @return to be given to [giveSound].
     */
    fun takeSound(alone: Boolean, to: (RouteKind?, Boolean) -> Unit): Any {
        player = to
        this.alone = alone
        main.removeCallbacks(insist)
        Logbook.add("sound", "played by the app from now on, on ${shown.route?.kind}${if (alone) ", Android cannot move it" else ""}")
        to(shown.route?.kind, false)
        return Any().also { taker = it }
    }

    /** The line is back with the phone: the last wish is for Android now. Main thread. */
    fun giveSound(taken: Any?) {
        if (taken == null || taker !== taken) return
        taker = null
        player = null
        alone = false
        Logbook.add("sound", "played by the phone again, wanted on ${wish?.kind ?: "the same"}")
        // The mode of the call settles first.
        if (wish != null) { asks = 0; main.removeCallbacks(rest); main.postDelayed(insist, 250) }
    }

    private fun forgetSound() { wish = null; asks = 0; player = null; taker = null; alone = false; main.removeCallbacks(insist); main.removeCallbacks(rest) }

    fun setRoute(route: AudioRoute) {
        Logbook.add("sound", "wanted on ${route.kind}, now on ${shown.route?.kind}, for Android on ${audio.route?.kind}")
        wish = route
        asks = 0
        main.removeCallbacks(insist)
        main.removeCallbacks(rest)
        player?.invoke(route.kind, true)
        publish()
        ask()
    }

    private val insist = Runnable { ask() }
    private val rest = Runnable { wish = null; asks = 0; publish() }

    /** Asks Android, again when it does not answer, and gives up rather than go on showing what is not true. */
    private fun ask() {
        val w = wish ?: return
        if (player != null && alone) return
        if (same(w, audio.route)) { main.removeCallbacks(rest); main.postDelayed(rest, HOLD_MS); return }
        if (service == null) return
        if (++asks > 4) { Logbook.bad("sound", "Android left it on ${audio.route?.kind}, given up"); wish = null; publish(); return }
        main.postDelayed(insist, 1_100)
        move(w, asks % 2 == 1)
    }

    /** @param newer the way of Android 14, where there is one. */
    private fun move(w: AudioRoute, newer: Boolean) {
        val s = service ?: return
        val e = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) null else endpoints.firstOrNull { it.identifier.toString() == w.key } ?: endpoints.firstOrNull { same(route(it), w) }
        if (e != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && newer) {
            s.requestCallEndpointChange(e, s.mainExecutor, object : android.os.OutcomeReceiver<Void, android.telecom.CallEndpointException> {
                override fun onResult(result: Void?) = Logbook.add("sound", "Android: request ${w.kind} accepted")
                override fun onError(error: android.telecom.CallEndpointException) {
                    Logbook.bad("sound", "Android: request ${w.kind} refused, ${error.code} ${error.message}")
                    if (wish === w) { main.removeCallbacks(insist); main.postDelayed(insist, 200) }
                }
            })
        } else {
            // The older way, also as a second attempt: some makers only finished one of the two.
            Logbook.add("sound", "Android: asked for ${w.kind} the older way")
            @Suppress("DEPRECATION")
            when (w.kind) {
                RouteKind.EARPIECE -> CallAudioState.ROUTE_EARPIECE
                RouteKind.SPEAKER -> CallAudioState.ROUTE_SPEAKER
                RouteKind.WIRED -> CallAudioState.ROUTE_WIRED_HEADSET
                RouteKind.BLUETOOTH, RouteKind.CAR, RouteKind.HEARING -> CallAudioState.ROUTE_BLUETOOTH
                else -> null
            }?.let { r -> runCatching { s.setAudioRoute(r) }.onFailure { Logbook.bad("sound", "older way", it) } }
        }
    }

    /** Android moved the sound. Done as wished, or an earlier wish that comes late: then once more. */
    private fun settle() {
        if (player != null && alone) return
        val w = wish ?: run { player?.invoke(audio.route?.kind, false); return }
        main.removeCallbacks(insist)
        main.removeCallbacks(rest)
        if (same(w, audio.route)) main.postDelayed(rest, HOLD_MS) else main.postDelayed(insist, 150)
    }

    /** A headset came or went: it counts more than an earlier wish. */
    private fun outputs(before: List<AudioRoute>) {
        val w = wish
        val fresh = audio.routes.firstOrNull { r -> before.isNotEmpty() && before.none { it.kind == r.kind && it.name == r.name } && r.kind != RouteKind.EARPIECE && r.kind != RouteKind.SPEAKER }
        if (fresh != null && player != null && alone) { wish = fresh; player?.invoke(fresh.kind, false) }
        else if (fresh != null) wish = null
        else if (w != null && audio.routes.none { same(it, w) }) { wish = null; player?.invoke(shown.route?.kind, false) }
    }

    /** One tap: speaker on, or back to the headset if there is one, else the earpiece. */
    fun toggleSpeaker() {
        val a = shown
        val target = if (a.speaker) {
            a.routes.firstOrNull { it.kind == RouteKind.BLUETOOTH || it.kind == RouteKind.CAR || it.kind == RouteKind.HEARING } ?: a.routes.firstOrNull { it.kind == RouteKind.WIRED }
                ?: a.routes.firstOrNull { it.kind == RouteKind.EARPIECE }
        } else {
            a.routes.firstOrNull { it.kind == RouteKind.SPEAKER }
        }
        if (target == null) Logbook.bad("sound", "nowhere to go from ${a.route?.kind}, of ${a.routes.joinToString { it.kind.name }}") else setRoute(target)
    }

    fun setSpeaker(on: Boolean) { if (shown.speaker != on) toggleSpeaker() }
    fun useEarpiece() = setSpeaker(false)

    /** Volume key while it rings. */
    fun silence() { RingEffects.silence(Graph.app); service?.let { (it as? InCall)?.hush() } }

    fun playTone(c: Char) { (first(CallPhase.ACTIVE) ?: first(CallPhase.DIALING))?.playDtmfTone(c) }
    fun stopTone() { (first(CallPhase.ACTIVE) ?: first(CallPhase.DIALING))?.stopDtmfTone() }

    fun continuePostDial(proceed: Boolean) {
        val p = _postDial.value ?: return
        _postDial.value = null
        find(p.first)?.postDialContinue(proceed)
    }

    fun pickSim(id: String, handle: PhoneAccountHandle, remember: Boolean) {
        val c = find(id) ?: return
        c.phoneAccountSelected(handle, false)
        val key = PhoneNumbers.key(numberOf(c), Graph.sims.countryIso)
        if (remember && key.isNotEmpty()) Graph.scope.launch { Graph.db.setSimChoice(key, handle.id) }
    }

    fun dismissEnded() {
        main.removeCallbacks(clearEnded)
        clearEnded.run()
    }

    /** The after-call card needs more time than the plain "call ended" text. */
    fun keepEnded() = main.removeCallbacks(clearEnded)

    private const val ENDED_VISIBLE_MS = 2_000L
    private const val HOLD_MS = 4_000L
}
