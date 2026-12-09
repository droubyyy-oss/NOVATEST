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

class ArabSeedProvider : ContentProvider {
    override val name = "ArabSeed"
    override val mainUrl = "https://arabseed.trade"
    private val bases = listOf("https://arabseed.trade", "https://a.asd.homes", "https://m.myseed.tv")

    private val adDomains = listOf(
        "adsterra", "clickadu", "adfox", "adcash", "shorten", "popads", "propeller",
        "ouo.io", "linkvertise", "adf.ly", "exe.io", "gplinks", "mgid", "exoclick",
        "doubleclick", "googleads", "googlesyndication", "adnxs", "disable-devtool", "googletagmanager"
    )

    private fun isAdUrl(url: String): Boolean {
        val low = url.lowercase()
        return adDomains.any { low.contains(it) } || low.contains("/ad/") || low.contains("/ads/")
    }

    private suspend fun safeGetDoc(url: String, referer: String = "$mainUrl/home/"): Document {
        val res = Http.getResponse(url, referer = referer)
        if (!Http.isCloudflareBlocked(res.code, res.text) && res.text.length > 200) {
            return res.document
        }
        val wvHtml = WebViewResolver.fetchHtmlWithWebView(url, referer)
        return Jsoup.parse(wvHtml.ifBlank { res.text }, url)
    }

    override suspend fun getHomeSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        for (base in bases) {
            val sections = coroutineScope {
                val cats = listOf(
                    "$base/category/%d8%a7%d9%81%d9%84%d8%a7%d9%85-%d8%a7%d8%ac%d9%86%d8%a8%d9%8a/" to "ArabSeed - أفلام أجنبي",
                    "$base/category/%d8%a7%d9%81%d9%84%d8%a7%d9%85-%d8%b9%d8%b1%d8%a8%d9%8a/" to "ArabSeed - أفلام عربي",
                    "$base/category/%d9%85%d8%b3%d9%84%d8%b3%d9%84%d8%a7%d8%aa-%d8%a7%d8%ac%d9%86%d8%a8%d9%8a/" to "ArabSeed - مسلسلات أجنبي",
                    "$base/category/%d9%85%d8%b3%d9%84%d8%b3%d9%84%d8%a7%d8%aa-%d8%b9%d8%b1%d8%a8%d9%8a/" to "ArabSeed - مسلسلات عربي",
                    "$base/home/" to "ArabSeed - المضاف حديثاً"
                )
                cats.map { (u, title) ->
                    async {
                        val doc = runCatching { safeGetDoc(u, "$base/home/") }.getOrNull() ?: return@async null
                        val items = parseCards(doc, base).take(20)
                        if (items.isNotEmpty()) HomeSection(title, items) else null
                    }
                }.awaitAll().filterNotNull()
            }
            if (sections.isNotEmpty()) return@withContext sections
        }
        emptyList()
    }

    override suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        for (base in bases) {
            val doc = runCatching { safeGetDoc("$base/?s=$encoded", "$base/home/") }.getOrNull() ?: continue
            val list = parseCards(doc, base).take(25)
            if (list.isNotEmpty()) return@withContext list
        }
        emptyList()
    }

    override suspend fun loadDetails(item: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        val url = item.pageUrl.ifBlank { return@withContext item }
        val base = Http.baseOf(url)
        val doc = runCatching { safeGetDoc(url, "$base/home/") }.getOrNull() ?: return@withContext item
        val seriesLink = doc.selectFirst("a[href*='/series/']")?.attr("href")?.let { Http.fixUrl(it, base) }
        val targetUrl = seriesLink ?: url
        val targetDoc = if (seriesLink != null && seriesLink != url) {
            runCatching { safeGetDoc(seriesLink, url) }.getOrDefault(doc)
        } else doc

        val title = (targetDoc.selectFirst(".post__name")?.text()
            ?: doc.selectFirst(".post__name")?.text()
            ?: doc.select("h1").text()).cleanTitle().ifBlank { item.title }

        val poster = Http.fixUrl(
            targetDoc.selectFirst(".images__loader img")?.attr("data-src")
                ?: targetDoc.selectFirst(".poster__single img")?.attr("src")
                ?: targetDoc.selectFirst(".poster__single img")?.attr("data-src")
                ?: targetDoc.selectFirst(".poster img, .single__poster img, img[data-src]")?.attr("data-src")
                ?: item.imageUrl,
            base
        ).ifBlank { item.imageUrl }

        val desc = targetDoc.select(".single__contents").text()
            .replace("قصة العرض :", "").replace("قصة العرض", "").trim()
            .ifBlank { item.description }
        val year = Regex("""\d{4}""").find(targetDoc.select("a[href*='/release-year/']").text())?.value ?: item.year

        val seasonTabs = targetDoc.select("#seasons__list li[data-season], .seasons__list li[data-season], li[data-season]")
        val isMovie = seasonTabs.isEmpty() && !targetUrl.contains("/series/") && !url.contains("مسلسل")
        if (isMovie) {
            return@withContext item.copy(
                title = title, imageUrl = poster, backdropUrl = poster,
                description = desc, year = year, type = ContentType.MOVIE, streamUrl = url
            )
        }

        val episodes = mutableListOf<EpisodeItem>()
        for ((index, tab) in seasonTabs.withIndex()) {
            val seasonId = tab.attr("data-season").trim()
            val seasonNum = Regex("""\d+""").find(tab.text())?.value?.toIntOrNull() ?: (index + 1)
            if (seasonId.isBlank()) continue
            runCatching {
                val resp = Http.postForm(
                    "$base/wp-admin/admin-ajax.php",
                    mapOf("action" to "load_episodes", "season" to seasonId, "page" to "1"),
                    referer = targetUrl
                )
                val epDoc = Jsoup.parse(resp, targetUrl)
                epDoc.select("a[href]").forEach { a ->
                    val href = Http.fixUrl(a.attr("href"), base)
                    val epNum = a.selectFirst("b")?.text()?.toIntOrNull()
                        ?: Regex("""\d+""").find(a.text())?.value?.toIntOrNull()
                        ?: (episodes.size + 1)
                    episodes.add(EpisodeItem("الحلقة $epNum", epNum, seasonNum, href, poster))
                }
            }
        }

        if (episodes.isEmpty()) {
            targetDoc.select("#episodes_container a, .episodes__list a, .Episodes--List a, a[href*='الحلقة']").forEach { a ->
                val href = Http.fixUrl(a.attr("href"), base)
                val epNum = Regex("""\d+""").find(a.text())?.value?.toIntOrNull() ?: (episodes.size + 1)
                episodes.add(EpisodeItem("الحلقة $epNum", epNum, 1, href, poster))
            }
        }

        if (episodes.isEmpty() && url.contains("الحلقة")) {
            val epNum = Regex("""\d+""").find(url)?.value?.toIntOrNull() ?: 1
            episodes.add(EpisodeItem("الحلقة $epNum", epNum, 1, url, poster))
        }

        val sorted = episodes.distinctBy { it.pageUrl }.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        item.copy(
            title = title, imageUrl = poster, backdropUrl = poster,
            description = desc, year = year, type = ContentType.SERIES,
            streamUrl = sorted.firstOrNull()?.pageUrl ?: url, episodes = sorted
        )
    }

    override suspend fun loadStreamLinks(item: MediaItem): List<StreamSource> = withContext(Dispatchers.IO) {
        val data = item.streamUrl.ifBlank { item.pageUrl }
        if (data.isBlank()) return@withContext emptyList()
        if (data.contains(".m3u8", true) || data.contains(".mp4", true)) {
            return@withContext listOf(StreamSource(data, "ArabSeed Direct", mainUrl))
        }

        val base = Http.baseOf(data)
        val doc = runCatching { safeGetDoc(data, "$base/home/") }.getOrNull() ?: return@withContext emptyList()
        val watchHref = doc.select(".watch__btn, a.watch__btn, a[href*='/watch']").attr("href")
        val fullWatchUrl = if (watchHref.isNotBlank()) Http.fixUrl(watchHref, base) else {
            if (data.endsWith("/watch/")) data else "${data.trimEnd('/')}/watch/"
        }

        val watchDoc = runCatching { safeGetDoc(fullWatchUrl, data) }.getOrDefault(doc)
        val out = mutableListOf<StreamSource>()

        val candidates = mutableListOf<String>()
        watchDoc.select("ul#watch li, .watch--servers--list li, .servers__list li, li[data-link], li[data-src], li[data-url]")
            .forEach { li ->
                val link = li.attr("data-link").ifBlank { li.attr("data-src") }.ifBlank { li.attr("data-url") }.trim()
                if (link.isNotBlank() && !isAdUrl(link)) candidates.add(link)
            }

        val mainIframe = watchDoc.selectFirst("iframe#videoIframe, div.player--iframe iframe, .WatchIframe iframe")?.attr("src")?.trim().orEmpty()
        if (mainIframe.isNotBlank() && !isAdUrl(mainIframe)) candidates.add(mainIframe)

        val dlHref = doc.select(".download__btn, a.download__btn, a[href*='/download']").attr("href")
        if (dlHref.isNotBlank()) {
            runCatching {
                val dlDoc = safeGetDoc(Http.fixUrl(dlHref, base), data)
                dlDoc.select(".downloads__links__list li a").forEach { a ->
                    var link = a.attr("href")
                    if (link.contains("/download/?download_url=")) link = link.substringAfter("download_url=").substringBefore("&")
                    if (link.contains("%3A%2F%2F") || link.contains("%2F")) {
                        link = runCatching { URLDecoder.decode(link, "UTF-8") }.getOrDefault(link)
                    }
                    if (link.isNotBlank() && !isAdUrl(link)) candidates.add(link)
                }
            }
        }

        for (raw in candidates.distinct()) {
            var u = raw
            if (u.contains("/watch/?url=")) u = u.substringAfter("url=")
            if (u.contains("%3A%2F%2F") || u.contains("%2F")) {
                u = runCatching { URLDecoder.decode(u, "UTF-8") }.getOrDefault(u)
            }
            u = Http.fixUrl(u, base)
            if (!u.startsWith("http") || isAdUrl(u)) continue

            if (u.contains("govid") || u.contains("vidsharing") || u.contains("fsdcmo") || u.contains("fdewsdc")) {
                val gov = extractGovid(u, fullWatchUrl)
                if (gov != null) { out.add(gov); continue }
            }
            out.addAll(Extractors.extract(u, fullWatchUrl))
        }

        if (out.isEmpty()) {
            val wv = WebViewResolver.resolveMediaUrl(fullWatchUrl, data)
            if (wv.isNotBlank()) out.add(StreamSource(wv, "ArabSeed WebView", fullWatchUrl))
        }
        out.distinctBy { it.url }
    }

    private fun extractGovid(url: String, referer: String): StreamSource? {
        return runCatching {
            val embedUrl = when {
                url.contains("/e/") -> url
                url.contains("/d/") -> url.replace("/d/", "/e/")
                url.contains("/play/") -> {
                    val html = Http.get(url, referer = referer)
                    Regex("""<!--\s*sss(https?://[^\s]+)\s*-->""").find(html)?.groupValues?.get(1)
                        ?: Jsoup.parse(html).selectFirst("iframe[referrerpolicy], iframe[src*='/e/'], iframe[src*='voe'], iframe[src*='uqload']")
                            ?.attr("src")?.let { Http.fixUrl(it, url) }
                }
                else -> null
            } ?: return null

            if (embedUrl.contains("/e/") && embedUrl.contains("govid")) {
                val page = Http.get(embedUrl, referer = "https://govid.live/")
                val hex = Regex("""(?:const|var)\s+Mohix\s*=\s*["']([0-9a-fA-F]+)["']""").find(page)?.groupValues?.get(1)
                if (hex != null) {
                    val decoded = hex.chunked(2).mapNotNull { it.toIntOrNull(16)?.toChar() }.joinToString("")
                    if (decoded.contains(".m3u8") || decoded.contains(".mp4")) {
                        return StreamSource(decoded, "ArabSeed GoVid", "https://govid.live/")
                    }
                }
            }
            Extractors.extract(embedUrl, "https://govid.live/").firstOrNull()
        }.getOrNull()
    }

    private fun parseCards(doc: Document, base: String): List<MediaItem> {
        return doc.select(".item__contents, a.movie__block, .Movie--Block, .Block--Item").mapNotNull { el ->
            el.toMediaItem(base)
        }.distinctBy { it.pageUrl }
    }

    private fun Element.toMediaItem(base: String): MediaItem? {
        val a = if (tagName() == "a") this else selectFirst("a") ?: return null
        val href = Http.fixUrl(a.attr("href"), base)
        if (!href.startsWith("http")) return null
        val title = (selectFirst(".post__info h3, h3, h2, .title")?.text() ?: a.attr("title").ifBlank { a.text() }).trim()
        if (title.isBlank()) return null
        val poster = Http.fixUrl(
            selectFirst(".post__image img, img.images__loader, img")?.let {
                it.attr("data-src").ifBlank { it.attr("src") }
            }.orEmpty(),
            base
        )
        val isSeries = href.contains("/series/") || href.contains("مسلسل") || a.hasClass("is__episode")
        return MediaItem(
            id = href.hashCode(),
            title = title,
            subtitle = if (isSeries) "مسلسل • ArabSeed" else "فيلم • ArabSeed",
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

    private fun String.cleanTitle(): String =
        replace(")", "").replace("(", "")
            .replace("مشاهدة", "").replace("تحميل", "")
            .replace("فيلم", "").replace("مسلسل", "")
            .replace("مترجم", "").replace("اون لاين", "").trim()
}
