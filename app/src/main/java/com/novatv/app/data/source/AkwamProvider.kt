package com.novatv.app.data.source

import com.novatv.app.data.ContentType
import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.net.URLEncoder

class AkwamProvider : ContentProvider {
    override val name = "Akwam"
    override val mainUrl = "https://ak.sv"

    private val bases = listOf("https://ak.sv", "https://akw.to", "https://akw.cx", "https://akwams.org")

    override suspend fun getHomeSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        val sections = mutableListOf<HomeSection>()
        for (base in bases) {
            val movies = runCatching { parseCards(Http.getDoc("/movies", referer = base), base) }.getOrDefault(emptyList())
            val series = runCatching { parseCards(Http.getDoc("/series", referer = base), base) }.getOrDefault(emptyList())
            if (movies.isNotEmpty() || series.isNotEmpty()) {
                if (movies.isNotEmpty()) sections.add(HomeSection("Akwam - \u0623\u0641\u0644\u0627\u0645", movies.take(12)))
                if (series.isNotEmpty()) sections.add(HomeSection("Akwam - \u0645\u0633\u0644\u0633\u0644\u0627\u062a", series.take(12)))
                return@withContext sections
            }
        }
        sections
    }

    private fun fetch(url: String): org.jsoup.nodes.Document {
        var last: Exception? = null
        val candidates = mutableListOf(url)
        for (b in bases) candidates.add(url.replace(Regex("^https?://[^/]+"), b))
        for (u in candidates.distinct()) {
            try { return Http.getDoc(u, referer = u.substringBefore("/", u).let { if (it.startsWith("http")) "//" else mainUrl }) } catch (e: Exception) { last = e }
        }
        throw (last ?: RuntimeException("Akwam fetch failed"))
    }

    override suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        for (base in bases) {
            val items = runCatching { parseCards(Http.getDoc("/search?q=", referer = base), base) }.getOrDefault(emptyList())
            if (items.isNotEmpty()) return@withContext items.take(30)
        }
        emptyList()
    }

    override suspend fun loadDetails(item: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        val url = item.pageUrl.ifBlank { return@withContext item }
        val d = runCatching { fetch(url) }.getOrDefault(Jsoup.parse(""))
        val title = d.selectFirst("h1.entry-title, h1")?.text()?.trim()?.ifBlank { item.title } ?: item.title
        val poster = d.selectFirst("picture > img, .entry-image img, img")?.let { el ->
            el.attr("data-src").ifBlank { el.attr("src") }
        }?.let { Http.fixUrl(it, baseFor(url)) } ?: item.imageUrl
        val desc = d.selectFirst("div.widget-body p, .entry-content p")?.text()?.trim().orEmpty().ifBlank { item.description }
        val year = Regex("(20\\d{2}|19\\d{2})").find(d.select("div.font-size-16.text-white.mt-2, .badge-secondary").text())?.groupValues?.get(1) ?: item.year

        val epLinks = d.select("#series-episodes a[href]").mapNotNull { a ->
            val href = a.attr("href").trim()
            if (href.isBlank()) null else Http.fixUrl(href, baseFor(url))
        }.distinct()
        val watchTarget = epLinks.firstOrNull() ?: url
        val note = if (epLinks.size > 1) "\n\n\u0639\u062f\u062f \u0627\u0644\u062d\u0644\u0642\u0627\u062a \u0627\u0644\u0645\u0643\u062a\u0634\u0641\u0629:  (\u0633\u064a\u062a\u0645 \u062a\u0634\u063a\u064a\u0644 \u0627\u0644\u0623\u0648\u0644 \u062d\u0627\u0644\u064a\u0627\u064b)." else ""
        item.copy(
            title = title,
            imageUrl = poster,
            backdropUrl = poster,
            description = desc + note,
            year = year,
            streamUrl = watchTarget,
            pageUrl = url
        )
    }

    override suspend fun loadStreamUrl(item: MediaItem): String = withContext(Dispatchers.IO) {
        val page = item.streamUrl.ifBlank { item.pageUrl }
        if (page.isBlank()) return@withContext ""
        if (page.contains(".m3u8") || page.contains(".mp4")) return@withContext page
        val baseUrl = page.trimEnd('/')

        val watchUrl = if (baseUrl.endsWith("/watch")) baseUrl else "/watch"
        runCatching {
            val watchDoc = fetch(watchUrl)
            val html = watchDoc.outerHtml()
            val direct = Regex("""https?://[^\s"'<>\\]+\.(?:m3u8|mp4)[^\s"'<>\\]*""").find(html)?.value
            if (!direct.isNullOrBlank()) return@withContext direct.replace("\\/", "/")
            for (ifr in watchDoc.select("iframe[src], iframe[data-src]")) {
                var src = ifr.attr("src").trim().ifBlank { ifr.attr("data-src").trim() }
                if (src.startsWith("//")) src = "https:"
                if (!src.startsWith("http")) continue
                if (src.contains("facebook") || src.contains("ads")) continue
                val inner = runCatching { Http.get(src, referer = watchUrl) }.getOrNull().orEmpty()
                val m = Regex("""https?://[^\s"'<>\\]+\.(?:m3u8|mp4)[^\s"'<>\\]*""").find(inner)?.value
                if (!m.isNullOrBlank()) return@withContext m.replace("\\/", "/")
                val file = Regex("\"(?:file|src|url)\"\\s*:\\s*\"([^\"]+\\.(?:m3u8|mp4)[^\"]*)\"").find(inner)?.groupValues?.get(1)
                if (!file.isNullOrBlank()) return@withContext file.replace("\\/", "/")
            }
        }

        val downloadUrl = if (baseUrl.endsWith("/download")) baseUrl else "/download"
        runCatching {
            val d = fetch(downloadUrl)
            for (a in d.select("a[href]")) {
                var href = a.attr("href").trim()
                if (href.startsWith("//")) href = "https:"
                if (href.contains(".mp4") || href.contains(".m3u8")) return@withContext href
            }
            for (a in d.select("a[href]").take(10)) {
                var href = a.attr("href").trim()
                if (href.startsWith("//")) href = "https:"
                if (!href.startsWith("http")) continue
                val txt = (a.text() + " " + a.className()).lowercase()
                if (txt.contains("download") || txt.contains("\u062a\u062d\u0645\u064a\u0644") || href.contains("/link/")) {
                    val inner = runCatching { Http.get(href, referer = downloadUrl) }.getOrNull().orEmpty()
                    val m = Regex("""https?://[^\s"'<>\\]+\.(?:m3u8|mp4)[^\s"'<>\\]*""").find(inner)?.value
                    if (!m.isNullOrBlank()) return@withContext m.replace("\\/", "/")
                }
            }
        }

        ""
    }

    private fun parseCards(doc: org.jsoup.nodes.Document, base: String): List<MediaItem> {
        val out = mutableListOf<MediaItem>()
        val boxes = doc.select("div.entry-box, div.col-lg-auto, .entry-card, .widget-body .row > div")
        val elements = if (boxes.isNotEmpty()) boxes else doc.select("a.box, .entry-box")
        for (el in elements) {
            val a = if (el.tagName() == "a") el else el.selectFirst("a.box, a[href]") ?: continue
            val href = a.attr("href").orEmpty()
            if (href.isBlank()) continue
            if (href.contains("/games/") || href.contains("/programs/") || href.contains("/ones/")) continue
            val url = Http.fixUrl(href, baseFor(href).ifBlank { base })
            val poster = el.selectFirst("picture > img, img")
            val title = poster?.attr("alt")?.takeIf { it.isNotBlank() }
                ?: el.selectFirst("h3.entry-title, .entry-title, h3")?.text()?.takeIf { it.isNotBlank() }
                ?: a.attr("title").takeIf { it.isNotBlank() }
                ?: continue
            val img = (poster?.attr("data-src")?.ifBlank { null } ?: poster?.attr("src").orEmpty())
            val imgUrl = if (img.isBlank()) "" else Http.fixUrl(img, baseFor(url))
            val isSeries = url.contains("/series/") || url.contains("/shows/")
            val type = if (isSeries) ContentType.SERIES else ContentType.MOVIE
            val year = el.selectFirst(".badge-secondary, .badge")?.text()?.let { Regex("(20\\d{2})").find(it)?.groupValues?.get(1) } ?: ""
            out.add(
                MediaItem(
                    id = url.hashCode(),
                    title = title.trim(),
                    subtitle = if (isSeries) "\u0645\u0633\u0644\u0633\u0644 ? Akwam" else "\u0641\u064a\u0644\u0645 ? Akwam",
                    description = "\u0627\u0636\u063a\u0637 \u0644\u0639\u0631\u0636 \u0627\u0644\u062a\u0641\u0627\u0635\u064a\u0644.",
                    imageUrl = imgUrl,
                    backdropUrl = imgUrl,
                    type = type,
                    category = if (isSeries) "\u0645\u0633\u0644\u0633\u0644\u0627\u062a" else "\u0623\u0641\u0644\u0627\u0645",
                    rating = 0.0,
                    year = year,
                    duration = "",
                    streamUrl = "",
                    pageUrl = url,
                    source = name
                )
            )
        }
        return out.distinctBy { it.pageUrl }
    }

    private fun baseFor(url: String): String = runCatching {
        val u = java.net.URI(url)
        "://"
    }.getOrDefault(mainUrl)
}
