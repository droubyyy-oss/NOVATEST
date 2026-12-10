package com.novatv.app.data.source

import com.novatv.app.data.ContentType
import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

data class LiveCategory(
    val id: String,
    val name: String,
    val channels: List<MediaItem>
)

object LiveTvProvider {

    private val builtInChannels = listOf(
        liveItem("iFilmTV العربية", "iFilmTV", "https://live.presstv.ir/hls/ifilmar.m3u8", "https://ar.ifilmtv.ir/img/i.png"),
        liveItem("iFilmTV English", "iFilmTV", "https://live.presstv.ir/hls/ifilmen.m3u8", "https://en.ifilmtv.ir/img/i.png"),
        liveItem("iFilmTV فارسی", "iFilmTV", "https://live.presstv.ir/hls/ifilmfa.m3u8", "https://ar.ifilmtv.ir/img/i.png"),
        liveItem("الجزيرة الإخبارية", "أخبار", "https://live-hls-web-aja.getaj.net/AJA/index.m3u8", ""),
        liveItem("الجزيرة مباشر", "أخبار", "https://live-hls-web-ajm.getaj.net/AJM/index.m3u8", ""),
        liveItem("الجزيرة الوثائقية", "وثائقي", "https://live-hls-web-ajd.getaj.net/AJD/index.m3u8", ""),
        liveItem("Al Jazeera English", "News", "https://live-hls-web-aje.getaj.net/AJE/index.m3u8", ""),
        liveItem("العربية الإخبارية", "أخبار", "https://live.alarabiya.net/alarabiapublish/alarabiya.smil/playlist.m3u8", ""),
        liveItem("الحدث", "أخبار", "https://av.alarabiya.net/alarabiapublish/alhadath.smil/playlist.m3u8", ""),
        liveItem("سكاي نيوز عربية", "أخبار", "https://stream.skynewsarabia.com/hls/sna.m3u8", ""),
        liveItem("فرانس 24 عربي", "أخبار", "https://cdn.france24.com/hls/fr24ar.m3u8", ""),
        liveItem("DW عربية", "أخبار", "https://dwamdstream103.akamaized.net/hls/live/2015526/dwstream103/index.m3u8", "")
    )

    @Volatile private var cachedCategories: List<LiveCategory>? = null

    fun clearCache() {
        cachedCategories = null
        com.novatv.app.data.PlaylistRepo.clearCache()
    }

    suspend fun loadCategories(forceRefresh: Boolean = false): List<LiveCategory> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            cachedCategories?.let { return@withContext familyFiltered(it) }
        }

        // A subscription playlist is active: show only its channels (the free channels are hidden)
        val ctx = com.novatv.app.NovaApp.instance
        if (com.novatv.app.data.PlaylistRepo.active(ctx) != null) {
            val pc = runCatching { com.novatv.app.data.PlaylistRepo.liveCategories(ctx) }.getOrDefault(emptyList())
            val all = pc.flatMap { it.channels }.distinctBy { it.streamUrl }
            val result = if (all.isEmpty()) emptyList() else listOf(LiveCategory("all", "كل القنوات", all)) + pc
            cachedCategories = result
            return@withContext familyFiltered(result)
        }

        val playlists = listOf(
            "قنوات عربية" to "https://iptv-org.github.io/iptv/languages/ara.m3u",
            "أخبار" to "https://iptv-org.github.io/iptv/categories/news.m3u",
            "رياضة" to "https://iptv-org.github.io/iptv/categories/sports.m3u",
            "أفلام" to "https://iptv-org.github.io/iptv/categories/movies.m3u",
            "أطفال" to "https://iptv-org.github.io/iptv/categories/kids.m3u",
            "وثائقي" to "https://iptv-org.github.io/iptv/categories/documentary.m3u"
        )

        val fetched = coroutineScope {
            playlists.map { (catName, url) ->
                async {
                    val m3u = runCatching { Http.get(url) }.getOrNull().orEmpty()
                    val parsed = parseM3u(m3u, catName).take(60)
                    catName to parsed
                }
            }.awaitAll()
        }

        val allChannels = mutableListOf<MediaItem>()
        allChannels.addAll(builtInChannels)

        val cats = mutableListOf<LiveCategory>()
        cats.add(LiveCategory("ifilmtv", "قنوات iFilmTV والمميزة", builtInChannels))

        fetched.forEach { (catName, list) ->
            if (list.isNotEmpty()) {
                cats.add(LiveCategory(catName, catName, list))
                allChannels.addAll(list)
            }
        }

        val distinctAll = allChannels.distinctBy { it.streamUrl }
        val finalCats = listOf(LiveCategory("all", "كل القنوات", distinctAll)) + cats
        cachedCategories = finalCats
        familyFiltered(finalCats)
    }

    private fun familyFiltered(cats: List<LiveCategory>) =
        cats.map { it.copy(channels = com.novatv.app.util.ContentFilter.apply(it.channels)) }

    suspend fun sections(): List<HomeSection> {
        val cats = loadCategories()
        return cats.filter { it.channels.isNotEmpty() }.map { HomeSection(it.name, it.channels.take(30)) }
    }

    suspend fun search(query: String): List<MediaItem> {
        if (query.isBlank()) return emptyList()
        val all = loadCategories().flatMap { it.channels }.distinctBy { it.streamUrl }
        return all.filter { com.novatv.app.util.TextNorm.matches(it.title, query) }.take(80)
    }

    private fun parseM3u(text: String, category: String): List<MediaItem> {
        if (!text.contains("#EXTINF")) return emptyList()
        val out = mutableListOf<MediaItem>()
        val lines = text.lines()
        var currentTitle = ""
        var currentLogo = ""
        for (line in lines) {
            val l = line.trim()
            if (l.startsWith("#EXTINF")) {
                currentTitle = l.substringAfterLast(",").trim()
                currentLogo = Regex("""tvg-logo=\"([^\"]*)\"""").find(l)?.groupValues?.get(1).orEmpty()
            } else if (l.startsWith("http://") || l.startsWith("https://")) {
                if (currentTitle.isNotBlank()) {
                    out.add(liveItem(currentTitle, category, l, currentLogo))
                }
                currentTitle = ""
                currentLogo = ""
            }
        }
        return out
    }

    private fun liveItem(title: String, category: String, url: String, logo: String) = MediaItem(
        id = url.hashCode(),
        title = title,
        subtitle = " • بث مباشر",
        description = "بث مباشر: ",
        imageUrl = logo,
        backdropUrl = logo,
        type = ContentType.LIVE,
        category = category,
        rating = 0.0,
        year = "LIVE",
        duration = "مباشر",
        streamUrl = url,
        pageUrl = url,
        source = "LiveTV"
    )
}
