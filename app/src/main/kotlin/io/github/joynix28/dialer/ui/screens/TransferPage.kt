// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.Manifest
import android.accounts.Account
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.NameOrder
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.system.Net
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.IconTile
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.open
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everybody in, everybody out. [file]: a .vcf opened from another app. */
@Composable
fun TransferPage(file: String, nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val resumed = rememberResumeCount()
    var version by remember { mutableIntStateOf(0) }
    val state by produceState<Pair<List<Account>, Int>?>(null, resumed, version) { value = withContext(Dispatchers.IO) { Graph.transfer.google() to Graph.transfer.count() } }
    val google = state?.first.orEmpty()
    val people = state?.second ?: 0
    var busy by remember { mutableStateOf<Int?>(null) }
    var bringing by remember { mutableStateOf(false) }
    var result by rememberSaveable { mutableStateOf("") }
    var opened by rememberSaveable { mutableStateOf(file) }
    val ask = rememberPermissionRequest { version++ }

    fun many(id: Int, n: Int) = ctx.resources.getQuantityString(id, n, n)
    fun work(label: Int, block: suspend () -> String) {
        if (busy != null) return
        busy = label
        scope.launch {
            val text = runCatching { block() }.getOrElse { ctx.getString(R.string.save_failed) }
            busy = null
            version++
            messages.show(text)
        }
    }
    suspend fun read(u: Uri): String {
        val r = Graph.transfer.import(u)
        return many(R.plurals.imported_n, r.added) + if (r.added < r.total) ". " + ctx.getString(R.string.contact_refused, Graph.contacts.refusal) else ""
    }
    fun bring() {
        // Android does it, but because this app asked.
        if (bringing || Net.missing()) return
        bringing = true
        result = ""
        scope.launch {
            withContext(Dispatchers.IO) { Graph.transfer.bring(google) }
            // Android gives no result: watch the requests until they leave the queue.
            delay(2_000)
            var left = 90
            while (left-- > 0 && withContext(Dispatchers.IO) { Graph.transfer.busy(google) }) { version++; delay(1_000) }
            val n = withContext(Dispatchers.IO) { Graph.transfer.count() }
            result = ctx.getString(R.string.google_all_done, google.size, n)
            bringing = false
            version++
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-vcard")) { u: Uri? ->
        if (u != null) work(R.string.vcf_all) { many(R.plurals.exported_n, Graph.transfer.export(u)) }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? -> if (u != null) work(R.string.import_vcf) { read(u) } }

    Page(stringResource(R.string.contacts_io), onBack = nav::back) { p ->
        GroupColumn(p) {
            if (!Graph.contacts.canRead) {
                Group {
                    NavRow(stringResource(R.string.contacts_locked_title), stringResource(R.string.contacts_locked_text), R.drawable.ic_lock, danger = true) {
                        ask(listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS))
                    }
                }
                return@GroupColumn
            }
            val only by produceState(0, version, resumed) { value = withContext(Dispatchers.IO) { Graph.transfer.onlyGoogle() } }
            var step by remember { mutableStateOf("") }
            var askCopy by remember { mutableStateOf(false) }
            if (google.isNotEmpty()) Action(
                R.drawable.ic_phone_device, Hue.keypad, R.string.copy_phone,
                if (busy == R.string.copy_phone) step else if (only == 0) stringResource(R.string.copy_phone_none) else pluralStringResource(R.plurals.copy_phone_n, only, only), busy == R.string.copy_phone,
            ) { Button(enabled = busy == null && only > 0, onClick = { askCopy = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.copy_phone_go)) } }
            val card by produceState(0, version, resumed) { value = withContext(Dispatchers.IO) { Graph.transfer.onSim().size } }
            if (card > 0 || busy == R.string.sim_people) Action(R.drawable.ic_sim_card, Hue.network, R.string.sim_people, pluralStringResource(R.plurals.sim_people_n, card, card), busy == R.string.sim_people) {
                Button(enabled = busy == null, onClick = { work(R.string.sim_people) { many(R.plurals.imported_n, Graph.transfer.fromSim()) } }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.sim_people_go)) }
            }
            if (askCopy) ConfirmDialog(stringResource(R.string.copy_phone), stringResource(R.string.copy_phone_text), stringResource(R.string.copy_phone_go), onDismiss = { askCopy = false }) {
                askCopy = false
                work(R.string.copy_phone) {
                    val r = Graph.transfer.copyToPhone { i, n -> step = "$i / $n" }
                    if (r.added == 0 && r.refused > 0) ctx.getString(R.string.copy_phone_refused) else many(R.plurals.copied_n, r.added)
                }
            }
            Group {
                NavRow(stringResource(R.string.twins), stringResource(R.string.twins_short), R.drawable.ic_call_merge) { nav.open(Dest.TWINS) }
                ChoiceRow(stringResource(R.string.name_sort), Graph.settings.nameSort, listOf(NameOrder.FIRST to stringResource(R.string.name_first), NameOrder.LAST to stringResource(R.string.name_last)), null, R.drawable.ic_sort)
                ChoiceRow(stringResource(R.string.name_shown), Graph.settings.nameShown, listOf(NameOrder.FIRST to stringResource(R.string.name_first), NameOrder.LAST to stringResource(R.string.name_last)), null, R.drawable.ic_person)
            }
            Action(
                R.drawable.ic_cloud, Hue.contacts, R.string.google_all,
                when {
                    bringing -> stringResource(R.string.google_all_wait) + "\n" + pluralStringResource(R.plurals.contacts_n, people, people)
                    result.isNotEmpty() -> result
                    state != null && google.isEmpty() -> stringResource(R.string.google_all_none)
                    else -> stringResource(R.string.google_all_text)
                },
                bringing,
            ) {
                if (state != null && google.isEmpty()) Button(onClick = { ctx.open(Graph.transfer.addAccount()) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.google_all_add)) }
                else Button(enabled = !bringing && google.isNotEmpty(), onClick = ::bring, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.google_all_go)) }
            }
            Action(
                R.drawable.ic_download, Hue.keypad, R.string.vcf_all,
                if (busy == R.string.vcf_all) stringResource(R.string.vcf_all_wait) else pluralStringResource(R.plurals.contacts_n, people, people) + ". " + stringResource(R.string.export_vcf_text), busy == R.string.vcf_all,
            ) {
                Button(enabled = busy == null && people > 0, onClick = { export.launch("contacts-${LocalDate.now()}.vcf") }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.save)) }
                FilledTonalButton(enabled = busy == null && people > 0, modifier = Modifier.heightIn(min = 48.dp), onClick = {
                    work(R.string.vcf_all) {
                        val f = File(ctx.cacheDir, "share").apply { mkdirs() }.resolve("contacts.vcf")
                        val n = Graph.transfer.export(Uri.fromFile(f))
                        val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                        ctx.open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/x-vcard").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
                        many(R.plurals.exported_n, n)
                    }
                }) { Text(stringResource(R.string.share)) }
            }
            Group {
                NavRow(stringResource(R.string.import_vcf), stringResource(R.string.import_vcf_text), R.drawable.ic_contact_page, enabled = busy == null, chevron = false) {
                    if (Health.granted(ctx, Manifest.permission.WRITE_CONTACTS)) load.launch(arrayOf("text/x-vcard", "text/vcard", "text/directory", "application/octet-stream"))
                    else ask(listOf(Manifest.permission.WRITE_CONTACTS))
                }
                if (busy == R.string.import_vcf) Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Text(stringResource(R.string.import_vcf), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
    if (opened.isNotBlank() && Graph.contacts.canRead) ConfirmDialog(stringResource(R.string.import_vcf), stringResource(R.string.import_ask), stringResource(R.string.save), onDismiss = { opened = "" }) {
        val u = Uri.parse(opened)
        opened = ""
        work(R.string.import_vcf) { read(u) }
    }
}

/** One thing to do, said large, with its state and its button. */
@Composable
private fun Action(icon: Int, color: Color, title: Int, text: String, busy: Boolean, buttons: @Composable () -> Unit) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                IconTile(icon, color, 48.dp)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp).semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { buttons() }
        }
    }
}
