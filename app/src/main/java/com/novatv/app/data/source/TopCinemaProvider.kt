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
import org.json.JSONArray
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder

class TopCinemaProvider : ContentProvider {
    override val name = "TopCinema"
    override val mainUrl = "https://topcinema.film"
    private val bases = listOf("https://topcinema.film", "https://topcinema.cam", "https://topcima.online")

    private val seriesCategories = setOf(70137, 4, 17979, 53293, 56428, 53911, 53256, 56302, 76, 38, 59186, 67, 7, 8, 9)

    private suspend fun fetchDoc(url: String, referer: String = "$mainUrl/"): Document {
        val res = Http.getResponse(url, referer = referer)
        if (!Http.isCloudflareBlocked(res.code, res.text) && res.text.length > 200) return res.document
        val wvHtml = WebViewResolver.fetchHtmlWithWebView(url, referer)
        return Jsoup.parse(wvHtml.ifBlank { res.text }, url)
    }

    override suspend fun getHomeSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        for (base in bases) {
            val sections = coroutineScope {
                val cats = listOf(
                    "$base/wp-json/wp/v2/posts?categories=3&page=1&per_page=15&_embed" to "TopCinema - أفلام أجنبية",
                    "$base/wp-json/wp/v2/posts?categories=7&page=1&per_page=15&_embed" to "TopCinema - مسلسلات أجنبية",
                    "$base/wp-json/wp/v2/posts?categories=5&page=1&per_page=15&_embed" to "TopCinema - أفلام أنمي",
                    "$base/wp-json/wp/v2/posts?categories=8&page=1&per_page=15&_embed" to "TopCinema - مسلسلات أنمي",
                    "$base/wp-json/wp/v2/posts?page=1&per_page=15&_embed" to "TopCinema - الأحدث"
                )
                cats.map { (u, title) ->
                    async {
                        val txt = runCatching { Http.get(u, referer = "$base/") }.getOrNull().orEmpty()
                        val items = parseWpPostsJson(txt)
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
            val txt = runCatching { Http.get("$base/wp-json/wp/v2/posts?search=$q&per_page=18&_embed", referer = "$base/") }
                .getOrNull().orEmpty()
            val items = parseWpPostsJson(txt)
            if (items.isNotEmpty()) return@withContext items
        }
        emptyList()
    }

    override suspend fun loadDetails(item: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        val rawUrl = item.pageUrl.ifBlank { return@withContext item }
        val base = Http.baseOf(rawUrl)
        var doc = runCatching { fetchDoc(rawUrl, "$base/") }.getOrNull() ?: return@withContext item

        val seriesLink = doc.select(".breadcrumbs a[href*='/series/'], .breadcrumbs a[href*='/مسلسل/'], .breadcrumbs a:nth-last-child(2)").firstOrNull()
        if (seriesLink != null && rawUrl.contains(Regex("/episodes/|/الحلقة/"))) {
            val sUrl = Http.fixUrl(seriesLink.attr("href"), base)
            if (sUrl != rawUrl) doc = runCatching { fetchDoc(sUrl, rawUrl) }.getOrDefault(doc)
        }

        val title = doc.select("h1.title, .movie-title, .PostTitle, h1").text().cleanTitle().ifBlank { item.title }
        val poster = Http.fixUrl(doc.select("meta[property='og:image']").attr("content").ifBlank { item.imageUrl }, base).ifBlank { item.imageUrl }
        val desc = doc.select(".description, .plot, .summary, .StoryArea, .Story").text().trim().ifBlank { item.description }
        val year = doc.select(".year, .release-year, a[href*='/release-year/']").text().filter { it.isDigit() }.take(4).ifBlank { item.year }

        val hasEps = doc.select(".allepcont, .EpisodesList, .list-episodes, .seasonslist").isNotEmpty()
        val isMovie = !hasEps && !rawUrl.contains(Regex("/series/|/مسلسل/|/season/"))
        if (isMovie) {
            return@withContext item.copy(
                title = title, imageUrl = poster, backdropUrl = poster,
                description = desc, year = year, type = ContentType.MOVIE, streamUrl = rawUrl
            )
        }

        val episodes = mutableListOf<EpisodeItem>()
        doc.select(".allepcont .row a, .EpisodesList .row a").forEach { a ->
            val epLink = Http.fixUrl(a.attr("href"), base)
            val rawName = a.select(".ep-info h2").text().ifBlank { a.text() }
            val epNum = a.select(".epnum").text().toIntOrNull() ?: Regex("""\d+""").find(rawName)?.value?.toIntOrNull() ?: (episodes.size + 1)
            episodes.add(EpisodeItem(rawName.cleanTitle().ifBlank { "الحلقة $epNum" }, epNum, 1, epLink, poster))
        }

        if (episodes.isEmpty()) {
            doc.select(".Small--Box, .Block--Item, .GridItem").forEach { box ->
                val a = box.selectFirst("a") ?: return@forEach
                val epLink = Http.fixUrl(a.attr("href"), base)
                val rawName = a.select("h3").text()
                val epNum = box.select(".number em").text().toIntOrNull() ?: Regex("""\d+""").find(rawName)?.value?.toIntOrNull()
                if (rawName.contains(Regex("حلقة|الحلقة")) || epNum != null) {
                    val n = epNum ?: (episodes.size + 1)
                    episodes.add(EpisodeItem(rawName.cleanTitle().ifBlank { "الحلقة $n" }, n, 1, epLink, poster))
                }
            }
        }

        if (episodes.isEmpty() || doc.select(".seasonslist").isNotEmpty()) {
            runCatching {
                val scripts = doc.select("script").joinToString("\n") { it.html() }
                val ajaxtUrl = Regex("""var AjaxtURL = "(.*?)";""").find(scripts)?.groupValues?.get(1)
                    ?: "$base/wp-content/themes/Master%20Decode-TopCinema-2-1/Ajaxt/"
                val htmlStr = doc.outerHtml()
                val postId = doc.select("input#shortlink").attr("value").split("?p=").lastOrNull()?.takeIf { it.isNotBlank() }
                    ?: Regex("""post_id:\s*'(\d+)'""").find(htmlStr)?.groupValues?.get(1)
                    ?: Regex(""""post_id","(\d+)"""").find(htmlStr)?.groupValues?.get(1)
                if (!postId.isNullOrBlank()) {
                    val seasons = doc.select(".seasonslist li").ifEmpty { listOf(null) }
                    seasons.forEachIndexed { idx, sEl ->
                        val sNum = sEl?.attr("data-season")?.toIntOrNull() ?: (idx + 1)
                        val resp = Http.postForm(
                            "${ajaxtUrl}Single/Episodes.php",
                            mapOf("season" to "$sNum", "post_id" to postId),
                            referer = rawUrl,
                            headers = mapOf("X-Requested-With" to "XMLHttpRequest")
                        )
                        val sDoc = Jsoup.parse(resp, base)
                        sDoc.select(".allepcont .row a, .EpisodesList .row a, a").forEach { ep ->
                            val epLink = Http.fixUrl(ep.attr("href"), base)
                            if (epLink.isBlank() || epLink == base) return@forEach
                            val rawName = ep.select(".ep-info h2").text().ifBlank { ep.text() }.trim()
                            if (rawName.contains(Regex("المشاهدة الان|التحميل الان"))) return@forEach
                            val epNum = ep.select(".epnum").text().toIntOrNull() ?: Regex("""\d+""").find(rawName)?.value?.toIntOrNull() ?: (episodes.size + 1)
                            episodes.add(EpisodeItem(rawName.cleanTitle().ifBlank { "الحلقة $epNum" }, epNum, sNum, epLink, poster))
                        }
                    }
                }
            }
        }

        val sorted = episodes.distinctBy { it.pageUrl }.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        item.copy(
            title = title, imageUrl = poster, backdropUrl = poster,
            description = desc, year = year, type = ContentType.SERIES,
            streamUrl = sorted.firstOrNull()?.pageUrl ?: rawUrl, episodes = sorted
        )
    }

    override suspend fun loadStreamLinks(item: MediaItem): List<StreamSource> = withContext(Dispatchers.IO) {
        val raw = item.streamUrl.ifBlank { item.pageUrl }
        if (raw.isBlank()) return@withContext emptyList()
        if (raw.contains(".m3u8", true) || raw.contains(".mp4", true)) {
            return@withContext listOf(StreamSource(raw, "TopCinema Direct", mainUrl))
        }

        val base = Http.baseOf(raw)
        val pageUrl = raw.trimEnd('/')
        val watchUrl = if (pageUrl.endsWith("/watch")) "$pageUrl/" else "$pageUrl/watch/"

        val doc = runCatching { fetchDoc(watchUrl, pageUrl) }.getOrNull() ?: return@withContext emptyList()
        val out = mutableListOf<StreamSource>()

        val iframes = mutableListOf<String>()
        doc.selectFirst("div.player--iframe iframe, div.WatchIframe iframe, .player-embed iframe, iframe")?.attr("src")
            ?.takeIf { it.isNotBlank() }?.let { iframes.add(it) }

        val serverItems = doc.select("li.server--item, .watch--servers--list li")
        val postId = serverItems.firstOrNull()?.attr("data-id")?.takeIf { it.isNotBlank() }
            ?: Regex("""id\s*:\s*['"]?(\d+)""").find(doc.outerHtml())?.groupValues?.get(1)
        if (!postId.isNullOrBlank() && serverItems.isNotEmpty()) {
            val ajaxUrl = "$base/wp-content/themes/movies2023/Ajaxat/Single/Server.php"
            for (li in serverItems) {
                val idx = li.attr("data-server")
                if (idx.isBlank() || idx == "0") continue
                runCatching {
                    val resp = Http.postForm(
                        ajaxUrl,
                        mapOf("id" to postId, "i" to idx),
                        referer = watchUrl,
                        headers = mapOf("X-Requested-With" to "XMLHttpRequest")
                    )
                    Jsoup.parse(resp).selectFirst("iframe")?.attr("src")?.takeIf { it.isNotBlank() }?.let { iframes.add(it) }
                }
            }
        }

        doc.select("ul#watch > li, .servers-list li, [data-watch]").forEach { li ->
            val u = li.attr("data-watch").trim().ifBlank { li.select("noscript iframe, iframe").attr("src").trim() }
            if (u.isNotBlank() && u != pageUrl && u != watchUrl) iframes.add(u)
        }

        doc.select("iframe[src]").forEach { ifr ->
            val src = ifr.attr("src").trim()
            if (src.isNotBlank() && !src.contains("youtube") && !src.contains("google") && !src.startsWith("javascript")) {
                iframes.add(src)
            }
        }

        for (u in iframes.distinct()) {
            val fixed = Http.fixUrl(u, watchUrl)
            if (fixed.startsWith("http")) out.addAll(Extractors.extract(fixed, "$base/"))
        }

        if (out.isEmpty()) {
            val wv = WebViewResolver.resolveMediaUrl(watchUrl, pageUrl)
            if (wv.isNotBlank()) out.add(StreamSource(wv, "TopCinema WebView", watchUrl))
        }
        out.distinctBy { it.url }
    }

    private fun parseWpPostsJson(jsonText: String): List<MediaItem> {
        if (!jsonText.trimStart().startsWith("[")) return emptyList()
        val out = mutableListOf<MediaItem>()
        runCatching {
            val arr = JSONArray(jsonText)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val href = obj.optString("link").trim()
                val titleRaw = obj.optJSONObject("title")?.optString("rendered").orEmpty()
                    .replace("&#8211;", "-").replace("&#038;", "&").replace("&#8217;", "'")
                if (href.isBlank() || titleRaw.isBlank()) continue
                val title = titleRaw.cleanTitle().ifBlank { titleRaw }

                var poster = ""
                val embedded = obj.optJSONObject("_embedded")?.optJSONArray("wp:featuredmedia")
                if (embedded != null && embedded.length() > 0) {
                    poster = embedded.getJSONObject(0).optString("source_url")
                }
                if (poster.isBlank()) {
                    val og = obj.optJSONObject("yoast_head_json")?.optJSONArray("og_image")
                    if (og != null && og.length() > 0) poster = og.getJSONObject(0).optString("url")
                }

                val catsArr = obj.optJSONArray("categories")
                var isSeries = titleRaw.contains("مسلسل") || titleRaw.contains("انمي")
                if (catsArr != null) {
                    for (c in 0 until catsArr.length()) {
                        if (catsArr.getInt(c) in seriesCategories) isSeries = true
                    }
                }
                out.add(
                    MediaItem(
                        id = href.hashCode(),
                        title = title,
                        subtitle = if (isSeries) "مسلسل • TopCinema" else "فيلم • TopCinema",
                        description = "اضغط لعرض التفاصيل والتشغيل.",
                        imageUrl = poster,
                        backdropUrl = poster,
                        type = if (isSeries) ContentType.SERIES else ContentType.MOVIE,
                        category = if (isSeries) "مسلسلات" else "أفلام",
                        rating = 0.0,
                        year = Regex("""(20\d{2}|19\d{2})""").find(titleRaw)?.value.orEmpty(),
                        duration = "",
                        pageUrl = href,
                        source = name
                    )
                )
            }
        }
        return out
    }

    private fun String.cleanTitle(): String =
        replace(Regex("مشاهدة|فيلم|مترجم|مسلسل|اون لاين|كامل|جميع الحلقات|الموسم|الحلقة|انمي|تحميل"), "")
            .replace(Regex("""\(\d+\)"""), "")
            .replace(Regex("""\b(19|20)\d{2}\b"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
}
