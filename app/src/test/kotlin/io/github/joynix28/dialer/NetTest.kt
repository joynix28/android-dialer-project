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
        val doors = Regex("""openConnection\(|openStream\(|\.createSocket\(|\bSocket\(|DownloadManager|WebView\(|DatagramSocket|SocketChannel|AdbConnection\.Builder\(|URL\([^)]*\)\.read""")
        val found = files().filter { f -> f.readLines().any { l -> doors.containsMatchIn(l.substringBefore("//")) } }.map { it.name }.toSortedSet()
        // WebSocket opens one, and only Engines asks it to, after Net.
        // The two others talk to the phone itself, for the privileged service: see below.
        assertEquals(sortedSetOf("AdbLine.kt", "Net.kt", "OwnLink.kt", "WebSocket.kt"), found)
    }

    @Test fun linkStaysInThePhone() {
        assumeTrue(main != null)
        val f = files().first { it.name == "OwnLink.kt" }.readText()
        Regex("""InetSocketAddress\(([^,]+),""").findAll(f).forEach { assertEquals("\"127.0.0.1\"", it.groupValues[1]) }
        // And so does the debugging, for the key as for the commands.
        val adb = listOf("AdbLine.kt" to """AdbConnection\.Builder\(([^,]+),""", "AdbManager.kt" to """\bpair\(([^,]+),""")
        adb.forEach { (name, door) -> assertEquals(listOf("AdbDiscovery.LOOPBACK"), Regex(door).findAll(files().first { it.name == name }.readText()).map { it.groupValues[1] }.toList()) }
        assertTrue("const val LOOPBACK = \"127.0.0.1\"" in files().first { it.name == "AdbDiscovery.kt" }.readText())
    }

    @Test fun webSocketsAskFirst() {
        assumeTrue(main != null)
        val users = files().filter { it.name != "WebSocket.kt" && "WebSocket.connect(" in it.readText() }.toList()
        assertTrue(users.isNotEmpty())
        users.forEach { f -> f.readLines().withIndex().filter { "WebSocket.connect(" in it.value }.forEach { (i, _) -> assertTrue("${f.name}:${i + 1}", f.readLines().subList(maxOf(0, i - 3), i + 1).any { "Net.check()" in it }) } }
    }
}
