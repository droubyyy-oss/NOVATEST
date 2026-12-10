package com.novatv.app.util

import android.content.Context
import com.novatv.app.NovaApp
import com.novatv.app.data.MediaItem
import com.novatv.app.data.UiPrefs

/** Family mode: drops adult (+18) titles and channels when enabled in Settings. */
object ContentFilter {
    private val words = listOf(
        "+18", "18+", "adult", "xxx", "porn", "erotic", "sexy", " sex", "playboy", "hustler", "brazzers",
        "للكبار", "للكبار فقط", "اباحي", "سكس", "ايروتيك", "جنسي"
    ).map { TextNorm.normalize(it) }

    private fun enabled(ctx: Context? = null): Boolean =
        runCatching { UiPrefs.familyMode(ctx ?: NovaApp.instance) }.getOrDefault(false)

    fun isAdult(m: MediaItem): Boolean {
        val text = " " + TextNorm.normalize(m.title + " " + m.category + " " + m.subtitle) + " "
        return words.any { text.contains(it) }
    }

    fun apply(items: List<MediaItem>, ctx: Context? = null): List<MediaItem> =
        if (!enabled(ctx)) items else items.filterNot { isAdult(it) }
}
