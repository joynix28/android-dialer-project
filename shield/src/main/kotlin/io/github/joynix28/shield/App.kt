// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.shield

import android.app.Application
import android.content.Context
import io.github.joynix28.dialer.core.Journal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Journal.open(filesDir)
        Shield.open(this)
        Shield.scope.launch { Renew.daily(this@App) }
    }
}

enum class Step {
    /** Nothing asked for. */ OFF,
    /** Nobody starts the privileged part. */ NO_LINK,
    /** Shizuku or the phone app is being asked. */ LINKING,
    WAITING,
    /** Of an ordinary call: nobody has answered yet, nothing is touched. */ RINGING,
    OPENING,
    /** The voice that leaves carries the signal. */ ON,
    /** This phone, or this app, does not let it in: the voice leaves as it is. */ NO_WAY,
    /** An emergency call, or by choice. */ LEFT_ALONE,
}

/**
 * @param app of the call, "" for an ordinary one. @param sure confirmed. @param blind nothing on this phone can confirm it: only the other person.
 * @param why in place of the usual words of this step.
 */
data class Now(val step: Step = Step.OFF, val app: String = "", val sure: Boolean = false, val blind: Boolean = false, val why: Int = 0)

enum class Theme { SYSTEM, LIGHT, DARK }
enum class Tint(val light: Long, val dark: Long) { GREEN(0xFF128A48, 0xFF6EDB98), BLUE(0xFF0B6BB8, 0xFF8CC8FF), VIOLET(0xFF6B4FD0, 0xFFC9B8FF), ROSE(0xFFBE2F6E, 0xFFFFB0CB) }

/** What the user wants, what is happening, and the scope all of it runs in. */
object Shield {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val now = MutableStateFlow(Now())
    val on = MutableStateFlow(false)
    /** Every call; else only the next one, then it goes off. */
    val auto = MutableStateFlow(true)
    val way = MutableStateFlow(Way.AUTO)
    val strong = MutableStateFlow(false)
    /** During an ordinary call this phone goes on playing the other person at the ear by itself: played from here too, they are heard twice. */
    val native = MutableStateFlow(false)
    /** On the loudspeaker too. */
    val nativeLoud = MutableStateFlow(false)
    val theme = MutableStateFlow(Theme.SYSTEM)
    val tint = MutableStateFlow(Tint.GREEN)
    /** The refusal said aloud, see Spoken. */
    val say = MutableStateFlow(false)
    val law = MutableStateFlow(true)
    val tongue = MutableStateFlow(Tongue.FR)
    /** The user's own sentence, in place of ours. */
    val own = MutableStateFlow("")
    private lateinit var store: android.content.SharedPreferences

    fun open(ctx: Context) {
        store = ctx.getSharedPreferences("shield", Context.MODE_PRIVATE)
        on.value = store.getBoolean("on", false); auto.value = store.getBoolean("auto", true); strong.value = store.getBoolean("strong", false)
        say.value = store.getBoolean("say", false); law.value = store.getBoolean("law", true); own.value = store.getString("own", "").orEmpty()
        // Known of these, as in the phone app; the others can say so during a call.
        native.value = store.getBoolean("native", android.os.Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")); nativeLoud.value = store.getBoolean("native_loud", false)
        val here = java.util.Locale.getDefault().language
        tongue.value = of("tongue", Tongue.entries.firstOrNull { it.tag.substringBefore('-') == here } ?: Tongue.EN)
        way.value = of("way", Way.AUTO); theme.value = of("theme", Theme.SYSTEM); tint.value = of("tint", Tint.GREEN)
    }

    private inline fun <reified E : Enum<E>> of(key: String, d: E): E = store.getString(key, null)?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: d

    fun turn(ctx: Context, v: Boolean) { store.edit().putBoolean("on", v).apply(); on.value = v; if (v) Guard.start(ctx) else Guard.stop(ctx); Button.refresh(ctx) }
    fun auto(v: Boolean) { store.edit().putBoolean("auto", v).apply(); auto.value = v }
    fun strong(v: Boolean) { store.edit().putBoolean("strong", v).apply(); strong.value = v }
    fun native(v: Boolean) { store.edit().putBoolean("native", v).apply(); native.value = v }
    fun nativeLoud(v: Boolean) { store.edit().putBoolean("native_loud", v).apply(); nativeLoud.value = v }
    fun say(v: Boolean) { store.edit().putBoolean("say", v).apply(); say.value = v }
    fun law(v: Boolean) { store.edit().putBoolean("law", v).apply(); law.value = v }
    fun tongue(v: Tongue) { store.edit().putString("tongue", v.name).apply(); tongue.value = v }
    fun own(v: String) { store.edit().putString("own", v.take(300)).apply(); own.value = v.take(300) }
    fun theme(v: Theme) { store.edit().putString("theme", v.name).apply(); theme.value = v }
    fun tint(v: Tint) { store.edit().putString("tint", v.name).apply(); tint.value = v }
    fun way(ctx: Context, v: Way) { store.edit().putString("way", v.name).apply(); way.value = v; scope.launch(Dispatchers.IO) { Shell.close(ctx); Guard.again(ctx) } }

    /** Between this app and its privileged part. */
    val word: String get() = store.getString("word", null) ?: (java.util.UUID.randomUUID().toString() + java.util.UUID.randomUUID()).also { store.edit().putString("word", it).commit() }

    /** The way into an ordinary call that was good, and through which microphone. */
    var good: Pair<Int, String>?
        get() = store.getString("good", null)?.split('|')?.let { (it[0].toIntOrNull() ?: return null) to it.getOrElse(1) { "" } }
        set(v) { store.edit().putString("good", v?.let { "${it.first}|${it.second}" }).apply() }
    /** What this phone answered to, and has to be asked again after an update of it or of this app. */
    private val here get() = "${BuildConfig.VERSION_CODE}/${android.os.Build.VERSION.INCREMENTAL}"
    /** Ways into an ordinary call that lead nowhere on this phone: not tried again at the expense of the user's voice. */
    var bad: Set<Int>
        get() = store.getString("bad", null)?.split('|')?.takeIf { it[0] == here }?.drop(1)?.mapNotNull { it.toIntOrNull() }?.toSet().orEmpty()
        set(v) { store.edit().putString("bad", (listOf(here) + v).joinToString("|")).apply() }
    /** In an ordinary call the other person could not hear the user: nothing begins by itself any more, until it is asked for or something was updated. */
    fun unheard(ctx: Context): Boolean = store.getString("unheard", null) == both(ctx)
    fun unheard(ctx: Context, v: Boolean) { if (v != unheard(ctx)) store.edit().putString("unheard", if (v) both(ctx) else null).apply() }
    private fun both(ctx: Context) = "$here/${Shell.phoneVersion(ctx)}"
    /** Calls in a row where the good way was refused. */
    var failed: Int
        get() = store.getInt("failed", 0)
        set(v) { store.edit().putInt("failed", v).apply() }
    var looked: Long
        get() = store.getLong("looked", 0)
        set(v) { store.edit().putLong("looked", v).apply() }
}
