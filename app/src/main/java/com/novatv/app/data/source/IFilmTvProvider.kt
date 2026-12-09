package com.novatv.app.data.source

import com.novatv.app.data.ContentType
import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder

class IFilmTvProvider(
    override val name: String,
    override val mainUrl: String,
    private val langLabel: String
) : ContentProvider {

    override suspend fun getHomeSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        val doc = fetch(mainUrl) ?: return@withContext emptyList()
        val items = parseCards(doc)
        if (items.isEmpty()) emptyList() else listOf(HomeSection(" - الأحدث", items.take(12)))
    }

    override suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val doc = fetch("/Search/Audio?searchText=") ?: fetch("/?s=") ?: return@withContext emptyList()
        parseCards(doc).take(30)
    }

    override suspend fun loadDetails(item: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        val doc = fetch(item.pageUrl) ?: return@withContext item
        val title = doc.selectFirst("h1, .title")?.text()?.trim().orEmpty().ifBlank { item.title }
        val poster = metaImage(doc).ifBlank { item.imageUrl }
        val desc = doc.selectFirst(".about, .description, p")?.text()?.trim().orEmpty().ifBlank { item.description }
        val eps = doc.select("a[href*='Series'], a[href*='Episode'], a[href*='Video']").map {
            (it.text().trim().ifBlank { "حلقة" }) to Http.fixUrl(it.attr("href"), mainUrl)
        }.filter { it.second.startsWith("http") }.distinctBy { it.second }
        val chosen = eps.firstOrNull()?.second ?: item.pageUrl
        item.copy(title = title, imageUrl = poster, backdropUrl = poster, description = desc + if (eps.size > 1) "\n\nعدد الحلقات المكتشفة: " else "", streamUrl = chosen)
    }

    override suspend fun loadStreamUrl(item: MediaItem): String = withContext(Dispatchers.IO) {
        extractFromPage(item.streamUrl.ifBlank { item.pageUrl }, 0)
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
            if ((c.contains("video", true) || c.contains("play", true) || c.contains("embed", true)) && c != url) {
                val n = runCatching { extractFromPage(c, depth + 1) }.getOrNull().orEmpty()
                if (n.isNotBlank()) return n
            }
        }
        return ""
    }

    private fun fetch(url: String): Document? = runCatching { Http.getDoc(url, referer = mainUrl) }.getOrNull()
    private fun metaImage(doc: Document): String = Http.fixUrl(doc.selectFirst("meta[property=og:image]")?.attr("content").orEmpty().ifBlank {
        doc.selectFirst("img[src]")?.attr("src").orEmpty()
    }, mainUrl)

    private fun parseCards(doc: Document): List<MediaItem> {
        return doc.select("a[href]").mapNotNull { a ->
            val href = Http.fixUrl(a.attr("href"), mainUrl)
            if (!href.contains("ifilm", true)) return@mapNotNull null
            if (!(href.contains("Series", true) || href.contains("Video", true) || href.contains("Movie", true))) return@mapNotNull null
            val title = a.attr("title").ifBlank { a.text() }.trim()
            if (title.length < 3) return@mapNotNull null
            val img = Http.fixUrl(a.selectFirst("img")?.attr("data-src").orEmpty().ifBlank { a.selectFirst("img")?.attr("src").orEmpty() }, mainUrl)
            val isSeries = href.contains("Series", true)
            MediaItem(id = href.hashCode(), title = title.replace(Regex("\\s+"), " "), subtitle = (if (isSeries) "مسلسل" else "فيلم") + " • ", description = "اضغط لعرض التفاصيل.", imageUrl = img, backdropUrl = img, type = if (isSeries) ContentType.SERIES else ContentType.MOVIE, category = if (isSeries) "مسلسلات" else "أفلام", rating = 0.0, year = "", duration = "", streamUrl = "", pageUrl = href, source = name)
        }.distinctBy { it.pageUrl }
    }
}
