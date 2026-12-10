package com.novatv.app.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.novatv.app.R
import com.novatv.app.data.ContentType
import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem
import com.novatv.app.data.Review
import com.novatv.app.data.ReviewsRepo
import com.novatv.app.data.UiPrefs
import com.novatv.app.data.WeatherRepo
import com.novatv.app.databinding.DialogRateBinding
import com.novatv.app.ui.adapters.ReviewsAdapter
import com.novatv.app.util.ThemeManager
import android.Manifest
import android.content.pm.PackageManager
import android.app.UiModeManager
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.provider.Settings
import android.content.res.ColorStateList
import com.novatv.app.data.source.LiveTvProvider
import com.novatv.app.data.source.Repo
import com.novatv.app.databinding.ActivityMainBinding
import com.novatv.app.ui.adapters.PosterAdapter
import com.novatv.app.util.CrashReporter
import com.novatv.app.vpn.VpnManager
import com.novatv.app.vpn.VpnQuickConnectDialog
import com.novatv.app.vpn.VpnStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.novatv.app.util.ThemeManager.wrapScale(newBase))
    }

    private lateinit var b: ActivityMainBinding
    private var featured: MediaItem? = null
    private var loadJob: Job? = null
    private var appliedTheme: ThemeManager.AppTheme? = null
    private var appliedScale = 0
    private val reviewsAdapter = ReviewsAdapter(emptyList())

    private val locationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { loadWeather() }

    private val clockHandler = Handler(Looper.getMainLooper())
    private val clockRunnable = object : Runnable {
        override fun run() {
            updateClock()
            clockHandler.postDelayed(this, 15_000L)
        }
    }

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            VpnManager.connect(this)
        } else {
            Toast.makeText(this, "لم يتم منح إذن تشغيل VPN", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.apply(this)
        appliedTheme = ThemeManager.current(this)
        appliedScale = ThemeManager.scaleIndex(this)
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        setupSidebar()
        setupTopBar()
        setupHero()
        setupReviews()
        observeVpnState()
        loadHome(forceRefresh = false)
        askLocationOnceThenLoadWeather()
        b.navLive.requestFocus()
        CrashReporter.showIfCrashed(this)
    }

    override fun onResume() {
        super.onResume()
        if (appliedTheme != ThemeManager.current(this) || appliedScale != ThemeManager.scaleIndex(this)) { recreate(); return }
        clockHandler.postDelayed(clockRunnable, 15_000L)
        applyHomePrefs()
    }

    /** Re-reads the display preferences (weather, banner, reviews, clock) and updates the screen. */
    private fun applyHomePrefs() {
        updateClock()
        if (UiPrefs.showWeather(this)) loadWeather() else showWeatherPill(false)
        b.heroCard.visibility = if (UiPrefs.showHero(this)) View.VISIBLE else View.GONE
        b.rowsContainer.visibility = if (UiPrefs.showRows(this)) View.VISIBLE else View.GONE
        b.btnVpnMain.visibility = if (UiPrefs.showVpnButton(this)) View.VISIBLE else View.GONE
        val clock = if (UiPrefs.showClock(this)) View.VISIBLE else View.GONE
        b.tvClockTime.visibility = clock
        b.tvClockDate.visibility = clock
        applyCustomBackground()
        featured?.let { applyHeroLight(it) }
        updateWifi()
        fitTopBar()
        val showReviews = UiPrefs.showReviews(this)
        listOf(b.tvReviewsTitle.parent as View, b.rvReviews).forEach {
            it.visibility = if (showReviews) View.VISIBLE else View.GONE
        }
        if (!showReviews) b.tvReviewsEmpty.visibility = View.GONE else loadReviews()
    }

    override fun onPause() {
        super.onPause()
        clockHandler.removeCallbacks(clockRunnable)
    }

    private val netCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = runOnUiThread { updateWifi() }
        override fun onLost(network: Network) = runOnUiThread { updateWifi() }
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = runOnUiThread { updateWifi() }
    }

    override fun onStart() {
        super.onStart()
        runCatching { getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(netCallback) }
    }

    override fun onStop() {
        super.onStop()
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(netCallback) }
    }

    /** Wi-Fi icon: green when connected over Wi-Fi (or Ethernet on TVs), crossed red otherwise. */
    private fun updateWifi() {
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = runCatching { cm.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
        val onWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        b.imgWifi.setImageResource(if (onWifi) R.drawable.ic_wifi else R.drawable.ic_wifi_off)
        b.imgWifi.imageTintList = ColorStateList.valueOf(Color.parseColor(if (onWifi) "#FF22C55E" else "#FFEF4444"))
    }

    /** Keeps the top bar on one line on every screen: drops labels/date when it does not fit. */
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    /** Expiry of the user's subscription (Xtream), or Unlimited. */
    private fun expiryText(): String {
        val exp = com.novatv.app.data.PlaylistRepo.active(this)?.expiry ?: 0L
        return if (exp > 0) SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(exp * 1000)) else "Unlimited"
    }

    private fun fitTopBar() {
        val bar = b.topBar
        bar.post {
            fun overflows(): Boolean {
                var sum = 0
                for (i in 0 until bar.childCount) {
                    val c = bar.getChildAt(i)
                    if (c.visibility == View.GONE || (c.layoutParams as LinearLayout.LayoutParams).weight > 0f) continue
                    c.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
                    val lp = c.layoutParams as LinearLayout.LayoutParams
                    sum += c.measuredWidth + lp.marginStart + lp.marginEnd
                }
                return sum + dp(10) > bar.width
            }
            // start from the full bar, then shrink step by step; the date is the last thing to go
            listOf(b.btnHomeRate, b.btnHomeWhatsNew, b.btnHomeCustomize).forEach { it.compoundDrawablePadding = dp(6) }
            b.btnHomeRate.text = "قيّم"; b.btnHomeWhatsNew.text = "ما الجديد"; b.btnHomeCustomize.text = "تخصيص"
            b.tvClockDate.visibility = if (UiPrefs.showClock(this)) View.VISIBLE else View.GONE
            b.tvExpiry.visibility = View.VISIBLE
            b.tvExpiry.text = "Expiry: ${expiryText()}"
            if (overflows()) b.tvExpiry.text = expiryText()
            if (overflows()) { b.btnHomeWhatsNew.text = ""; b.btnHomeCustomize.text = ""; b.btnHomeWhatsNew.compoundDrawablePadding = 0; b.btnHomeCustomize.compoundDrawablePadding = 0 }
            if (overflows()) { b.btnHomeRate.text = ""; b.btnHomeRate.compoundDrawablePadding = 0 }
            if (overflows()) b.tvExpiry.visibility = View.GONE
            if (overflows()) b.tvClockDate.visibility = View.GONE
        }
    }


    // ---------- Sidebar ----------

    private fun setupSidebar() {
        b.navLive.setOnClickListener { openLocked(com.novatv.app.util.ParentalLock.Section.LIVE, LiveTvActivity::class.java) }
        b.navMovies.setOnClickListener { openLocked(com.novatv.app.util.ParentalLock.Section.MOVIES, MoviesActivity::class.java) }
        b.navSeries.setOnClickListener { openLocked(com.novatv.app.util.ParentalLock.Section.SERIES, SeriesActivity::class.java) }
        b.navSearch.setOnClickListener { open(SearchActivity::class.java) }
        b.navSettings.setOnClickListener { openLocked(com.novatv.app.util.ParentalLock.Section.SETTINGS, SettingsActivity::class.java) }
        // "Change playlist": placeholder for now, wired up later
        b.navChangeList.setOnClickListener { com.novatv.app.util.ParentalLock.require(this, com.novatv.app.util.ParentalLock.Section.PLAYLISTS) { } }
        b.navRefresh.setOnClickListener { loadHome(forceRefresh = true) }
        b.navExit.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("خروج")
                .setMessage("هل تريد إغلاق التطبيق؟")
                .setPositiveButton("نعم") { _, _ -> finishAffinity() }
                .setNegativeButton("إلغاء", null)
                .show()
        }
    }

    private fun open(cls: Class<*>) = startActivity(Intent(this, cls))

    /** Opens a screen, asking for the parental PIN first if that section is locked. */
    private fun openLocked(section: com.novatv.app.util.ParentalLock.Section, cls: Class<*>) =
        com.novatv.app.util.ParentalLock.require(this, section) { open(cls) }

    // ---------- Top bar ----------

    private fun isTv(): Boolean {
        val ui = getSystemService(UI_MODE_SERVICE) as UiModeManager
        return ui.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    }

    private fun setupTopBar() {
        // Device settings (phone or TV system settings)
        b.btnSystemSettings.setOnClickListener {
            runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }
                .onFailure { Toast.makeText(this, "تعذر فتح إعدادات الجهاز", Toast.LENGTH_SHORT).show() }
        }
        // TV inputs (HDMI / AV): only meaningful on Android TV, hidden on phones
        b.btnTvInputs.visibility = if (isTv()) View.VISIBLE else View.GONE
        b.btnTvInputs.setOnClickListener { openTvInputs() }
        b.btnHomeCustomize.setOnClickListener { openLocked(com.novatv.app.util.ParentalLock.Section.CUSTOMIZE, CustomizeActivity::class.java) }
        b.btnVpnMain.setOnClickListener {
            VpnQuickConnectDialog(this, vpnPermissionLauncher).show()
        }
        b.btnHomeWhatsNew.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("ما الجديد في الجود+")
                .setMessage(
                    "• واجهة جديدة بالكامل بهوية الجود+\n" +
                        "• قائمة جانبية سريعة وصفوف محتوى في الرئيسية\n" +
                        "• المشغّل يجرب رابطاً آخر تلقائياً إذا فشل الأول\n" +
                        "• VPN مدمج و DNS آمن\n" +
                        "• المصادر المفعّلة: " + Repo.providerNames().joinToString("، ")
                )
                .setPositiveButton("حسناً", null)
                .show()
        }
    }

    private fun openTvInputs() {
        val candidates = listOf(
            Intent("com.android.tv.action.VIEW_INPUTS"),
            Intent("android.settings.TV_INPUT_SETTINGS"),
            Intent().setClassName("com.android.tv.settings", "com.android.tv.settings.device.display.inputs.InputsActivity"),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (i in candidates) {
            if (runCatching { startActivity(i) }.isSuccess) return
        }
        Toast.makeText(this, "مداخل التلفاز (HDMI) غير متوفرة على هذا الجهاز", Toast.LENGTH_SHORT).show()
    }

    private fun showThemeDialog() {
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

    private fun showWeatherPill(show: Boolean) {
        val v = if (show) View.VISIBLE else View.GONE
        b.tvWeather.visibility = v
        b.sepWeather.visibility = v
    }

    // ---------- Weather ----------

    private fun askLocationOnceThenLoadWeather() {
        val prefs = getSharedPreferences("aljoud_ui", MODE_PRIVATE)
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted && !prefs.getBoolean("asked_location", false) && UiPrefs.showWeather(this)) {
            prefs.edit().putBoolean("asked_location", true).apply()
            locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        } else {
            loadWeather()
        }
    }

    private fun loadWeather() {
        if (!UiPrefs.showWeather(this)) return
        lifecycleScope.launch {
            val w = runCatching { WeatherRepo.current(this@MainActivity) }.getOrNull()
            if (w != null) {
                b.tvWeather.text = "${w.emoji} ${w.tempC}°C"
                showWeatherPill(true)
            } else {
                showWeatherPill(false)
            }
            fitTopBar()
        }
    }

    // ---------- Reviews ----------

    private fun setupReviews() {
        b.rvReviews.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        b.rvReviews.adapter = reviewsAdapter
        b.btnHomeRate.setOnClickListener { showRateDialog() }
        b.btnAddReview.setOnClickListener { showRateDialog() }
    }

    private fun loadReviews() {
        lifecycleScope.launch {
            val list = runCatching { ReviewsRepo.list(this@MainActivity) }.getOrNull()
            if (list == null) {
                b.tvReviewsEmpty.text = "تعذر تحميل التقييمات حالياً"
                b.tvReviewsEmpty.visibility = View.VISIBLE
                return@launch
            }
            reviewsAdapter.submit(list)
            if (list.isEmpty()) {
                b.tvReviewsEmpty.text = "لا توجد تقييمات بعد — كن أول من يقيّم الجود+"
                b.tvReviewsEmpty.visibility = View.VISIBLE
                b.tvReviewsTitle.text = "تقييمات المستخدمين"
            } else {
                b.tvReviewsEmpty.visibility = View.GONE
                val avg = list.map { it.rating }.average().toFloat()
                b.tvReviewsTitle.text = "تقييمات المستخدمين  •  ★ ${ReviewsAdapter.formatRating((avg * 10).toInt() / 10f)}  (${list.size})"
            }
        }
    }

    private fun showRateDialog() {
        val d = DialogRateBinding.inflate(layoutInflater)
        d.rateBar.setOnRatingBarChangeListener { _, rating, _ ->
            d.tvRateValue.text = "${ReviewsAdapter.formatRating(rating)} / 5"
        }
        val dialog = AlertDialog.Builder(this)
            .setView(d.root)
            .setPositiveButton("إرسال التقييم", null)
            .setNegativeButton("إلغاء", null)
            .create()
        dialog.setOnShowListener {
            d.rateBar.requestFocus()
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = d.etRateName.text.toString().trim()
                val comment = d.etRateComment.text.toString().trim()
                val rating = d.rateBar.rating
                val problem = ReviewsRepo.validate(name, rating, comment)
                if (problem != null) {
                    Toast.makeText(this, problem, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                it.isEnabled = false
                lifecycleScope.launch {
                    val ok = runCatching {
                        ReviewsRepo.add(this@MainActivity, Review(name, rating, comment, System.currentTimeMillis()))
                    }.isSuccess
                    if (ok) {
                        Toast.makeText(this@MainActivity, "شكراً! تم إرسال تقييمك", Toast.LENGTH_SHORT).show()
                        dialog.dismiss()
                        loadReviews()
                    } else {
                        it.isEnabled = true
                        Toast.makeText(this@MainActivity, "تعذر إرسال التقييم — تأكد من الإنترنت", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
        dialog.show()
    }

    private fun updateClock() {
        val now = Date()
        val pattern = if (UiPrefs.use24h(this)) "HH:mm" else "hh:mm a"
        b.tvClockTime.text = SimpleDateFormat(pattern, Locale.US).format(now)
        b.tvClockDate.text = SimpleDateFormat("EEE d MMM", Locale("ar")).format(now)
    }

    // ---------- Featured banner ----------

    private fun setupHero() {
        b.btnHeroPlay.setOnClickListener {
            val item = featured
            if (item == null) {
                Toast.makeText(this, "المحتوى لسا عم يتحمّل...", Toast.LENGTH_SHORT).show()
            } else {
                openDetails(item)
            }
        }
        b.btnHeroLive.setOnClickListener { openLocked(com.novatv.app.util.ParentalLock.Section.LIVE, LiveTvActivity::class.java) }
        b.btnHeroSeries.setOnClickListener { openLocked(com.novatv.app.util.ParentalLock.Section.SERIES, SeriesActivity::class.java) }
    }

    /** User-picked home background (from Customize), or the theme background. */
    private fun applyCustomBackground() {
        val f = UiPrefs.customBgFile(this)
        if (UiPrefs.hasCustomBg(this) && f.exists()) {
            val bmp = android.graphics.BitmapFactory.decodeFile(f.absolutePath)
            if (bmp != null) { b.homeRoot.background = android.graphics.drawable.BitmapDrawable(resources, bmp); return }
        }
        val tv = android.util.TypedValue()
        theme.resolveAttribute(R.attr.ajBackground, tv, true)
        b.homeRoot.setBackgroundResource(tv.resourceId)
    }

    /** Dynamic lighting: banner border and badge take the main color of the featured poster. */
    private fun applyHeroLight(item: MediaItem) {
        val accent = ThemeManager.color(this, R.attr.ajAccent2)
        if (!UiPrefs.dynamicLight(this)) {
            b.heroCard.strokeColor = accent
            b.tvHeroBadge.backgroundTintList = null
            return
        }
        val url = item.backdropUrl.ifBlank { item.imageUrl }.ifBlank { return }
        lifecycleScope.launch {
            val req = coil.request.ImageRequest.Builder(this@MainActivity).data(url).allowHardware(false).build()
            val bmp = (runCatching { coil.Coil.imageLoader(this@MainActivity).execute(req).drawable }.getOrNull()
                as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return@launch
            val palette = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                androidx.palette.graphics.Palette.from(bmp).generate()
            }
            val c = palette.getVibrantColor(palette.getDominantColor(accent))
            b.heroCard.strokeColor = c
            b.tvHeroBadge.backgroundTintList = ColorStateList.valueOf(c)
        }
    }

    private fun showFeatured(item: MediaItem) {
        featured = item
        b.tvHeroTitle.text = item.title
        b.tvHeroMeta.text = listOf(
            item.year.takeIf { it.isNotBlank() && it != "LIVE" },
            item.category.takeIf { it.isNotBlank() },
            item.source.takeIf { it.isNotBlank() }
        ).filterNotNull().joinToString(" • ")
        b.imgHeroBackdrop.load(item.backdropUrl.ifBlank { item.imageUrl }.ifBlank { null }) {
            crossfade(!UiPrefs.reduceMotion(this@MainActivity))
        }
        applyHeroLight(item)
    }

    // ---------- Content ----------

    private fun loadHome(forceRefresh: Boolean) {
        if (loadJob?.isActive == true) return
        b.refreshProgress.visibility = View.VISIBLE
        b.heroLoading.visibility = View.VISIBLE
        b.tvHomeEmpty.visibility = View.GONE
        loadJob = lifecycleScope.launch {
            if (forceRefresh) runCatching { LiveTvProvider.loadCategories(forceRefresh = true) }
            val sections = runCatching { Repo.homeSections(forceRefresh) }.getOrDefault(emptyList())
                .filter { sec -> sec.items.any { it.type != ContentType.LIVE } }
            b.refreshProgress.visibility = View.GONE
            b.heroLoading.visibility = View.GONE

            if (sections.isEmpty()) {
                b.tvHeroTitle.text = "لا يوجد محتوى حالياً"
                b.tvHomeEmpty.visibility = View.VISIBLE
                if (forceRefresh) Toast.makeText(this@MainActivity, "تعذر الوصول للمصادر — جرّب تفعيل VPN", Toast.LENGTH_LONG).show()
                return@launch
            }
            val all = sections.flatMap { it.items }
            val hero = all.firstOrNull { it.featured && it.backdropUrl.isNotBlank() }
                ?: all.firstOrNull { it.backdropUrl.isNotBlank() }
                ?: all.firstOrNull { it.imageUrl.isNotBlank() }
                ?: all.first()
            showFeatured(hero)
            renderRows(sections)
            if (forceRefresh) {
                Toast.makeText(this@MainActivity, "تم تحديث المصادر (${all.size} عنصر)", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun renderRows(sections: List<HomeSection>) {
        val container = b.rowsContainer
        container.removeAllViews()
        val font = ResourcesCompat.getFont(this, R.font.meme)
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        for (section in sections.take(12)) {
            val items = section.items.filter { it.type != ContentType.LIVE }.take(25)
            if (items.isEmpty()) continue

            val header = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(18), dp(4), dp(8))
            }
            val title = TextView(this).apply {
                text = section.title
                setTextColor(Color.WHITE)
                textSize = 16f
                typeface = font
                paint.isFakeBoldText = true
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val showAll = TextView(this).apply {
                text = "عرض الكل"
                setTextColor(com.novatv.app.util.ThemeManager.color(this@MainActivity, R.attr.ajAccent1))
                textSize = 12f
                typeface = font
                setPadding(dp(14), dp(6), dp(14), dp(6))
                background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_aj_pill)
                isFocusable = true
                isClickable = true
                setOnClickListener {
                    startActivity(
                        Intent(this@MainActivity, SectionListActivity::class.java)
                            .putExtra("title", section.title)
                            .putParcelableArrayListExtra("items", ArrayList(section.items))
                    )
                }
            }
            header.addView(title)
            header.addView(showAll)

            val row = RecyclerView(this).apply {
                layoutManager = LinearLayoutManager(this@MainActivity, LinearLayoutManager.HORIZONTAL, false)
                adapter = PosterAdapter(items) { openDetails(it) }
                clipToPadding = false
                setPadding(dp(2), 0, dp(2), 0)
                isNestedScrollingEnabled = false
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            container.addView(header)
            container.addView(row)
        }
    }

    private fun openDetails(item: MediaItem) {
        val sec = when (item.type) {
            ContentType.SERIES -> com.novatv.app.util.ParentalLock.Section.SERIES
            ContentType.LIVE, ContentType.SPORT -> com.novatv.app.util.ParentalLock.Section.LIVE
            else -> com.novatv.app.util.ParentalLock.Section.MOVIES
        }
        com.novatv.app.util.ParentalLock.require(this, sec) {
            startActivity(Intent(this, DetailsActivity::class.java).putExtra("item", item))
        }
    }

    private fun showSourceSwitcherDialog() {
        val sources = Repo.providerNames()
        AlertDialog.Builder(this)
            .setTitle("تصفح حسب المصدر")
            .setItems(sources.toTypedArray()) { _, which ->
                val chosen = sources[which]
                val options = arrayOf("عرض الأفلام من $chosen", "عرض المسلسلات من $chosen")
                AlertDialog.Builder(this)
                    .setTitle(chosen)
                    .setItems(options) { _, mode ->
                        val cls = if (mode == 0) MoviesActivity::class.java else SeriesActivity::class.java
                        startActivity(Intent(this, cls).putExtra("filterSource", chosen))
                    }
                    .show()
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    // ---------- VPN ----------

    private fun observeVpnState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                VpnManager.state.collect { state ->
                    when (state.status) {
                        VpnStatus.CONNECTED -> {
                            b.tvVpnStatusMain.text = "VPN: ON"
                            b.tvVpnStatusMain.setTextColor(Color.parseColor("#FF22C55E"))
                            b.dotVpnStatusMain.imageTintList = ColorStateList.valueOf(Color.parseColor("#FF22C55E"))
                        }
                        VpnStatus.CONNECTING -> {
                            b.tvVpnStatusMain.text = "VPN: ..."
                            b.tvVpnStatusMain.setTextColor(Color.parseColor("#FFFACC15"))
                            b.dotVpnStatusMain.imageTintList = ColorStateList.valueOf(Color.parseColor("#FFFACC15"))
                        }
                        VpnStatus.DISCONNECTED, VpnStatus.ERROR -> {
                            b.tvVpnStatusMain.text = "VPN: OFF"
                            b.tvVpnStatusMain.setTextColor(Color.WHITE)
                            b.dotVpnStatusMain.imageTintList = ColorStateList.valueOf(Color.parseColor("#FFEF4444"))
                        }
                    }
                }
            }
        }
    }
}
