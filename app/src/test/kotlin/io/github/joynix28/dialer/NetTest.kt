// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** "Do not use the internet" is a promise: this reads the sources, and fails when something opens a door of its own. */
class NetTest {
    private val main = listOf("src/main/kotlin", "app/src/main/kotlin").map(::File).firstOrNull { it.isDirectory }

    private fun files() = main!!.walk().filter { it.extension == "kt" }

    @Test fun oneDoorOnly() {
        assumeTrue(main != null)
        val doors = Regex("""openConnection\(|openStream\(|\.createSocket\(|\bSocket\(|DownloadManager|WebView\(|DatagramSocket|SocketChannel|URL\([^)]*\)\.read""")
        val found = files().filter { f -> f.readLines().any { l -> doors.containsMatchIn(l.substringBefore("//")) } }.map { it.name }.toSortedSet()
        // WebSocket opens one, and only Engines asks it to, after Net.
        // The two others talk to the phone itself, for the recorder: see below.
        assertEquals(sortedSetOf("AdbManager.kt", "AdbRecorderService.kt", "Net.kt", "WebSocket.kt"), found)
    }

    @Test fun recorderStaysInThePhone() {
        assumeTrue(main != null)
        val f = files().first { it.name == "AdbRecorderService.kt" }.readText()
        Regex("""InetSocketAddress\(([^,]+),""").findAll(f).forEach { assertEquals("\"127.0.0.1\"", it.groupValues[1]) }
    }

    @Test fun webSocketsAskFirst() {
        assumeTrue(main != null)
        val users = files().filter { it.name != "WebSocket.kt" && "WebSocket.connect(" in it.readText() }.toList()
        assertTrue(users.isNotEmpty())
        users.forEach { f -> f.readLines().withIndex().filter { "WebSocket.connect(" in it.value }.forEach { (i, _) -> assertTrue("${f.name}:${i + 1}", f.readLines().subList(maxOf(0, i - 3), i + 1).any { "Net.check()" in it }) } }
    }
}
