package com.novatv.app.data.source

import android.util.Base64
import com.novatv.app.data.ContentType
import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder

class ShoffreeProvider : ContentProvider {
    override val name = "Shoffree"
    override val mainUrl = "https://shoffree.cc"
    private val key = "LlyopEA5QYg1xmZ4"
    private val bases = listOf("https://shoffree.cc", "https://www.shoffree.cc")

    override suspend fun getHomeSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        val sections = mutableListOf<HomeSection>()
        for (base in bases) {
            val recent = runCatching { parseCards(Http.getDoc("/recent", referer = base), base) }.getOrDefault(emptyList())
            val movies = runCatching { parseCards(Http.getDoc("/movies", referer = base), base) }.getOrDefault(emptyList())
            val series = runCatching { parseCards(Http.getDoc("/series", referer = base), base) }.getOrDefault(emptyList())
            if (recent.isNotEmpty() || movies.isNotEmpty() || series.isNotEmpty()) {
                if (recent.isNotEmpty()) sections.add(HomeSection("Shoffree - \u0627\u0644\u0623\u062d\u062f\u062b", recent.take(12)))
                if (movies.isNotEmpty()) sections.add(HomeSection("Shoffree - \u0623\u0641\u0644\u0627\u0645", movies.take(12)))
                if (series.isNotEmpty()) sections.add(HomeSection("Shoffree - \u0645\u0633\u0644\u0633\u0644\u0627\u062a", series.take(12)))
                return@withContext sections
            }
        }
        sections
    }

    override suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        for (base in bases) {
            val doc = runCatching { Http.getDoc("/search?query=", referer = base) }.getOrNull() ?: continue
            val items = parseCards(doc, base)
            if (items.isNotEmpty()) return@withContext items.take(30)
        }
        emptyList()
    }

    override suspend fun loadDetails(item: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        val url = item.pageUrl.ifBlank { return@withContext item }
        val doc = runCatching { Http.getDoc(url, referer = mainUrl) }.getOrDefault(Jsoup.parse(""))
        val title = doc.selectFirst("h1")?.text()?.trim()?.takeIf { it.isNotBlank() } ?: item.title
        val poster = doc.selectFirst("meta[property=og:image]")?.attr("content")
            ?.ifBlank { doc.selectFirst(".poster img, img.poster, .image img, img[data-src]")?.attr("data-src")?.ifBlank { doc.selectFirst("img[data-src]")?.attr("src") } }
            ?.let { Http.fixUrl(it, mainUrl) } ?: item.imageUrl
        val desc = doc.selectFirst(".story p, .description p, .post-story p, p.story, .content p, meta[property=og:description]")
            ?.let { if (it.tagName() == "meta") it.attr("content") else it.text() }
            ?.trim()?.takeIf { it.isNotBlank() } ?: item.description

        val watchLink = doc.selectFirst("a[href*='/watch/']")?.attr("href")?.let { Http.fixUrl(it, mainUrl) }
        val episodeLinks = doc.select("a[href*='/watch/']").mapNotNull { a ->
            val href = a.attr("href").orEmpty()
            if (!href.contains("/watch/")) return@mapNotNull null
            val full = Http.fixUrl(href, mainUrl)
            val name = a.text().trim().ifBlank { a.attr("title").trim() }.ifBlank { null }
            name to full
        }.distinctBy { it.second }

        val chosenWatch = watchLink ?: episodeLinks.firstOrNull()?.second ?: item.streamUrl
        val note = if (episodeLinks.size > 1) "\n\n\u0639\u062f\u062f \u0627\u0644\u062d\u0644\u0642\u0627\u062a/\u0627\u0644\u0631\u0648\u0627\u0628\u0637 \u0627\u0644\u0645\u0643\u062a\u0634\u0641\u0629:  (\u0633\u064a\u062a\u0645 \u062a\u0634\u063a\u064a\u0644 \u0627\u0644\u0623\u0648\u0644 \u062d\u0627\u0644\u064a\u0627\u064b)." else ""
        item.copy(
            title = title,
            imageUrl = poster,
            backdropUrl = poster,
            description = desc + note,
            streamUrl = chosenWatch,
            pageUrl = url
        )
    }

    override suspend fun loadStreamUrl(item: MediaItem): String = withContext(Dispatchers.IO) {
        val page = item.streamUrl.ifBlank { item.pageUrl }
        if (page.isBlank()) return@withContext ""
        if (page.contains(".m3u8") || page.contains(".mp4")) return@withContext page

        val watchUrl = when {
            page.contains("/watch/") -> page
            page.contains("/movie/") -> page.replace("/movie/", "/watch/")
            else -> page
        }

        runCatching {
            val watchHtml = Http.get(watchUrl, referer = mainUrl)
            val watchDoc = Jsoup.parse(watchHtml, watchUrl)
            val keyToken = watchDoc.selectFirst("button[name='key_token'], input[name='key_token']")?.attr("value")
                ?: Regex("""name=["']key_token["']\s+value=["']([^"']+)["']""").find(watchHtml)?.groupValues?.get(1)
                ?: Regex("""value=["']([^"']+)["']\s+name=["']key_token["']""").find(watchHtml)?.groupValues?.get(1)
                ?: extractId(watchUrl).ifBlank { null }

            var streemUrl: String? = null
            if (!keyToken.isNullOrBlank()) {
                runCatching {
                    val postText = Http.postForm(
                        watchUrl,
                        mapOf("key_token" to keyToken),
                        referer = watchUrl,
                        headers = mapOf("X-Requested-With" to "XMLHttpRequest")
                    )
                    val iframeMatch = Regex("""(?:src=[\"']|src=\\?[\"'])(https?://[^\"'\\\\]*streem/watch/[^\"'\\\\]*)""").find(postText)
                    if (iframeMatch != null) streemUrl = iframeMatch.groupValues[1].replace("\\/", "/")
                }
            }
            if (streemUrl == null) {
                val (contentType, contentId, episodeId) = parseWatchUrl(watchUrl)
                streemUrl = when (contentType) {
                    "movie" -> "/streem/watch/movie/"
                    "serie" -> if (episodeId != null) "/streem/watch/serie//" else null
                    "wrestling" -> "/streem/watch/wrestling/"
                    else -> null
                }
            }
            if (streemUrl != null) {
                val fromStreem = extractFromStreem(streemUrl!!)
                if (fromStreem.isNotBlank()) return@withContext fromStreem
            }
        }

        runCatching {
            val doc = Http.getDoc(watchUrl, referer = mainUrl)
            val iframe = doc.selectFirst("iframe[src]")?.attr("src")
            if (!iframe.isNullOrBlank()) {
                val full = Http.fixUrl(iframe, mainUrl)
                val direct = Regex("""https?://[^\s"'<>]+\.(?:m3u8|mp4)[^\s"'<>]*""").find(full)?.value
                if (direct != null) return@withContext direct
            }
            val html = doc.outerHtml()
            val direct = Regex("""https?://[^\s"'<>\\]+\.(?:m3u8|mp4)[^\s"'<>\\]*""").find(html)?.value
            if (direct != null) return@withContext direct.replace("\\/", "/")
        }

        ""
    }

    private fun parseCards(doc: Document, base: String): List<MediaItem> {
        val out = mutableListOf<MediaItem>()
        val anchors = doc.select("a[href*='/movie/'], a[href*='/serie/'], a[href*='/series/'], a[href*='/watch/']")
        for (a in anchors) {
            val href = a.attr("href").orEmpty()
            if (href.isBlank()) continue
            val url = Http.fixUrl(href, base)
            if (url == base || url == "/" || url.endsWith("/movies") || url.endsWith("/series")) continue
            val title = a.attr("title").ifBlank { a.text() }.ifBlank {
                a.selectFirst("img[alt]")?.attr("alt").orEmpty()
            }.trim()
            if (title.isBlank() || title.length < 2) continue
            val img = (a.selectFirst("img[data-src]")?.attr("data-src")
                ?: a.selectFirst("img[data-lazy-src]")?.attr("data-lazy-src")
                ?: a.selectFirst("img[src]")?.attr("src")
                ?: "").let { if (it.isBlank()) "" else Http.fixUrl(it, base) }
            val isSeries = url.contains("/serie") || url.contains("/series/")
            val type = if (isSeries) ContentType.SERIES else ContentType.MOVIE
            val year = Regex("(20\\d{2})").find(title)?.groupValues?.get(1) ?: ""
            val item = MediaItem(
                id = url.hashCode(),
                title = cleanTitle(title),
                subtitle = if (isSeries) "\u0645\u0633\u0644\u0633\u0644 ? Shoffree" else "\u0641\u064a\u0644\u0645 ? Shoffree",
                description = "\u0627\u0636\u063a\u0637 \u0644\u0639\u0631\u0636 \u0627\u0644\u062a\u0641\u0627\u0635\u064a\u0644.",
                imageUrl = img,
                backdropUrl = img,
                type = type,
                category = if (isSeries) "\u0645\u0633\u0644\u0633\u0644\u0627\u062a" else "\u0623\u0641\u0644\u0627\u0645",
                rating = 0.0,
                year = year,
                duration = "",
                streamUrl = "",
                pageUrl = url,
                source = name
            )
            out.add(item)
        }
        return out.distinctBy { it.pageUrl }.filter { it.title.length > 2 }
    }

    private fun cleanTitle(t: String): String = t.replace(Regex("""\s+"""), " ").trim()

    private fun extractId(url: String): String =
        Regex("""/(movie|serie|watch/[^/]+)/(\d+)/""").find(url)?.groupValues?.get(2)
            ?: Regex("""/(\d+)/?""").find(url)?.groupValues?.get(1) ?: ""

    private fun parseWatchUrl(url: String): Triple<String, String, String?> {
        return when {
            url.contains("/watch/movie/") -> Triple("movie", Regex("""/watch/movie/(\d+)/""").find(url)?.groupValues?.get(1).orEmpty(), null)
            url.contains("/serie/") || url.contains("/watch/") -> {
                val contentId = Regex("""/watch/(\d+)/episode/""").find(url)?.groupValues?.get(1)
                    ?: Regex("""/serie/(\d+)/""").find(url)?.groupValues?.get(1).orEmpty()
                val episodeId = Regex("""/episode/(\d+)/""").find(url)?.groupValues?.get(1)
                Triple("serie", contentId, episodeId)
            }
            url.contains("/watch/wrestling/") -> Triple("wrestling", Regex("""/watch/wrestling/(\d+)/""").find(url)?.groupValues?.get(1).orEmpty(), null)
            else -> Triple("movie", extractId(url), null)
        }
    }

    private fun extractFromStreem(streemUrl: String): String {
        val responseText = Http.get(streemUrl, referer = mainUrl)
        if (responseText.isBlank()) return ""
        val decodedHtml = decryptResponse(responseText) ?: return ""
        if (decodedHtml.isBlank()) return ""

        val direct = Regex("""https?://[^\s"'<>\\]+\.(?:m3u8|mp4)[^\s"'<>\\]*""").find(decodedHtml)?.value
        if (!direct.isNullOrBlank()) return direct.replace("\\/", "/")

        val keyMatch = Regex("""\bKEY\s*=\s*'([^']+)'""").find(decodedHtml)
            ?: Regex("""\bKEY\s*=\s*"([^"]+)"""").find(decodedHtml)
        val apiKey = keyMatch?.groupValues?.get(1)
        if (!apiKey.isNullOrBlank()) {
            val apiUrl = streemUrl.replace("/watch/", "/sources/")
            for (serverNum in 1..3) {
                val body = runCatching {
                    Http.postForm(apiUrl, mapOf("key" to apiKey, "server" to serverNum.toString()), referer = streemUrl, headers = mapOf("X-Requested-With" to "XMLHttpRequest"))
                }.getOrNull() ?: continue
                val m3u8 = Regex("""https?://[^\s"'<>\\]+\.m3u8[^\s"'<>\\]*""").find(body)?.value
                if (!m3u8.isNullOrBlank()) return m3u8.replace("\\/", "/")
                val mp4 = Regex("""https?://[^\s"'<>\\]+\.mp4[^\s"'<>\\]*""").find(body)?.value
                if (!mp4.isNullOrBlank()) return mp4.replace("\\/", "/")
                val file = Regex("\"(?:file|url|src)\"\\s*:\\s*\"([^\"]+)\"").find(body)?.groupValues?.get(1)
                if (!file.isNullOrBlank() && (file.contains(".m3u8") || file.contains(".mp4") || file.startsWith("http"))) {
                    return file.replace("\\/", "/")
                }
            }
        }

        val iframe = Regex("""<iframe[^>]+src=["']([^"']+)["']""").find(decodedHtml)?.groupValues?.get(1)
        if (!iframe.isNullOrBlank()) {
            val full = Http.fixUrl(iframe, streemUrl)
            val nested = runCatching { Http.get(full, referer = streemUrl) }.getOrNull().orEmpty()
            val m = Regex("""https?://[^\s"'<>\\]+\.(?:m3u8|mp4)[^\s"'<>\\]*""").find(nested)?.value
            if (!m.isNullOrBlank()) return m.replace("\\/", "/")
        }
        return ""
    }

    private fun decryptResponse(response: String): String? {
        val payloadMatch = Regex("""\("([^"]+)",\s*"([0-9a-fA-F]+)"\)""").find(response)
        if (payloadMatch != null) {
            val pKey = payloadMatch.groupValues[1]
            val payload = payloadMatch.groupValues[2]
            return runCatching {
                val decryptedHex = decryptShoffreePlayer(payload, pKey)
                val decodedBytes = Base64.decode(decryptedHex, Base64.DEFAULT)
                String(decodedBytes, Charsets.UTF_8)
            }.getOrNull()
        }
        val altMatch = Regex("""_decrypt\(_payload,\s*_key\)""").find(response)
        if (altMatch != null) {
            val payloadMatch2 = Regex("""_payload\s*=\s*"([^"]+)""").find(response)
            if (payloadMatch2 != null) {
                val payload = payloadMatch2.groupValues[1]
                return runCatching {
                    val decryptedHex = decryptShoffreePlayer(payload, key)
                    val decodedBytes = Base64.decode(decryptedHex, Base64.DEFAULT)
                    String(decodedBytes, Charsets.UTF_8)
                }.getOrNull()
            }
        }
        return null
    }

    private fun decryptShoffreePlayer(payload: String, key: String): String {
        val hexPairs = payload.chunked(2)
        val output = StringBuilder()
        for (i in hexPairs.indices) {
            val charByte = hexPairs[i].toInt(16)
            val keyChar = key[i % key.length].code
            output.append((charByte xor keyChar).toChar())
        }
        return output.toString()
    }
}
