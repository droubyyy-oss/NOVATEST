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
    private lateinit var b: ActivityMainBinding
    private var featured: MediaItem? = null
    private var loadJob: Job? = null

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
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        setupSidebar()
        setupTopBar()
        setupHero()
        observeVpnState()
        loadHome(forceRefresh = false)
        b.navLive.requestFocus()
        CrashReporter.showIfCrashed(this)
    }

    override fun onResume() {
        super.onResume()
        updateClock()
        clockHandler.postDelayed(clockRunnable, 15_000L)
        b.tvSourcesBadge.text = "${Repo.providers.size} مصادر"
    }

    override fun onPause() {
        super.onPause()
        clockHandler.removeCallbacks(clockRunnable)
    }

    // ---------- Sidebar ----------

    private fun setupSidebar() {
        b.navLive.setOnClickListener { open(LiveTvActivity::class.java) }
        b.navMovies.setOnClickListener { open(MoviesActivity::class.java) }
        b.navSeries.setOnClickListener { open(SeriesActivity::class.java) }
        b.navSearch.setOnClickListener { open(SearchActivity::class.java) }
        b.navSettings.setOnClickListener { open(SettingsActivity::class.java) }
        b.navSources.setOnClickListener { showSourceSwitcherDialog() }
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

    // ---------- Top bar ----------

    private fun setupTopBar() {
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

    private fun updateClock() {
        val now = Date()
        b.tvClockTime.text = SimpleDateFormat("hh:mm a", Locale.US).format(now)
        b.tvClockDate.text = SimpleDateFormat("EEEE، d MMMM yyyy", Locale("ar")).format(now)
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
        b.btnHeroLive.setOnClickListener { open(LiveTvActivity::class.java) }
        b.btnHeroSeries.setOnClickListener { open(SeriesActivity::class.java) }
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
            crossfade(true)
        }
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
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.aj_cyan))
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
        startActivity(Intent(this, DetailsActivity::class.java).putExtra("item", item))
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
                            b.tvVpnStatusMain.text = "VPN: متصل"
                            b.tvVpnStatusMain.setTextColor(Color.parseColor("#FF22C55E"))
                            b.dotVpnStatusMain.setBackgroundResource(R.drawable.bg_badge_connected)
                        }
                        VpnStatus.CONNECTING -> {
                            b.tvVpnStatusMain.text = "VPN: جاري الاتصال..."
                            b.tvVpnStatusMain.setTextColor(Color.parseColor("#FF22D3EE"))
                        }
                        VpnStatus.DISCONNECTED, VpnStatus.ERROR -> {
                            b.tvVpnStatusMain.text = "VPN: غير متصل"
                            b.tvVpnStatusMain.setTextColor(Color.parseColor("#FF9AA6C8"))
                            b.dotVpnStatusMain.setBackgroundResource(R.drawable.bg_vpn_status_dot)
                        }
                    }
                }
            }
        }
    }
}
