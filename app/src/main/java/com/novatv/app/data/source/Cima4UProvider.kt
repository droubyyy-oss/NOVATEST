package com.novatv.app.data.source

import com.novatv.app.data.ContentType
import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder

class Cima4UProvider : ContentProvider {
    override val name = "Cima4U"
    override val mainUrl = "https://cima4u.mov"
    private val hosts = listOf("https://cima4u.mov", "https://cima4u.actor", "https://cima4u.cam", "https://cima4u.tv")

    override suspend fun getHomeSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        val doc = fetchAny(hosts.map { "/" } + hosts.map { "/category/افلام/" } + hosts.map { "/category/مسلسلات/" }) ?: return@withContext emptyList()
        val items = parseCards(doc)
        val movies = items.filter { it.type == ContentType.MOVIE }.take(12)
        val series = items.filter { it.type == ContentType.SERIES }.take(12)
        buildList {
            if (items.isNotEmpty()) add(HomeSection("Cima4U - الأحدث", items.take(12)))
            if (movies.isNotEmpty()) add(HomeSection("Cima4U - أفلام", movies))
            if (series.isNotEmpty()) add(HomeSection("Cima4U - مسلسلات", series))
        }
    }

    override suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val doc = fetchAny(hosts.map { "/?s=" }) ?: return@withContext emptyList()
        parseCards(doc).take(30)
    }

    override suspend fun loadDetails(item: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        val doc = fetchAny(listOf(item.pageUrl)) ?: return@withContext item
        val title = doc.selectFirst("h1, .Title, .post-title")?.text()?.trim().orEmpty().ifBlank { item.title }
        val poster = metaImage(doc).ifBlank { item.imageUrl }
        val desc = doc.selectFirst(".Story, .story, .post-story, p")?.text()?.trim().orEmpty().ifBlank { item.description }
        val watch = doc.selectFirst("a[href*='watch'], a[href*='play'], .watch a")?.attr("href").orEmpty()
        val eps = doc.select("a[href*='episode'], a[href*='حلقة'], .episodes a").map {
            (it.text().trim().ifBlank { "حلقة" }) to Http.fixUrl(it.attr("href"), mainUrl)
        }.filter { it.second.startsWith("http") }.distinctBy { it.second }
        val chosen = Http.fixUrl(watch, mainUrl).ifBlank { eps.firstOrNull()?.second ?: item.streamUrl }
        val note = if (eps.size > 1) "\n\nعدد الحلقات المكتشفة:  (سيتم تشغيل الأول حالياً)." else ""
        item.copy(title = title, imageUrl = poster, backdropUrl = poster, description = desc + note, streamUrl = chosen)
    }

    override suspend fun loadStreamUrl(item: MediaItem): String = withContext(Dispatchers.IO) {
        val page = item.streamUrl.ifBlank { item.pageUrl }
        extractFromPage(page, 0)
    }

    private fun extractFromPage(url: String, depth: Int): String {
        if (depth > 2 || url.isBlank()) return ""
        val html = runCatching { Http.get(url, referer = mainUrl) }.getOrNull().orEmpty()
        if (html.isBlank()) return ""
        Http.extractDirectMedia(html).let { if (it.isNotBlank()) return it }
        val doc = runCatching { Jsoup.parse(html, url) }.getOrNull() ?: return ""
        val links = doc.select("iframe[src], iframe[data-src], source[src], a[href]").map {
            Http.fixUrl(it.attr("src").ifBlank { it.attr("data-src") }.ifBlank { it.attr("href") }, url)
        }.filter { it.startsWith("http") }
        for (c in links) {
            val d = Http.extractDirectMedia(c)
            if (d.isNotBlank()) return d
            if ((c.contains("watch") || c.contains("embed") || c.contains("play") || c.contains("vid")) && c != url) {
                val nested = runCatching { extractFromPage(c, depth + 1) }.getOrNull().orEmpty()
                if (nested.isNotBlank()) return nested
            }
        }
        return ""
    }

    private fun fetchAny(urls: List<String>): Document? {
        for (u in urls) {
            val d = runCatching { Http.getDoc(u, referer = mainUrl) }.getOrNull() ?: continue
            if (d.text().length > 100 && !d.text().contains("Just a moment", true)) return d
        }
        return null
    }

    private fun metaImage(doc: Document): String = Http.fixUrl(doc.selectFirst("meta[property=og:image]")?.attr("content").orEmpty().ifBlank {
        doc.selectFirst("img[data-src]")?.attr("data-src").orEmpty().ifBlank { doc.selectFirst("img")?.attr("src").orEmpty() }
    }, mainUrl)

    private fun parseCards(doc: Document): List<MediaItem> {
        return doc.select("a[href]").mapNotNull { a ->
            val href = Http.fixUrl(a.attr("href"), mainUrl)
            if (!hosts.any { href.startsWith(it) || href.contains("cima4u") }) return@mapNotNull null
            if (!(href.contains("movie") || href.contains("series") || href.contains("film") || href.contains("مسلسل") || href.contains("%d9"))) return@mapNotNull null
            val title = a.attr("title").ifBlank { a.text() }.trim()
            if (title.length < 3 || title.contains("الرئيسية")) return@mapNotNull null
            val img = Http.fixUrl(a.selectFirst("img")?.attr("data-src").orEmpty().ifBlank { a.selectFirst("img")?.attr("src").orEmpty() }, mainUrl)
            val isSeries = href.contains("series") || href.contains("مسلسل") || title.contains("مسلسل")
            MediaItem(id = href.hashCode(), title = title.replace(Regex("\\s+"), " "), subtitle = if (isSeries) "مسلسل • Cima4U" else "فيلم • Cima4U",
                description = "اضغط لعرض التفاصيل.", imageUrl = img, backdropUrl = img, type = if (isSeries) ContentType.SERIES else ContentType.MOVIE,
                category = if (isSeries) "مسلسلات" else "أفلام", rating = 0.0, year = Regex("(20\\d{2})").find(title)?.value ?: "", duration = "", streamUrl = "", pageUrl = href, source = name)
        }.distinctBy { it.pageUrl }
    }
}
