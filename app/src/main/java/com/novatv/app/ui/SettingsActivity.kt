package com.novatv.app.ui

import android.app.Activity
import android.os.Bundle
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
import com.novatv.app.util.ThemeManager
import com.novatv.app.data.source.Http
import com.novatv.app.data.source.LiveTvProvider
import com.novatv.app.data.source.Repo
import com.novatv.app.databinding.ActivitySettingsBinding
import com.novatv.app.ui.adapters.SettingRow
import com.novatv.app.ui.adapters.SettingsAdapter
import com.novatv.app.vpn.VpnManager
import com.novatv.app.vpn.VpnQuickConnectDialog
import com.novatv.app.vpn.VpnStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding
    private lateinit var adapter: SettingsAdapter

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) VpnManager.connect(this)
        else Toast.makeText(this, "لم يتم منح إذن تشغيل VPN", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        com.novatv.app.util.ThemeManager.apply(this)
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.btnBackSettings.setOnClickListener { finish() }
        binding.txtVersion.text = "الجود+ • الإصدار ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

        adapter = SettingsAdapter(emptyList()) { onRowClicked(it) }
        val columns = if (resources.configuration.screenWidthDp >= 600) 2 else 1
        binding.rvSettings.layoutManager = GridLayoutManager(this, columns)
        binding.rvSettings.adapter = adapter
        refreshRows()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                VpnManager.state.collect { refreshRows() }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshRows()
    }

    private fun refreshRows() {
        val doh = AppConfig.isDohEnabled(this)
        val vpnOn = VpnManager.state.value.status == VpnStatus.CONNECTED
        val favCount = FavoritesManager.getAll(this).size
        val theme = ThemeManager.current(this)
        val clock24 = UiPrefs.use24h(this)
        val weather = UiPrefs.showWeather(this)
        val reviews = UiPrefs.showReviews(this)
        adapter.submit(
            listOf(
                SettingRow("theme", "مظهر التطبيق", "اختر بين 3 تصاميم: الجود، الأحمر الكلاسيكي، الزمردي",
                    R.drawable.ic_whats_new_sparkle, theme.label, true, isNew = true),
                SettingRow("resize", "أبعاد الشاشة في المشغّل", "طريقة عرض الفيديو: ملاءمة أو ملء أو تكبير",
                    R.drawable.ic_fullscreen, UiPrefs.resizeLabels[UiPrefs.playerResize(this)].substringAfter("(").removeSuffix(")"), true),
                SettingRow("clock", "تنسيق الساعة", if (clock24) "نظام 24 ساعة" else "نظام 12 ساعة (ص / م)",
                    R.drawable.ic_settings, if (clock24) "24H" else "12H", true),
                SettingRow("weather", "الطقس في الشريط العلوي", "درجة الحرارة حسب موقع جهازك",
                    R.drawable.ic_weather_sun, if (weather) "ظاهر" else "مخفي", weather),
                SettingRow("reviews", "شريط تقييمات المستخدمين",
                    if (ReviewsRepo.isShared) "يظهر بأسفل الرئيسية ومشترك بين كل المستخدمين" else "يظهر بأسفل الرئيسية (محلي على هذا الجهاز حالياً)",
                    R.drawable.ic_star_rating, if (reviews) "ظاهر" else "مخفي", reviews),
                SettingRow("vpn", "اتصال VPN السريع", "تجاوز الحجب واختيار الخادم",
                    R.drawable.ic_vpn_shield, if (vpnOn) "متصل" else "غير متصل", vpnOn),
                SettingRow("doh", "DNS آمن (DoH)", "تشفير طلبات DNS عبر Cloudflare لتجاوز حجب المواقع",
                    R.drawable.ic_nav_dns, if (doh) "مفعّل" else "معطّل", doh),
                SettingRow("sources", "المصادر المفعّلة", Repo.providerNames().joinToString(" • "),
                    R.drawable.ic_nav_sources, "${Repo.providers.size}", true),
                SettingRow("refresh", "تحديث المحتوى", "سحب أحدث الأفلام والمسلسلات والقنوات من كل المصادر",
                    R.drawable.ic_refresh, "تحديث", true),
                SettingRow("cache", "تنظيف الذاكرة المؤقتة", "حذف الصور والقوائم المخزّنة لتسريع التطبيق",
                    R.drawable.ic_nav_trash, "تنظيف", false),
                SettingRow("favorites", "المفضلة", "عدد العناصر المحفوظة: $favCount",
                    R.drawable.ic_nav_heart, if (favCount > 0) "مسح" else "فارغة", favCount > 0),
                SettingRow("about", "حول الجود+", "مشغّل أفلام ومسلسلات وبث مباشر للهاتف والتلفاز",
                    R.drawable.ic_nav_info, "v${BuildConfig.VERSION_NAME}", true)
            )
        )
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
                        if (which != current) {
                            ThemeManager.set(this, themes[which])
                            recreate()
                        }
                    }
                    .setNegativeButton("إلغاء", null)
                    .show()
            }
            "resize" -> AlertDialog.Builder(this)
                .setTitle("أبعاد الشاشة في المشغّل")
                .setSingleChoiceItems(UiPrefs.resizeLabels.toTypedArray(), UiPrefs.playerResize(this)) { dlg, which ->
                    UiPrefs.setPlayerResize(this, which); dlg.dismiss(); refreshRows()
                }
                .show()
            "clock" -> { UiPrefs.setUse24h(this, !UiPrefs.use24h(this)); refreshRows() }
            "weather" -> { UiPrefs.setShowWeather(this, !UiPrefs.showWeather(this)); refreshRows() }
            "reviews" -> { UiPrefs.setShowReviews(this, !UiPrefs.showReviews(this)); refreshRows() }
            "vpn" -> VpnQuickConnectDialog(this, vpnPermissionLauncher).show()
            "doh" -> {
                val enabled = !AppConfig.isDohEnabled(this)
                AppConfig.setDohEnabled(this, enabled)
                Http.dohEnabled = enabled
                Repo.clearCache()
                Toast.makeText(this, if (enabled) "تم تفعيل DNS الآمن" else "تم تعطيل DNS الآمن", Toast.LENGTH_SHORT).show()
                refreshRows()
            }
            "sources" -> AlertDialog.Builder(this)
                .setTitle("المصادر المفعّلة")
                .setMessage(Repo.providerNames().joinToString("\n") { "• $it" } + "\n• البث المباشر")
                .setPositiveButton("حسناً", null)
                .show()
            "refresh" -> refreshContent()
            "cache" -> clearCaches()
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
                .setMessage("الإصدار ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n\nأفلام ومسلسلات وبث مباشر مع VPN مدمج، للهاتف والتلفاز.")
                .setPositiveButton("إغلاق", null)
                .show()
        }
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
