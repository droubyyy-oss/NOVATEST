package com.novatv.app.util

import android.app.Activity
import android.content.Context
import android.util.TypedValue
import androidx.annotation.AttrRes
import com.novatv.app.R

/** The app's three looks. Each activity calls [apply] before super.onCreate. */
object ThemeManager {
    enum class AppTheme(val key: String, val label: String, val styleRes: Int) {
        RED("red", "الأحمر الكلاسيكي (الأساسي)", R.style.Theme_NovaTV_Red),
        ALJOUD("aljoud", "الجود (ألوان اللوجو)", R.style.Theme_NovaTV),
        EMERALD("emerald", "الزمردي", R.style.Theme_NovaTV_Emerald)
    }

    private const val PREF = "aljoud_ui"
    private const val KEY = "theme"

    fun current(ctx: Context): AppTheme {
        val key = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, null)
        return AppTheme.values().firstOrNull { it.key == key } ?: AppTheme.RED
    }

    fun set(ctx: Context, theme: AppTheme) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY, theme.key).apply()
    }

    fun apply(activity: Activity) {
        activity.setTheme(current(activity).styleRes)
    }

    /** Reads a color from the active theme, e.g. R.attr.ajAccent1. */
    fun color(ctx: Context, @AttrRes attr: Int): Int {
        val tv = TypedValue()
        ctx.theme.resolveAttribute(attr, tv, true)
        return tv.data
    }
}
