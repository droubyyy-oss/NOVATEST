package com.novatv.app.ui

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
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
 * Settings: a scrolling grid, two cards per row. Cards with choices open a list,
 * on/off cards switch on click, and information cards (version) are not clickable.
 */
class SettingsActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(ThemeManager.wrapScale(newBase))
    }

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var adapter: SettingsAdapter

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) VpnManager.connect(this)
        else Toast.makeText(this, "لم يتم منح إذن تشغيل VPN", Toast.LENGTH_SHORT).show()
    }

    private val uiScaleDescriptions = listOf(
        "عادي (100%) — الحجم الافتراضي",
        "كبير (115%) — مريح للقراءة من مسافة بعيدة",
        "كبير جداً (130%) — وضوح عالي",
        "ضخم (150%) — لضعاف البصر وكبار السن"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.apply(this)
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.btnBackSettings.setOnClickListener { finish() }
        binding.txtVersion.text = "الجود+ • الإصدار ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        binding.tvDeviceInfo.text = deviceInfo()

        adapter = SettingsAdapter(emptyList()) { onRowClicked(it) }
        binding.rvSettings.layoutManager = GridLayoutManager(this, 2)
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

    private fun deviceInfo(): String {
        val mi = ActivityManager.MemoryInfo().also { getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        return "Android ${Build.VERSION.RELEASE} • RAM ${(mi.totalMem - mi.availMem) / 1048576}/${mi.totalMem / 1048576} MB"
    }

    private fun refreshRows() {
        if (!::adapter.isInitialized) return
        val scaleIdx = UiPrefs.uiScaleIndex(this)
        val vpnOn = VpnManager.state.value.status == VpnStatus.CONNECTED
        val doh = AppConfig.isDohEnabled(this)
        val favCount = FavoritesManager.getAll(this).size
        val clock24 = UiPrefs.use24h(this)
        adapter.submit(
            listOf(
                SettingRow("uiscale", "حجم الواجهة والأيقونات والخط", uiScaleDescriptions[scaleIdx],
                    R.drawable.ic_customize, UiPrefs.uiScaleLabels[scaleIdx].substringBefore(" ("), true),
                SettingRow("theme", "مظهر التطبيق (التصميم)", ThemeManager.current(this).label,
                    R.drawable.ic_whats_new_sparkle, ThemeManager.current(this).label.substringBefore(" ("), true),
                SettingRow("resize", "أبعاد الشاشة الافتراضية", UiPrefs.resizeLabels[UiPrefs.playerResize(this)],
                    R.drawable.ic_fullscreen, UiPrefs.resizeLabels[UiPrefs.playerResize(this)].substringAfter("(").removeSuffix(")"), true),
                SettingRow("clock", "تنسيق الوقت (الساعة)", if (clock24) "نظام 24 ساعة" else "نظام 12 ساعة (ص / م)",
                    R.drawable.ic_nav_info, if (clock24) "24H" else "12H", true),
                SettingRow("customize", "تخصيص الشاشة الرئيسية", "الخلفية، الإضاءة، وإظهار أو إخفاء أقسام الرئيسية",
                    R.drawable.ic_customize, "فتح", true),
                SettingRow("vpn", "اتصال VPN السريع", "تجاوز الحجب واختيار الخادم",
                    R.drawable.ic_vpn_shield, if (vpnOn) "ON" else "OFF", vpnOn),
                SettingRow("doh", "DNS آمن (DoH)", "تشفير طلبات DNS عبر Cloudflare لتجاوز حجب المواقع",
                    R.drawable.ic_nav_dns, if (doh) "مفعّل" else "معطّل", doh),
                SettingRow("playlists", "إدارة وتبديل القوائم", "عرض القوائم المحفوظة، التبديل، أو الحذف",
                    R.drawable.ic_pill_change, "قريباً", false, clickable = false),
                SettingRow("refresh", "تحديث المحتوى", "سحب أحدث الأفلام والمسلسلات والقنوات",
                    R.drawable.ic_refresh, "تحديث", true),
                SettingRow("cache", "تنظيف الذاكرة المؤقتة (الكاش)", "تحرير مساحة التخزين وتسريع الأداء",
                    R.drawable.ic_nav_trash, "تنظيف", true),
                SettingRow("favorites", "المفضلة", "عدد العناصر المحفوظة: $favCount",
                    R.drawable.ic_nav_heart, if (favCount > 0) "مسح" else "فارغة", favCount > 0),
                SettingRow("sources", "المصادر المفعّلة", Repo.providerNames().joinToString(" • "),
                    R.drawable.ic_nav_sources, "${Repo.providers.size}", true),
                SettingRow("system", "إعدادات الجهاز", "فتح إعدادات الهاتف أو التلفاز",
                    R.drawable.ic_settings, "فتح", true),
                SettingRow("about", "حول التطبيق (الجود+)", "أفلام ومسلسلات وبث مباشر للهاتف والتلفاز",
                    R.drawable.ic_nav_info, "الجود+", true),
                SettingRow("version", "إصدار التطبيق", "الإصدار المثبّت حالياً • يدعم أندرويد 7 فما فوق",
                    R.drawable.ic_refresh, "v${BuildConfig.VERSION_NAME}", true, clickable = false)
            )
        )
    }

    private fun choose(title: String, options: List<String>, current: Int, onPick: (Int) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setSingleChoiceItems(options.toTypedArray(), current) { dlg, which ->
                dlg.dismiss()
                if (which != current) onPick(which)
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun onRowClicked(row: SettingRow) {
        when (row.id) {
            "uiscale" -> choose(row.title, uiScaleDescriptions, UiPrefs.uiScaleIndex(this)) {
                UiPrefs.setUiScaleIndex(this, it); recreate()
            }
            "theme" -> {
                val themes = ThemeManager.AppTheme.values()
                choose(row.title, themes.map { it.label }, themes.indexOf(ThemeManager.current(this))) {
                    ThemeManager.set(this, themes[it]); recreate()
                }
            }
            "resize" -> choose(row.title, UiPrefs.resizeLabels, UiPrefs.playerResize(this)) {
                UiPrefs.setPlayerResize(this, it); refreshRows()
            }
            "clock" -> choose(row.title, listOf("12 ساعة (ص / م)", "24 ساعة"), if (UiPrefs.use24h(this)) 1 else 0) {
                UiPrefs.setUse24h(this, it == 1); refreshRows()
            }
            "customize" -> startActivity(Intent(this, CustomizeActivity::class.java))
            "vpn" -> VpnQuickConnectDialog(this, vpnPermissionLauncher).show()
            "doh" -> {
                val enabled = !AppConfig.isDohEnabled(this)
                AppConfig.setDohEnabled(this, enabled)
                Http.dohEnabled = enabled
                Repo.clearCache()
                refreshRows()
            }
            "refresh" -> refreshContent()
            "cache" -> AlertDialog.Builder(this)
                .setTitle(row.title)
                .setMessage("حذف الصور والقوائم المخزّنة؟ (المفضلة والإعدادات ما بتنحذف)")
                .setPositiveButton("تنظيف") { _, _ -> clearCaches() }
                .setNegativeButton("إلغاء", null)
                .show()
            "favorites" -> if (FavoritesManager.getAll(this).isEmpty()) {
                Toast.makeText(this, "لا توجد عناصر في المفضلة", Toast.LENGTH_SHORT).show()
            } else {
                AlertDialog.Builder(this)
                    .setTitle("مسح المفضلة")
                    .setMessage("هل تريد حذف كل العناصر من المفضلة؟")
                    .setPositiveButton("مسح") { _, _ -> FavoritesManager.clear(this); refreshRows() }
                    .setNegativeButton("إلغاء", null)
                    .show()
            }
            "sources" -> AlertDialog.Builder(this)
                .setTitle("المصادر المفعّلة")
                .setMessage(Repo.providerNames().joinToString("\n") { "• $it" } + "\n• البث المباشر")
                .setPositiveButton("حسناً", null)
                .show()
            "system" -> runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
                .onFailure { Toast.makeText(this, "تعذر فتح إعدادات الجهاز", Toast.LENGTH_SHORT).show() }
            "about" -> AlertDialog.Builder(this)
                .setTitle("الجود+")
                .setMessage("الإصدار ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n${deviceInfo()}\n\nأفلام ومسلسلات وبث مباشر مع VPN مدمج، للهاتف والتلفاز.")
                .setPositiveButton("إغلاق", null)
                .show()
        }
    }

    private fun refreshContent() {
        Toast.makeText(this, "جاري التحديث...", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            LiveTvProvider.clearCache()
            val count = runCatching { Repo.homeSections(forceRefresh = true) }.getOrDefault(emptyList()).sumOf { it.items.size }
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
