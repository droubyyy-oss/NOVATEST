package com.novatv.app.ui

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import com.novatv.app.R
import com.novatv.app.databinding.ActivityParentalBinding
import com.novatv.app.ui.adapters.SettingRow
import com.novatv.app.ui.adapters.SettingsAdapter
import com.novatv.app.util.ParentalLock
import com.novatv.app.util.ThemeManager

/** Parental control page: set/change/remove the PIN and lock sections. Opened only after the PIN (if one exists). */
class ParentalActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(ThemeManager.wrapScale(newBase))
    }

    private lateinit var b: ActivityParentalBinding
    private lateinit var adapter: SettingsAdapter

    private val icons = mapOf(
        ParentalLock.Section.LIVE to R.drawable.ic_nav_live,
        ParentalLock.Section.MOVIES to R.drawable.ic_nav_movies,
        ParentalLock.Section.SERIES to R.drawable.ic_nav_series,
        ParentalLock.Section.CUSTOMIZE to R.drawable.ic_customize,
        ParentalLock.Section.PLAYLISTS to R.drawable.ic_pill_change,
        ParentalLock.Section.SETTINGS to R.drawable.ic_settings
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeManager.apply(this)
        super.onCreate(savedInstanceState)
        b = ActivityParentalBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.btnBackParental.setOnClickListener { finish() }
        b.btnSetPin.setOnClickListener { ParentalLock.askNewPin(this) { refresh() } }
        b.btnClearPin.setOnClickListener {
            if (!ParentalLock.hasPin(this)) {
                Toast.makeText(this, "لا يوجد رمز سري حالياً", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            AlertDialog.Builder(this)
                .setTitle("إلغاء الرمز وفتح الكل")
                .setMessage("سيتم حذف الرمز السري وفتح جميع الأقسام. متأكد؟")
                .setPositiveButton("نعم") { _, _ -> ParentalLock.clear(this); refresh() }
                .setNegativeButton("إلغاء", null)
                .show()
        }
        adapter = SettingsAdapter(emptyList()) { row -> toggle(row.id) }
        b.rvLocks.layoutManager = GridLayoutManager(this, if (resources.configuration.screenWidthDp >= 900) 2 else 1)
        b.rvLocks.adapter = adapter
        refresh()
    }

    private fun toggle(key: String) {
        val section = ParentalLock.Section.values().first { it.key == key }
        if (!ParentalLock.hasPin(this)) {
            Toast.makeText(this, "عيّن الرمز السري أولاً", Toast.LENGTH_SHORT).show()
            ParentalLock.askNewPin(this) {
                ParentalLock.setLocked(this, section, true)
                refresh()
            }
            return
        }
        ParentalLock.setLocked(this, section, !ParentalLock.isLocked(this, section))
        refresh()
    }

    private fun refresh() {
        val has = ParentalLock.hasPin(this)
        b.tvPinStatus.text = if (has) "الرمز السري: مفعّل" else "الرمز السري: غير مفعّل"
        adapter.submit(ParentalLock.Section.values().map { s ->
            val locked = ParentalLock.isLocked(this, s)
            SettingRow(s.key, s.title, s.desc, icons[s] ?: R.drawable.ic_lock, if (locked) "🔒 مقفل" else "🔓 مفتوح", !locked)
        })
    }
}
