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
import com.novatv.app.data.PlaylistRepo
import com.novatv.app.util.ParentalLock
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
        val family = UiPrefs.familyMode(this)
        val autoNext = UiPrefs.autoNext(this)
        val pl = PlaylistRepo.active(this)
        val pinOn = ParentalLock.hasPin(this)
        adapter.submit(
            listOf(
                SettingRow("uiscale", "حجم الواجهة والأيقونات والخط", uiScaleDescriptions[scaleIdx],
                    R.drawable.ic_customize, UiPrefs.uiScaleLabels[scaleIdx].substringBefore(" ("), true),
                SettingRow("theme", "مظهر التطبيق (التصميم)", ThemeManager.current(this).label,
                    R.drawable.ic_whats_new_sparkle, ThemeManager.current(this).label.substringBefore(" ("), true),
                SettingRow("clock", "تنسيق الوقت (الساعة)", if (clock24) "نظام 24 ساعة (مثال: 20:30)" else "نظام 12 ساعة (مثال: 08:30 م)",
                    R.drawable.ic_nav_info, if (clock24) "24H" else "12H", true),
                SettingRow("resize", "أبعاد الشاشة الافتراضية", UiPrefs.resizeLabels[UiPrefs.playerResize(this)].substringAfter("— "),
                    R.drawable.ic_fullscreen, UiPrefs.resizeShort[UiPrefs.playerResize(this)], true),
                SettingRow("pmode", "وضع المشغّل وسرعة البث", UiPrefs.playerModeLabels[UiPrefs.playerMode(this)].substringBefore(" —"),
                    R.drawable.ic_play_filled, listOf("Turbo", "Deep", "متوازن")[UiPrefs.playerMode(this)], true),
                SettingRow("lformat", "صيغة قنوات البث المباشر", UiPrefs.liveFormatLabels[UiPrefs.liveFormat(this)],
                    R.drawable.ic_nav_live, if (UiPrefs.liveFormat(this) == 1) "TS" else "M3U8", true),
                SettingRow("lview", "طريقة عرض البث المباشر", UiPrefs.liveViewLabels[UiPrefs.liveView(this)].substringBefore(" —"),
                    R.drawable.ic_tv_input, if (UiPrefs.liveView(this) == 1) "رسيفر" else "كلاسيكي", true, isNew = true),
                SettingRow("favorites", "المفضلة", "عدد العناصر المحفوظة: $favCount",
                    R.drawable.ic_nav_heart, if (favCount > 0) "مسح" else "فارغة", favCount > 0),
                SettingRow("dlnet", "شبكة تحميل الأفلام والمسلسلات", UiPrefs.downloadNetLabels[UiPrefs.downloadNet(this)],
                    R.drawable.ic_download_cloud, listOf("الكل", "واي فاي", "بيانات")[UiPrefs.downloadNet(this)], true),
                SettingRow("family", "الوضع العائلي (تخطي المشاهد +18)",
                    if (family) "مفعّل: فلترة المحتوى المخصص للبالغين" else "معطّل: عرض جميع المحتويات والقنوات",
                    R.drawable.ic_lock, if (family) "مفعّل" else "معطّل", family),
                SettingRow("autonext", "تشغيل الحلقة التالية تلقائياً",
                    if (autoNext) "الانتقال تلقائياً للحلقة التالية عند انتهاء الحالية" else "التوقف عند انتهاء الحلقة",
                    R.drawable.ic_forward_10, if (autoNext) "مفعّل" else "معطّل", autoNext),
                SettingRow("playlists", "إدارة وتبديل قوائم التشغيل",
                    "القائمة النشطة: " + (pl?.name ?: "المحتوى المجاني") + " • التبديل أو الحذف",
                    R.drawable.ic_playlist, "القوائم", true),
                SettingRow("addpl", "إضافة قائمة تشغيل جديدة", "Xtream Codes، رابط M3U، كود التفعيل السريع",
                    R.drawable.ic_customize, "جديد +", true, isNew = pl == null),
                SettingRow("sync", "تحديث القنوات والاشتراك", "مزامنة مع السيرفر وسحب أحدث القنوات والأفلام والمسلسلات",
                    R.drawable.ic_refresh, "مزامنة", true),
                SettingRow("subinfo", "تفاصيل الاشتراك الحالي", pl?.let { "${it.name} • ${if (it.isXtream) "Xtream Codes API" else "M3U"}" } ?: "القائمة النشطة: المحتوى المجاني",
                    R.drawable.ic_nav_info, if (pl != null) "نشط" else "—", pl != null),
                SettingRow("update", "التحقق من تحديث التطبيق", "الإصدار المثبّت: v${BuildConfig.VERSION_NAME} • يدعم أندرويد 7.0+",
                    R.drawable.ic_refresh, "v${BuildConfig.VERSION_NAME}", true),
                SettingRow("about", "حول التطبيق (الجود+)", "مشغّل الوسائط الذكي لأجهزة التلفزيون والشاشات",
                    R.drawable.ic_nav_info, "الجود+", true),
                SettingRow("cache", "تنظيف الذاكرة المؤقتة (الكاش)", "تحرير مساحة التخزين وتحسين سرعة التطبيق وأدائه",
                    R.drawable.ic_nav_trash, "تنظيف", true),
                SettingRow("support", "الدعم الفني المباشر (واتساب)", "تواصل مباشر مع فريق الدعم الفني",
                    R.drawable.ic_nav_info, "دعم 24/7", true),
                SettingRow("customize", "تخصيص الشاشة الرئيسية", "الخلفية، الإضاءة، وإظهار أو إخفاء أقسام الرئيسية",
                    R.drawable.ic_customize, "فتح", true),
                SettingRow("vpn", "اتصال VPN السريع", "تجاوز الحجب واختيار الخادم",
                    R.drawable.ic_vpn_shield, if (vpnOn) "ON" else "OFF", vpnOn),
                SettingRow("doh", "DNS آمن (DoH)", "تشفير طلبات DNS عبر Cloudflare لتجاوز حجب المواقع",
                    R.drawable.ic_nav_dns, if (doh) "مفعّل" else "معطّل", doh),
                SettingRow("system", "إعدادات الجهاز", "فتح إعدادات الهاتف أو التلفاز",
                    R.drawable.ic_settings, "فتح", true),
                SettingRow("parental", "الحماية الأبوية وقفل الأقسام", "قفل أو فتح أي قسم في التطبيق برمز سري من 4 أرقام",
                    R.drawable.ic_lock, if (pinOn) "🔒 مفعّل" else "إعداد", pinOn)
            )
        )
    }

    private fun choose(title: String, options: List<String>, current: Int, onPick: (Int) -> Unit) {
        AjDialog.choose(this, title, options, current, R.drawable.ic_settings, onPick)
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
            "clock" -> choose(row.title, listOf("نظام 12 ساعة (مثال: 08:30 م)", "نظام 24 ساعة (مثال: 20:30)"), if (UiPrefs.use24h(this)) 1 else 0) {
                UiPrefs.setUse24h(this, it == 1); refreshRows()
            }
            "resize" -> choose(row.title, UiPrefs.resizeLabels, UiPrefs.playerResize(this)) { UiPrefs.setPlayerResize(this, it); refreshRows() }
            "pmode" -> choose(row.title, UiPrefs.playerModeLabels, UiPrefs.playerMode(this)) { UiPrefs.setPlayerMode(this, it); refreshRows() }
            "lformat" -> choose(row.title, UiPrefs.liveFormatLabels, UiPrefs.liveFormat(this)) {
                UiPrefs.setLiveFormat(this, it); LiveTvProvider.clearCache(); refreshRows()
            }
            "lview" -> choose(row.title, UiPrefs.liveViewLabels, UiPrefs.liveView(this)) { UiPrefs.setLiveView(this, it); refreshRows() }
            "dlnet" -> choose(row.title, UiPrefs.downloadNetLabels, UiPrefs.downloadNet(this)) { UiPrefs.setDownloadNet(this, it); refreshRows() }
            "family" -> choose(row.title, listOf("معطّل — عرض جميع المحتويات والقنوات", "مفعّل — فلترة المحتوى المخصص للبالغين"),
                if (UiPrefs.familyMode(this)) 1 else 0) { UiPrefs.setFamilyMode(this, it == 1); refreshRows() }
            "autonext" -> choose(row.title, listOf("مفعّل — الانتقال تلقائياً للحلقة التالية", "معطّل — التوقف عند انتهاء الحلقة"),
                if (UiPrefs.autoNext(this)) 0 else 1) { UiPrefs.setAutoNext(this, it == 0); refreshRows() }
            "addpl" -> ParentalLock.require(this, ParentalLock.Section.PLAYLISTS) { PlaylistUi.add(this, lifecycleScope) { refreshRows() } }
            "playlists" -> ParentalLock.require(this, ParentalLock.Section.PLAYLISTS) { PlaylistUi.manager(this, lifecycleScope) { refreshRows() } }
            "support" -> { /* WhatsApp link will be added later */ }
            "sync" -> refreshContent()
            "subinfo" -> PlaylistUi.subscription(this)
            "update" -> AjDialog.message(this, "التحقق من تحديث التطبيق",
                "الإصدار المثبّت: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\nالحد الأدنى المدعوم: Android 7.0+\n\nأنت تستخدم آخر إصدار متاح على هذا الجهاز.",
                icon = R.drawable.ic_refresh)
            "about" -> AjDialog.message(this, "الجود+ ALJOUD+",
                    "مشغّل الوسائط الذكي لأجهزة التلفزيون والشاشات\n" +
                        "الإصدار: v${BuildConfig.VERSION_NAME}\n\n" +
                        "• محرك تشغيل سريع وبدء لحظي للقنوات والأفلام\n" +
                        "• دعم أندرويد 7.0 فما فوق\n" +
                        "• تنقّل متكامل وسلس بريموت التلفزيون\n" +
                        "• يدعم الروابط المباشرة، Xtream Codes و M3U\n\n" +
                        "جميع الحقوق محفوظة © 2026"
                , "إغلاق", icon = R.drawable.ic_nav_info)
            "cache" -> AjDialog.confirm(this, row.title, "حذف الصور والقوائم المخزّنة؟ (المفضلة والإعدادات ما بتنحذف)",
                "تنظيف", { clearCaches() }, R.drawable.ic_nav_trash)
            "favorites" -> if (FavoritesManager.getAll(this).isEmpty()) {
                Toast.makeText(this, "لا توجد عناصر في المفضلة", Toast.LENGTH_SHORT).show()
            } else {
                AjDialog.confirm(this, "مسح المفضلة", "هل تريد حذف كل العناصر من المفضلة؟", "مسح",
                    { FavoritesManager.clear(this); refreshRows() }, R.drawable.ic_nav_heart)
            }
            "customize" -> ParentalLock.require(this, ParentalLock.Section.CUSTOMIZE) {
                startActivity(Intent(this, CustomizeActivity::class.java))
            }
            "vpn" -> VpnQuickConnectDialog(this, vpnPermissionLauncher).show()
            "doh" -> {
                val enabled = !AppConfig.isDohEnabled(this)
                AppConfig.setDohEnabled(this, enabled)
                Http.dohEnabled = enabled
                Repo.clearCache()
                refreshRows()
            }
            "system" -> runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
                .onFailure { Toast.makeText(this, "تعذر فتح إعدادات الجهاز", Toast.LENGTH_SHORT).show() }
            "parental" -> {
                val go = { startActivity(Intent(this, ParentalActivity::class.java)) }
                if (ParentalLock.hasPin(this)) ParentalLock.askPin(this, "الحماية الأبوية", go) else go()
            }
        }
    }

    private fun refreshContent() {
        Toast.makeText(this, "جاري التحديث...", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            LiveTvProvider.clearCache()
            val live = runCatching { LiveTvProvider.loadCategories(forceRefresh = true) }.getOrDefault(emptyList())
                .firstOrNull()?.channels?.size ?: 0
            val count = live + runCatching { Repo.homeSections(forceRefresh = true) }.getOrDefault(emptyList()).sumOf { it.items.size }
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
