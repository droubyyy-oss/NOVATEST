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

    fun showClock(ctx: Context) = p(ctx).getBoolean("clock", true)
    fun setShowClock(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("clock", v).apply()

    fun showVpnButton(ctx: Context) = p(ctx).getBoolean("vpnbtn", true)
    fun setShowVpnButton(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("vpnbtn", v).apply()

    fun showRows(ctx: Context) = p(ctx).getBoolean("rows", true)
    fun setShowRows(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("rows", v).apply()

    /** Dynamic lighting: banner glow follows the featured poster's main color. */
    fun dynamicLight(ctx: Context) = p(ctx).getBoolean("dynlight", true)
    fun setDynamicLight(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("dynlight", v).apply()

    /** Performance mode: no fade animations. */
    fun reduceMotion(ctx: Context) = p(ctx).getBoolean("reducemotion", false)
    fun setReduceMotion(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("reducemotion", v).apply()

    /** Custom home background picked by the user (a file in app storage), or false. */
    fun hasCustomBg(ctx: Context) = p(ctx).getBoolean("custombg", false)
    fun setHasCustomBg(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("custombg", v).apply()
    fun customBgFile(ctx: Context) = java.io.File(ctx.filesDir, "custom_bg.jpg")

    /** Interface size: 1.0, 1.15, 1.3, 1.5 */
    val uiScales = listOf(1.0f, 1.15f, 1.3f, 1.5f)
    val uiScaleLabels = listOf("عادي (100%)", "كبير (115%)", "كبير جداً (130%)", "ضخم (150%)")
    fun uiScaleIndex(ctx: Context) = p(ctx).getInt("uiscale", 0).coerceIn(0, uiScales.size - 1)
    fun setUiScaleIndex(ctx: Context, v: Int) = p(ctx).edit().putInt("uiscale", v).apply()

    /** 0 = fit, 1 = fill, 2 = zoom. Used by the player. */
    fun playerResize(ctx: Context) = p(ctx).getInt("resize", 0)
    fun setPlayerResize(ctx: Context, v: Int) = p(ctx).edit().putInt("resize", v).apply()

    val resizeLabels = listOf("ملاءمة (Fit)", "ملء الشاشة (Fill)", "تكبير (Zoom)")
}
