package com.novatv.app.data.source

import android.util.Base64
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
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder

class ShoffreeProvider : ContentProvider {
    override val name = "Shoffree"
    override val mainUrl = "https://shoffree.cc"
    private val streemDecryptKey = "LlyopEA5QYg1xmZ4"

    private suspend fun fetchDoc(url: String, referer: String = mainUrl): Document {
        val res = Http.getResponse(url, referer = referer)
        if (!Http.isCloudflareBlocked(res.code, res.text) && res.text.isNotBlank()) {
            return res.document
        }
        val wvHtml = WebViewResolver.fetchHtmlWithWebView(url, referer)
        return Jsoup.parse(wvHtml.ifBlank { res.text }, url)
    }

    override suspend fun getHomeSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        coroutineScope {
            val specs = listOf(
                Triple("$mainUrl/movies", "Shoffree - أفلام", ContentType.MOVIE),
                Triple("$mainUrl/series", "Shoffree - مسلسلات", ContentType.SERIES),
                Triple("$mainUrl/recent", "Shoffree - المضاف حديثاً", ContentType.MOVIE),
                Triple("$mainUrl/anime", "Shoffree - أنمي وكرتون", ContentType.KIDS)
            )
            specs.map { (url, title, defaultType) ->
                async {
                    val doc = runCatching { fetchDoc(url) }.getOrNull() ?: return@async null
                    val items = parseGrid(doc, defaultType).take(24)
                    if (items.isNotEmpty()) HomeSection(title, items) else null
                }
            }.awaitAll().filterNotNull()
        }
    }

    override suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val doc = runCatching { fetchDoc("$mainUrl/search?query=$q") }.getOrNull() ?: return@withContext emptyList()
        parseGrid(doc, ContentType.MOVIE).take(30)
    }

    override suspend fun loadDetails(item: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        val url = item.pageUrl.ifBlank { return@withContext item }
        val doc = runCatching { fetchDoc(url) }.getOrNull() ?: return@withContext item
        val title = doc.selectFirst("title")?.text()?.split(" | ")?.firstOrNull()?.trim()
            ?.ifBlank { item.title } ?: item.title
        val poster = extractDetailPoster(doc).ifBlank { item.imageUrl }
        val desc = doc.selectFirst("meta[property='og:description']")?.attr("content")?.trim()
            ?.ifBlank { item.description } ?: item.description
        val year = Regex("""\((\d{4})\)""").find(title)?.groupValues?.get(1) ?: item.year

        if (url.contains("/movie/") || url.contains("/watch/movie/") || url.contains("/wrestling/") || url.contains("/theater/")) {
            val watchHref = doc.selectFirst("a[href*='/watch/']")?.attr("href")
            val watchUrl = if (!watchHref.isNullOrBlank()) Http.fixUrl(watchHref, mainUrl) else {
                val id = Regex("""/(?:movie|watch/[^/]+)/(\d+)/""").find(url)?.groupValues?.get(1).orEmpty()
                val slug = Regex("""/\d+/([^/?#]+)""").find(url)?.groupValues?.get(1).orEmpty()
                if (id.isNotBlank() && slug.isNotBlank()) "$mainUrl/watch/movie/$id/$slug" else url
            }
            return@withContext item.copy(
                title = title, imageUrl = poster, backdropUrl = poster,
                description = desc, year = year, type = ContentType.MOVIE, streamUrl = watchUrl
            )
        }

        // Series: direct episode links, season cards, or sidebar playlist
        val episodes = mutableListOf<EpisodeItem>()
        doc.select("#episodes-area a[href*='/watch/'], #episodes_serie a[href*='/watch/'], .shoffree-item a[href*='/watch/'], a[href*='/watch/']")
            .filter { el ->
                val h = el.attr("href"); val t = el.text()
                (h.contains("episode-") || h.contains("/episode/") || t.contains("الحلقة")) && !t.contains("مشاهدة الآن")
            }.forEach { el ->
                val epUrl = Http.fixUrl(el.attr("href"), mainUrl)
                val epNum = Regex("""episode-(\d+)""").find(epUrl)?.groupValues?.get(1)?.toIntOrNull()
                    ?: Regex("""/episode/(\d+)/""").find(epUrl)?.groupValues?.get(1)?.toIntOrNull()
                    ?: Regex("""\d+""").find(el.text())?.value?.toIntOrNull() ?: (episodes.size + 1)
                episodes.add(EpisodeItem("الحلقة $epNum", epNum, 1, epUrl, poster))
            }

        if (episodes.isEmpty()) {
            val seasonCards = doc.select("#seasons-area .season-card-unified, #seasons-area .season-card, .seasons-area a, .seasons-list a, .season-card")
            if (seasonCards.isEmpty()) {
                val firstEp = doc.selectFirst("a[href*='/watch/'][href*='/episode/'], a[href*='/watch/']:not([href*='/movie/'])")
                    ?.attr("href")?.let { Http.fixUrl(it, mainUrl) }
                if (!firstEp.isNullOrBlank()) {
                    val wDoc = runCatching { fetchDoc(firstEp, url) }.getOrNull()
                    if (wDoc != null) episodes.addAll(extractSidebarEpisodes(wDoc, 1, poster))
                }
            } else {
                seasonCards.forEachIndexed { idx, card ->
                    val link = (if (card.tagName() == "a") card.attr("href") else card.selectFirst("a[href]")?.attr("href"))
                        ?.let { Http.fixUrl(it, mainUrl) }.orEmpty()
                    if (link.isBlank()) return@forEachIndexed
                    val sLabel = card.selectFirst(".s-year")?.text() ?: card.text()
                    val sNum = extractSeasonNumber(sLabel, idx + 1)
                    val sDoc = if (link == url) doc else runCatching { fetchDoc(link, url) }.getOrNull()
                    val epLink = sDoc?.selectFirst("a[href*='/watch/'][href*='/episode/'], a[href*='/watch/']:not([href*='/movie/'])")
                        ?.attr("href")?.let { Http.fixUrl(it, mainUrl) }
                    if (!epLink.isNullOrBlank()) {
                        val wDoc = runCatching { fetchDoc(epLink, link) }.getOrNull()
                        if (wDoc != null) episodes.addAll(extractSidebarEpisodes(wDoc, sNum, poster))
                    }
                }
            }
        }

        if (episodes.isEmpty() && url.contains("/episode/")) {
            episodes.addAll(extractSidebarEpisodes(doc, 1, poster))
        }

        val distinctEps = episodes.distinctBy { it.pageUrl }
            .sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        val firstWatch = distinctEps.firstOrNull()?.pageUrl ?: url

        item.copy(
            title = title, imageUrl = poster, backdropUrl = poster,
            description = desc, year = year, type = ContentType.SERIES,
            streamUrl = firstWatch, episodes = distinctEps
        )
    }

    override suspend fun loadStreamLinks(item: MediaItem): List<StreamSource> = withContext(Dispatchers.IO) {
        val raw = item.streamUrl.ifBlank { item.pageUrl }
        if (raw.isBlank()) return@withContext emptyList()
        if (raw.contains(".m3u8", true) || raw.contains(".mp4", true)) {
            return@withContext listOf(StreamSource(raw, "Shoffree Direct", mainUrl))
        }

        val streamUrl = when {
            raw.contains("/watch/") -> raw
            raw.contains("/movie/") -> raw.replace("/movie/", "/watch/")
            else -> raw
        }

        val out = mutableListOf<StreamSource>()

        // 1. Primary streem key_token + XOR/Base64 + /sources/ API flow from arprov
        runCatching {
            val watchHtml = Http.get(streamUrl, referer = mainUrl)
            val watchDoc = Jsoup.parse(watchHtml, streamUrl)
            val keyToken = watchDoc.selectFirst("button[name='key_token'], input[name='key_token']")?.attr("value")
                ?: Regex("""name=["']key_token["']\s+value=["']([^"']+)["']""").find(watchHtml)?.groupValues?.get(1)
                ?: Regex("""value=["']([^"']+)["']\s+name=["']key_token["']""").find(watchHtml)?.groupValues?.get(1)
                ?: Regex("""/(?:movie|serie|watch/[^/]+)/(\d+)/""").find(streamUrl)?.groupValues?.get(1)

            var streemUrl: String? = null
            if (!keyToken.isNullOrBlank()) {
                val postText = Http.postForm(
                    streamUrl,
                    mapOf("key_token" to keyToken),
                    referer = streamUrl,
                    headers = mapOf("X-Requested-With" to "XMLHttpRequest")
                )
                val ifr = Regex("""(?:src=["']|src=\\?["'])(https?://[^"'\\]*streem/watch/[^"'\\]*)""").find(postText)?.groupValues?.get(1)
                if (!ifr.isNullOrBlank()) streemUrl = ifr.replace("\\/", "/")
            }

            if (streemUrl == null) {
                streemUrl = buildStreemFallbackUrl(streamUrl)
            }

            if (!streemUrl.isNullOrBlank()) {
                out.addAll(tryDirectDecryption(streemUrl))
            }
        }

        // 2. Fallback: watch page iframes & direct sources
        if (out.isEmpty()) {
            runCatching {
                val watchDoc = fetchDoc(streamUrl, mainUrl)
                val html = watchDoc.outerHtml()
                out.addAll(extractFromPlayerHtml(html, streamUrl))
                if (out.isEmpty()) {
                    val ifr = watchDoc.selectFirst("iframe[src]")?.attr("src")
                        ?: watchDoc.selectFirst("meta[property='og:video:url']")?.attr("content")
                    if (!ifr.isNullOrBlank()) {
                        val fixed = Http.fixUrl(ifr, streamUrl)
                        if (!fixed.contains("shoffree.cc")) {
                            out.addAll(Extractors.extract(fixed, streamUrl))
                        }
                    }
                }
            }
        }

        // 3. Final fallback: WebView media interception
        if (out.isEmpty()) {
            val wvUrl = WebViewResolver.resolveMediaUrl(streamUrl, mainUrl)
            if (wvUrl.isNotBlank()) out.add(StreamSource(wvUrl, "Shoffree WebView", streamUrl))
        }

        out.distinctBy { it.url }
    }

    private fun buildStreemFallbackUrl(url: String): String? {
        return when {
            url.contains("/watch/movie/") -> {
                val id = Regex("""/watch/movie/(\d+)/""").find(url)?.groupValues?.get(1) ?: return null
                "$mainUrl/streem/watch/movie/$id"
            }
            url.contains("/watch/") && url.contains("/episode/") -> {
                val cid = Regex("""/watch/(\d+)/episode/""").find(url)?.groupValues?.get(1) ?: return null
                val eid = Regex("""/episode/(\d+)/""").find(url)?.groupValues?.get(1) ?: return null
                "$mainUrl/streem/watch/serie/$cid/$eid"
            }
            url.contains("/watch/wrestling/") -> {
                val id = Regex("""/watch/wrestling/(\d+)/""").find(url)?.groupValues?.get(1) ?: return null
                "$mainUrl/streem/watch/wrestling/$id"
            }
            else -> null
        }
    }

    private fun tryDirectDecryption(streemUrl: String): List<StreamSource> {
        val out = mutableListOf<StreamSource>()
        val resp = Http.get(streemUrl, referer = mainUrl)
        if (resp.isBlank()) return emptyList()
        val decodedHtml = decryptResponse(resp) ?: return emptyList()
        out.addAll(extractFromPlayerHtml(decodedHtml, streemUrl))
        if (out.isNotEmpty()) return out

        // AJAX /sources/ endpoint
        val key = Regex("""\bKEY\s*=\s*['"]([^'"]+)['"]""").find(decodedHtml)?.groupValues?.get(1)
        if (!key.isNullOrBlank()) {
            val apiUrl = streemUrl.replace("/watch/", "/sources/")
            for (serverNum in 1..3) {
                runCatching {
                    val res = Http.postFormResponse(
                        apiUrl,
                        mapOf("key" to key, "server" to serverNum.toString()),
                        referer = streemUrl,
                        headers = mapOf("X-Requested-With" to "XMLHttpRequest")
                    )
                    if (!res.isSuccessful || res.text.isBlank()) return@runCatching
                    val json = JSONObject(res.text)
                    val sources = json.optJSONArray("sources")
                    if (sources != null) {
                        for (i in 0 until sources.length()) {
                            val s = sources.getJSONObject(i)
                            val file = s.optString("file")
                            val label = s.optString("label", "Server $serverNum")
                            if (file.isNotBlank()) {
                                out.add(StreamSource(file, "Shoffree $label", mainUrl))
                            }
                        }
                    }
                    val more = json.optJSONArray("more_server")
                    if (more != null) {
                        for (i in 0 until more.length()) {
                            val embed = more.getJSONObject(i).optString("url")
                            if (embed.isNotBlank()) {
                                out.addAll(Extractors.extract(Http.fixUrl(embed, mainUrl), streemUrl))
                            }
                        }
                    }
                }
            }
        }
        return out
    }

    private fun decryptResponse(response: String): String? {
        val m = Regex("""\("([^"]+)",\s*"([0-9a-fA-F]+)"\)""").find(response)
        if (m != null) {
            val key = m.groupValues[1]
            val payload = m.groupValues[2]
            val hex = xorHex(payload, key)
            return runCatching { String(Base64.decode(hex, Base64.DEFAULT), Charsets.UTF_8) }.getOrNull()
        }
        if (response.contains("_decrypt(_payload")) {
            val payload = Regex("""_payload\s*=\s*"([^"]+)""").find(response)?.groupValues?.get(1) ?: return null
            val hex = xorHex(payload, streemDecryptKey)
            return runCatching { String(Base64.decode(hex, Base64.DEFAULT), Charsets.UTF_8) }.getOrNull()
        }
        return null
    }

    private fun xorHex(payload: String, key: String): String {
        val pairs = payload.chunked(2)
        val sb = StringBuilder()
        for (i in pairs.indices) {
            val b = pairs[i].toIntOrNull(16) ?: continue
            val k = key[i % key.length].code
            sb.append((b xor k).toChar())
        }
        return sb.toString()
    }

    private fun extractFromPlayerHtml(html: String, referer: String): List<StreamSource> {
        val out = mutableListOf<StreamSource>()
        val doc = Jsoup.parse(html, referer)
        doc.select("source[src], video[src], [data-src], [data-url], [data-video]").forEach { el ->
            val src = el.attr("src").ifBlank { el.attr("data-src") }.ifBlank { el.attr("data-url") }.ifBlank { el.attr("data-video") }
            if (src.isNotBlank() && (src.contains(".m3u8") || src.contains(".mp4"))) {
                out.add(StreamSource(Http.fixUrl(src, referer), "Shoffree", referer))
            }
        }
        Regex("""https?://[^"'\s<>]+\.(?:m3u8|mp4)[^"'\s<>]*""").findAll(html).forEach {
            out.add(StreamSource(it.value, "Shoffree", referer))
        }
        if (out.isEmpty()) {
            doc.select("iframe[src]").forEach { ifr ->
                val src = Http.fixUrl(ifr.attr("src"), referer)
                if (src.startsWith("http") && !src.contains("shoffree.cc")) {
                    out.addAll(Extractors.extract(src, referer))
                }
            }
        }
        return out.distinctBy { it.url }
    }

    private fun extractSidebarEpisodes(doc: Document, seasonNum: Int, fallbackPoster: String): List<EpisodeItem> {
        return doc.select("#playlist-list .playlist-item[data-ep-id]").mapNotNull { el ->
            val epUrl = el.attr("href").trim().takeIf { it.isNotBlank() }?.let { Http.fixUrl(it, mainUrl) } ?: return@mapNotNull null
            val epNum = el.attr("data-ep").toIntOrNull() ?: return@mapNotNull null
            val epTitle = el.selectFirst("h4, .item-meta h4")?.text()?.trim()?.ifBlank { "الحلقة $epNum" } ?: "الحلقة $epNum"
            val epPoster = el.selectFirst("img")?.attr("src")?.let { Http.fixUrl(it, mainUrl) }?.ifBlank { fallbackPoster } ?: fallbackPoster
            EpisodeItem(epTitle, epNum, seasonNum, epUrl, epPoster)
        }.sortedBy { it.episodeNumber }
    }

    private fun extractSeasonNumber(label: String, fallback: Int): Int = when {
        label.contains("الأول") -> 1
        label.contains("الثاني") -> 2
        label.contains("الثالث") -> 3
        label.contains("الرابع") -> 4
        label.contains("الخامس") -> 5
        label.contains("السادس") -> 6
        label.contains("السابع") -> 7
        label.contains("الثامن") -> 8
        else -> Regex("""\d+""").find(label)?.value?.toIntOrNull() ?: fallback
    }

    private fun extractDetailPoster(doc: Document): String {
        val og = doc.selectFirst("meta[property='og:image']")?.attr("content").orEmpty()
        if (og.isNotBlank() && !og.contains("logo", true) && !og.contains("favicon", true)) return Http.fixUrl(og, mainUrl)
        val el = doc.selectFirst("img.poster, .poster img, .video-poster img, article img")
        val raw = el?.attr("data-src")?.ifBlank { el.attr("src") }.orEmpty()
        return Http.fixUrl(raw, mainUrl)
    }

    private fun parseGrid(doc: Document, defaultType: ContentType): List<MediaItem> {
        val items = mutableListOf<MediaItem>()
        val cards = doc.select(".shoffree-item, .card-item, .video-card, .shoffree-row, article[aria-label='post'], .video-result")
        for (card in cards) {
            parseCard(card, defaultType)?.let { items.add(it) }
        }
        return items.distinctBy { it.pageUrl }
    }

    private fun parseCard(card: Element, defaultType: ContentType): MediaItem? {
        val href = card.selectFirst("a[href]")?.attr("href")?.trim().orEmpty()
        if (href.isBlank() || href.contains("/news/") || href.contains("coming-soon")) return null
        val pageUrl = Http.fixUrl(href, mainUrl)
        val title = (card.selectFirst(".video-title, .shoffree-title, h2, h3, h4, [aria-label='title']")?.text()
            ?: card.selectFirst("img")?.attr("alt")).orEmpty().trim()
        if (title.isBlank() || title.equals("logo", true)) return null
        val img = card.selectFirst("img")
        val poster = Http.fixUrl(
            img?.attr("data-src")?.takeIf { it.isNotBlank() && !it.startsWith("data:") }
                ?: img?.attr("src")?.takeIf { !it.startsWith("data:") }.orEmpty(),
            mainUrl
        )
        val isSeries = pageUrl.contains("/serie/") || (pageUrl.contains("/watch/") && pageUrl.contains("/episode/"))
        val isAnime = title.contains("انمي", true) || title.contains("أنمي", true) || defaultType == ContentType.KIDS
        val type = when {
            isAnime -> ContentType.KIDS
            isSeries -> ContentType.SERIES
            else -> ContentType.MOVIE
        }
        return MediaItem(
            id = pageUrl.hashCode(),
            title = title,
            subtitle = if (type == ContentType.SERIES) "مسلسل • Shoffree" else "فيلم • Shoffree",
            description = "اضغط لعرض التفاصيل والتشغيل.",
            imageUrl = poster,
            backdropUrl = poster,
            type = type,
            category = when (type) {
                ContentType.SERIES -> "مسلسلات"
                ContentType.KIDS -> "أنمي وكرتون"
                else -> "أفلام"
            },
            rating = 0.0,
            year = Regex("""(20\d{2}|19\d{2})""").find(title)?.value.orEmpty(),
            duration = "",
            pageUrl = pageUrl,
            source = name
        )
    }
}
