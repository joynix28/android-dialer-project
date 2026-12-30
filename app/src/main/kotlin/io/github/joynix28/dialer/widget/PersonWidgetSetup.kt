// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Labels
import io.github.joynix28.dialer.core.Locales
import io.github.joynix28.dialer.data.Contact
import io.github.joynix28.dialer.ui.CallHost
import io.github.joynix28.dialer.ui.SystemBars
import io.github.joynix28.dialer.ui.components.LocalMessages
import io.github.joynix28.dialer.ui.components.NavRow
import io.github.joynix28.dialer.ui.components.Page
import io.github.joynix28.dialer.ui.components.SearchField
import io.github.joynix28.dialer.ui.components.rememberMessages
import io.github.joynix28.dialer.ui.components.taps
import io.github.joynix28.dialer.ui.screens.ContactList
import io.github.joynix28.dialer.ui.components.Watched
import io.github.joynix28.dialer.ui.theme.JoynixTheme
import io.github.joynix28.dialer.ui.theme.isAppDark

/** Whose widget is it? Asked by the home screen when it is placed, and again by a long press. */
class PersonWidgetSetup : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Locales.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val answer = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(Activity.RESULT_CANCELED, answer)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        fun choose(c: Contact, number: String) {
            PersonWidget.Chosen(c.id, number, c.name).save(this, id)
            Widgets.refresh(this)
            setResult(Activity.RESULT_OK, answer)
            finish()
        }
        setContent {
            val dark = isAppDark()
            SystemBars(dark)
            JoynixTheme(dark) {
                Watched {
                CompositionLocalProvider(LocalMessages provides rememberMessages()) {
                    Surface(color = MaterialTheme.colorScheme.background) {
                        CallHost {
                            var query by remember { mutableStateOf("") }
                            var numbers by remember { mutableStateOf<Contact?>(null) }
                            Page(stringResource(R.string.w_person_pick), onBack = ::finish, large = false) { p ->
                                Column(Modifier.padding(top = p.calculateTopPadding())) {
                                    SearchField(query, { query = it }, stringResource(R.string.search_contacts), Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                                    ContactList(query, PaddingValues(bottom = p.calculateBottomPadding())) { c -> if (c.phones.size == 1) choose(c, c.phones[0].number) else if (c.phones.isNotEmpty()) numbers = c }
                                }
                            }
                            numbers?.let { c ->
                                AlertDialog(
                                    modifier = Modifier.taps(), onDismissRequest = { numbers = null }, title = { Text(c.name) }, confirmButton = {},
                                    text = { Column { c.phones.forEach { n -> NavRow(Labels.number(n.number), n.label, chevron = false) { choose(c, n.number) } } } },
                                    dismissButton = { TextButton(onClick = { numbers = null }) { Text(stringResource(R.string.cancel)) } },
                                )
                            }
                        }
                    }
                }
                }
            }
        }
    }

    companion object {
        fun intent(ctx: Context, id: Int): Intent = Intent(ctx, PersonWidgetSetup::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
