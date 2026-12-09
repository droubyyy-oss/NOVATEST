package com.novatv.app.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.novatv.app.R
import com.novatv.app.data.AppConfig
import com.novatv.app.data.source.LiveTvProvider
import com.novatv.app.data.source.Repo
import com.novatv.app.databinding.ActivityMainBinding
import com.novatv.app.util.CrashReporter
import com.novatv.app.vpn.VpnManager
import com.novatv.app.vpn.VpnQuickConnectDialog
import com.novatv.app.vpn.VpnStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var b: ActivityMainBinding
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

        setupTopBar()
        setupMainCards()
        setupBottomActions()
        observeVpnState()
        updateTopCapsule()
        CrashReporter.showIfCrashed(this)
    }

    override fun onResume() {
        super.onResume()
        updateClock()
        clockHandler.postDelayed(clockRunnable, 15_000L)
        updateTopCapsule()
    }

    override fun onPause() {
        super.onPause()
        clockHandler.removeCallbacks(clockRunnable)
    }

    private fun setupTopBar() {
        b.btnHomeSearch.setOnClickListener {
            startActivity(Intent(this, SearchActivity::class.java))
        }
        b.btnHomeWhatsNew.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("ما الجديد • المصادر والاتصال")
                .setMessage(
                    "• واجهة ALJOUD+ الكاملة للهاتف والتلفاز\n" +
                        "• VPN مدمج (WireGuard + Cloudflare WARP)\n" +
                        "• DNS آمن (Cloudflare DoH)\n" +
                        "• المصادر المفعّلة:\n" +
                        "  - Shoffree\n" +
                        "  - ArabSeed\n" +
                        "  - Cima4U\n" +
                        "  - CimaClub\n" +
                        "  - TopCinema\n" +
                        "  - iFilmTV (Arabic & English)\n" +
                        "  - Akwam\n" +
                        "  - البث المباشر (قنوات عربية وعالمية)"
                )
                .setPositiveButton("حسناً", null)
                .show()
        }
        b.btnHomeRate.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("حول التطبيق")
                .setMessage("تطبيق بث القنوات والأفلام والمسلسلات مع VPN مدمج ومصادر عربية متعددة.")
                .setPositiveButton("إغلاق", null)
                .show()
        }
        b.btnVpnMain.setOnClickListener {
            VpnQuickConnectDialog(this, vpnPermissionLauncher).show()
        }
    }

    private fun setupMainCards() {
        b.cardLiveTv.setOnClickListener {
            startActivity(Intent(this, LiveTvActivity::class.java))
        }
        b.cardMovies.setOnClickListener {
            startActivity(Intent(this, MoviesActivity::class.java))
        }
        b.cardSeries.setOnClickListener {
            startActivity(Intent(this, SeriesActivity::class.java))
        }
        b.cardLiveTv.requestFocus()
    }

    private fun setupBottomActions() {
        b.cardSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        b.cardRefresh.setOnClickListener {
            refreshAllSources()
        }
        b.cardChangePlaylist.setOnClickListener {
            showSourceSwitcherDialog()
        }
        b.cardExit.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("خروج")
                .setMessage("هل تريد إغلاق التطبيق؟")
                .setPositiveButton("نعم") { _, _ -> finishAffinity() }
                .setNegativeButton("إلغاء", null)
                .show()
        }
    }

    private fun refreshAllSources() {
        if (b.layoutRefreshProgress.visibility == View.VISIBLE) return
        b.layoutRefreshProgress.visibility = View.VISIBLE
        b.viewRefreshGlow.visibility = View.VISIBLE
        lifecycleScope.launch {
            val count = runCatching {
                coroutineScope {
                    val vod = async { Repo.homeSections(forceRefresh = true) }
                    val live = async { LiveTvProvider.loadCategories(forceRefresh = true) }
                    vod.await().sumOf { it.items.size } + (live.await().firstOrNull()?.channels?.size ?: 0)
                }
            }.getOrDefault(0)
            b.layoutRefreshProgress.visibility = View.GONE
            b.viewRefreshGlow.visibility = View.GONE
            val msg = if (count > 0) "تم تحديث المصادر ($count عنصر)" else "تعذر الوصول للمصادر — جرّب تفعيل VPN"
            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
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
                            b.tvVpnStatusMain.text = "VPN: ..."
                            b.tvVpnStatusMain.setTextColor(Color.parseColor("#FF38BDF8"))
                        }
                        VpnStatus.DISCONNECTED, VpnStatus.ERROR -> {
                            b.tvVpnStatusMain.text = "VPN: Off"
                            b.tvVpnStatusMain.setTextColor(Color.parseColor("#FF9E9E9E"))
                            b.dotVpnStatusMain.setBackgroundResource(R.drawable.bg_vpn_status_dot)
                        }
                    }
                }
            }
        }
    }

    private fun updateTopCapsule() {
        b.tvExpiryDays.text = "${Repo.providers.size} مصادر نشطة"
        b.tvWeatherCity.text = "الحماية:"
        b.tvWeatherTemp.text = if (AppConfig.isDohEnabled(this)) "DoH مفعّل" else "عادي"
    }

    private fun updateClock() {
        val now = Date()
        b.tvClockTime.text = SimpleDateFormat("hh:mm", Locale.US).format(now)
        b.tvClockAmPm.text = SimpleDateFormat("a", Locale.US).format(now).lowercase()
        b.tvClockDate.text = SimpleDateFormat("dd MMM yyyy", Locale.US).format(now)
    }
}
