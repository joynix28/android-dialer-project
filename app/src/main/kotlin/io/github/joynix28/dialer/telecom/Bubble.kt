// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.telecom

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Chronometer
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.joynix28.dialer.Graph
import io.github.joynix28.dialer.R
import io.github.joynix28.dialer.core.FloatingMode
import io.github.joynix28.dialer.ui.call.CallActivity
import kotlin.math.abs

/** Floating call timer shown over other apps. Drag it anywhere, tap to come back. */
class Bubble(private val ctx: Context) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private var view: View? = null
    private var timer: Chronometer? = null
    private var label: TextView? = null

    fun update(ui: CallsUi, screenVisible: Boolean) {
        val c = ui.primary
        // Somebody who is with the switchboard is nobody's business yet: the notification is enough.
        val want = c != null && !screenVisible && c.phase.live && c.phase != CallPhase.RINGING && c.phase != CallPhase.PICK_SIM && c.phase != CallPhase.DESK &&
            Graph.settings.floating.value == FloatingMode.BUBBLE && Settings.canDrawOverlays(ctx)
        if (!want) { hide(); return }
        if (view == null) show()
        bind(c!!)
    }

    private fun bind(c: UiCall) {
        val running = c.connectedAt > 0
        timer?.visibility = if (running) View.VISIBLE else View.GONE
        label?.visibility = if (running) View.GONE else View.VISIBLE
        if (running) timer?.let {
            it.base = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - c.connectedAt)
            it.start()
        }
        view?.contentDescription = ctx.getString(R.string.return_to_call)
    }

    @SuppressLint("ClickableViewAccessibility") // performClick() is called on tap
    private fun show() {
        val d = ctx.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(16), dp(10))
            minimumHeight = dp(48)
            background = GradientDrawable().apply { cornerRadius = 28 * d; setColor(0xFF178A54.toInt()) }
            elevation = 6 * d
        }
        box.addView(ImageView(ctx).apply { setImageResource(R.drawable.ic_call); setColorFilter(0xFFFFFFFF.toInt()) }, LinearLayout.LayoutParams(dp(20), dp(20)))
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) }
        timer = Chronometer(ctx).apply { setTextColor(0xFFFFFFFF.toInt()); textSize = 15f; fontFeatureSettings = "tnum" }.also { box.addView(it, lp) }
        label = TextView(ctx).apply { setTextColor(0xFFFFFFFF.toInt()); textSize = 15f; setText(R.string.call_dialing) }.also { box.addView(it, lp) }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START; x = dp(12); y = dp(96) }

        val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        box.setOnClickListener {
            ctx.startActivity(CallActivity.intent(ctx).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        box.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = params.x; startY = params.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(e.rawX - downX) > slop || abs(e.rawY - downY) > slop) moved = true
                    if (moved) {
                        params.x = startX + (e.rawX - downX).toInt()
                        params.y = startY + (e.rawY - downY).toInt()
                        runCatching { wm?.updateViewLayout(v, params) }
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) v.performClick()
            }
            true
        }
        if (runCatching { wm?.addView(box, params) }.isSuccess) view = box
    }

    fun hide() {
        timer?.stop()
        view?.let { v -> runCatching { wm?.removeView(v) } }
        view = null
        timer = null
        label = null
    }
}
