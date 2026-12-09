package com.novatv.app.data

import android.content.Context

object AppConfig {
    private const val PREF = "novatv_settings"
    private const val KEY_VPN_DOH = "vpn_doh_enabled"
    private const val KEY_USER_AGENT = "user_agent"

    fun isDohEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getBoolean(KEY_VPN_DOH, true)

    fun setDohEnabled(ctx: Context, enabled: Boolean) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putBoolean(KEY_VPN_DOH, enabled).apply()
    }

    fun userAgent(): String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
}
