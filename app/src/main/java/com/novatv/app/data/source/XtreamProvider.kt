package com.novatv.app.data.source

import com.novatv.app.data.ContentType
import com.novatv.app.data.EpisodeItem
import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem
import com.novatv.app.data.Playlist
import com.novatv.app.data.PlaylistRepo
import com.novatv.app.data.StreamSource
import com.novatv.app.util.TextNorm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Movies and series of the user's Xtream Codes subscription. */
class XtreamProvider(private val pl: Playlist) : ContentProvider {
    override val name: String = pl.name
    override val mainUrl: String = pl.server

    @Volatile private var all: List<MediaItem>? = null

    private fun get(action: String, extra: String = ""): String = Http.get(PlaylistRepo.api(pl, action) + extra)

    private fun categories(action: String): Map<String, String> = runCatching {
        val arr = JSONArray(get(action))
        (0 until arr.length()).associate { i ->
            val o = arr.getJSONObject(i); o.optString("category_id") to o.optString("category_name")
        }
    }.getOrDefault(emptyMap())

    private fun rating(o: JSONObject): Double =
        o.optString("rating").toDoubleOrNull() ?: o.optString("rating_5based").toDoubleOrNull()?.times(2) ?: 0.0

    private suspend fun loadAll(): List<MediaItem> = all ?: coroutineScope {
        val movies = async(Dispatchers.IO) {
            runCatching {
                val cats = categories("get_vod_categories")
                val arr = JSONArray(get("get_vod_streams"))
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    val id = o.optString("stream_id")
                    val ext = o.optString("container_extension").ifBlank { "mp4" }
                    MediaItem(
                        id = "m$id".hashCode(), title = o.optString("name"), subtitle = "", description = "",
                        imageUrl = o.optString("stream_icon"), backdropUrl = o.optString("stream_icon"),
                        type = ContentType.MOVIE, category = cats[o.optString("category_id")] ?: "أفلام",
                        rating = rating(o), year = o.optString("year").takeIf { it != "null" }.orEmpty(), duration = "",
                        streamUrl = "${pl.server}/movie/${pl.username}/${pl.password}/$id.$ext",
                        pageUrl = "xtream:movie:$id", source = pl.name
                    )
                }
            }.getOrDefault(emptyList())
        }
        val series = async(Dispatchers.IO) {
            runCatching {
                val cats = categories("get_series_categories")
                val arr = JSONArray(get("get_series"))
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    MediaItem(
                        id = "s${o.optString("series_id")}".hashCode(), title = o.optString("name"), subtitle = "",
                        description = o.optString("plot").takeIf { it != "null" }.orEmpty(),
                        imageUrl = o.optString("cover"), backdropUrl = o.optString("cover"),
                        type = ContentType.SERIES, category = cats[o.optString("category_id")] ?: "مسلسلات",
                        rating = rating(o), year = o.optString("releaseDate").take(4), duration = "",
                        pageUrl = "xtream:series:${o.optString("series_id")}", source = pl.name
                    )
                }
            }.getOrDefault(emptyList())
        }
        (movies.await() + series.await()).also { if (it.isNotEmpty()) all = it }
    }

    override suspend fun getHomeSections(): List<HomeSection> {
        val items = loadAll()
        val movies = items.filter { it.type == ContentType.MOVIE }.groupBy { it.category }
            .map { (cat, list) -> HomeSection("أفلام - $cat", list) }
        val series = items.filter { it.type == ContentType.SERIES }.groupBy { it.category }
            .map { (cat, list) -> HomeSection("مسلسلات - $cat", list) }
        return movies + series
    }

    override suspend fun search(query: String): List<MediaItem> =
        loadAll().filter { TextNorm.matches(it.title, query) }.take(150)

    override suspend fun loadDetails(item: MediaItem): MediaItem = withContext(Dispatchers.IO) {
        when {
            item.pageUrl.startsWith("xtream:movie:") -> runCatching {
                val id = item.pageUrl.substringAfterLast(":")
                val info = JSONObject(get("get_vod_info", "&vod_id=$id")).optJSONObject("info") ?: return@runCatching item
                item.copy(
                    description = clean(info, "plot", "description").ifBlank { item.description },
                    year = clean(info, "releasedate", "release_date").take(4).ifBlank { item.year },
                    duration = clean(info, "duration"),
                    backdropUrl = backdrop(info) ?: item.backdropUrl,
                    subtitle = clean(info, "cast", "actors").ifBlank { item.subtitle },
                    rating = clean(info, "rating").toDoubleOrNull()?.takeIf { it > 0 } ?: item.rating
                )
            }.getOrDefault(item)
            item.pageUrl.startsWith("xtream:series:") -> runCatching {
                val id = item.pageUrl.substringAfterLast(":")
                val root = JSONObject(get("get_series_info", "&series_id=$id"))
                val info = root.optJSONObject("info")
                val eps = mutableListOf<EpisodeItem>()
                fun addEpisode(e: JSONObject, seasonKey: String?) {
                    val ext = e.optString("container_extension").ifBlank { "mp4" }
                    val season = e.optString("season").toIntOrNull() ?: seasonKey?.toIntOrNull() ?: 1
                    val num = e.optString("episode_num").toIntOrNull() ?: (eps.count { it.seasonNumber == season } + 1)
                    val epInfo = e.optJSONObject("info")
                    eps.add(
                        EpisodeItem(
                            title = "الحلقة $num",
                            episodeNumber = num,
                            seasonNumber = season,
                            pageUrl = "${pl.server}/series/${pl.username}/${pl.password}/${e.optString("id")}.$ext",
                            posterUrl = epInfo?.optString("movie_image")?.takeIf { it.startsWith("http") }.orEmpty()
                        )
                    )
                }
                // Panels send "episodes" either as {"1":[...],"2":[...]} or as [[...],[...]].
                when (val raw = root.opt("episodes")) {
                    is JSONObject -> raw.keys().forEach { key ->
                        val arr = raw.optJSONArray(key) ?: return@forEach
                        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { addEpisode(it, key) }
                    }
                    is JSONArray -> for (s in 0 until raw.length()) {
                        val inner = raw.optJSONArray(s)
                        if (inner != null) {
                            for (i in 0 until inner.length()) inner.optJSONObject(i)?.let { addEpisode(it, (s + 1).toString()) }
                        } else raw.optJSONObject(s)?.let { addEpisode(it, null) }
                    }
                }
                item.copy(
                    description = info?.let { clean(it, "plot", "description") }.orEmpty().ifBlank { item.description },
                    backdropUrl = info?.let { backdrop(it) } ?: item.backdropUrl,
                    subtitle = info?.let { clean(it, "cast", "actors") }.orEmpty().ifBlank { item.subtitle },
                    year = info?.let { clean(it, "releaseDate", "release_date").take(4) }.orEmpty().ifBlank { item.year },
                    episodes = eps.distinctBy { it.pageUrl }.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
                )
            }.getOrDefault(item)
            else -> item
        }
    }

    private fun clean(o: JSONObject, vararg keys: String): String =
        keys.asSequence().map { o.optString(it).trim() }.firstOrNull { it.isNotBlank() && it != "null" }.orEmpty()

    private fun backdrop(o: JSONObject): String? =
        o.optJSONArray("backdrop_path")?.optString(0)?.takeIf { it.startsWith("http") }
            ?: o.optString("backdrop_path").takeIf { it.startsWith("http") }

    override suspend fun loadStreamLinks(item: MediaItem): List<StreamSource> = when {
        item.streamUrl.isNotBlank() -> listOf(StreamSource(item.streamUrl, pl.name))
        item.pageUrl.startsWith("http") -> listOf(StreamSource(item.pageUrl, pl.name)) // an episode
        else -> emptyList()
    }
}
