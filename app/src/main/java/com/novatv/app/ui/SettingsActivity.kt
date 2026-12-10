package com.novatv.app.ui

import android.app.Activity
import android.app.ActivityManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.novatv.app.BuildConfig
import com.novatv.app.R
import com.novatv.app.data.AppConfig
import com.novatv.app.data.FavoritesManager
import com.novatv.app.data.ReviewsRepo
import com.novatv.app.data.UiPrefs
import com.novatv.app.data.source.Http
import com.novatv.app.data.source.LiveTvProvider
import com.novatv.app.data.source.Repo
import com.novatv.app.databinding.ActivitySettingsBinding
import com.novatv.app.ui.adapters.SettingRow
import com.novatv.app.ui.adapters.SettingsAdapter
import com.novatv.app.util.ThemeManager
import com.novatv.app.vpn.VpnManager
import com.novatv.app.vpn.VpnQuickConnectDialog
import com.novatv.app.vpn.VpnStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings in two columns: categories on the right, the selected category's options on the left.
 * Every option opens a list of choices.
 */
class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding
    private lateinit var adapter: SettingsAdapter

    private enum class Category(val title: String, val desc: String, val icon: Int) {
        LOOK("المظهر والألوان", "تصميم التطبيق وألوانه", R.drawable.ic_whats_new_sparkle),
        HOME("الشاشة الرئيسية", "إظهار أو إخفاء أقسام الرئيسية", R.drawable.ic_customize),
        PLAYER("المشغّل", "طريقة عرض الفيديو", R.drawable.ic_play_filled),
        NETWORK("الشبكة والاتصال", "VPN و DNS الآمن", R.drawable.ic_vpn_shield),
        CONTENT("المحتوى والتخزين", "المصادر والتحديث والذاكرة المؤقتة", R.drawable.ic_nav_sources),
        ABOUT("حول التطبيق", "الإصدار وإعدادات الجهاز", R.drawable.ic_nav_info)
    }

    private var category = Category.LOOK
    private val categoryViews = mutableMapOf<Category, TextView>()

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) VpnManager.connect(this)
        else Toast.makeText(this, "لم يتم منح إذن تشغيل VPN", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.apply(this)
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.btnBackSettings.setOnClickListener { finish() }
        binding.txtVersion.text = "الجود+ • الإصدار ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        binding.tvDeviceInfo.text = deviceInfo()

        savedInstanceState?.getString("cat")?.let { key -> Category.values().firstOrNull { it.name == key } }
            ?.let { category = it }

        adapter = SettingsAdapter(emptyList()) { onRowClicked(it) }
        val columns = if (resources.configuration.screenWidthDp >= 900) 2 else 1
        binding.rvSettings.layoutManager = GridLayoutManager(this, columns)
        binding.rvSettings.adapter = adapter

        buildCategories()
        selectCategory(category)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                VpnManager.state.collect { if (category == Category.NETWORK) refreshRows() }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("cat", category.name)
    }

    override fun onResume() {
        super.onResume()
        refreshRows()
    }

    private fun deviceInfo(): String {
        val am = getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val used = (mi.totalMem - mi.availMem) / (1024 * 1024)
        val total = mi.totalMem / (1024 * 1024)
        return "Android ${Build.VERSION.RELEASE} • RAM $used/$total MB"
    }

    // ---------- Categories ----------

    private fun buildCategories() {
        val container = binding.categoriesContainer
        container.removeAllViews()
        for (c in Category.values()) {
            val tv = layoutInflater.inflate(R.layout.item_settings_category, container, false) as TextView
            tv.text = c.title
            tv.setCompoundDrawablesRelativeWithIntrinsicBounds(c.icon, 0, 0, 0)
            tv.setOnClickListener { selectCategory(c) }
            tv.setOnFocusChangeListener { _, has -> if (has) selectCategory(c) }
            categoryViews[c] = tv
            container.addView(tv)
        }
    }

    private fun selectCategory(c: Category) {
        category = c
        binding.tvCategoryTitle.text = c.title
        binding.tvCategoryDesc.text = c.desc
        categoryViews.forEach { (cat, v) -> v.isSelected = cat == c }
        refreshRows()
    }

    // ---------- Options ----------

    private fun refreshRows() {
        if (!::adapter.isInitialized) return
        val rows = when (category) {
            Category.LOOK -> listOf(
                SettingRow("theme", "مظهر التطبيق", "اختر التصميم: الأحمر الكلاسيكي، الجود، أو الزمردي",
                    R.drawable.ic_whats_new_sparkle, ThemeManager.current(this).label.substringBefore(" ("), true, isNew = true)
            )
            Category.HOME -> listOf(
                toggleRow("weather", "الطقس في الشريط العلوي", "درجة الحرارة حسب موقع جهازك", R.drawable.ic_weather_sun, UiPrefs.showWeather(this)),
                toggleRow("hero", "البانر المميز", "الفيلم المميز في أعلى الرئيسية", R.drawable.ic_nav_movies, UiPrefs.showHero(this)),
                toggleRow("reviews", "تقييمات المستخدمين",
                    if (ReviewsRepo.isShared) "شريط التقييمات بأسفل الرئيسية (مشترك بين الكل)" else "شريط التقييمات بأسفل الرئيسية",
                    R.drawable.ic_star_rating, UiPrefs.showReviews(this)),
                SettingRow("clock", "تنسيق الساعة", if (UiPrefs.use24h(this)) "نظام 24 ساعة" else "نظام 12 ساعة (ص / م)",
                    R.drawable.ic_settings, if (UiPrefs.use24h(this)) "24H" else "12H", true)
            )
            Category.PLAYER -> listOf(
                SettingRow("resize", "أبعاد الشاشة الافتراضية", "طريقة عرض الفيديو في المشغّل",
                    R.drawable.ic_fullscreen, UiPrefs.resizeLabels[UiPrefs.playerResize(this)].substringAfter("(").removeSuffix(")"), true)
            )
            Category.NETWORK -> {
                val vpnOn = VpnManager.state.value.status == VpnStatus.CONNECTED
                val doh = AppConfig.isDohEnabled(this)
                listOf(
                    SettingRow("vpn", "اتصال VPN السريع", "تجاوز الحجب واختيار الخادم", R.drawable.ic_vpn_shield, if (vpnOn) "ON" else "OFF", vpnOn),
                    SettingRow("doh", "DNS آمن (DoH)", "تشفير طلبات DNS عبر Cloudflare لتجاوز حجب المواقع", R.drawable.ic_nav_dns, if (doh) "مفعّل" else "معطّل", doh),
                    SettingRow("wifi", "إعدادات الواي فاي", "فتح إعدادات الشبكة في الجهاز", R.drawable.ic_wifi, "فتح", true)
                )
            }
            Category.CONTENT -> {
                val favCount = FavoritesManager.getAll(this).size
                listOf(
                    SettingRow("sources", "المصادر المفعّلة", Repo.providerNames().joinToString(" • "), R.drawable.ic_nav_sources, "${Repo.providers.size}", true),
                    SettingRow("refresh", "تحديث المحتوى", "سحب أحدث الأفلام والمسلسلات والقنوات", R.drawable.ic_refresh, "تحديث", true),
                    SettingRow("cache", "تنظيف الذاكرة المؤقتة", "حذف الصور والقوائم المخزّنة لتسريع التطبيق", R.drawable.ic_nav_trash, "تنظيف", false),
                    SettingRow("favorites", "المفضلة", "عدد العناصر المحفوظة: $favCount", R.drawable.ic_nav_heart, if (favCount > 0) "مسح" else "فارغة", favCount > 0)
                )
            }
            Category.ABOUT -> listOf(
                SettingRow("about", "حول الجود+", "أفلام ومسلسلات وبث مباشر للهاتف والتلفاز", R.drawable.ic_nav_info, "v${BuildConfig.VERSION_NAME}", true),
                SettingRow("system", "إعدادات الجهاز", "فتح إعدادات الهاتف أو التلفاز", R.drawable.ic_settings, "فتح", true)
            )
        }
        adapter.submit(rows)
    }

    private fun toggleRow(id: String, title: String, sub: String, icon: Int, on: Boolean) =
        SettingRow(id, title, sub, icon, if (on) "ظاهر" else "مخفي", on)

    /** Show/hide choice for a home-screen section. */
    private fun chooseShowHide(title: String, current: Boolean, save: (Boolean) -> Unit) {
        val options = arrayOf("إظهار", "إخفاء")
        AlertDialog.Builder(this)
            .setTitle(title)
            .setSingleChoiceItems(options, if (current) 0 else 1) { dlg, which ->
                save(which == 0); dlg.dismiss(); refreshRows()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun onRowClicked(row: SettingRow) {
        when (row.id) {
            "theme" -> {
                val themes = ThemeManager.AppTheme.values()
                val current = themes.indexOf(ThemeManager.current(this))
                AlertDialog.Builder(this)
                    .setTitle("مظهر التطبيق")
                    .setSingleChoiceItems(themes.map { it.label }.toTypedArray(), current) { dlg, which ->
                        dlg.dismiss()
                        if (which != current) { ThemeManager.set(this, themes[which]); recreate() }
                    }
                    .setNegativeButton("إلغاء", null)
                    .show()
            }
            "weather" -> chooseShowHide(row.title, UiPrefs.showWeather(this)) { UiPrefs.setShowWeather(this, it) }
            "hero" -> chooseShowHide(row.title, UiPrefs.showHero(this)) { UiPrefs.setShowHero(this, it) }
            "reviews" -> chooseShowHide(row.title, UiPrefs.showReviews(this)) { UiPrefs.setShowReviews(this, it) }
            "clock" -> AlertDialog.Builder(this)
                .setTitle("تنسيق الساعة")
                .setSingleChoiceItems(arrayOf("12 ساعة (ص / م)", "24 ساعة"), if (UiPrefs.use24h(this)) 1 else 0) { dlg, which ->
                    UiPrefs.setUse24h(this, which == 1); dlg.dismiss(); refreshRows()
                }
                .show()
            "resize" -> AlertDialog.Builder(this)
                .setTitle("أبعاد الشاشة الافتراضية")
                .setSingleChoiceItems(UiPrefs.resizeLabels.toTypedArray(), UiPrefs.playerResize(this)) { dlg, which ->
                    UiPrefs.setPlayerResize(this, which); dlg.dismiss(); refreshRows()
                }
                .show()
            "vpn" -> VpnQuickConnectDialog(this, vpnPermissionLauncher).show()
            "doh" -> AlertDialog.Builder(this)
                .setTitle("DNS آمن (DoH)")
                .setSingleChoiceItems(arrayOf("مفعّل", "معطّل"), if (AppConfig.isDohEnabled(this)) 0 else 1) { dlg, which ->
                    val enabled = which == 0
                    AppConfig.setDohEnabled(this, enabled)
                    Http.dohEnabled = enabled
                    Repo.clearCache()
                    dlg.dismiss(); refreshRows()
                }
                .show()
            "wifi" -> openSystem(Settings.ACTION_WIFI_SETTINGS)
            "system" -> openSystem(Settings.ACTION_SETTINGS)
            "sources" -> AlertDialog.Builder(this)
                .setTitle("المصادر المفعّلة")
                .setMessage(Repo.providerNames().joinToString("\n") { "• $it" } + "\n• البث المباشر")
                .setPositiveButton("حسناً", null)
                .show()
            "refresh" -> refreshContent()
            "cache" -> AlertDialog.Builder(this)
                .setTitle("تنظيف الذاكرة المؤقتة")
                .setMessage("حذف الصور والقوائم المخزّنة؟ (المفضلة والإعدادات ما بتنحذف)")
                .setPositiveButton("تنظيف") { _, _ -> clearCaches() }
                .setNegativeButton("إلغاء", null)
                .show()
            "favorites" -> {
                if (FavoritesManager.getAll(this).isEmpty()) {
                    Toast.makeText(this, "لا توجد عناصر في المفضلة", Toast.LENGTH_SHORT).show()
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("مسح المفضلة")
                        .setMessage("هل تريد حذف كل العناصر من المفضلة؟")
                        .setPositiveButton("مسح") { _, _ -> FavoritesManager.clear(this); refreshRows() }
                        .setNegativeButton("إلغاء", null)
                        .show()
                }
            }
            "about" -> AlertDialog.Builder(this)
                .setTitle("الجود+")
                .setMessage("الإصدار ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n${deviceInfo()}\n\nأفلام ومسلسلات وبث مباشر مع VPN مدمج، للهاتف والتلفاز.")
                .setPositiveButton("إغلاق", null)
                .show()
        }
    }

    private fun openSystem(action: String) {
        runCatching { startActivity(Intent(action)) }
            .recoverCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            .onFailure { Toast.makeText(this, "تعذر فتح إعدادات الجهاز", Toast.LENGTH_SHORT).show() }
    }

    private fun refreshContent() {
        Toast.makeText(this, "جاري التحديث...", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            LiveTvProvider.clearCache()
            val count = runCatching { Repo.homeSections(forceRefresh = true) }.getOrDefault(emptyList())
                .sumOf { it.items.size }
            val msg = if (count > 0) "تم التحديث ($count عنصر)" else "تعذر الوصول للمصادر — جرّب تفعيل VPN"
            Toast.makeText(this@SettingsActivity, msg, Toast.LENGTH_LONG).show()
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun clearCaches() {
        lifecycleScope.launch {
            Repo.clearCache()
            LiveTvProvider.clearCache()
            imageLoader.memoryCache?.clear()
            withContext(Dispatchers.IO) { runCatching { imageLoader.diskCache?.clear() } }
            Toast.makeText(this@SettingsActivity, "تم تنظيف الذاكرة المؤقتة", Toast.LENGTH_SHORT).show()
        }
    }
}
