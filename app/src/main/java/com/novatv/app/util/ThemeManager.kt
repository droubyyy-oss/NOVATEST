package com.novatv.app.util

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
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

    /** Applies the interface size chosen in Settings (100% / 115% / 130% / 150%) to a screen. */
    fun wrapScale(base: Context): Context {
        val idx = base.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt("uiscale", 0)
        val scale = com.novatv.app.data.UiPrefs.uiScales.getOrElse(idx) { 1f }
        if (scale == 1f) return base
        val conf = Configuration(base.resources.configuration)
        conf.densityDpi = (conf.densityDpi * scale).toInt()
        conf.screenWidthDp = (conf.screenWidthDp / scale).toInt()
        conf.screenHeightDp = (conf.screenHeightDp / scale).toInt()
        conf.smallestScreenWidthDp = (conf.smallestScreenWidthDp / scale).toInt()
        return base.createConfigurationContext(conf)
    }

    fun scaleIndex(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getInt("uiscale", 0)

    /** Reads a color from the active theme, e.g. R.attr.ajAccent1. */
    fun color(ctx: Context, @AttrRes attr: Int): Int {
        val tv = TypedValue()
        ctx.theme.resolveAttribute(attr, tv, true)
        return tv.data
    }
}
