package com.novatv.app.data.source

import android.util.Log
import com.novatv.app.data.AppConfig
import okhttp3.Dns
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.dnsoverhttps.DnsOverHttps
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.InetAddress
import java.util.concurrent.TimeUnit

object Http {
    private const val TAG = "NovaHTTP"
    @Volatile var dohEnabled: Boolean = true

    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val dohClient: OkHttpClient by lazy {
        runCatching {
            val doh = DnsOverHttps.Builder().client(baseClient)
                .url("https://cloudflare-dns.com/dns-query".toHttpUrl())
                .bootstrapDnsHosts(
                    InetAddress.getByName("1.1.1.1"),
                    InetAddress.getByName("1.0.0.1"),
                    InetAddress.getByName("9.9.9.9")
                )
                .build()
            baseClient.newBuilder().dns(doh).build()
        }.getOrElse { baseClient }
    }

    val client: OkHttpClient
        get() = if (dohEnabled) dohClient else baseClient

    fun get(url: String, referer: String? = null, headers: Map<String, String> = emptyMap()): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", AppConfig.userAgent())
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "ar,en-US;q=0.9,en;q=0.8")
            .apply { if (!referer.isNullOrBlank()) header("Referer", referer) }
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            Log.d(TAG, "GET  ")
            return body
        }
    }

    fun getDoc(url: String, referer: String? = null, headers: Map<String, String> = emptyMap()): Document {
        return Jsoup.parse(get(url, referer, headers), url)
    }

    fun postForm(url: String, fields: Map<String, String>, referer: String? = null, headers: Map<String, String> = emptyMap()): String {
        val body = FormBody.Builder().apply { fields.forEach { (k, v) -> add(k, v) } }.build()
        val req = Request.Builder()
            .url(url)
            .post(body)
            .header("User-Agent", AppConfig.userAgent())
            .header("Accept", "*/*")
            .header("Accept-Language", "ar,en-US;q=0.9,en;q=0.8")
            .apply { if (!referer.isNullOrBlank()) header("Referer", referer) }
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        client.newCall(req).execute().use { resp ->
            val b = resp.body?.string().orEmpty()
            Log.d(TAG, "POST  ")
            return b
        }
    }

    fun fixUrl(url: String, base: String): String {
        val u = url.trim()
        if (u.isBlank()) return ""
        if (u.startsWith("http://") || u.startsWith("https://")) return u
        if (u.startsWith("//")) return "https:"
        return runCatching { java.net.URI(base).resolve(u).toString() }.getOrDefault(u)
    }

    fun extractDirectMedia(html: String): String {
        val patterns = listOf(
            """https?://[^\s"'<>\\]+\.m3u8[^\s"'<>\\]*""",
            """https?://[^\s"'<>\\]+\.mp4[^\s"'<>\\]*""",
            """https?://[^\s"'<>\\]+\.mpd[^\s"'<>\\]*"""
        )
        for (p in patterns) {
            val m = Regex(p, RegexOption.IGNORE_CASE).find(html)?.value
            if (!m.isNullOrBlank()) return m.replace("\\/", "/")
        }
        return ""
    }
}
