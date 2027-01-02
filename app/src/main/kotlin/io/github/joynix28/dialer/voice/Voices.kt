// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.voice

import android.content.Context
import android.os.Build
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.system.Net
import java.io.File
import java.io.FilterInputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** @param pitch semitones that suit this voice, as chosen in VoiceMaude. */
internal data class Voice(val id: String, val label: String, val speaker: Int, val pitch: Int)

internal val VOICES = listOf(
    Voice("skye", "Skye", 10, 7), Voice("lina", "Lina", 3, 6), Voice("zoe", "Zoé", 14, 6), Voice("maelle", "Maëlle", 4, 5), Voice("siwis", "Siwis", 9, 5),
    Voice("quinn", "Quinn", 7, 5), Voice("solara", "Solara", 11, 4), Voice("tom", "Tom", 12, 0), Voice("axel", "Axel", 0, -1), Voice("harper", "Harper", 1, -1),
    Voice("malo", "Malo", 5, -2), Voice("justus", "Justus", 2, -3), Voice("tristan", "Tristan", 13, -4), Voice("noe", "Noé", 6, -5), Voice("sebastien", "Sébastien", 8, -6),
)

/** What was chosen, and the files of the voices. They are not in the APK: fetched once, when asked, from where Voracle publishes them. */
internal class Voices(private val ctx: Context) {
    private val sp = ctx.getSharedPreferences("voice_lab", Context.MODE_PRIVATE)
    private val _picked = MutableStateFlow(sp.getString("voice", null)?.let { id -> VOICES.firstOrNull { it.id == id } } ?: VOICES.first())
    val picked: StateFlow<Voice> = _picked
    private val _shift = MutableStateFlow(sp.getInt("shift", 0))
    /** The user's own correction, on top of the voice's. */
    val shift: StateFlow<Int> = _shift
    private val _on = MutableStateFlow(sp.getBoolean("on", false))
    /** The button shows in calls. */
    val on: StateFlow<Boolean> = _on
    /** What the other person said they hear alone: way into the call, then the ear used. Empty: not found yet. */
    var good: Pair<Int, String>?
        get() = sp.getString("good", null)?.split(' ')?.takeIf { it.size == 2 }?.let { l -> l[0].toIntOrNull()?.let { it to l[1] } }
        set(v) = sp.edit().putString("good", v?.let { "${it.first} ${it.second}" }).apply()

    /** The last pair that opened: tried first, it saves the search. */
    var last: Pair<Int, String>?
        get() = sp.getString("last", null)?.split(' ')?.takeIf { it.size == 2 }?.let { l -> l[0].toIntOrNull()?.let { it to l[1] } }
        set(v) = sp.edit().putString("last", v?.let { "${it.first} ${it.second}" }).apply()

    /**
     * The phone goes on playing the other person by itself while the line is taken: nothing to play then, or
     * they are heard twice. Xiaomi's do, others fall silent; the user corrects it from the call.
     */
    private val _native = MutableStateFlow(sp.getBoolean("native", Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")))
    val native: StateFlow<Boolean> = _native
    fun native(v: Boolean) { _native.value = v; sp.edit().putBoolean("native", v).apply() }

    /** The same with the loudspeaker on. No phone is expected to: only the owner of the mode of a call moves its sound. */
    var nativeLoud: Boolean
        get() = sp.getBoolean("native_loud", false)
        set(v) { sp.edit().putBoolean("native_loud", v).apply() }

    /** The user hears the other person twice, or not at all. Learnt for the output in use. */
    fun learn(loud: Boolean, twice: Boolean) { if (loud && (native.value || !twice)) nativeLoud = twice else native(twice) }

    /** Ways by which the other person heard nothing of the signed voice: never taken again by itself. Another Android may do better. */
    var unheard: Set<Int>
        get() = sp.getString("unheard", null)?.split(' ')?.takeIf { it[0] == here }?.drop(1)?.mapNotNull { it.toIntOrNull() }?.toSet().orEmpty()
        set(v) = sp.edit().putString("unheard", (listOf(here) + v).joinToString(" ")).apply()
    private fun ways(key: String): Set<Int> = names(key).mapNotNull { it.toIntOrNull() }.toSet()
    private fun names(key: String): Set<String> = sp.getString(key, null)?.split(' ')?.takeIf { it[0] == here }?.drop(1)?.filter { it.isNotEmpty() }?.toSet().orEmpty()
    private fun names(key: String, v: Set<Any>) = sp.edit().putString(key, (listOf<Any>(here) + v).joinToString(" ")).apply()

    /** Ways that leave the microphone to the driver's own switch, and where it was seen to be off the line, see [Witness]. */
    var clear: Set<Int> get() = ways("clear"); set(v) = names("clear", v)
    /** Those that were seen not to do, in three calls: the real microphone stays on the line, and the other person would hear both voices. */
    val leaks: Set<Int> get() = failed().groupBy { it }.filterValues { it.size > 2 }.keys.mapNotNull { it.toIntOrNull() }.toSet()
    private fun failed() = sp.getString("failed", null)?.split(' ')?.takeIf { it[0] == here }?.drop(1).orEmpty()
    /** A way or an ear that did not do this time. @return the third time: it is no chance. */
    fun fail(what: String): Boolean { val l = (failed() + what).takeLast(40); sp.edit().putString("failed", (listOf(here) + l).joinToString(" ")).apply(); return l.count { it == what } > 2 }
    /** The ears that do not hear through the usual mute of a call. */
    var silent: Set<String> get() = names("silent"); set(v) = names("silent", v)
    /** The one that hears while the microphone is open, in a call. */
    var open: String get() = names("open").firstOrNull().orEmpty(); set(v) = names("open", setOf(v))
    private val here get() = Build.VERSION.INCREMENTAL.replace(' ', '_')

    /** The line was taken and not given back yet. Written down: it outlives a crash. */
    var held: Boolean
        get() = sp.getBoolean("held", false)
        set(v) { sp.edit().putBoolean("held", v).commit() }

    fun pick(v: Voice) { _picked.value = v; sp.edit().putString("voice", v.id).apply() }
    fun shift(n: Int) { _shift.value = n.coerceIn(-6, 6); sp.edit().putInt("shift", _shift.value).apply() }
    fun switch(v: Boolean) { _on.value = v; sp.edit().putBoolean("on", v).apply() }
    fun pitch(): Int = (_picked.value.pitch + _shift.value).coerceIn(-12, 12)

    val folder = File(ctx.filesDir, "voices")
    private val _ready = MutableStateFlow(File(folder, DONE).exists())
    val ready: StateFlow<Boolean> = _ready
    private val _progress = MutableStateFlow<Float?>(null)
    /** Null: nothing is being fetched. */
    val progress: StateFlow<Float?> = _progress

    /** @return null when it went well. */
    suspend fun fetch(): String? = withContext(Dispatchers.IO) {
        if (_progress.value != null || _ready.value) return@withContext null
        _progress.value = 0f
        val part = File(ctx.cacheDir, "voices.zip")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            Net.use(PACK) { c ->
            c.connectTimeout = 15_000; c.readTimeout = 30_000
                if (c.responseCode != 200) error("HTTP ${c.responseCode}")
                DigestInputStream(c.inputStream, digest).use { i ->
                    part.outputStream().use { o ->
                        val b = ByteArray(64 * 1024)
                        var got = 0L
                        while (isActive) { val n = i.read(b); if (n < 0) break; o.write(b, 0, n); got += n; if (got > SIZE) error("too large"); _progress.value = got.toFloat() / SIZE }
                    }
                }
            }
            if (digest.digest().joinToString("") { "%02x".format(it) } != SHA) error("not the expected file")
            folder.mkdirs()
            ZipInputStream(part.inputStream().buffered()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    // Known names only: nothing in the archive decides where it is written.
                    val name = e.name.substringAfterLast('/')
                    if (NAMES.matches(name)) File(folder, name).outputStream().use { o -> object : FilterInputStream(z) { override fun close() = Unit }.copyTo(o) }
                }
            }
            val missing = listOf("phone", "pitch", "vocoder-shared-v1").map { "$it.weights" } + VOICES.map { "speaker-${it.speaker}.weights" }
            missing.firstOrNull { !File(folder, it).exists() }?.let { error("missing $it") }
            File(folder, DONE).createNewFile()
            _ready.value = true
            Journal.add("voice", "voices ready")
            null
        } catch (e: CancellationException) { throw e } catch (t: Throwable) {
            Journal.add("voice", "voices: ${t.javaClass.simpleName} ${t.message}")
            t.message ?: t.javaClass.simpleName
        } finally { part.delete(); _progress.value = null }
    }

    fun forget() { folder.listFiles()?.forEach { it.delete() }; _ready.value = false }

    private companion object {
        const val PACK = "https://github.com/fox3000foxy/Voracle/releases/download/models-beatrice-native-v1/Official-Flamingo-Runtime-Pack.zip"
        const val SHA = "a9e1f1ad0d7087c91b48b53c492871a905db9b04de6fa266b7f5bf6857c77b0f"
        const val SIZE = 56_842_426L
        const val DONE = "complete"
        val NAMES = Regex("(phone|pitch|vocoder-shared-v1|speaker-\\d{1,2})\\.weights")
    }
}
