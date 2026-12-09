package com.novatv.app.data.source

import com.novatv.app.data.ContentType
import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.nodes.Document
import java.net.URLEncoder

class ArabSeedProvider : ContentProvider {
    override val name = "ArabSeed"
    override val mainUrl = "https://arabseed.show"
    private val hosts = listOf("https://arabseed.show", "https://arabseed.ws", "https://arabseed.ink")

    override suspend fun getHomeSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        val doc = fetchAny(listOf("/", "/movies/", "/series/")) ?: return@withContext emptyList()
        val items = parseCards(doc)
        val movies = items.filter { it.type == ContentType.MOVIE }.take(12)
        val series = items.filter { it.type == ContentType.SERIES }.take(12)
        buildList {
            if (items.isNotEmpty()) add(HomeSection("ArabSeed - الأحدث", items.take(12)))
            if (movies.isNotEmpty()) add(HomeSection("ArabSeed - أفلام", movies))
            if (series.isNotEmpty()) add(HomeSection("ArabSeed - مسلسلات", series))
        }
    }

    override suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val doc = fetchAny(hosts.map { "/find/?find=&offset=0" } + hosts.map { "/?s=" }) ?: return@withContext emptyList()
        parseCards(doc).take(30)
    }

    override suspend fun loadDetails(item: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        val doc = fetchAny(listOf(item.pageUrl)) ?: return@withContext item
        val title = doc.selectFirst("h1, .post-title, .title")?.text()?.trim().orEmpty().ifBlank { item.title }
        val poster = doc.selectFirst("meta[property=og:image]")?.attr("content").orEmpty().ifBlank {
            doc.selectFirst(".poster img, .post__image img, img")?.attr("data-src").orEmpty().ifBlank { doc.selectFirst("img")?.attr("src").orEmpty() }
        }
        val desc = doc.selectFirst(".story, .post-story, .description, [itemprop=description], meta[property=og:description]")
            ?.let { if (it.tagName() == "meta") it.attr("content") else it.text() }?.trim().orEmpty().ifBlank { item.description }
        val watch = doc.selectFirst("a.watch__btn, a[href*='watch'], a[href*='download'], .watch-btn")?.attr("href").orEmpty()
        val eps = doc.select("a[href*='episode'], a[href*='eps'], a[href*='-ep-'], a[href*='الحلقة']").map {
            val u = Http.fixUrl(it.attr("href"), mainUrl)
            (it.text().trim().ifBlank { "حلقة" }) to u
        }.filter { it.second.contains("arabseed") || it.second.contains("/episode") || it.second.contains("ep") }.distinctBy { it.second }
        val chosen = Http.fixUrl(watch, mainUrl).ifBlank { eps.firstOrNull()?.second ?: item.streamUrl }
        val note = if (eps.size > 1) "\n\nعدد الحلقات المكتشفة:  (سيتم تشغيل الأول حالياً)." else ""
        item.copy(title = title, imageUrl = Http.fixUrl(poster, mainUrl).ifBlank { item.imageUrl }, backdropUrl = Http.fixUrl(poster, mainUrl).ifBlank { item.backdropUrl }, description = desc + note, streamUrl = chosen, pageUrl = item.pageUrl)
    }

    override suspend fun loadStreamUrl(item: MediaItem): String = withContext(Dispatchers.IO) {
        val page = item.streamUrl.ifBlank { item.pageUrl }
        if (page.isBlank()) return@withContext ""
        extractFromPage(page, depth = 0)
    }

    private fun extractFromPage(url: String, depth: Int): String {
        if (depth > 2 || url.isBlank()) return ""
        val html = runCatching { Http.get(url, referer = mainUrl) }.getOrNull().orEmpty()
        if (html.isBlank()) return ""
        Http.extractDirectMedia(html).let { if (it.isNotBlank()) return it }
        val doc = runCatching { org.jsoup.Jsoup.parse(html, url) }.getOrNull() ?: return ""
        val candidates = doc.select("iframe[src], iframe[data-src], source[src], video source[src], a[href*='watch'], a[href*='play']")
            .map { it.attr("src").ifBlank { it.attr("data-src") }.ifBlank { it.attr("href") } }
            .map { Http.fixUrl(it, url) }
            .filter { it.startsWith("http") }
        for (c in candidates) {
            val direct = Http.extractDirectMedia(c)
            if (direct.isNotBlank()) return direct
            if (c != url) {
                val nested = runCatching { extractFromPage(c, depth + 1) }.getOrNull().orEmpty()
                if (nested.isNotBlank()) return nested
            }
        }
        val packed = Regex("""https?://[^\s"'<>]+(?:embed|player)[^\s"'<>]*""", RegexOption.IGNORE_CASE).findAll(html).map { it.value.replace("\\/", "/") }
        for (c in packed) {
            val nested = runCatching { extractFromPage(c, depth + 1) }.getOrNull().orEmpty()
            if (nested.isNotBlank()) return nested
        }
        return ""
    }

    private fun fetchAny(urls: List<String>): Document? {
        for (u in urls) {
            val d = runCatching { Http.getDoc(u, referer = mainUrl) }.getOrNull() ?: continue
            val text = d.text()
            if (text.length > 100 && !text.contains("Just a moment", true)) return d
        }
        return null
    }

    private fun parseCards(doc: Document): List<MediaItem> {
        val out = mutableListOf<MediaItem>()
        val anchors = doc.select("a[href]")
        for (a in anchors) {
            val href = Http.fixUrl(a.attr("href"), mainUrl)
            if (!href.contains("arabseed")) continue
            if (!(href.contains("/movie") || href.contains("/series") || href.contains("/selary") || href.contains("/season") || href.contains("مسلسل") || href.contains("%d9%85"))) continue
            val title = a.attr("title").ifBlank { a.selectFirst("h3,h2,.title")?.text().orEmpty() }.ifBlank { a.text() }.trim()
            if (title.length < 3 || title.contains("تسجيل", true)) continue
            val img = (a.selectFirst("img[data-src]")?.attr("data-src")
                ?: a.selectFirst("img[src]")?.attr("src")
                ?: "").let { Http.fixUrl(it, mainUrl) }
            val isSeries = href.contains("series") || href.contains("season") || href.contains("selary") || title.contains("مسلسل")
            out.add(MediaItem(
                id = href.hashCode(),
                title = title.replace(Regex("\\s+"), " "),
                subtitle = if (isSeries) "مسلسل • ArabSeed" else "فيلم • ArabSeed",
                description = "اضغط لعرض التفاصيل.",
                imageUrl = img,
                backdropUrl = img,
                type = if (isSeries) ContentType.SERIES else ContentType.MOVIE,
                category = if (isSeries) "مسلسلات" else "أفلام",
                rating = 0.0,
                year = Regex("(20\\d{2})").find(title)?.value ?: "",
                duration = "",
                streamUrl = "",
                pageUrl = href,
                source = name
            ))
        }
        return out.distinctBy { it.pageUrl }.filter { it.imageUrl.isNotBlank() || it.title.length > 4 }
    }
}
