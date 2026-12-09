package com.novatv.app.data.source

import com.novatv.app.data.ContentType
import com.novatv.app.data.EpisodeItem
import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem
import com.novatv.app.data.StreamSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLDecoder
import java.net.URLEncoder

class Cima4UProvider : ContentProvider {
    override val name = "Cima4U"
    override val mainUrl = "https://cimafu.live"
    private val bases = listOf("https://cimafu.live", "https://cima4u.mov", "https://cima4u.info")

    private suspend fun fetchDoc(url: String, referer: String = "$mainUrl/"): Document {
        val res = Http.getResponse(url, referer = referer)
        if (!Http.isCloudflareBlocked(res.code, res.text) && res.text.length > 200) return res.document
        val wvHtml = WebViewResolver.fetchHtmlWithWebView(url, referer)
        return Jsoup.parse(wvHtml.ifBlank { res.text }, url)
    }

    override suspend fun getHomeSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        for (base in bases) {
            val sections = coroutineScope {
                val urls = listOf(
                    base to "Cima4U - جديد السينما",
                    "$base/category/افلام-اجنبي/" to "Cima4U - أفلام أجنبي",
                    "$base/category/افلام-انمي/" to "Cima4U - أفلام أنمي",
                    "$base/category/مسلسلات-اجنبي/" to "Cima4U - مسلسلات أجنبي",
                    "$base/category/مسلسلات-انمي/" to "Cima4U - مسلسلات أنمي"
                )
                urls.map { (u, title) ->
                    async {
                        val doc = runCatching { fetchDoc(u, "$base/") }.getOrNull() ?: return@async null
                        val items = parseGrid(doc, base).take(20)
                        if (items.isNotEmpty()) HomeSection(title, items) else null
                    }
                }.awaitAll().filterNotNull()
            }
            if (sections.isNotEmpty()) return@withContext sections
        }
        emptyList()
    }

    override suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        for (base in bases) {
            val doc = runCatching { fetchDoc("$base/?s=$q", "$base/") }.getOrNull() ?: continue
            val list = parseGrid(doc, base).take(25)
            if (list.isNotEmpty()) return@withContext list
        }
        emptyList()
    }

    override suspend fun loadDetails(item: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        val rawUrl = item.pageUrl.ifBlank { return@withContext item }
        val base = Http.baseOf(rawUrl)
        val seriesUrl = rawUrl.replace(Regex("""(الحلقة|%d8%a7%d9%84%d8%ad%d9%84%d9%82%d8%a9)[^/\d]*?\d+.*"""), "")
            .let { if (it.endsWith("/")) it else "$it/" }
        val doc = runCatching { fetchDoc(seriesUrl, "$base/") }.getOrNull() ?: return@withContext item

        val rawTitle = (doc.selectFirst(".SingleContent h1, h1.Title, .PageTitle h1, .Title")?.ownText()?.trim()
            ?: doc.selectFirst("meta[property='og:title']")?.attr("content")?.trim()
            ?: doc.title()).trim()
        val title = rawTitle
            .replace(Regex("مشاهدة|تحميل|فيلم|مسلسل|انمي|مترجم|مدبلج|كامل|اون لاين"), "")
            .replace("Cima4u", "", ignoreCase = true)
            .replace(Regex("""(\s-)+$"""), "").trim().ifBlank { item.title }

        val poster = Http.fixUrl(
            doc.selectFirst(".SinglePoster img, .Thumb img, figure img")?.let {
                it.attr("data-image").ifBlank { it.attr("data-src") }.ifBlank { it.attr("src") }
            } ?: item.imageUrl,
            base
        ).ifBlank { item.imageUrl }

        val desc = doc.selectFirst(".Story, .story, div[class*=story], p")?.text()?.trim().orEmpty().ifBlank { item.description }
        val year = Regex("""(19|20)\d{2}""").find(doc.text())?.value ?: item.year

        val episodes = doc.select("#related a, div#related a").mapNotNull { el ->
            val href = el.attr("href").trim().takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val epUrl = Http.fixUrl(href, base)
            val txt = normalizeArabicNumbers(el.text())
            val epNum = extractEpNumber(txt) ?: extractEpNumber(epUrl) ?: return@mapNotNull null
            val sNum = extractSeasonNumber(txt) ?: extractSeasonNumber(epUrl) ?: 1
            EpisodeItem("الحلقة $epNum", epNum, sNum, epUrl, poster)
        }.distinctBy { "${it.seasonNumber}-${it.episodeNumber}" }
            .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))

        val isSeries = episodes.isNotEmpty() || doc.selectFirst("ul.insert_ep, ul.Episodes, div.Episodes") != null || seriesUrl.contains("مسلسل")
        item.copy(
            title = title, imageUrl = poster, backdropUrl = poster,
            description = desc, year = year,
            type = if (isSeries) ContentType.SERIES else ContentType.MOVIE,
            streamUrl = episodes.firstOrNull()?.pageUrl ?: rawUrl,
            episodes = episodes
        )
    }

    override suspend fun loadStreamLinks(item: MediaItem): List<StreamSource> = withContext(Dispatchers.IO) {
        val data = item.streamUrl.ifBlank { item.pageUrl }
        if (data.isBlank()) return@withContext emptyList()
        if (data.contains(".m3u8", true) || data.contains(".mp4", true)) {
            return@withContext listOf(StreamSource(data, "Cima4U Direct", mainUrl))
        }

        val base = Http.baseOf(data)
        val clean = data.replace(Regex("/+"), "/").replace("https:/", "https://").replace("http:/", "http://")
        val watchUrl = if (clean.contains("/watch")) {
            if (clean.endsWith("/")) clean else "$clean/"
        } else "${clean.trimEnd('/')}/watch/"

        val doc = runCatching { fetchDoc(watchUrl, "$base/") }.getOrNull()
            ?: runCatching { fetchDoc(data, "$base/") }.getOrNull()
            ?: return@withContext emptyList()

        val rawLinks = mutableListOf<String>()
        doc.select("iframe[src]").forEach { rawLinks.add(it.attr("src")) }
        doc.select(".serversWatchSide li, .serversList li, [data-url], [data-src], [data-link]").forEach { li ->
            rawLinks.add(li.attr("data-url").ifBlank { li.attr("data-link") }.ifBlank { li.attr("data-src") })
        }
        doc.select(".DownloadServers a, a.DownloadLink, a[href*='dood'], a[href*='streamtape'], a[href*='filemoon'], a[href*='lulustream']")
            .forEach { a ->
                val h = a.attr("href")
                if (!h.contains("midgerelativelyhoax")) rawLinks.add(h)
            }

        val out = mutableListOf<StreamSource>()
        for (raw in rawLinks.distinct()) {
            var u = raw.trim()
            if (u.isBlank() || u.startsWith("javascript")) continue
            if (u.contains("/watch/?url=")) u = u.substringAfter("url=")
            if (u.contains("%3A%2F%2F") || u.contains("%2F")) {
                u = runCatching { URLDecoder.decode(u, "UTF-8") }.getOrDefault(u)
            }
            u = Http.fixUrl(u, watchUrl)
            if (u.startsWith("http")) out.addAll(Extractors.extract(u, watchUrl))
        }

        if (out.isEmpty()) {
            val wv = WebViewResolver.resolveMediaUrl(watchUrl, data)
            if (wv.isNotBlank()) out.add(StreamSource(wv, "Cima4U WebView", watchUrl))
        }
        out.distinctBy { it.url }
    }

    private fun parseGrid(doc: Document, base: String): List<MediaItem> {
        return doc.select("li.MovieBlock, a[href*=\"مشاهدة-\"], a[href*=\"%d9%85%d8%b4%d8%a7%d9%87%d8%a9\"]")
            .mapNotNull { it.toMediaItem(base) }.distinctBy { it.pageUrl }
    }

    private fun Element.toMediaItem(base: String): MediaItem? {
        val a = if (tagName() == "a") this else selectFirst("a") ?: return null
        val href = Http.fixUrl(a.attr("href"), base)
        if (!href.startsWith("http") || href == base) return null
        var title = selectFirst(".BoxTitle, .Title")?.ownText()?.trim().orEmpty()
        if (title.isBlank() || title.equals("Cima4u", true)) title = a.attr("title").trim()
        if (title.isBlank() || title.equals("Cima4u", true)) title = selectFirst("img")?.attr("alt")?.trim().orEmpty()
        if (title.isBlank() || title.equals("Cima4u", true)) return null
        val poster = Http.fixUrl(
            selectFirst("img")?.let {
                it.attr("data-image").ifBlank { it.attr("data-src") }.ifBlank { it.attr("lazy-src") }.ifBlank { it.attr("src") }
            }.orEmpty(),
            base
        )
        val isSeries = selectFirst("ul.Episodes, ul.insert_ep, div.Episodes") != null ||
            href.contains("-الحلقة-") || href.contains("%d8%a7%d9%84%d8%ad%d9%84%d9%82%d8%a9-") || href.contains("مسلسل")
        return MediaItem(
            id = href.hashCode(),
            title = title,
            subtitle = if (isSeries) "مسلسل • Cima4U" else "فيلم • Cima4U",
            description = "اضغط لعرض التفاصيل والتشغيل.",
            imageUrl = poster,
            backdropUrl = poster,
            type = if (isSeries) ContentType.SERIES else ContentType.MOVIE,
            category = if (isSeries) "مسلسلات" else "أفلام",
            rating = 0.0,
            year = Regex("""(20\d{2}|19\d{2})""").find(title)?.value.orEmpty(),
            duration = "",
            pageUrl = href,
            source = name
        )
    }

    private fun normalizeArabicNumbers(s: String): String {
        val map = mapOf('٠' to '0', '١' to '1', '٢' to '2', '٣' to '3', '٤' to '4', '٥' to '5', '٦' to '6', '٧' to '7', '٨' to '8', '٩' to '9')
        return s.map { map[it] ?: it }.joinToString("")
    }

    private fun extractEpNumber(t: String): Int? =
        Regex("""(?:الحلقة|episode|ep)\s*[:\-]?\s*(\d{1,4})""", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)?.toIntOrNull()

    private fun extractSeasonNumber(t: String): Int? =
        Regex("""(?:الموسم|season|s)\s*[:\-]?\s*(\d{1,3})""", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)?.toIntOrNull()
}
