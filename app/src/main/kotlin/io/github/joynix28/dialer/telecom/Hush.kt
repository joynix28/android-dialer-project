// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.telecom

import android.content.Context
import android.media.AudioManager
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.core.Logbook

/**
 * The call's own volume at its lowest while something else than the user holds the line: whatever the phone still lets
 * through stays inaudible. The volume to give back is written down first, in case the app is stopped in the meantime.
 */
internal object Hush {
    fun set(ctx: Context, on: Boolean) {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        val held = Graph.settings.heldVolume
        runCatching {
            if (on) {
                if (held.value < 0) held.value = am.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
                am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, am.getStreamMinVolume(AudioManager.STREAM_VOICE_CALL), 0)
            } else if (held.value >= 0) {
                am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, held.value, 0)
                held.value = -1
            } else return
            Logbook.add("sound", "call volume ${if (on) "turned down" else "given back"}: now ${am.getStreamVolume(AudioManager.STREAM_VOICE_CALL)} of ${am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)}")
        }
    }

    /** At start. */
    fun recover(ctx: Context) { if (Graph.settings.heldVolume.value >= 0 && !Graph.assistant.ui.value.active && !Graph.desk.active && !Graph.holdLine.active) set(ctx, false) }
}
