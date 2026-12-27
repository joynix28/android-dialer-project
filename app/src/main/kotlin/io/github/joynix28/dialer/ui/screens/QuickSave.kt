// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.screens

import android.Manifest
import android.accounts.Account
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.data.ContactDraft
import io.github.joynix28.dialer.system.Health
import io.github.joynix28.dialer.ui.components.AppIcon
import io.github.joynix28.dialer.ui.components.Avatar
import io.github.joynix28.dialer.ui.components.HSpace
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.PhotoSheet
import io.github.joynix28.dialer.ui.components.clickableRow
import io.github.joynix28.dialer.ui.components.rememberPermissionRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** A name, a picture if wanted, done. The full form is one tap away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickSaveSheet(number: String, onDismiss: () -> Unit, onMore: () -> Unit, onSaved: (Long) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val focus = remember { FocusRequester() }
    var name by rememberSaveable { mutableStateOf("") }
    var photo by rememberSaveable { mutableStateOf<String?>(null) }
    var pickPhoto by remember { mutableStateOf(false) }
    var account by remember { mutableStateOf<Account?>(null) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { account = Graph.accounts.chosen() }

    fun save() {
        if (saving || name.isBlank()) return
        saving = true
        scope.launch {
            val words = name.trim()
            val id = Graph.contacts.save(
                ContactDraft(
                    firstName = words.substringBefore(' '), lastName = words.substringAfter(' ', "").trim(), account = account, photo = photo?.let { Uri.parse(it) },
                    phones = listOf(ContactDraft.Field(null, number, CommonDataKinds.Phone.TYPE_MOBILE)),
                ),
            )
            saving = false
            if (id == null) messages.show(ctx.getString(R.string.save_failed)) else { onDismiss(); onSaved(id) }
        }
    }
    val ask = rememberPermissionRequest { ok -> if (ok) save() }
    fun trySave() = if (Health.granted(ctx, Manifest.permission.WRITE_CONTACTS)) save() else ask(listOf(Manifest.permission.WRITE_CONTACTS, Manifest.permission.READ_CONTACTS))

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        Column(
            Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding().padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.quick_save), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    Box(Modifier.clip(CircleShape).clickableRow(onClickLabel = stringResource(R.string.choose_photo)) { pickPhoto = true }) { Avatar(name, photo, 72.dp) }
                    Box(Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                        AppIcon(R.drawable.ic_camera, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                    }
                }
                HSpace(16.dp)
                OutlinedTextField(
                    name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.weight(1f).focusRequester(focus), shape = MaterialTheme.shapes.large,
                    supportingText = { Text(Labels.number(number)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { trySave() }),
                )
            }
            Text(
                stringResource(R.string.saved_in, account?.name ?: stringResource(R.string.this_phone)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onDismiss(); onMore() }) { Text(stringResource(R.string.more_fields)) }
                Button(enabled = name.isNotBlank() && !saving, onClick = ::trySave, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text(stringResource(R.string.save)) }
            }
        }
    }
    if (pickPhoto) PhotoSheet(photo != null, { pickPhoto = false }) { jpeg ->
        scope.launch {
            photo = withContext(Dispatchers.IO) {
                jpeg?.let { File(ctx.cacheDir, "camera").apply { mkdirs() }.resolve("new-${System.currentTimeMillis()}.jpg").also { f -> f.writeBytes(it) }.let { f -> Uri.fromFile(f).toString() } }
            }
        }
    }
}
