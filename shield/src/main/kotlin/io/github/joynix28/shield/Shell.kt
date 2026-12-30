// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.shield

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import dev.lyo.callrec.aidl.IRecorderService
import dev.lyo.callrec.userservice.RecorderService
import io.github.joynix28.dialer.core.Journal
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

/** The part that Shizuku runs. The very same as that of the phone app, for this one alone. */
object Shell {
    enum class State { MISSING, STOPPED, NOT_ALLOWED, READY }

    const val PACKAGE = "moe.shizuku.privileged.api"
    private val service = MutableStateFlow<IRecorderService?>(null)

    private val link = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, b: IBinder?) { if (b?.pingBinder() == true) { Journal.add("shizuku", "there"); service.value = IRecorderService.Stub.asInterface(b) } }
        override fun onServiceDisconnected(name: ComponentName) { Journal.add("shizuku", "gone"); service.value = null }
    }

    private fun args(ctx: Context) = Shizuku.UserServiceArgs(ComponentName(ctx.packageName, RecorderService::class.java.name)).daemon(false).processNameSuffix("shield").debuggable(BuildConfig.DEBUG).version(dev.lyo.callrec.userservice.BuildConfig.VERSION_CODE_USERSERVICE).tag("shield")

    fun state(ctx: Context): State = when {
        !runCatching { Shizuku.pingBinder() }.getOrDefault(false) -> if (runCatching { ctx.packageManager.getPackageInfo(PACKAGE, 0) }.isSuccess) State.STOPPED else State.MISSING
        runCatching { Shizuku.checkSelfPermission() }.getOrNull() != PackageManager.PERMISSION_GRANTED -> State.NOT_ALLOWED
        else -> State.READY
    }

    fun ask() { runCatching { Shizuku.requestPermission(1) } }

    /** @return null when it does not come. */
    suspend fun get(ctx: Context): IRecorderService? {
        service.value?.takeIf { it.asBinder().pingBinder() }?.let { return it }
        service.value = null
        // Shizuku introduces itself a moment after the app starts.
        for (i in 0 until 20) { if (state(ctx) == State.READY) break; delay(150) }
        if (state(ctx) != State.READY) return null
        runCatching { Shizuku.bindUserService(args(ctx), link) }.onFailure { Journal.add("shizuku", "${it.javaClass.simpleName} ${it.message}", true); return null }
        return withTimeoutOrNull(10_000) { service.first { it != null } }
    }

    fun close(ctx: Context) { runCatching { Shizuku.unbindUserService(args(ctx), link, true) }; service.value = null }
}
