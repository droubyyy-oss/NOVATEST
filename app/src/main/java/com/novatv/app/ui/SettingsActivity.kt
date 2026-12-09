package com.novatv.app.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.novatv.app.BuildConfig
import com.novatv.app.data.AppConfig
import com.novatv.app.data.source.Http
import com.novatv.app.data.source.Repo
import com.novatv.app.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.btnBackSettings.setOnClickListener { finish() }

        binding.txtVersion.text = "الإصدار  ()"
        binding.txtSources.text = "المصادر المفعّلة حالياً: " + Repo.providerNames().joinToString("، ") + "\n(قيد الإضافة: ArabSeed, Cima4U, CimaClub, TopCinema, iFilmTV AR/EN)"

        binding.switchVpn.isChecked = AppConfig.isDohEnabled(this)
        binding.switchVpn.setOnCheckedChangeListener { _, checked ->
            AppConfig.setDohEnabled(this, checked)
            Http.dohEnabled = checked
        }
    }
}
