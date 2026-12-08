package com.novatv.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.novatv.app.ui.mobile.MainMobileActivity
import com.novatv.app.ui.tv.MainTvActivity
import com.novatv.app.util.DeviceUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SplashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            delay(900)
            val next = if (DeviceUtils.isTv(this@SplashActivity)) {
                Intent(this@SplashActivity, MainTvActivity::class.java)
            } else {
                Intent(this@SplashActivity, MainMobileActivity::class.java)
            }
            startActivity(next)
            finish()
        }
    }
}
