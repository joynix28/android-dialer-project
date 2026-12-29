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
    }

    private val main = Handler(Looper.getMainLooper())
    private val tracked = LinkedHashMap<Call, Track>()
    private var nextId = 1
    private var service: InCallService? = null
    private var audio = AudioUi()
    private var canAdd = true
    private var endpoints: List<CallEndpoint> = emptyList()
    private var recordedId: String? = null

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
        service = null
        tracked.keys.forEach { runCatching { it.unregisterCallback(callback) } }
        tracked.clear()
        audio = AudioUi()
        _postDial.value = null
        stopRecording()
        publish()
    }

    fun add(call: Call) {
        val t = Track((nextId++).toString())
        tracked[call] = t
        call.registerCallback(callback, main)
        main.removeCallbacks(clearEnded)
        t.verdict = Graph.spam.lastVerdict(numberOf(call))
        publish()
        val number = numberOf(call)
        Graph.scope.launch {
            val caller = Graph.contacts.caller(number)
            withContext(Dispatchers.Main) {
                if (tracked[call] === t) { t.caller = caller; publish() }
            }
        }
    }

    fun remove(call: Call) {
        val t = tracked.remove(call) ?: return
        call.unregisterCallback(callback)
        if (_postDial.value?.first == t.id) _postDial.value = null
        if (recordedId == t.id) stopRecording()
        val gone = toUi(call, t).copy(phase = CallPhase.ENDED)
        publish(if (tracked.isEmpty() && call.parent == null) gone else null)
        if (tracked.isEmpty()) main.postDelayed(clearEnded, ENDED_VISIBLE_MS)
    }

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
        audio = AudioUi(s.isMuted, routes.firstOrNull { it.key == "r${s.route}" }, routes)
        publish()
    }

    // Android 14 replaced the route mask with named endpoints.
    fun onMute(muted: Boolean) { audio = audio.copy(muted = muted); publish() }

    fun onEndpoints(list: List<CallEndpoint>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        endpoints = list
        audio = audio.copy(routes = list.map { route(it) })
        publish()
    }

    fun onEndpoint(e: CallEndpoint) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        audio = audio.copy(route = route(e))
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
        val phase = phaseOf(call)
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
            connectedAt = d.connectTimeMillis,
            conference = conf,
            children = call.children.orEmpty().mapNotNull { c -> tracked[c]?.let { toUi(c, it) } },
            canHold = d.can(Call.Details.CAPABILITY_HOLD) || phase == CallPhase.HOLDING,
            canMerge = d.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) || call.conferenceableCalls.orEmpty().isNotEmpty(),
            canSwapConference = d.can(Call.Details.CAPABILITY_SWAP_CONFERENCE),
            canSplit = d.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE),
            canReplyByText = d.can(Call.Details.CAPABILITY_RESPOND_VIA_TEXT),
            canMute = d.can(Call.Details.CAPABILITY_MUTE) || phase == CallPhase.DIALING,
            video = VideoProfile.isVideo(d.videoState),
            hd = d.hasProperty(Call.Details.PROPERTY_HIGH_DEF_AUDIO),
            wifi = d.hasProperty(Call.Details.PROPERTY_WIFI),
            emergency = d.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL) || Placer.isEmergency(number),
            endReason = cause?.label?.toString()?.takeIf { it.isNotBlank() },
            missed = cause?.code == DisconnectCause.MISSED,
            simChoices = if (phase == CallPhase.PICK_SIM) accountChoices(call) else emptyList(),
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
        _ui.value = CallsUi(list, silent?.let { audio.copy(muted = it) } ?: audio, canAdd, if (list.isEmpty()) ended else null)
        autoRecord(list)
        Graph.assistant.follow(list)
        Graph.text.follow(list)
    }

    // --- Recording

    private fun autoRecord(calls: List<UiCall>) {
        val c = calls.firstOrNull { it.phase == CallPhase.ACTIVE } ?: return
        val t = tracked.values.firstOrNull { it.id == c.id } ?: return
        // The assistant writes everything down by itself.
        if (t.recordingChecked || c.emergency || Graph.assistant.ui.value.active) return
        t.recordingChecked = true
        if (Graph.recorder.shouldRecord(c.number, c.caller != null, Graph.sims.countryIso)) startRecording(c, auto = true)
    }

    private fun startRecording(c: UiCall, auto: Boolean = false) {
        recordedId = c.id
        Graph.recorder.start(RecordedCall(c.number, c.name, c.incoming), auto)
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

    fun answer(id: String? = null) {
        val c = find(id) ?: first(CallPhase.RINGING) ?: return
        c.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun decline(id: String? = null, message: String? = null) {
        val c = find(id) ?: first(CallPhase.RINGING) ?: return
        c.reject(message != null, message)
    }

    fun hangUp(id: String? = null) {
        val c = find(id) ?: _ui.value.primary?.let { find(it.id) } ?: return
        if (phaseOf(c) == CallPhase.RINGING) c.reject(false, null) else c.disconnect()
    }

    fun toggleHold(id: String? = null) {
        val c = find(id) ?: first(CallPhase.ACTIVE) ?: first(CallPhase.HOLDING) ?: return
        if (phaseOf(c) == CallPhase.HOLDING) c.unhold() else c.hold()
    }

    fun swap() {
        val active = first(CallPhase.ACTIVE)
        val held = first(CallPhase.HOLDING)
        when {
            // Telecom holds the active line itself when the other one resumes.
            held != null -> held.unhold()
            active != null && active.details.can(Call.Details.CAPABILITY_SWAP_CONFERENCE) -> active.swapConference()
        }
    }

    fun merge() {
        val c = first(CallPhase.ACTIVE) ?: first(CallPhase.HOLDING) ?: return
        val other = c.conferenceableCalls.orEmpty().firstOrNull()
        if (other != null) c.conference(other)
        else if (c.details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE)) c.mergeConference()
    }

    fun split(id: String) { find(id)?.splitFromConference() }

    /** Not null while a changed voice speaks for the user: the real microphone is shut then, and the mute button is about that voice. Main thread. */
    @Volatile var silent: Boolean? = null
        set(v) { if (field != v) { field = v; publish() } }

    fun setMuted(muted: Boolean) { if (silent != null) silent = muted else service?.setMuted(muted) }

    fun setRoute(route: AudioRoute) {
        val s = service ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val e = endpoints.firstOrNull { it.identifier.toString() == route.key } ?: return
            s.requestCallEndpointChange(e, s.mainExecutor, object : android.os.OutcomeReceiver<Void, android.telecom.CallEndpointException> {
                override fun onResult(result: Void?) = Unit
                override fun onError(error: android.telecom.CallEndpointException) = Unit
            })
        } else {
            @Suppress("DEPRECATION")
            route.key.removePrefix("r").toIntOrNull()?.let { s.setAudioRoute(it) }
        }
    }

    /** One tap: speaker on, or back to the headset if there is one, else the earpiece. */
    fun toggleSpeaker() {
        val a = audio
        val target = if (a.speaker) {
            a.routes.firstOrNull { it.kind == RouteKind.BLUETOOTH || it.kind == RouteKind.CAR || it.kind == RouteKind.HEARING } ?: a.routes.firstOrNull { it.kind == RouteKind.WIRED }
                ?: a.routes.firstOrNull { it.kind == RouteKind.EARPIECE }
        } else {
            a.routes.firstOrNull { it.kind == RouteKind.SPEAKER }
        }
        target?.let { setRoute(it) }
    }

    fun setSpeaker(on: Boolean) { if (audio.speaker != on) toggleSpeaker() }
    fun useEarpiece() { if (audio.speaker) toggleSpeaker() }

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
}
