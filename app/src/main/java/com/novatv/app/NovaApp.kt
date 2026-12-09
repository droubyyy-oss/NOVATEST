package com.novatv.app

import android.app.Application
import com.novatv.app.data.AppConfig
import com.novatv.app.data.source.Http

class NovaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Http.dohEnabled = AppConfig.isDohEnabled(this)
    }
}
