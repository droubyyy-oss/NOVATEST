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
import java.net.URLEncoder

class AkwamProvider : ContentProvider {
    override val name = "Akwam"
    override val mainUrl = "https://akwams.org"
    private val bases = listOf("https://akwams.org", "https://ak.sv", "https://akw.to", "https://akw.cx")

    private suspend fun fetchDoc(url: String, referer: String = mainUrl): Document {
        val res = Http.getResponse(url, referer = referer)
        if (!Http.isCloudflareBlocked(res.code, res.text) && res.text.length > 200) return res.document
        val wvHtml = WebViewResolver.fetchHtmlWithWebView(url, referer)
        return Jsoup.parse(wvHtml.ifBlank { res.text }, url)
    }

    override suspend fun getHomeSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        for (base in bases) {
            val sections = coroutineScope {
                val mDef = async {
                    runCatching { parseCards(fetchDoc("$base/movies?page=1", base), base) }.getOrDefault(emptyList())
                }
                val sDef = async {
                    runCatching { parseCards(fetchDoc("$base/series?page=1", base), base) }.getOrDefault(emptyList())
                }
                val movies = mDef.await()
                val series = sDef.await()
                buildList {
                    if (movies.isNotEmpty()) add(HomeSection("Akwam - أفلام", movies.take(18)))
                    if (series.isNotEmpty()) add(HomeSection("Akwam - مسلسلات", series.take(18)))
                }
            }
            if (sections.isNotEmpty()) return@withContext sections
        }
        emptyList()
    }

    override suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        for (base in bases) {
            val items = runCatching { parseCards(fetchDoc("$base/search?q=$q", base), base) }.getOrDefault(emptyList())
            if (items.isNotEmpty()) return@withContext items.take(25)
        }
        emptyList()
    }

    override suspend fun loadDetails(item: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        val url = item.pageUrl.ifBlank { return@withContext item }
        val base = Http.baseOf(url)
        val doc = runCatching { fetchDoc(url, base) }.getOrNull() ?: return@withContext item
        val title = doc.selectFirst("h1.entry-title, h1")?.text()?.trim()?.ifBlank { item.title } ?: item.title
        val poster = doc.selectFirst("picture > img, .entry-image img, img")?.let { el ->
            el.attr("data-src").ifBlank { el.attr("src") }
        }?.let { Http.fixUrl(it, base) }?.ifBlank { item.imageUrl } ?: item.imageUrl
        val desc = doc.selectFirst("div.widget-body p, .entry-content p")?.text()?.trim().orEmpty().ifBlank { item.description }
        val year = Regex("""(20\d{2}|19\d{2})""").find(doc.select("div.font-size-16.text-white.mt-2, .badge-secondary").text())?.value ?: item.year

        val epElements = doc.select("#series-episodes a.text-white, #series-episodes a[href]")
            .toList()
            .filter { el -> el.attr("href").isNotBlank() && el.text().isNotBlank() }
            .distinctBy { it.attr("href") }

        val episodes = epElements.mapIndexed { idx, a ->
            val epHref = Http.fixUrl(a.attr("href"), base)
            val epText = a.text().trim()
            val epNum = Regex("""\d+""").find(epText)?.value?.toIntOrNull()
                ?: Regex("""الحلقة[^\d]*(\d+)""").find(epHref)?.groupValues?.get(1)?.toIntOrNull()
                ?: (idx + 1)
            EpisodeItem(epText.ifBlank { "الحلقة $epNum" }, epNum, 1, epHref, poster)
        }.let { eps ->
            if ((eps.lastOrNull()?.episodeNumber ?: 1) < (eps.firstOrNull()?.episodeNumber ?: 0)) eps.reversed() else eps
        }

        val isSeries = episodes.isNotEmpty() || url.contains("/series/")
        item.copy(
            title = title, imageUrl = poster, backdropUrl = poster,
            description = desc, year = year,
            type = if (isSeries) ContentType.SERIES else ContentType.MOVIE,
            streamUrl = episodes.firstOrNull()?.pageUrl ?: url,
            episodes = episodes
        )
    }

    override suspend fun loadStreamLinks(item: MediaItem): List<StreamSource> = withContext(Dispatchers.IO) {
        val page = item.streamUrl.ifBlank { item.pageUrl }
        if (page.isBlank()) return@withContext emptyList()
        if (page.contains(".m3u8", true) || page.contains(".mp4", true)) {
            return@withContext listOf(StreamSource(page, "Akwam Direct", mainUrl))
        }

        val baseUrl = page.trimEnd('/')
        val out = mutableListOf<StreamSource>()

        val watchUrl = if (baseUrl.endsWith("/watch")) baseUrl else "$baseUrl/watch"
        runCatching {
            val watchDoc = fetchDoc(watchUrl, baseUrl)
            val html = watchDoc.outerHtml()
            val direct = Http.extractDirectMedia(html)
            if (direct.isNotBlank()) out.add(StreamSource(direct, "Akwam Direct", watchUrl))
            watchDoc.select("iframe[src], iframe[data-src]").forEach { ifr ->
                val src = Http.fixUrl(ifr.attr("src").ifBlank { ifr.attr("data-src") }, watchUrl)
                if (src.startsWith("http") && !src.contains("ads") && !src.contains("facebook")) {
                    out.addAll(Extractors.extract(src, baseUrl))
                }
            }
        }

        if (out.isEmpty()) {
            val dlUrl = if (baseUrl.endsWith("/download")) baseUrl else "$baseUrl/download"
            val mirrorRegex = Regex("""(?i)(?:mixdrop|dood|streamruby|send\.cm|uqload|streamwish|byseraguci|vidhide|voe|hgcloud|mp4upload|vidmoly)""")
            runCatching {
                val dlDoc = fetchDoc(dlUrl, baseUrl)
                dlDoc.select("a[href]").forEach { a ->
                    val href = Http.fixUrl(a.attr("href"), dlUrl)
                    if (href.startsWith("http") && mirrorRegex.containsMatchIn(href)) {
                        out.addAll(Extractors.extract(href, baseUrl))
                    }
                }
            }
        }

        if (out.isEmpty()) {
            val wv = WebViewResolver.resolveMediaUrl(watchUrl, baseUrl)
            if (wv.isNotBlank()) out.add(StreamSource(wv, "Akwam WebView", watchUrl))
        }
        out.distinctBy { it.url }
    }

    private fun parseCards(doc: Document, base: String): List<MediaItem> {
        return doc.select("div.entry-box").mapNotNull { box ->
            val a = box.selectFirst("a.box, a") ?: return@mapNotNull null
            val rawUrl = a.attr("href").trim()
            if (rawUrl.isBlank() || rawUrl.contains("/games/") || rawUrl.contains("/programs/")) return@mapNotNull null
            val pageUrl = Http.fixUrl(rawUrl, base)
            val img = box.selectFirst("picture > img, img")
            val title = img?.attr("alt")?.takeIf { it.isNotBlank() }
                ?: img?.attr("title")?.takeIf { it.isNotBlank() }
                ?: box.selectFirst("h3, .entry-title")?.text()?.trim()
                ?: return@mapNotNull null
            val poster = Http.fixUrl(img?.attr("data-src")?.takeIf { it.isNotBlank() } ?: img?.attr("src").orEmpty(), base)
            val year = box.selectFirst(".badge-secondary, .badge")?.text()?.trim().orEmpty()
            val isSeries = pageUrl.contains("/series/")
            MediaItem(
                id = pageUrl.hashCode(),
                title = title,
                subtitle = if (isSeries) "مسلسل • Akwam" else "فيلم • Akwam",
                description = "اضغط لعرض التفاصيل والتشغيل.",
                imageUrl = poster,
                backdropUrl = poster,
                type = if (isSeries) ContentType.SERIES else ContentType.MOVIE,
                category = if (isSeries) "مسلسلات" else "أفلام",
                rating = 0.0,
                year = year,
                duration = "",
                pageUrl = pageUrl,
                source = name
            )
        }.distinctBy { it.pageUrl }
    }
}
