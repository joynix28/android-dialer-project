// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.Locales
import io.github.joynix28.dialer.core.Journal
import io.github.joynix28.dialer.system.ShizukuWatch
import io.github.joynix28.dialer.system.Tiles
import io.github.joynix28.dialer.widget.Widgets
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One touch on the home screen or on the reminder: Shizuku works and a few words say so, or it does not
 * and it opens. Nothing to see of its own. An activity, because Android lets no other part of an app
 * open another app from the home screen, and HyperOS stops even a notification from doing it.
 */
class ShizukuCheckActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Locales.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val ctx = applicationContext
            var state = ShizukuWatch.state(ctx, 1_500)
            if (state != ShizukuWatch.State.READY && ShizukuWatch.own) {
                toast(R.string.own_starting)
                // Nothing is seen of this screen, and nothing else can be touched under it: what takes longer is shown on the page of the link.
                state = if (withTimeoutOrNull(5_000) { ShizukuWatch.wake(ctx) } == true) ShizukuWatch.State.READY else ShizukuWatch.State.OWN_OFF
            }
            Graph.scope.launch { runCatching { ShizukuWatch.check(ctx) }; Widgets.refresh(ctx); Tiles.refresh(ctx) }
            when (state) {
                ShizukuWatch.State.READY -> toast(if (ShizukuWatch.own) R.string.own_works else R.string.shizuku_works)
                ShizukuWatch.State.OWN_OFF -> startActivity(MainActivity.intent(this@ShizukuCheckActivity, MainActivity.TARGET_LINK))
                ShizukuWatch.State.NOT_ALLOWED -> startActivity(MainActivity.intent(this@ShizukuCheckActivity, MainActivity.TARGET_SHIZUKU))
                else -> {
                    toast(if (state == ShizukuWatch.State.STOPPED) R.string.shizuku_start_there else R.string.shizuku_state_missing)
                    val there = ShizukuWatch.openIntent(this@ShizukuCheckActivity) ?: ShizukuWatch.installIntent()
                    runCatching { startActivity(there) }.onFailure {
                        Journal.add("shizuku", "does not open: ${it.message}")
                        startActivity(MainActivity.intent(this@ShizukuCheckActivity, MainActivity.TARGET_SHIZUKU))
                    }
                }
            }
            finish()
        }
    }

    companion object {
        fun intent(ctx: Context): Intent = Intent(ctx, ShizukuCheckActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
}
