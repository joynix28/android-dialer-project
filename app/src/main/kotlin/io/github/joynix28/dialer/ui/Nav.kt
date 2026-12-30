// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import io.github.joynix28.dialer.core.Logbook

enum class Tab { PHONE, CONTACTS, FAVOURITES, MORE }

/** Pages opened above a tab. [Dest] names are saved: renaming one only loses the back stack. */
enum class Dest {
    CONTACT, NUMBER, EDIT_CONTACT, PICK_CONTACT, HISTORY, RECORDINGS, PROTECTION, RULES, LISTS, FILTERED, HEALTH, NETWORK, CODES,
    SET_LOOK, SET_KEYPAD, SET_CALLS, SET_RECORDING, SET_ADB, SET_BACKUP, ABOUT, SPEED_DIAL,
    TRANSFER, SET_RING, SET_REPLIES, SET_AI, SET_ASSISTANT, SET_TEXT, LANGUAGES, DEMO, SUMMARY, TESTS, DEAD, WIDGETS, TWINS, SHIZUKU, CONSOLE, LOGS, EASE, ICON_STUDIO, UPDATES, VOICE_LAB,
    DESK, DESK_PLAN, DESK_NUMBERS, DESK_TRY, DESK_STEP, DESK_SOUND, DESK_VOICE, SET_HOLD, MESSAGES, SET_APPS, SET_COPY, SET_EAR,
}

data class Route(val dest: Dest, val arg: String = "")

/** Small back stack: survives rotation and process death, no navigation library. */
@Stable
class Navigator(initial: List<Route> = emptyList()) {
    private val stack: SnapshotStateList<Route> = mutableStateListOf<Route>().apply { addAll(initial) }
    val current: Route? get() = stack.lastOrNull()
    val depth: Int get() = stack.size

    /** One visit of a page: the same contact opened twice keeps two scroll positions. */
    data class Entry(val depth: Int, val route: Route) { val key: String get() = "$depth/${route.dest}/${route.arg}" }
    /** Null when the tabs are in front. */
    val entry: Entry? get() = stack.lastOrNull()?.let { Entry(stack.size, it) }
    val previous: Entry? get() = stack.getOrNull(stack.size - 2)?.let { Entry(stack.size - 1, it) }

    fun holds(key: String): Boolean = stack.withIndex().any { (i, r) -> Entry(i + 1, r).key == key }

    fun open(dest: Dest, arg: Any = "") {
        val r = Route(dest, arg.toString())
        if (stack.lastOrNull() != r) { stack.add(r); Logbook.add("screen", "$dest, ${stack.size} deep") }
    }

    /** Swaps the current page, e.g. "new contact" for the contact just created. */
    fun replace(dest: Dest, arg: Any = "") {
        if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        open(dest, arg)
    }

    /** From a list: the detail pane shows one item at a time. */
    fun show(dest: Dest, arg: Any = "") {
        stack.clear()
        open(dest, arg)
    }

    fun back() { if (stack.isNotEmpty()) { stack.removeAt(stack.lastIndex); Logbook.add("screen", "back to ${stack.lastOrNull()?.dest ?: "the tabs"}") } }
    fun home() = stack.clear()

    companion object {
        private const val SEP = '\u001F'
        val saver: Saver<Navigator, Any> = Saver(
            save = { n -> ArrayList(n.stack.map { it.dest.name + SEP + it.arg }) },
            restore = { saved ->
                Navigator(
                    (saved as List<*>).mapNotNull { s ->
                        val (d, a) = (s as String).split(SEP, limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
                        Dest.entries.firstOrNull { it.name == d }?.let { Route(it, a) }
                    },
                )
            },
        )
    }
}

@Composable
fun rememberNavigator(): Navigator = rememberSaveable(saver = Navigator.saver) { Navigator() }
