package com.novatv.app.data.source

import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.concurrent.TimeUnit

object Http {
    val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

    fun get(url: String, referer: String? = null, headers: Map<String, String> = emptyMap()): String {
        val req = Request.Builder().url(url).header("User-Agent", UA)
        if (!referer.isNullOrBlank()) req.header("Referer", referer)
        headers.forEach { (k, v) -> req.header(k, v) }
        client.newCall(req.build()).execute().use { resp ->
            return resp.body?.string().orEmpty()
        }
    }

    fun getDoc(url: String, referer: String? = null, headers: Map<String, String> = emptyMap()): Document {
        return Jsoup.parse(get(url, referer, headers), url)
    }

    fun postForm(url: String, fields: Map<String, String>, referer: String? = null, headers: Map<String, String> = emptyMap()): String {
        val body = FormBody.Builder().apply { fields.forEach { (k, v) -> add(k, v) } }.build()
        val req = Request.Builder().url(url).post(body).header("User-Agent", UA)
        if (!referer.isNullOrBlank()) req.header("Referer", referer)
        headers.forEach { (k, v) -> req.header(k, v) }
        client.newCall(req.build()).execute().use { resp ->
            return resp.body?.string().orEmpty()
        }
    }

    fun fixUrl(url: String, base: String): String {
        val u = url.trim()
        if (u.startsWith("http://") || u.startsWith("https://")) return u
        if (u.startsWith("//")) return "https:"
        if (u.startsWith("/")) return base.trimEnd('/') + u
        return base.trimEnd('/') + "/" + u
    }

    fun textOrNull(s: String?): String? = s?.trim()?.takeIf { it.isNotBlank() }
}
