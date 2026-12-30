// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.telecom

import android.telecom.PhoneAccountHandle
import io.github.joynix28.dialer.core.LockInfo
import io.github.joynix28.dialer.data.Caller
import io.github.joynix28.dialer.spam.SpamVerdict

enum class CallPhase {
    PICK_SIM, RINGING, DIALING, ACTIVE,
    /** The switchboard has the caller, see desk/Desk.kt: the user may come in at any moment, and has nothing to do. */
    DESK, HOLDING, ENDING, ENDED;
    val live: Boolean get() = this != ENDING && this != ENDED
}

data class UiCall(
    val id: String,
    val phase: CallPhase,
    /** Empty when hidden. */
    val number: String,
    val hidden: Boolean,
    val incoming: Boolean,
    val caller: Caller?,
    /** Name sent by the network (CNAP), when the number is not a contact. */
    val networkName: String?,
    val verdict: SpamVerdict?,
    val simId: String?,
    /** Wall clock, 0 before the call is answered. */
    val connectedAt: Long,
    val conference: Boolean = false,
    val children: List<UiCall> = emptyList(),
    val canHold: Boolean = false,
    val canMerge: Boolean = false,
    val canSwapConference: Boolean = false,
    val canSplit: Boolean = false,
    val canReplyByText: Boolean = false,
    val canMute: Boolean = true,
    val video: Boolean = false,
    val hd: Boolean = false,
    val wifi: Boolean = false,
    val emergency: Boolean = false,
    val endReason: String? = null,
    val missed: Boolean = false,
    val simChoices: List<PhoneAccountHandle> = emptyList(),
    /** Answered as far as the network knows, whatever [phase] tells the screens. */
    val connected: Boolean = false,
    /** Greeted by the switchboard before the phone rang. */
    val greeted: Boolean = false,
) {
    val name: String? get() = caller?.name ?: networkName

    /** The same call with only what a locked screen may show. For display only: the number is needed to act. */
    fun discreet(info: LockInfo, placeholder: String): UiCall = when (info) {
        LockInfo.ALL -> this
        LockInfo.NAME -> if (name == null) copy(caller = null, networkName = placeholder, number = "", hidden = false) else copy(caller = caller?.copy(label = ""), number = "", hidden = false)
        LockInfo.NOTHING -> copy(caller = null, networkName = placeholder, number = "", hidden = false)
    }
}

enum class RouteKind { EARPIECE, SPEAKER, WIRED, BLUETOOTH, CAR, HEARING, STREAMING, UNKNOWN }

data class AudioRoute(val kind: RouteKind, val name: String, val key: String)

data class AudioUi(
    val muted: Boolean = false,
    val route: AudioRoute? = null,
    val routes: List<AudioRoute> = emptyList(),
) {
    val speaker: Boolean get() = route?.kind == RouteKind.SPEAKER
}

data class CallsUi(
    val calls: List<UiCall> = emptyList(),
    val audio: AudioUi = AudioUi(),
    val canAdd: Boolean = true,
    /** Kept a moment after the last call so the screen can say how it ended. */
    val ended: UiCall? = null,
) {
    /** The call the screen is about: ringing first, then the one being heard. */
    val primary: UiCall? get() = calls.minByOrNull {
        when (it.phase) {
            CallPhase.PICK_SIM -> 0
            CallPhase.RINGING -> 1
            CallPhase.DIALING -> 2
            CallPhase.ACTIVE -> 3
            CallPhase.DESK -> 4
            CallPhase.HOLDING -> 5
            CallPhase.ENDING -> 6
            CallPhase.ENDED -> 7
        }
    }
    val ringing: UiCall? get() = calls.firstOrNull { it.phase == CallPhase.RINGING }
    /** The conversation in progress behind a second incoming call or beside another line. */
    val background: UiCall? get() = primary?.let { p -> calls.firstOrNull { it.id != p.id && it.phase.live } }
    val inCall: Boolean get() = calls.any { it.phase.live }
}
