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

    /** Player buffering: 0 = Turbo Instant, 1 = Deep Buffer (50s), 2 = Balanced */
    fun playerMode(ctx: Context) = p(ctx).getInt("pmode", 2)
    fun setPlayerMode(ctx: Context, v: Int) = p(ctx).edit().putInt("pmode", v).apply()
    val playerModeLabels = listOf(
        "تشغيل لحظي فائق (Turbo Instant) — تشغيل فوري مع استهلاك أعلى للإنترنت",
        "بافر عميق (Deep Buffer) — تخزين مؤقت 50 ثانية، للإنترنت الضعيف والمتقطع",
        "متوازن (Balanced) — توازن بين سرعة التشغيل واستقرار البث"
    )

    /** Live stream format for Xtream playlists: 0 = M3U8 (HLS), 1 = TS */
    fun liveFormat(ctx: Context) = p(ctx).getInt("lformat", 0)
    fun setLiveFormat(ctx: Context, v: Int) = p(ctx).edit().putInt("lformat", v).apply()
    val liveFormatLabels = listOf("M3U8 (HLS) — بث تكيفي وأكثر استقراراً", "TS (MPEG-TS) — بث مباشر")

    /** Live TV view: 0 = classic columns, 1 = smart receiver (full screen) */
    fun liveView(ctx: Context) = p(ctx).getInt("lview", 0)
    fun setLiveView(ctx: Context, v: Int) = p(ctx).edit().putInt("lview", v).apply()
    val liveViewLabels = listOf(
        "النمط الكلاسيكي — أعمدة مقسّمة (الافتراضي)",
        "نمط الرسيفر الذكي — ملء الشاشة، والقائمة بزر OK والأزرار الملوّنة"
    )

    /** Network for downloads: 0 = all, 1 = Wi-Fi only, 2 = mobile data only */
    fun downloadNet(ctx: Context) = p(ctx).getInt("dlnet", 0)
    fun setDownloadNet(ctx: Context, v: Int) = p(ctx).edit().putInt("dlnet", v).apply()
    val downloadNetLabels = listOf(
        "الكل — واي فاي وبيانات الهاتف",
        "واي فاي فقط — لا يستهلك من باقة بيانات الهاتف",
        "بيانات الهاتف فقط"
    )

    /** Family mode: hide adult (+18) titles and channels */
    fun familyMode(ctx: Context) = p(ctx).getBoolean("family", false)
    fun setFamilyMode(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("family", v).apply()

    fun autoNext(ctx: Context) = p(ctx).getBoolean("autonext", true)
    fun setAutoNext(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("autonext", v).apply()

    /** 0 = fit, 1 = fill, 2 = zoom. Used by the player. */
    fun playerResize(ctx: Context) = p(ctx).getInt("resize", 0)
    fun setPlayerResize(ctx: Context, v: Int) = p(ctx).edit().putInt("resize", v).apply()

    val resizeLabels = listOf(
        "تناسب الحجم الأصلي (Fit) — يحافظ على أبعاد الصورة الأصلية",
        "ملء كامل الشاشة (Fill) — يغطي كامل مساحة الشاشة",
        "تقريب الشاشة (Zoom) — تكبير الصورة لتناسب الشاشة"
    )
    val resizeShort = listOf("FIT", "FILL", "ZOOM")
}
