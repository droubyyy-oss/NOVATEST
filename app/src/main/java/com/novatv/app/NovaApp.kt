package com.novatv.app

import android.app.Application
import com.novatv.app.data.AppConfig
import com.novatv.app.data.source.Http
import com.novatv.app.vpn.VpnManager

class NovaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        Http.dohEnabled = AppConfig.isDohEnabled(this)
        VpnManager.init(this)
    }

    companion object {
        lateinit var instance: NovaApp
            private set
    }
}
