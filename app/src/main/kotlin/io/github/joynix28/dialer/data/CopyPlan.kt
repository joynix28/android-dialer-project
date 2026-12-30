// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.data

/** Which recordings still have to go to the folder of copies. No Android here: tested by itself. */
object CopyPlan {
    /** One of ours, by the id of its call. @param size 0 when the file is gone or out of reach. */
    data class Local(val id: String, val name: String, val size: Long)
    /** One of the folder. @param size null when the folder does not say, as those of the internet do for a while. */
    data class Remote(val doc: String, val name: String, val size: Long?)

    /** @param stale left there by a copy that was cut short, to be removed before the new one. */
    data class Task(val item: Local, val name: String, val stale: String?)
    data class Plan(val tasks: List<Task>, /** Already there, only not written down. */ val known: List<String>)

    /** @param done the ids of what was copied to the end once: never again, even when its owner removed it from the folder. */
    fun of(local: List<Local>, remote: List<Remote>, done: Set<String>): Plan {
        val there = remote.associateBy { it.name }
        val taken = HashSet<String>()
        val tasks = ArrayList<Task>()
        val known = ArrayList<String>()
        for (l in local) {
            if (l.id in done || l.size <= 0) continue
            // Two calls of the same person in the same minute.
            var name = l.name
            var n = 2
            while (!taken.add(name)) { val dot = l.name.lastIndexOf('.').let { if (it < 0) l.name.length else it }; name = l.name.take(dot) + " (${n++})" + l.name.drop(dot) }
            val r = there[name]
            if (r != null && r.size == l.size) known += l.id else tasks += Task(l, name, r?.doc)
        }
        return Plan(tasks, known)
    }
}
