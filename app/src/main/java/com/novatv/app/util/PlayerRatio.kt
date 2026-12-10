package com.novatv.app.util

import android.view.Gravity
import android.widget.FrameLayout
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

/** Picture size choices shared by the movie player and live TV. */
object PlayerRatio {
    val LABELS = listOf("افتراضي", "ملء الشاشة", "تكبير", "16:9", "16:10", "4:3", "3:2")

    fun apply(pv: PlayerView, index: Int) {
        val frame = pv.findViewById<AspectRatioFrameLayout>(androidx.media3.ui.R.id.exo_content_frame) ?: return
        val lp = frame.layoutParams as? FrameLayout.LayoutParams ?: return
        val fixed = when (index) { 3 -> 16f / 9f; 4 -> 16f / 10f; 5 -> 4f / 3f; 6 -> 3f / 2f; else -> 0f }
        if (fixed == 0f) {
            pv.resizeMode = when (index) {
                1 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                2 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
            lp.width = FrameLayout.LayoutParams.MATCH_PARENT
            lp.height = FrameLayout.LayoutParams.MATCH_PARENT
        } else {
            val w = pv.width.toFloat(); val h = pv.height.toFloat()
            if (w <= 0f || h <= 0f) return
            pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
            if (w / h > fixed) { lp.height = h.toInt(); lp.width = (h * fixed).toInt() }
            else { lp.width = w.toInt(); lp.height = (w / fixed).toInt() }
        }
        lp.gravity = Gravity.CENTER
        frame.layoutParams = lp
    }

    /** Re-applies a fixed ratio whenever the player changes size (full screen, rotation). */
    fun follow(pv: PlayerView, index: () -> Int) {
        pv.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) pv.post { apply(pv, index()) }
        }
    }
}
