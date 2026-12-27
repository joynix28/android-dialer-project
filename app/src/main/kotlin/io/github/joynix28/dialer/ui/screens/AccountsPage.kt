// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import androidx.compose.runtime.saveable.rememberSaveable
import android.Manifest
import android.accounts.Account
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.data.Accounts
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.GroupColumn
import io.github.joynix28.dialer.ui.components.IconTile
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.RadioRow
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.rememberResumeCount
import io.github.joynix28.dialer.ui.open
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

/** Contacts in the Google account, on the phone, or in a file. [file]: a .vcf opened from another app. */
@Composable
fun AccountsPage(file: String, nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val resumed = rememberResumeCount()
    var version by remember { mutableIntStateOf(0) }
    val places by produceState<List<Accounts.Place>?>(null, resumed, version) { value = Graph.accounts.places() }
    val target by produceState<Account?>(null, places) { value = Graph.accounts.chosen() }
    val google = places.orEmpty().filter { it.google }.mapNotNull { it.account }
    val phone = places.orEmpty().filter { it.account == null }.sumOf { it.count }
    var busy by remember { mutableStateOf<Int?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var askMove by remember { mutableStateOf(false) }
    var opened by rememberSaveable { mutableStateOf(file) }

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
    fun many(id: Int, n: Int) = ctx.resources.getQuantityString(id, n, n)
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { version++ }
    val ask = rememberPermissionRequest { version++ }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-vcard")) { u: Uri? ->
        if (u != null) work(R.string.export_vcf) { many(R.plurals.exported_n, Graph.accounts.export(u)) }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? ->
        if (u != null) work(R.string.import_vcf) { many(R.plurals.imported_n, Graph.accounts.import(u)) }
    }
    LaunchedEffect(syncing) {
        if (!syncing) return@LaunchedEffect
        // Android gives no result: watch the request until it leaves the queue.
        delay(1_500)
        var left = 40
        while (left-- > 0 && google.any { Graph.accounts.syncing(it) }) delay(1_000)
        syncing = false
        version++
    }

    Page(stringResource(R.string.accounts), onBack = nav::back) { p ->
        GroupColumn(p) {
            if (!Graph.contacts.canRead) {
                Group {
                    NavRow(stringResource(R.string.contacts_locked_title), stringResource(R.string.contacts_locked_text), R.drawable.ic_lock, danger = true) {
                        ask(listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS))
                    }
                }
                return@GroupColumn
            }
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        IconTile(R.drawable.ic_cloud, Hue.contacts, 44.dp)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(if (google.isEmpty()) R.string.google_none else R.string.google_sync), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(if (google.isEmpty()) R.string.google_none_text else R.string.google_sync_text), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (google.isEmpty()) Button(onClick = { runCatching { chooser.launch(Graph.accounts.chooser()) } }) { Text(stringResource(R.string.google_connect)) }
                    else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Button(enabled = !syncing, onClick = { google.forEach { Graph.accounts.sync(it) }; syncing = true }) { Text(stringResource(R.string.sync_now)) }
                        if (syncing) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    }
                    if (google.any { !Graph.accounts.syncOn(it) }) Text(stringResource(R.string.sync_off), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
            }
            val list = places.orEmpty()
            if (list.isNotEmpty()) Group(stringResource(R.string.save_to)) {
                list.filter { it.account != null }.forEach { a ->
                    RadioRow(a.account!!.name, Accounts.key(target) == Accounts.key(a.account), pluralStringResource(R.plurals.contacts_n, a.count, a.count)) { Graph.accounts.choose(a.account); version++ }
                }
                RadioRow(stringResource(R.string.this_phone), target == null, pluralStringResource(R.plurals.contacts_n, phone, phone)) { Graph.accounts.choose(null); version++ }
            }
            Group(stringResource(R.string.transfer)) {
                if (phone > 0 && google.isNotEmpty()) NavRow(
                    stringResource(R.string.move_to_google), pluralStringResource(R.plurals.move_to_google_text, phone, phone), R.drawable.ic_upload, enabled = busy == null, chevron = false,
                ) { askMove = true }
                NavRow(stringResource(R.string.export_vcf), stringResource(R.string.export_vcf_text), R.drawable.ic_download, enabled = busy == null, chevron = false) { export.launch("contacts-${LocalDate.now()}.vcf") }
                NavRow(stringResource(R.string.share_vcf), stringResource(R.string.share_vcf_text), R.drawable.ic_share, enabled = busy == null, chevron = false) {
                    work(R.string.share_vcf) {
                        val f = File(ctx.cacheDir, "share").apply { mkdirs() }.resolve("contacts.vcf")
                        val n = Graph.accounts.export(Uri.fromFile(f))
                        val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                        ctx.open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/x-vcard").putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
                        many(R.plurals.exported_n, n)
                    }
                }
                NavRow(stringResource(R.string.import_vcf), stringResource(R.string.import_vcf_text), R.drawable.ic_contact_page, enabled = busy == null, chevron = false) {
                    val go = { load.launch(arrayOf("text/x-vcard", "text/vcard", "text/directory", "application/octet-stream")) }
                    if (Health.granted(ctx, Manifest.permission.WRITE_CONTACTS)) go() else ask(listOf(Manifest.permission.WRITE_CONTACTS))
                }
                busy?.let { b ->
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text(stringResource(b), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Group {
                NavRow(stringResource(R.string.google_other), stringResource(R.string.google_other_text), R.drawable.ic_account_circle) { runCatching { chooser.launch(Graph.accounts.chooser()) } }
                NavRow(stringResource(R.string.accounts_system), null, R.drawable.ic_settings) { ctx.open(Intent(Settings.ACTION_SYNC_SETTINGS)) }
            }
            Box(Modifier.padding(bottom = 4.dp))
        }
    }
    if (opened.isNotBlank() && Graph.contacts.canRead) ConfirmDialog(stringResource(R.string.import_vcf), stringResource(R.string.import_ask), stringResource(R.string.save), onDismiss = { opened = "" }) {
        val u = Uri.parse(opened)
        opened = ""
        work(R.string.import_vcf) { many(R.plurals.imported_n, Graph.accounts.import(u)) }
    }
    val to = google.firstOrNull { Accounts.key(it) == Accounts.key(target) } ?: google.firstOrNull()
    if (askMove && to != null) ConfirmDialog(
        stringResource(R.string.move_to_google), stringResource(R.string.move_to_google_confirm, to.name), stringResource(R.string.move_action), onDismiss = { askMove = false },
    ) {
        askMove = false
        work(R.string.move_to_google) { many(R.plurals.moved_n, Graph.accounts.moveFromPhone(to)).also { Graph.accounts.sync(to) } }
    }
}
