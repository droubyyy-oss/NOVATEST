package com.novatv.app.data.source

import com.novatv.app.data.ContentType
import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.net.URLEncoder

class AkwamProvider : ContentProvider {
    override val name = "Akwam"
    override val mainUrl = "https://ak.sv" // common mirror; provider code used akwams.org but domains change

    private fun doc(url: String) = runCatching { Http.getDoc(url, referer = mainUrl) }.getOrElse {
        // fallback to alternative domain
        val alt = url.replace(mainUrl, "https://akwams.org")
        Http.getDoc(alt, referer = "https://akwams.org")
    }

    override suspend fun getHomeSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        val sections = mutableListOf<HomeSection>()
        runCatching {
            val movies = parseCards(fetch("/movies")).take(12)
            if (movies.isNotEmpty()) sections.add(HomeSection("Akwam - ?????", movies))
        }
        runCatching {
            val series = parseCards(fetch("/series")).take(12)
            if (series.isNotEmpty()) sections.add(HomeSection("Akwam - ???????", series))
        }
        if (sections.isEmpty()) {
            // try old domain
            runCatching {
                val movies = parseCards(Http.getDoc("https://akwams.org/movies")).take(12)
                if (movies.isNotEmpty()) sections.add(HomeSection("Akwam - ?????", movies))
            }
            runCatching {
                val series = parseCards(Http.getDoc("https://akwams.org/series")).take(12)
                if (series.isNotEmpty()) sections.add(HomeSection("Akwam - ???????", series))
            }
        }
        sections
    }

    private fun fetch(url: String): org.jsoup.nodes.Document {
        return runCatching { Http.getDoc(url, referer = mainUrl) }.getOrElse {
            val alt = when {
                url.contains("ak.sv") -> url.replace("https://ak.sv", "https://akwams.org")
                else -> url.replace("https://akwams.org", "https://ak.sv")
            }
            Http.getDoc(alt, referer = alt.substringBefore("/", alt))
        }
    }

    override suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val d = runCatching { fetch("/search?q=") }.getOrElse { Http.getDoc("https://akwams.org/search?q=") }
        parseCards(d).take(30)
    }

    override suspend fun loadDetails(item: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        val url = item.pageUrl.ifBlank { return@withContext item }
        val d = runCatching { fetch(url) }.getOrDefault(Jsoup.parse(""))
        val title = d.selectFirst("h1.entry-title, h1")?.text()?.trim()?.ifBlank { item.title } ?: item.title
        val poster = d.selectFirst("picture > img, .entry-image img, img")?.let { el ->
            el.attr("data-src").ifBlank { el.attr("src") }
        }?.let { Http.fixUrl(it, baseFor(url)) } ?: item.imageUrl
        val desc = d.selectFirst("div.widget-body p, .entry-content p")?.text()?.trim().orEmpty().ifBlank { item.description }
        val year = Regex("""(20\d{2}|19\d{2})""").find(d.select("div.font-size-16.text-white.mt-2, .badge-secondary").text())?.groupValues?.get(1) ?: item.year

        val epLinks = d.select("#series-episodes a[href]").mapNotNull { a ->
            val href = a.attr("href").trim()
            if (href.isBlank()) null else Http.fixUrl(href, baseFor(url))
        }.distinct()
        val watchTarget = epLinks.firstOrNull() ?: url
        val note = if (epLinks.size > 1) "\n\n??? ??????? ????????:  (???? ????? ????? ??????)." else ""
        item.copy(
            title = title,
            imageUrl = poster,
            backdropUrl = poster,
            description = desc + note,
            year = year,
            streamUrl = watchTarget,
            pageUrl = url
        )
    }

    override suspend fun loadStreamUrl(item: MediaItem): String = withContext(Dispatchers.IO) {
        val page = item.streamUrl.ifBlank { item.pageUrl }
        if (page.isBlank()) return@withContext ""
        if (page.contains(".m3u8") || page.contains(".mp4")) return@withContext page
        val baseUrl = page.trimEnd('/')

        // Try watch page for direct/iframe sources
        val watchUrl = if (baseUrl.endsWith("/watch")) baseUrl else "/watch"
        runCatching {
            val watchDoc = fetch(watchUrl)
            val html = watchDoc.outerHtml()
            // direct media
            val direct = Regex("""https?://[^\s"'<>\\]+\.(?:m3u8|mp4)[^\s"'<>\\]*""").find(html)?.value
            if (!direct.isNullOrBlank()) return@withContext direct.replace("\\/", "/")
            // iframe src (may be embeddable but not always directly playable; still try to find media inside)
            for (ifr in watchDoc.select("iframe[src]")) {
                var src = ifr.attr("src").trim()
                if (src.startsWith("//")) src = "https:"
                if (!src.startsWith("http")) continue
                if (src.contains("facebook") || src.contains("ads")) continue
                // try to fetch iframe page and find direct file
                val inner = runCatching { Http.get(src, referer = watchUrl) }.getOrNull().orEmpty()
                val m = Regex("""https?://[^\s"'<>\\]+\.(?:m3u8|mp4)[^\s"'<>\\]*""").find(inner)?.value
                if (!m.isNullOrBlank()) return@withContext m.replace("\\/", "/")
                val file = Regex(""""(?:file|src|url)"\s*:\s*"([^"]+\.(?:m3u8|mp4)[^"]*)"""").find(inner)?.groupValues?.get(1)
                if (!file.isNullOrBlank()) return@withContext file.replace("\\/", "/")
            }
        }

        // Try download page for direct links
        val downloadUrl = if (baseUrl.endsWith("/download")) baseUrl else "/download"
        runCatching {
            val d = fetch(downloadUrl)
            for (a in d.select("a[href]")) {
                var href = a.attr("href").trim()
                if (href.startsWith("//")) href = "https:"
                if (href.contains(".mp4") || href.contains(".m3u8")) return@withContext href
            }
            // follow short links like /link/ or download buttons and look for media
            for (a in d.select("a[href]").take(10)) {
                var href = a.attr("href").trim()
                if (href.startsWith("//")) href = "https:"
                if (!href.startsWith("http")) continue
                val txt = (a.text() + " " + a.className()).lowercase()
                if (txt.contains("download") || txt.contains("?????") || href.contains("/link/")) {
                    val inner = runCatching { Http.get(href, referer = downloadUrl) }.getOrNull().orEmpty()
                    val m = Regex("""https?://[^\s"'<>\\]+\.(?:m3u8|mp4)[^\s"'<>\\]*""").find(inner)?.value
                    if (!m.isNullOrBlank()) return@withContext m.replace("\\/", "/")
                }
            }
        }

        ""
    }

    private fun parseCards(doc: org.jsoup.nodes.Document): List<MediaItem> {
        val out = mutableListOf<MediaItem>()
        val boxes = doc.select("div.entry-box, div.col-lg-auto, .entry-card")
        val elements = if (boxes.isNotEmpty()) boxes else doc.select("a.box")
        for (el in elements) {
            val a = if (el.tagName() == "a") el else el.selectFirst("a.box, a[href]") ?: continue
            val href = a.attr("href").orEmpty()
            if (href.isBlank()) continue
            if (href.contains("/games/") || href.contains("/programs/") || href.contains("/ones/")) continue
            val url = Http.fixUrl(href, baseFor(href).ifBlank { mainUrl })
            val poster = el.selectFirst("picture > img, img")
            val title = poster?.attr("alt")?.takeIf { it.isNotBlank() }
                ?: el.selectFirst("h3.entry-title, .entry-title, h3")?.text()?.takeIf { it.isNotBlank() }
                ?: a.attr("title").takeIf { it.isNotBlank() }
                ?: continue
            val img = (poster?.attr("data-src")?.ifBlank { null } ?: poster?.attr("src").orEmpty())
            val imgUrl = if (img.isBlank()) "" else Http.fixUrl(img, baseFor(url))
            val isSeries = url.contains("/series/") || url.contains("/shows/")
            val type = if (isSeries) ContentType.SERIES else ContentType.MOVIE
            val year = el.selectFirst(".badge-secondary, .badge")?.text()?.let { Regex("""(20\d{2})""").find(it)?.groupValues?.get(1) } ?: ""
            out.add(
                MediaItem(
                    id = url.hashCode(),
                    title = title.trim(),
                    subtitle = if (isSeries) "????? ? Akwam" else "???? ? Akwam",
                    description = "????? ?? Akwam (???? ??? ???????? ??? ?????).",
                    imageUrl = imgUrl,
                    backdropUrl = imgUrl,
                    type = type,
                    category = if (isSeries) "?????" else "????",
                    rating = 0.0,
                    year = year,
                    duration = "",
                    streamUrl = "",
                    pageUrl = url,
                    source = name
                )
            )
        }
        return out.distinctBy { it.pageUrl }
    }

    private fun baseFor(url: String): String = runCatching {
        val u = java.net.URI(url)
        "://"
    }.getOrDefault(mainUrl)
}
