// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.voice

import android.content.Context
import androidx.compose.runtime.Composable
import io.github.joynix28.dialer.telecom.UiCall
import io.github.joynix28.dialer.ui.Navigator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What only the beta has: see src/beta. Here, nothing. */
object Lab {
    val busy: StateFlow<Boolean> = MutableStateFlow(false)
    suspend fun follow(ctx: Context) = Unit
    fun recover(ctx: Context) = Unit
    @Composable fun Row(nav: Navigator) = Unit
    @Composable fun Chip(call: UiCall) = Unit
    @Composable fun Page(nav: Navigator) = Unit
}
