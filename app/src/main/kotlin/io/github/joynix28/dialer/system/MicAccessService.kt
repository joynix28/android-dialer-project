// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.system

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import io.github.joynix28.dialer.Graph
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Optional. During a call Android mutes the microphone of every app except enabled
 * accessibility services: turning this on is what lets the recorder work without
 * Shizuku. It receives no event and cannot read the screen.
 */
class MicAccessService : AccessibilityService() {
    override fun onServiceConnected() {
        serviceInfo = serviceInfo?.apply { eventTypes = 0 }
    }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
    /** Looked at a moment later: Android also lets go of it to take it again. */
    override fun onUnbind(intent: Intent?): Boolean {
        val ctx = applicationContext
        Graph.scope.launch { delay(1_500); if (!isEnabled(ctx)) Rights.left(Health.Item.ACCESSIBILITY) }
        return super.onUnbind(intent)
    }

    companion object {
        fun isEnabled(ctx: Context): Boolean {
            val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val me = ComponentName(ctx, MicAccessService::class.java)
            return list.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
