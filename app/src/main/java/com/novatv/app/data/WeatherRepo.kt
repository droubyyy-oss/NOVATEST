package com.novatv.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.novatv.app.data.source.Http
import android.os.Build
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import org.json.JSONObject
import java.util.Locale

data class Weather(val tempC: Int, val code: Int) {
    val emoji: String
        get() = when (code) {
            0 -> "☀️"
            1, 2 -> "🌤️"
            3 -> "☁️"
            45, 48 -> "🌫️"
            in 51..67 -> "🌧️"
            in 71..77, 85, 86 -> "❄️"
            in 80..82 -> "🌦️"
            in 95..99 -> "⛈️"
            else -> "🌡️"
        }
}

/**
 * Current weather where the device is. Uses the device location when the user allowed it
 * (phones), otherwise an approximate location from the internet connection (TVs).
 * Data from Open-Meteo (free, no key). Cached for 30 minutes.
 */
object WeatherRepo {
    private const val PREF = "aljoud_weather"
    private const val TTL = 30 * 60 * 1000L

    suspend fun current(ctx: Context): Weather? = withContext(Dispatchers.IO) {
        val p = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        if (System.currentTimeMillis() - p.getLong("at", 0) < TTL && p.contains("t")) {
            return@withContext Weather(p.getInt("t", 0), p.getInt("c", -1))
        }
        val (lat, lon) = (withTimeoutOrNull(8_000) { deviceLocation(ctx) }) ?: ipLocation() ?: return@withContext null
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&current=temperature_2m,weather_code",
            lat, lon
        )
        val cur = JSONObject(Http.get(url)).optJSONObject("current") ?: return@withContext null
        val w = Weather(Math.round(cur.optDouble("temperature_2m")).toInt(), cur.optInt("weather_code", -1))
        p.edit().putLong("at", System.currentTimeMillis()).putInt("t", w.tempC).putInt("c", w.code).apply()
        w
    }

    @SuppressLint("MissingPermission")
    private suspend fun deviceLocation(ctx: Context): Pair<Double, Double>? {
        val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        // A recent saved fix is good enough for weather.
        val last = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 6 * 60 * 60 * 1000L) return last.latitude to last.longitude
        // Otherwise ask the phone for a fresh one.
        val provider = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
            ?: return last?.let { it.latitude to it.longitude }
        val fresh = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<android.location.Location?> { cont ->
                runCatching {
                    if (Build.VERSION.SDK_INT >= 30) {
                        lm.getCurrentLocation(provider, null, ctx.mainExecutor) { loc -> if (cont.isActive) cont.resume(loc) }
                    } else {
                        @Suppress("DEPRECATION")
                        lm.requestSingleUpdate(provider, { loc -> if (cont.isActive) cont.resume(loc) }, Looper.getMainLooper())
                    }
                }.onFailure { if (cont.isActive) cont.resume(null) }
            }
        }
        return (fresh ?: last)?.let { it.latitude to it.longitude }
    }

    /** Approximate location from the internet connection, trying several free services. */
    private fun ipLocation(): Pair<Double, Double>? {
        val sources = listOf(
            Triple("https://ipwho.is/", "latitude", "longitude"),
            Triple("https://get.geojs.io/v1/ip/geo.json", "latitude", "longitude"),
            Triple("http://ip-api.com/json/?fields=lat,lon", "lat", "lon")
        )
        for ((url, latKey, lonKey) in sources) {
            val pair = runCatching {
                val o = JSONObject(Http.get(url))
                val lat = o.optString(latKey).toDoubleOrNull()
                val lon = o.optString(lonKey).toDoubleOrNull()
                if (lat == null || lon == null) null else lat to lon
            }.getOrNull()
            if (pair != null) return pair
        }
        return null
    }
}
