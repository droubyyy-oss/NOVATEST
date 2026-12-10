package com.novatv.app.util

import android.content.Context
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import com.novatv.app.data.UiPrefs

/** Buffer sizes for the three player modes chosen in Settings. */
object PlayerTuning {
    fun loadControl(ctx: Context): LoadControl {
        val (minMs, maxMs, startMs, rebufferMs) = when (UiPrefs.playerMode(ctx)) {
            0 -> listOf(8_000, 30_000, 500, 1_500)       // Turbo Instant: starts almost immediately
            1 -> listOf(50_000, 120_000, 3_000, 8_000)   // Deep Buffer: keeps ~50s ahead for weak internet
            else -> listOf(15_000, 50_000, 1_500, 3_000) // Balanced
        }
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(minMs, maxMs, startMs, rebufferMs)
            .build()
    }
}
