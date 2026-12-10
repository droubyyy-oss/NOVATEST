package com.novatv.app.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.novatv.app.R
import com.novatv.app.data.UiPrefs
import com.novatv.app.databinding.ActivityCustomizeBinding
import com.novatv.app.ui.adapters.SettingRow
import com.novatv.app.ui.adapters.SettingsAdapter
import com.novatv.app.util.ThemeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream

/** "تخصيص" page: appearance, home-screen sections, apps/cache, network & device. */
class CustomizeActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(ThemeManager.wrapScale(newBase))
    }

    private lateinit var b: ActivityCustomizeBinding
    private lateinit var adapter: SettingsAdapter

    private enum class Category(val title: String, val desc: String, val icon: Int) {
        LOOK("المظهر والألوان", "تغيير ألوان التطبيق بالكامل، الخلفية المخصّصة، والإضاءة", R.drawable.ic_whats_new_sparkle),
        SCREEN("تخصيص الشاشة", "إظهار أو إخفاء أي قسم أو عنصر في الرئيسية", R.drawable.ic_customize),
        APPS("إدارة التطبيقات", "الذاكرة المؤقتة وتطبيقات الجهاز", R.drawable.ic_star_rating),
        DEVICE("الشبكة والجهاز", "حالة الرام والتخزين، الشبكة، المداخل وإعدادات النظام", R.drawable.ic_settings)
    }

    private var category = Category.LOOK
    private val categoryViews = mutableMapOf<Category, TextView>()

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) saveBackground(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.apply(this)
        super.onCreate(savedInstanceState)
        b = ActivityCustomizeBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.btnBackSettings.setOnClickListener { finish() }
        b.tvDeviceInfo.text = "Android ${Build.VERSION.RELEASE} • RAM ${ramText()}"
        b.txtVersion.text = "التغييرات بتنطبق على الشاشة الرئيسية فوراً"

        savedInstanceState?.getString("cat")?.let { k -> Category.values().firstOrNull { it.name == k } }?.let { category = it }

        adapter = SettingsAdapter(emptyList()) { onRow(it) }
        b.rvSettings.layoutManager = GridLayoutManager(this, if (resources.configuration.screenWidthDp >= 900) 2 else 1)
        b.rvSettings.adapter = adapter

        for (c in Category.values()) {
            val tv = layoutInflater.inflate(R.layout.item_settings_category, b.categoriesContainer, false) as TextView
            tv.text = c.title
            tv.setCompoundDrawablesRelativeWithIntrinsicBounds(c.icon, 0, 0, 0)
            tv.setOnClickListener { select(c) }
            tv.setOnFocusChangeListener { _, has -> if (has) select(c) }
            categoryViews[c] = tv
            b.categoriesContainer.addView(tv)
        }
        select(category)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("cat", category.name)
    }

    private fun select(c: Category) {
        category = c
        b.tvCategoryTitle.text = c.title
        b.tvCategoryDesc.text = c.desc
        categoryViews.forEach { (k, v) -> v.isSelected = k == c }
        refresh()
    }

    private fun toggle(id: String, title: String, sub: String, icon: Int, on: Boolean) =
        SettingRow(id, title, sub, icon, if (on) "مفعّل" else "معطّل", on)

    private fun isTv() = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    private fun refresh() {
        val rows = when (category) {
            Category.LOOK -> listOf(
                SettingRow("theme", "ألوان التطبيق الكاملة", "تبديل ألوان الواجهة والقوائم والإعدادات بالكامل",
                    R.drawable.ic_whats_new_sparkle, ThemeManager.current(this).label.substringBefore(" ("), true),
                SettingRow("bg", "تعيين خلفية مخصّصة للشاشة",
                    if (UiPrefs.hasCustomBg(this)) "خلفية مخصّصة مفعّلة — اضغط للتغيير أو الإزالة" else "اختر صورة من جهازك كخلفية للشاشة الرئيسية",
                    R.drawable.ic_nav_sources, if (UiPrefs.hasCustomBg(this)) "إزالة / تغيير" else "اختيار صورة", UiPrefs.hasCustomBg(this),
                    isNew = UiPrefs.hasCustomBg(this)),
                toggle("dynlight", "الإضاءة الديناميكية حسب لون الصورة", "إطار البانر يأخذ لون صورة الفيلم المميز",
                    R.drawable.ic_whats_new_sparkle, UiPrefs.dynamicLight(this)),
                toggle("motion", "وضع الأداء السريع (تقليل الحركات)", "إيقاف حركات الظهور التدريجي لتسريع الأجهزة الضعيفة",
                    R.drawable.ic_refresh, UiPrefs.reduceMotion(this))
            )
            Category.SCREEN -> listOf(
                toggle("hero", "البانر المميز", "إظهار أو إخفاء الفيلم المميز أعلى الرئيسية", R.drawable.ic_nav_movies, UiPrefs.showHero(this)),
                toggle("rows", "صفوف الأفلام والمسلسلات", "إظهار أو إخفاء صفوف المحتوى في الرئيسية", R.drawable.ic_nav_series, UiPrefs.showRows(this)),
                toggle("reviews", "شريط تقييمات المستخدمين", "بطاقات التقييم في أسفل الرئيسية", R.drawable.ic_star_rating, UiPrefs.showReviews(this)),
                toggle("clock", "الساعة والتاريخ في الهيدر", "الساعة الرقمية والتاريخ أعلى الشاشة", R.drawable.ic_nav_info, UiPrefs.showClock(this)),
                toggle("weather", "حالة الطقس في الهيدر", "درجة الحرارة وأيقونة الطقس", R.drawable.ic_weather_sun, UiPrefs.showWeather(this)),
                toggle("vpnbtn", "زر الـ VPN السريع في الهيدر", "زر حالة الـ VPN أعلى الشاشة", R.drawable.ic_vpn_shield, UiPrefs.showVpnButton(this))
            )
            Category.APPS -> listOf(
                SettingRow("imgcache", "تفريغ ذاكرة الصور المؤقتة (Cache)", "تحرير الرام وتسريع الواجهة في حال بطء تحميل البوسترات",
                    R.drawable.ic_nav_trash, "تنظيف", true),
                SettingRow("apps", "تطبيقات الجهاز", "فتح قائمة التطبيقات المثبّتة في إعدادات الجهاز",
                    R.drawable.ic_nav_sources, "فتح", true)
            )
            Category.DEVICE -> buildList {
                add(SettingRow("devinfo", "حالة الجهاز والرام والتخزين", "تفاصيل المعالج والذاكرة ومساحة التخزين المتاحة", R.drawable.ic_nav_info, "عرض", true))
                add(SettingRow("wifi", "إعدادات الشبكة والـ Wi-Fi", "الاتصال بشبكات الواي فاي أو فحص الإنترنت", R.drawable.ic_wifi, "فتح", true))
                add(SettingRow("bt", "إعدادات البلوتوث والملحقات", "إقران الريموت أو سماعات البلوتوث أو أذرع التحكم", R.drawable.ic_settings, "فتح", true))
                if (isTv()) add(SettingRow("inputs", "مداخل التلفاز (HDMI / AV)", "التبديل إلى مداخل الريسيفر أو HDMI", R.drawable.ic_tv_input, "فتح", true))
                add(SettingRow("system", "إعدادات النظام الكاملة", "فتح قائمة إعدادات الأندرويد الرسمية للجهاز", R.drawable.ic_settings, "فتح", true))
            }
        }
        adapter.submit(rows)
    }

    private fun onRow(r: SettingRow) {
        when (r.id) {
            "theme" -> {
                val themes = ThemeManager.AppTheme.values()
                val cur = themes.indexOf(ThemeManager.current(this))
                AlertDialog.Builder(this).setTitle("ألوان التطبيق")
                    .setSingleChoiceItems(themes.map { it.label }.toTypedArray(), cur) { d, w ->
                        d.dismiss(); if (w != cur) { ThemeManager.set(this, themes[w]); recreate() }
                    }.setNegativeButton("إلغاء", null).show()
            }
            "bg" -> if (UiPrefs.hasCustomBg(this)) {
                AlertDialog.Builder(this).setTitle("الخلفية المخصّصة")
                    .setItems(arrayOf("اختيار صورة أخرى", "إزالة الخلفية والرجوع للطبيعي")) { _, w ->
                        if (w == 0) pickImage.launch("image/*")
                        else { UiPrefs.setHasCustomBg(this, false); UiPrefs.customBgFile(this).delete(); refresh() }
                    }.show()
            } else pickImage.launch("image/*")
            "dynlight" -> { UiPrefs.setDynamicLight(this, !UiPrefs.dynamicLight(this)); refresh() }
            "motion" -> { UiPrefs.setReduceMotion(this, !UiPrefs.reduceMotion(this)); refresh() }
            "hero" -> { UiPrefs.setShowHero(this, !UiPrefs.showHero(this)); refresh() }
            "rows" -> { UiPrefs.setShowRows(this, !UiPrefs.showRows(this)); refresh() }
            "reviews" -> { UiPrefs.setShowReviews(this, !UiPrefs.showReviews(this)); refresh() }
            "clock" -> { UiPrefs.setShowClock(this, !UiPrefs.showClock(this)); refresh() }
            "weather" -> { UiPrefs.setShowWeather(this, !UiPrefs.showWeather(this)); refresh() }
            "vpnbtn" -> { UiPrefs.setShowVpnButton(this, !UiPrefs.showVpnButton(this)); refresh() }
            "imgcache" -> clearImageCache()
            "apps" -> open(Settings.ACTION_APPLICATION_SETTINGS)
            "devinfo" -> AlertDialog.Builder(this).setTitle("حالة الجهاز").setMessage(deviceReport()).setPositiveButton("إغلاق", null).show()
            "wifi" -> open(Settings.ACTION_WIFI_SETTINGS)
            "bt" -> open(Settings.ACTION_BLUETOOTH_SETTINGS)
            "inputs" -> {
                val ok = listOf(Intent("com.android.tv.action.VIEW_INPUTS"), Intent("android.settings.TV_INPUT_SETTINGS"))
                    .any { runCatching { startActivity(it) }.isSuccess }
                if (!ok) Toast.makeText(this, "مداخل التلفاز (HDMI) غير متوفرة على هذا الجهاز", Toast.LENGTH_SHORT).show()
            }
            "system" -> open(Settings.ACTION_SETTINGS)
        }
    }

    private fun open(action: String) {
        runCatching { startActivity(Intent(action)) }
            .recoverCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
            .onFailure { Toast.makeText(this, "تعذر فتح الإعدادات", Toast.LENGTH_SHORT).show() }
    }

    private fun ramText(): String {
        val mi = ActivityManager.MemoryInfo().also { getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        return "${(mi.totalMem - mi.availMem) / 1048576}/${mi.totalMem / 1048576} MB"
    }

    private fun deviceReport(): String {
        val st = StatFs(Environment.getDataDirectory().path)
        val free = st.availableBytes / 1_073_741_824.0
        val total = st.totalBytes / 1_073_741_824.0
        return "الجهاز: ${Build.MANUFACTURER} ${Build.MODEL}\n" +
            "أندرويد: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
            "المعالج: ${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()} • ${Runtime.getRuntime().availableProcessors()} أنوية\n" +
            "الرام المستخدمة: ${ramText()}\n" +
            String.format("التخزين المتاح: %.1f من %.1f GB", free, total)
    }

    @OptIn(ExperimentalCoilApi::class)
    private fun clearImageCache() {
        lifecycleScope.launch {
            imageLoader.memoryCache?.clear()
            withContext(Dispatchers.IO) { runCatching { imageLoader.diskCache?.clear() } }
            Toast.makeText(this@CustomizeActivity, "تم تفريغ ذاكرة الصور", Toast.LENGTH_SHORT).show()
        }
    }

    /** Copies the picked image into app storage, cropped to the screen shape. */
    private fun saveBackground(uri: Uri) {
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val dm = resources.displayMetrics
                    val sw = maxOf(dm.widthPixels, dm.heightPixels)
                    val sh = minOf(dm.widthPixels, dm.heightPixels)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    var sample = 1
                    while (bounds.outWidth / (sample * 2) >= sw && bounds.outHeight / (sample * 2) >= sh) sample *= 2
                    val src = contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                    } ?: error("decode")
                    // center-crop to the landscape screen ratio
                    val target = sw.toFloat() / sh
                    var w = src.width; var h = (w / target).toInt()
                    if (h > src.height) { h = src.height; w = (h * target).toInt() }
                    val crop = Bitmap.createBitmap(src, (src.width - w) / 2, (src.height - h) / 2, w, h)
                    val out = Bitmap.createScaledBitmap(crop, minOf(w, sw), (minOf(w, sw) / target).toInt(), true)
                    FileOutputStream(UiPrefs.customBgFile(this@CustomizeActivity)).use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                }.isSuccess
            }
            if (ok) {
                UiPrefs.setHasCustomBg(this@CustomizeActivity, true)
                Toast.makeText(this@CustomizeActivity, "تم تعيين الخلفية", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this@CustomizeActivity, "تعذر استخدام هذه الصورة", Toast.LENGTH_SHORT).show()
            }
            refresh()
        }
    }
}
