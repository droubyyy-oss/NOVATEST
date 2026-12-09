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
import java.net.URLEncoder

class CimaClubProvider : ContentProvider {
    override val name = "CimaClub"
    override val mainUrl = "https://cimaclub.homes"
    private val bases = listOf("https://cimaclub.homes", "https://ciimaclub.us", "https://cimaclub.top")

    private suspend fun fetchDoc(url: String, referer: String = mainUrl): Document {
        val res = Http.getResponse(url, referer = referer)
        if (!Http.isCloudflareBlocked(res.code, res.text) && res.text.length > 200) return res.document
        val wvHtml = WebViewResolver.fetchHtmlWithWebView(url, referer)
        return Jsoup.parse(wvHtml.ifBlank { res.text }, url)
    }

    override suspend fun getHomeSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        for (base in bases) {
            val sections = coroutineScope {
                val pages = listOf(
                    "$base/movies/" to "CimaClub - أحدث الأفلام",
                    "$base/series/" to "CimaClub - أحدث المسلسلات",
                    base to "CimaClub - الرئيسية"
                )
                pages.map { (u, title) ->
                    async {
                        val doc = runCatching { fetchDoc(u, base) }.getOrNull() ?: return@async null
                        val items = doc.select(".Small--Box, .small--box, .MovieItem").mapNotNull { it.toMediaItem(base) }.distinctBy { it.pageUrl }.take(20)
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
            val doc = runCatching { fetchDoc("$base/search?s=$q", base) }.getOrNull() ?: continue
            val list = doc.select(".Small--Box, .small--box, .MovieItem").mapNotNull { it.toMediaItem(base) }.distinctBy { it.pageUrl }.take(25)
            if (list.isNotEmpty()) return@withContext list
        }
        emptyList()
    }

    override suspend fun loadDetails(item: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        val url = item.pageUrl.ifBlank { return@withContext item }
        val base = Http.baseOf(url)
        val doc = runCatching { fetchDoc(url, base) }.getOrNull() ?: return@withContext item
        val rawTitle = doc.selectFirst("h1, .TitleArea h1, .PageTitle")?.text()?.trim().orEmpty().ifBlank { item.title }
        val title = cleanTitle(rawTitle).ifBlank { item.title }
        val poster = Http.fixUrl(
            doc.selectFirst(".Poster img, .image img, .Thumb img, .SingleContent img, .PostThumb img")?.let {
                it.attr("data-src").ifBlank { it.attr("src") }
            } ?: item.imageUrl,
            base
        ).ifBlank { item.imageUrl }
        val desc = doc.selectFirst(".Story, .StoryArea, .description, .PostContent, .SinglePost p")?.text()?.trim().orEmpty().ifBlank { item.description }

        val epContainer = doc.selectFirst(".allepcont, .Episodes--Seasons--Episodes")
        if (epContainer != null) {
            val eps = epContainer.select("a").mapNotNull { a ->
                val h = a.attr("href").trim()
                if (h.isBlank() || h.contains("/series/")) return@mapNotNull null
                val epUrl = Http.fixUrl(h, base)
                val epTitle = a.text().trim()
                val epNum = Regex("""الحلقة\s*(\d+)""").find(epTitle)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                EpisodeItem(epTitle.ifBlank { "الحلقة $epNum" }, epNum, 1, epUrl, poster)
            }.distinctBy { it.pageUrl }.reversed()

            return@withContext item.copy(
                title = title, imageUrl = poster, backdropUrl = poster,
                description = desc, type = ContentType.SERIES,
                streamUrl = eps.firstOrNull()?.pageUrl ?: url, episodes = eps
            )
        }

        val isSeries = rawTitle.contains("الحلقة") || url.contains("episode") || url.contains("/series/")
        item.copy(
            title = title, imageUrl = poster, backdropUrl = poster,
            description = desc,
            type = if (isSeries) ContentType.SERIES else ContentType.MOVIE,
            streamUrl = url,
            episodes = if (isSeries) listOf(EpisodeItem(rawTitle, 1, 1, url, poster)) else emptyList()
        )
    }

    override suspend fun loadStreamLinks(item: MediaItem): List<StreamSource> = withContext(Dispatchers.IO) {
        val data = item.streamUrl.ifBlank { item.pageUrl }
        if (data.isBlank()) return@withContext emptyList()
        if (data.contains(".m3u8", true) || data.contains(".mp4", true)) {
            return@withContext listOf(StreamSource(data, "CimaClub Direct", mainUrl))
        }

        val base = Http.baseOf(data)
        val doc = runCatching { fetchDoc(data, base) }.getOrNull() ?: return@withContext emptyList()
        val watchBtn = doc.select("a[href*='/watch'], a.watch, a.watch-btn, a:contains(مشاهدة وتحميل)").firstOrNull {
            val h = it.attr("href")
            h.isNotBlank() && !h.startsWith("javascript") && !h.contains("/views") && !h.contains("/series/") && h != "$base/"
        }
        val watchUrl = if (watchBtn != null) Http.fixUrl(watchBtn.attr("href"), base)
        else if (data.endsWith("/watch") || data.endsWith("/watch/")) data
        else "${data.trimEnd('/')}/watch"

        val watchDoc = if (watchUrl != data) runCatching { fetchDoc(watchUrl, data) }.getOrDefault(doc) else doc
        val out = mutableListOf<StreamSource>()

        val candidates = mutableListOf<String>()
        watchDoc.select("#watch li, .ServersList li").forEach { li ->
            val u = li.attr("data-watch").ifBlank { li.attr("data-source") }.ifBlank { li.attr("data-url") }.trim()
            if (u.isNotBlank()) candidates.add(Http.fixUrl(u, base))
        }
        watchDoc.select("iframe[src]").forEach { ifr ->
            val u = Http.fixUrl(ifr.attr("src"), watchUrl)
            if (u.startsWith("http")) candidates.add(u)
        }
        listOf(doc, watchDoc).forEach { d ->
            d.select(".DownloadArea a[href], .download-area a[href], .downloads a[href], .ServersList.Download a[href]").forEach { a ->
                val h = Http.fixUrl(a.attr("href"), base)
                if (h.startsWith("http")) candidates.add(h)
            }
        }

        for (c in candidates.distinct()) {
            out.addAll(Extractors.extract(c, watchUrl))
        }

        if (out.isEmpty()) {
            val wv = WebViewResolver.resolveMediaUrl(watchUrl, data)
            if (wv.isNotBlank()) out.add(StreamSource(wv, "CimaClub WebView", watchUrl))
        }
        out.distinctBy { it.url }
    }

    private fun Element.toMediaItem(base: String): MediaItem? {
        val a = selectFirst("a") ?: return null
        val href = Http.fixUrl(a.attr("href"), base)
        if (!href.startsWith("http")) return null
        val rawTitle = selectFirst("h2, .inner--title h2, .title")?.text()?.trim() ?: return null
        val title = cleanTitle(rawTitle).ifBlank { rawTitle }
        val poster = Http.fixUrl(selectFirst("img")?.let { it.attr("data-src").ifBlank { it.attr("src") } }.orEmpty(), base)
        val cat = selectFirst(".category, .cat")?.text().orEmpty()
        val isSeries = href.contains("/series/") || rawTitle.contains("مسلسل") || rawTitle.contains("الحلقة")
        val isAnime = cat.contains("انمي") || rawTitle.contains("انمي") || href.contains("anime")
        return MediaItem(
            id = href.hashCode(),
            title = title,
            subtitle = if (isSeries) "مسلسل • CimaClub" else "فيلم • CimaClub",
            description = "اضغط لعرض التفاصيل والتشغيل.",
            imageUrl = poster,
            backdropUrl = poster,
            type = when {
                isAnime -> ContentType.KIDS
                isSeries -> ContentType.SERIES
                else -> ContentType.MOVIE
            },
            category = if (isSeries) "مسلسلات" else "أفلام",
            rating = 0.0,
            year = Regex("""(20\d{2}|19\d{2})""").find(rawTitle)?.value.orEmpty(),
            duration = "",
            pageUrl = href,
            source = name
        )
    }

    private fun cleanTitle(title: String): String =
        title.replace(Regex("""الحلقة\s*\d+"""), "")
            .replace(Regex("""الموسم\s*\d+"""), "")
            .replace(Regex("""\(.*?\)"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
}
