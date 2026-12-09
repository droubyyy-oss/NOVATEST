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
import org.jsoup.nodes.Document
import java.net.URLEncoder

class IFilmTvProvider(
    override val name: String,
    override val mainUrl: String,
    private val label: String
) : ContentProvider {

    companion object {
        val ALL_LIVE_STREAMS = listOf(
            Triple("iFilmTV العربية", "ar", "https://live.presstv.ir/hls/ifilmar.m3u8"),
            Triple("iFilmTV English", "en", "https://live.presstv.ir/hls/ifilmen.m3u8"),
            Triple("iFilmTV فارسی", "fa", "https://live.presstv.ir/hls/ifilmfa.m3u8")
        )
    }

    override suspend fun getHomeSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        coroutineScope {
            val seriesDef = async {
                runCatching {
                    val doc = Http.getDoc("$mainUrl/Series?order=1&page=1", referer = mainUrl)
                    parsePanel(doc, ContentType.SERIES).take(18)
                }.getOrDefault(emptyList())
            }
            val moviesDef = async {
                runCatching {
                    val doc = Http.getDoc("$mainUrl/Film?order=1&page=1", referer = mainUrl)
                    parsePanel(doc, ContentType.MOVIE).take(18)
                }.getOrDefault(emptyList())
            }
            val liveItems = ALL_LIVE_STREAMS.map { (title, langCode, stream) ->
                MediaItem(
                    id = ("$mainUrl/live/$langCode").hashCode(),
                    title = title,
                    subtitle = "بث مباشر • iFilmTV",
                    description = "البث الحي لقناة $title",
                    imageUrl = "$mainUrl/img/i.png",
                    backdropUrl = "$mainUrl/img/i.png",
                    type = ContentType.LIVE,
                    category = "بث مباشر",
                    rating = 9.0,
                    year = "مباشر",
                    duration = "LIVE",
                    streamUrl = stream,
                    pageUrl = "$mainUrl/Home/Live/$langCode",
                    source = name
                )
            }
            val series = seriesDef.await()
            val movies = moviesDef.await()
            buildList {
                if (movies.isNotEmpty()) add(HomeSection("$label - أفلام", movies))
                if (series.isNotEmpty()) add(HomeSection("$label - مسلسلات", series))
                add(HomeSection("$label - البث الحي", liveItems))
            }
        }
    }

    override suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val json = runCatching { Http.get("$mainUrl/Home/Search?searchstring=$q", referer = mainUrl) }
            .getOrNull().orEmpty()
        if (!json.trimStart().startsWith("[")) return@withContext emptyList()
        val out = mutableListOf<MediaItem>()
        runCatching {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.optInt("Id", 0)
                val title = o.optString("Title").trim()
                val catId = o.optInt("CategoryId", 0)
                val img = Http.fixUrl(o.optString("ImageAddress_S"), mainUrl)
                if (id == 0 || title.isBlank()) continue
                val isMovie = catId == 5
                val pageUrl = when (catId) {
                    5 -> "$mainUrl/Film/Content/$id"
                    7 -> "$mainUrl/Program/Content/$id"
                    else -> "$mainUrl/Series/Content/$id"
                }
                out.add(
                    MediaItem(
                        id = pageUrl.hashCode(),
                        title = title,
                        subtitle = if (isMovie) "فيلم • $label" else "مسلسل • $label",
                        description = "اضغط لعرض التفاصيل والتشغيل.",
                        imageUrl = img,
                        backdropUrl = img,
                        type = if (isMovie) ContentType.MOVIE else ContentType.SERIES,
                        category = if (isMovie) "أفلام" else "مسلسلات",
                        rating = 0.0,
                        year = "",
                        duration = "",
                        pageUrl = pageUrl,
                        source = name
                    )
                )
            }
        }
        out
    }

    override suspend fun loadDetails(item: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        if (item.type == ContentType.LIVE || item.pageUrl.contains("/Home/Live/")) {
            val langCode = item.pageUrl.substringAfterLast("/")
            val live = ALL_LIVE_STREAMS.firstOrNull { it.second == langCode } ?: ALL_LIVE_STREAMS[0]
            return@withContext item.copy(streamUrl = live.third)
        }

        val url = item.pageUrl.ifBlank { return@withContext item }
        val doc = runCatching { Http.getDoc(url, referer = mainUrl) }.getOrNull() ?: return@withContext item
        val html = doc.outerHtml()
        val title = doc.selectFirst("meta[property='og:title']")?.attr("content")?.trim()
            ?: doc.selectFirst("h5, h1")?.text()?.trim()
            ?: item.title
        val poster = Http.fixUrl(doc.selectFirst("meta[property='og:image']")?.attr("content").orEmpty(), mainUrl)
            .ifBlank { item.imageUrl }
        val desc = doc.selectFirst("meta[property='og:description']")?.attr("content")?.trim().orEmpty()
            .ifBlank { item.description }

        if (url.contains("/Film/Content/")) {
            val vid = doc.selectFirst("video source")?.attr("src")?.let { Http.fixUrl(it, mainUrl) }
                ?: doc.selectFirst("meta[property='og:video']")?.attr("content")?.let { Http.fixUrl(it, mainUrl) }
                ?: Http.extractDirectMedia(html)
            return@withContext item.copy(
                title = title, imageUrl = poster, backdropUrl = poster,
                description = desc, type = ContentType.MOVIE,
                streamUrl = vid.ifBlank { item.streamUrl }
            )
        }

        val episodes = mutableListOf<EpisodeItem>()
        val contentId = Regex("""Uid['"]?\s*['"]?(\d+)""").find(html)?.groupValues?.get(1) ?: url.substringAfterLast("/")
        val extrafild = Regex("""extrafild\s*=\s*"([^"]*)"""").find(html)?.groupValues?.get(1)
        val idSerial = Regex("""ID_Serial\s*=\s*(\d+)""").find(html)?.groupValues?.get(1)
        val inter = Regex("""inter_\s*=\s*(\d+)""").find(html)?.groupValues?.get(1)?.toIntOrNull()
        val langE = Regex("""langE\s*=\s*"(\w+)"""").find(html)?.groupValues?.get(1) ?: "ar"

        if (!extrafild.isNullOrBlank() && idSerial != null && inter != null) {
            for (ep in 1..inter) {
                episodes.add(EpisodeItem("الحلقة $ep", ep, 1, "ifilmtv_path_a|$idSerial|$ep|$langE", poster))
            }
        } else {
            var page = 1
            while (page <= 5) {
                val resp = runCatching {
                    Http.get("$mainUrl/Home/PageingAttachmentItem?id=$contentId&page=$page&size=20", referer = mainUrl)
                }.getOrNull().orEmpty()
                if (resp.isBlank() || resp == "[]") break
                val arr = runCatching { JSONArray(resp) }.getOrNull() ?: break
                if (arr.length() == 0) break
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val epNum = o.optInt("Episode", i + 1)
                    val vAddr = o.optString("VideoAddress")
                    val imgAddr = o.optString("ImageAddress_M")
                    if (vAddr.isNotBlank()) {
                        val vUrl = if (vAddr.startsWith("http")) vAddr else "https://video.ifilmtv.ir/ifilm/$vAddr"
                        val epPoster = if (imgAddr.isNotBlank()) Http.fixUrl(imgAddr, mainUrl) else poster
                        episodes.add(EpisodeItem("الحلقة $epNum", epNum, 1, vUrl, epPoster))
                    }
                }
                page++
            }
        }

        val sorted = episodes.distinctBy { it.pageUrl }.sortedBy { it.episodeNumber }
        item.copy(
            title = title, imageUrl = poster, backdropUrl = poster,
            description = desc, type = ContentType.SERIES,
            streamUrl = sorted.firstOrNull()?.pageUrl ?: url,
            episodes = sorted
        )
    }

    override suspend fun loadStreamLinks(item: MediaItem): List<StreamSource> = withContext(Dispatchers.IO) {
        val data = item.streamUrl.ifBlank { item.pageUrl }
        if (data.startsWith("ifilmtv_path_a|")) {
            val parts = data.split("|")
            if (parts.size >= 4) {
                val idSerial = parts[1]
                val ep = parts[2]
                val langE = parts[3]
                val videoLang = if (langE == "fa") "" else langE
                return@withContext listOf(
                    StreamSource("http://vod.ifilmtv.ir/hls/$videoLang$idSerial/,$ep,${ep}_320,.mp4.urlset/master.m3u8", "HLS (HTTP)", mainUrl, isHls = true),
                    StreamSource("http://preview.presstv.ir/ifilm/$videoLang$idSerial/$ep.mp4", "MP4 (HTTP)", mainUrl, isHls = false),
                    StreamSource("https://vod.ifilmtv.ir/hls/$videoLang$idSerial/,$ep,${ep}_320,.mp4.urlset/master.m3u8", "HLS (HTTPS)", mainUrl, isHls = true),
                    StreamSource("https://preview.presstv.ir/ifilm/$videoLang$idSerial/$ep.mp4", "MP4 (HTTPS)", mainUrl, isHls = false)
                )
            }
        }
        if (data.contains(".m3u8", true) || data.contains(".mp4", true)) {
            return@withContext listOf(StreamSource(data, label, mainUrl))
        }
        val doc = runCatching { Http.getDoc(data, referer = mainUrl) }.getOrNull() ?: return@withContext emptyList()
        val found = doc.selectFirst("video source")?.attr("src")?.let { Http.fixUrl(it, mainUrl) }
            ?: Http.extractDirectMedia(doc.outerHtml())
        if (found.isNotBlank()) listOf(StreamSource(found, label, mainUrl)) else emptyList()
    }

    private fun parsePanel(doc: Document, fallbackType: ContentType): List<MediaItem> {
        return doc.select("div.All-Film-body > div.content-all-film > a.inner-panel, a.inner-panel").mapNotNull { a ->
            val href = Http.fixUrl(a.attr("href"), mainUrl)
            val title = a.selectFirst("h3, h6")?.text()?.trim().orEmpty()
            if (title.isBlank() || href.isBlank()) return@mapNotNull null
            val img = Http.fixUrl(a.selectFirst("img.fill-box, img")?.attr("src").orEmpty(), mainUrl)
            val type = when {
                href.contains("/Series/Content/", true) || href.contains("/Program/Content/", true) -> ContentType.SERIES
                href.contains("/Film/Content/", true) -> ContentType.MOVIE
                else -> fallbackType
            }
            MediaItem(
                id = href.hashCode(),
                title = title,
                subtitle = if (type == ContentType.SERIES) "مسلسل • $label" else "فيلم • $label",
                description = "اضغط لعرض التفاصيل والتشغيل.",
                imageUrl = img,
                backdropUrl = img,
                type = type,
                category = if (type == ContentType.SERIES) "مسلسلات" else "أفلام",
                rating = 0.0,
                year = "",
                duration = "",
                pageUrl = href,
                source = name
            )
        }.distinctBy { it.pageUrl }
    }
}
