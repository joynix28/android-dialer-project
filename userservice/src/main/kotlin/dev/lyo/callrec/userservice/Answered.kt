// SPDX-License-Identifier: GPL-3.0-or-later
package dev.lyo.callrec.userservice

import java.util.concurrent.TimeUnit

/** Whether somebody answered an ordinary call. Android tells its own parts only, and the shell, which may read what it writes down. */
internal object Answered {
    private val state = Regex("^\\s*mForegroundCallState=(-?\\d+)|^\\s*mPreciseCallState=.*Foreground call state: (-?\\d+)")

    /** 2 answered, 1 not yet, 0 no call, -1 unknown. */
    fun now(): Int = runCatching {
        val p = ProcessBuilder("dumpsys", "-t", "2", "telephony.registry").redirectErrorStream(true).start()
        val said = p.inputStream.bufferedReader().useLines { l -> l.mapNotNull { x -> state.find(x)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toIntOrNull() }.toList() }
        if (!p.waitFor(1, TimeUnit.SECONDS)) p.destroy()
        read(said)
    }.getOrDefault(-1)

    /** One line for each SIM. Android's PreciseCallState: 1 active, 2 on hold, 3 dialling, 4 ringing over there. */
    fun read(said: List<Int>): Int = when { said.isEmpty() -> -1; 1 in said || 2 in said -> 2; said.any { it == 3 || it == 4 } -> 1; else -> 0 }
}
