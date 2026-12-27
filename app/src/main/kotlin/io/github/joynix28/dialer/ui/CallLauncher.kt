// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.FrenchNumbers
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.PhoneNumbers
import io.github.joynix28.dialer.data.Sim
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.telecom.Placer
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.SimDialog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Places calls from any screen, asking only what is still unknown: permission, confirmation, SIM. */
@Stable
class CallLauncher internal constructor(private val ctx: Context, private val scope: CoroutineScope) {
    internal data class Request(val number: String, val sim: Sim?, val video: Boolean)

    internal var confirm by mutableStateOf<Request?>(null)
    internal var pick by mutableStateOf<Pair<Request, List<Sim>>?>(null)
    internal var needPermission by mutableStateOf<Request?>(null)
    /** Waiting for the system permission prompt. */
    internal var asking: Request? = null
    internal var onDone: () -> Unit = {}

    fun call(number: String, sim: Sim? = null, video: Boolean = false) {
        if (number.isBlank()) return
        val r = Request(number, sim, video)
        if (!Placer.isEmergency(number) && (Graph.settings.confirmCall.value || expensive(number))) confirm = r else place(r)
    }

    private fun expensive(number: String): Boolean {
        val iso = Graph.sims.countryIso
        return iso == "FR" && Graph.settings.warnPremium.value && FrenchNumbers.price(PhoneNumbers.national(number, iso))?.expensive == true
    }

    internal fun place(r: Request) {
        scope.launch {
            when (val res = Placer.place(ctx, r.number, r.sim?.handle, r.video)) {
                Placer.Result.Done -> onDone()
                Placer.Result.NoPermission -> needPermission = r
                Placer.Result.Invalid -> onDone()
                is Placer.Result.PickSim -> pick = r to res.sims
            }
        }
    }

    internal fun picked(r: Request, sim: Sim, remember: Boolean) {
        pick = null
        scope.launch {
            if (remember) Graph.db.setSimChoice(PhoneNumbers.key(r.number, Graph.sims.countryIso), sim.id)
            place(r.copy(sim = sim))
        }
    }
}

val LocalCaller = staticCompositionLocalOf<CallLauncher> { error("CallHost missing") }

/** Hosts the dialogs of [CallLauncher]. One per window. */
@Composable
fun CallHost(onDone: () -> Unit = {}, onCancel: () -> Unit = {}, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = remember(ctx, scope) { CallLauncher(ctx, scope) }
    launcher.onDone = onDone
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val r = launcher.asking
        launcher.asking = null
        if (r != null && Health.granted(ctx, android.Manifest.permission.CALL_PHONE)) launcher.place(r) else onCancel()
    }
    CompositionLocalProvider(LocalCaller provides launcher, content = content)

    launcher.confirm?.let { r ->
        ConfirmDialog(
            title = stringResource(R.string.confirm_call_title), text = listOfNotNull(Labels.number(r.number), Labels.special(ctx, r.number)).joinToString("\n"), confirm = stringResource(R.string.call),
            onDismiss = { launcher.confirm = null; onCancel() }, onConfirm = { launcher.confirm = null; launcher.place(r) },
        )
    }
    launcher.pick?.let { (r, sims) ->
        SimDialog(sims, onDismiss = { launcher.pick = null; onCancel() }) { sim, remember -> launcher.picked(r, sim, remember) }
    }
    launcher.needPermission?.let { r ->
        ConfirmDialog(
            title = stringResource(R.string.permission_call_title), text = stringResource(R.string.permission_call_text),
            confirm = stringResource(R.string.allow),
            onDismiss = { launcher.needPermission = null; onCancel() },
            onConfirm = {
                launcher.needPermission = null
                launcher.asking = r
                ask.launch(arrayOf(android.Manifest.permission.CALL_PHONE, android.Manifest.permission.READ_PHONE_STATE))
            },
        )
    }
}

// --- Plain intents used by several screens

fun Context.open(i: Intent) {
    try {
        startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        toast(R.string.no_app)
    } catch (_: SecurityException) {
        toast(R.string.no_app)
    }
}

fun Context.toast(id: Int) = Toast.makeText(this, id, Toast.LENGTH_SHORT).show()
fun Context.toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

fun Context.sendMessage(number: String, body: String? = null) {
    val i = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))
    if (body != null) i.putExtra("sms_body", body)
    open(i)
}

fun Context.copy(text: String) {
    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("", text))
    // Android 13 shows its own confirmation.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) toast(R.string.copied)
}
