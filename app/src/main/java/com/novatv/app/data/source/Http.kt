package com.novatv.app.data.source

import android.util.Log
import android.webkit.CookieManager
import com.novatv.app.data.AppConfig
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.dnsoverhttps.DnsOverHttps
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class HttpResponse(
    val code: Int,
    val text: String,
    val finalUrl: String
) {
    val isSuccessful: Boolean get() = code in 200..299
    val document: Document get() = Jsoup.parse(text, finalUrl)
}

object Http {
    private const val TAG = "NovaHTTP"
    @Volatile var dohEnabled: Boolean = true

    private val cookieStore = ConcurrentHashMap<String, MutableList<Cookie>>()

    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val host = url.host
            val list = cookieStore.getOrPut(host) { mutableListOf() }
            synchronized(list) {
                for (c in cookies) {
                    list.removeAll { it.name == c.name && it.domain == c.domain }
                    list.add(c)
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val out = mutableListOf<Cookie>()
            val host = url.host
            cookieStore.forEach { (k, cookies) ->
                if (host == k || host.endsWith(".$k")) {
                    synchronized(cookies) {
                        out.addAll(cookies.filter { !it.persistent || it.expiresAt > System.currentTimeMillis() })
                    }
                }
            }
            // Merge WebView CookieManager cookies (e.g., cf_clearance)
            runCatching {
                val raw = CookieManager.getInstance().getCookie(url.toString())
                if (!raw.isNullOrBlank()) {
                    raw.split(";").forEach { pair ->
                        val kv = pair.trim().split("=", limit = 2)
                        if (kv.size == 2 && out.none { it.name == kv[0] }) {
                            Cookie.Builder()
                                .domain(host)
                                .path("/")
                                .name(kv[0])
                                .value(kv[1])
                                .build()
                                .let { out.add(it) }
                        }
                    }
                }
            }
            return out
        }
    }

    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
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

    fun getResponse(url: String, referer: String? = null, headers: Map<String, String> = emptyMap()): HttpResponse {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", headers["User-Agent"] ?: AppConfig.userAgent())
            .header("Accept", headers["Accept"] ?: "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", headers["Accept-Language"] ?: "ar,en-US;q=0.9,en;q=0.8")
            .apply { if (!referer.isNullOrBlank() && !headers.containsKey("Referer")) header("Referer", referer) }
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            val finalUrl = resp.request.url.toString()
            Log.d(TAG, "GET ${resp.code} $finalUrl (${body.length} bytes)")
            return HttpResponse(resp.code, body, finalUrl)
        }
    }

    fun get(url: String, referer: String? = null, headers: Map<String, String> = emptyMap()): String {
        return getResponse(url, referer, headers).text
    }

    fun getDoc(url: String, referer: String? = null, headers: Map<String, String> = emptyMap()): Document {
        val res = getResponse(url, referer, headers)
        return Jsoup.parse(res.text, res.finalUrl)
    }

    fun postFormResponse(
        url: String,
        fields: Map<String, String>,
        referer: String? = null,
        headers: Map<String, String> = emptyMap()
    ): HttpResponse {
        val body = FormBody.Builder().apply { fields.forEach { (k, v) -> add(k, v) } }.build()
        val req = Request.Builder()
            .url(url)
            .post(body)
            .header("User-Agent", headers["User-Agent"] ?: AppConfig.userAgent())
            .header("Accept", "*/*")
            .header("Accept-Language", "ar,en-US;q=0.9,en;q=0.8")
            .apply { if (!referer.isNullOrBlank() && !headers.containsKey("Referer")) header("Referer", referer) }
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        client.newCall(req).execute().use { resp ->
            val b = resp.body?.string().orEmpty()
            val finalUrl = resp.request.url.toString()
            Log.d(TAG, "POST ${resp.code} $finalUrl (${b.length} bytes)")
            return HttpResponse(resp.code, b, finalUrl)
        }
    }

    fun postForm(url: String, fields: Map<String, String>, referer: String? = null, headers: Map<String, String> = emptyMap()): String {
        return postFormResponse(url, fields, referer, headers).text
    }

    fun fixUrl(url: String, base: String): String {
        val u = url.trim()
        if (u.isBlank()) return ""
        if (u.startsWith("http://") || u.startsWith("https://")) return u
        if (u.startsWith("//")) return "https:$u"
        return runCatching { java.net.URI(base).resolve(u).toString() }.getOrDefault(u)
    }

    fun baseOf(url: String): String {
        return runCatching {
            val u = java.net.URI(url)
            "${u.scheme}://${u.host}"
        }.getOrDefault(url)
    }

    fun isCloudflareBlocked(code: Int, html: String): Boolean {
        if (code == 403 || code == 503) return true
        val low = html.take(2000).lowercase()
        return low.contains("just a moment") || low.contains("cf-browser-verification") || low.contains("attention required! | cloudflare")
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
