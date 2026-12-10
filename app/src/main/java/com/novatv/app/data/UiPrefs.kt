package com.novatv.app.data

import android.content.Context

/** Display preferences chosen in Settings. */
object UiPrefs {
    private const val PREF = "aljoud_ui"

    private fun p(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun use24h(ctx: Context) = p(ctx).getBoolean("clock24", false)
    fun setUse24h(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("clock24", v).apply()

    fun showWeather(ctx: Context) = p(ctx).getBoolean("weather", true)
    fun setShowWeather(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("weather", v).apply()

    fun showHero(ctx: Context) = p(ctx).getBoolean("hero", true)
    fun setShowHero(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("hero", v).apply()

    fun showReviews(ctx: Context) = p(ctx).getBoolean("reviews", true)
    fun setShowReviews(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("reviews", v).apply()

    /** 0 = fit, 1 = fill, 2 = zoom. Used by the player. */
    fun playerResize(ctx: Context) = p(ctx).getInt("resize", 0)
    fun setPlayerResize(ctx: Context, v: Int) = p(ctx).edit().putInt("resize", v).apply()

    val resizeLabels = listOf("ملاءمة (Fit)", "ملء الشاشة (Fill)", "تكبير (Zoom)")
}
