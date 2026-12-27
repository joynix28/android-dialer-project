// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.Manifest
import android.accounts.Account
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.data.ContactDraft
import io.github.joynix28.dialer.system.Avatars
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.ui.Dest
import io.github.joynix28.dialer.ui.Navigator
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Avatar
import io.github.joynix28.dialer.ui.components.ChoiceRow
import io.github.joynix28.dialer.ui.components.ConfirmDialog
import io.github.joynix28.dialer.ui.components.Group
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.IconAction
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import io.github.joynix28.dialer.ui.components.PhotoSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Create or edit. [arg] is a contact id, "new:<number>", or "<contact id>:<number>" to add
 * a number to somebody.
 */
@Composable
fun EditContactPage(arg: String, nav: Navigator) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val number = arg.substringAfter(':', "")
    val id = arg.substringBefore(':').toLongOrNull()
    // Kept outside saveable state: a photo and an account do not belong in a bundle.
    var original by remember(arg) { mutableStateOf<ContactDraft?>(null) }
    var draft by remember(arg) { mutableStateOf<ContactDraft?>(null) }
    var accounts by remember { mutableStateOf(emptyList<Account>()) }
    var saving by remember { mutableStateOf(false) }
    var askLeave by remember { mutableStateOf(false) }
    var birthday by remember { mutableStateOf(false) }
    val mobile = CommonDataKinds.Phone.TYPE_MOBILE

    LaunchedEffect(arg) {
        accounts = Graph.accounts.places().mapNotNull { it.account }
        val base = if (id != null) Graph.contacts.draft(id) else ContactDraft(account = Graph.accounts.chosen())
        if (base == null) { nav.back(); return@LaunchedEffect }
        original = base
        draft = if (number.isBlank()) base else {
            val kept = base.phones.filter { it.value.isNotBlank() }
            base.copy(phones = kept + ContactDraft.Field(null, number, mobile))
        }
    }
    val d = draft ?: return
    val changed = d != original
    val valid = d.firstName.isNotBlank() || d.lastName.isNotBlank() || d.company.isNotBlank() || d.phones.any { it.value.isNotBlank() }
    fun leave() { if (changed && valid) askLeave = true else nav.back() }
    BackHandler(enabled = changed) { leave() }

    fun save() {
        if (saving) return
        saving = true
        scope.launch {
            val saved = Graph.contacts.save(d)
            saving = false
            if (saved == null) { messages.show(ctx.getString(R.string.save_failed)); return@launch }
            Avatars.forget()
            if (id != null) nav.back() else nav.replace(Dest.CONTACT, saved)
        }
    }
    val ask = rememberPermissionRequest { ok -> if (ok) save() }
    var askPhoto by remember { mutableStateOf(false) }
    if (askPhoto) PhotoSheet(d.photo != null, { askPhoto = false }) { jpeg ->
        if (jpeg == null) draft = d.copy(photo = null, removePhoto = true)
        else scope.launch {
            val f = withContext(Dispatchers.IO) { File(ctx.cacheDir, "camera").apply { mkdirs() }.resolve("edit-${System.currentTimeMillis()}.jpg").also { it.writeBytes(jpeg) } }
            draft = draft?.copy(photo = Uri.fromFile(f), removePhoto = false)
        }
    }

    Page(
        stringResource(if (id != null) R.string.edit_contact else R.string.new_contact), Modifier.imePadding(), onBack = ::leave, large = false,
        actions = {
            Button(
                enabled = valid && !saving, modifier = Modifier.padding(end = 10.dp),
                onClick = { if (Health.granted(ctx, Manifest.permission.WRITE_CONTACTS)) save() else ask(listOf(Manifest.permission.WRITE_CONTACTS, Manifest.permission.READ_CONTACTS)) },
            ) { Text(stringResource(R.string.save)) }
        },
    ) { p ->
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(p).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val name = listOf(d.firstName, d.lastName).filter { it.isNotBlank() }.joinToString(" ")
                Box(contentAlignment = Alignment.BottomEnd) {
                    Box(Modifier.clip(CircleShape).clickableRow(onClickLabel = stringResource(R.string.choose_photo)) { askPhoto = true }) {
                        Avatar(name, if (d.removePhoto) null else d.photo?.toString() ?: rememberContactPhoto(id), 104.dp)
                    }
                    Box(
                        Modifier.size(34.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center,
                    ) { AppIcon(R.drawable.ic_edit, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp)) }
                }
                if (d.photo != null || (id != null && !d.removePhoto && rememberContactPhoto(id) != null)) {
                    TextButton(onClick = { draft = d.copy(photo = null, removePhoto = true) }) { Text(stringResource(R.string.remove_photo)) }
                }
                Input(d.firstName, R.string.first_name) { draft = d.copy(firstName = it) }
                Input(d.lastName, R.string.last_name) { draft = d.copy(lastName = it) }
                Input(d.company, R.string.company) { draft = d.copy(company = it) }

                Fields(
                    d.phones, R.string.phone, R.string.add_phone, KeyboardType.Phone, mobile,
                    listOf(mobile, CommonDataKinds.Phone.TYPE_HOME, CommonDataKinds.Phone.TYPE_WORK, CommonDataKinds.Phone.TYPE_MAIN, CommonDataKinds.Phone.TYPE_OTHER),
                    { CommonDataKinds.Phone.getTypeLabel(ctx.resources, it, "").toString() },
                ) { draft = d.copy(phones = it) }
                Fields(
                    d.emails, R.string.email, R.string.add_email, KeyboardType.Email, CommonDataKinds.Email.TYPE_HOME,
                    listOf(CommonDataKinds.Email.TYPE_HOME, CommonDataKinds.Email.TYPE_WORK, CommonDataKinds.Email.TYPE_OTHER),
                    { CommonDataKinds.Email.getTypeLabel(ctx.resources, it, "").toString() },
                ) { draft = d.copy(emails = it) }
                Input(d.address?.value.orEmpty(), R.string.address, lines = 2) { v ->
                    draft = d.copy(address = (d.address ?: ContactDraft.Field(null, "", CommonDataKinds.StructuredPostal.TYPE_HOME)).copy(value = v))
                }
                Input(d.note, R.string.contact_note, lines = 2) { draft = d.copy(note = it) }
                Group {
                    NavRow(
                        stringResource(R.string.birthday), d.birthday?.value?.takeIf { it.isNotBlank() }?.let { Labels.isoDate(ctx, it) } ?: stringResource(R.string.none),
                        R.drawable.ic_cake, chevron = false,
                    ) { birthday = true }
                    if (id == null && accounts.isNotEmpty()) ChoiceRow(
                        stringResource(R.string.save_to), d.account, accounts.map { it to it.name } + (null to stringResource(R.string.this_phone)), icon = R.drawable.ic_account_circle,
                    ) { draft = d.copy(account = it) }
                }
            }
        }
    }
    if (askLeave) ConfirmDialog(
        stringResource(R.string.discard_title), stringResource(R.string.discard_text), stringResource(R.string.discard), danger = true, onDismiss = { askLeave = false },
    ) { askLeave = false; nav.back() }
    if (birthday) BirthdayDialog(d.birthday?.value, { birthday = false }) { v ->
        birthday = false
        draft = d.copy(birthday = (d.birthday ?: ContactDraft.Field(null, "", CommonDataKinds.Event.TYPE_BIRTHDAY)).copy(value = v))
    }
}

@Composable
private fun rememberContactPhoto(id: Long?): String? {
    var uri by remember(id) { mutableStateOf<String?>(null) }
    LaunchedEffect(id) { uri = id?.let { Graph.contacts.detail(it)?.photoUri } }
    return uri
}

@Composable
private fun Input(value: String, label: Int, lines: Int = 1, onChange: (String) -> Unit) = OutlinedTextField(
    value, onChange, label = { Text(stringResource(label)) }, singleLine = lines == 1, minLines = lines,
    keyboardOptions = KeyboardOptions(
        capitalization = if (lines == 1) KeyboardCapitalization.Words else KeyboardCapitalization.Sentences,
        imeAction = if (lines == 1) ImeAction.Next else ImeAction.Default,
    ),
    modifier = Modifier.fillMaxWidth(),
)

/** Several values of the same kind, each with its type. */
@Composable
private fun Fields(
    values: List<ContactDraft.Field>, label: Int, add: Int, keyboard: KeyboardType, newType: Int, types: List<Int>, typeName: (Int) -> String,
    onChange: (List<ContactDraft.Field>) -> Unit,
) {
    fun set(i: Int, f: ContactDraft.Field) = onChange(values.toMutableList().also { it[i] = f })
    values.forEachIndexed { i, f ->
        // A blank existing row is deleted when saving: keep it in the list but out of sight.
        if (f.dataId != null && f.value.isEmpty() && f.type == REMOVED) return@forEachIndexed
        Row(verticalAlignment = Alignment.CenterVertically) {
            var open by remember { mutableStateOf(false) }
            OutlinedTextField(
                f.value, { set(i, f.copy(value = it)) }, label = { Text(stringResource(label)) }, singleLine = true, modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Next),
                trailingIcon = {
                    Box {
                        TextButton(onClick = { open = true }) { Text(typeName(f.type)); AppIcon(R.drawable.ic_expand_more, stringResource(R.string.type), Modifier.size(18.dp)) }
                        DropdownMenu(open, { open = false }) {
                            types.forEach { t -> DropdownMenuItem(text = { Text(typeName(t)) }, onClick = { open = false; set(i, f.copy(type = t)) }) }
                        }
                    }
                },
            )
            IconAction(R.drawable.ic_close, R.string.remove) {
                if (f.dataId != null) set(i, f.copy(value = "", type = REMOVED)) else onChange(values.filterIndexed { k, _ -> k != i })
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickableRow { onChange(values + ContactDraft.Field(null, "", newType)) }.padding(vertical = 12.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(R.drawable.ic_add, tint = MaterialTheme.colorScheme.primary)
        HSpace(12.dp)
        Text(stringResource(add), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

private const val REMOVED = -1

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BirthdayDialog(value: String?, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val start = remember(value) {
        runCatching { LocalDate.parse(if (value?.startsWith("--") == true) "2000" + value.drop(1) else value) }.getOrNull()?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
    }
    val state = rememberDatePickerState(initialSelectedDateMillis = start)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = { state.selectedDateMillis?.let { onSave(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) } },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            if (!value.isNullOrBlank()) TextButton(onClick = { onSave("") }) { Text(stringResource(R.string.remove)) }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    ) { DatePicker(state) }
}
