package com.novatv.app.data.source

import com.novatv.app.data.ContentType
import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem
import com.novatv.app.data.StreamSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object Repo {
    /** Free content (the official sites). Shown only when no subscription playlist is active. */
    private val freeProviders: List<ContentProvider> = listOf(
        ShoffreeProvider(),
        ArabSeedProvider(),
        Cima4UProvider(),
        CimaClubProvider(),
        TopCinemaProvider(),
        IFilmTvProvider("iFilmTV (AR)", "https://ar.ifilmtv.ir", "iFilmTV العربية"),
        IFilmTvProvider("iFilmTV (EN)", "https://en.ifilmtv.ir", "iFilmTV English"),
        AkwamProvider()
    )

    @Volatile private var xtream: XtreamProvider? = null
    @Volatile private var xtreamKey = ""

    /** The content sources in use: the active Xtream subscription, or the free sites. */
    val providers: List<ContentProvider>
        get() {
            val pl = com.novatv.app.data.PlaylistRepo.active(com.novatv.app.NovaApp.instance)
                ?: return freeProviders
            if (!pl.isXtream) return emptyList() // M3U playlists carry live channels only
            val key = pl.server + "|" + pl.username + "|" + pl.name
            if (xtream == null || xtreamKey != key) { xtream = XtreamProvider(pl); xtreamKey = key; cachedSections = null }
            return listOf(xtream!!)
        }

    /** True when a subscription playlist (not the free content) is active. */
    val usingPlaylist: Boolean
        get() = com.novatv.app.data.PlaylistRepo.active(com.novatv.app.NovaApp.instance) != null

    @Volatile private var cachedSections: List<HomeSection>? = null

    fun providerNames(): List<String> = providers.map { it.name }

    fun clearCache() {
        cachedSections = null
        xtream = null
    }

    private val loadLock = Mutex()

    /**
     * One shared load: if the home page is still loading when Movies / Series is opened,
     * that screen waits for the same load instead of starting a second one.
     * A slow site is given up after 15 seconds so it never holds the others back.
     */
    suspend fun homeSections(forceRefresh: Boolean = false): List<HomeSection> = withContext(Dispatchers.IO) {
        if (!forceRefresh) cachedSections?.let { if (it.isNotEmpty()) return@withContext familyFiltered(it) }
        val startedWith = cachedSections
        loadLock.withLock {
            // Someone else finished loading while we waited.
            cachedSections?.let { if (it.isNotEmpty() && (!forceRefresh || it !== startedWith)) return@withLock familyFiltered(it) }
            val sections = coroutineScope {
                val vod = providers.map { p ->
                    async { withTimeoutOrNull(PROVIDER_TIMEOUT) { runCatching { p.getHomeSections() }.getOrNull() }.orEmpty() }
                }
                val live = async { withTimeoutOrNull(PROVIDER_TIMEOUT) { runCatching { LiveTvProvider.sections() }.getOrNull() }.orEmpty() }
                (vod.awaitAll().flatten() + live.await())
            }.filter { it.items.isNotEmpty() }
            if (sections.isNotEmpty()) cachedSections = sections
            familyFiltered(sections)
        }
    }

    private const val PROVIDER_TIMEOUT = 15_000L

    /** Family mode (Settings): hide adult titles from every section. */
    private fun familyFiltered(sections: List<HomeSection>) =
        sections.map { it.copy(items = com.novatv.app.util.ContentFilter.apply(it.items)) }.filter { it.items.isNotEmpty() }

    suspend fun liveSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        runCatching { LiveTvProvider.sections() }.getOrDefault(emptyList())
    }

    suspend fun getMoviesBySource(forceRefresh: Boolean = false): Map<String, List<MediaItem>> = withContext(Dispatchers.Default) {
        val sections = homeSections(forceRefresh)
        val grouped = linkedMapOf<String, MutableList<MediaItem>>()
        for (sec in sections) {
            for (item in sec.items) {
                if (item.type == ContentType.MOVIE || item.type == ContentType.KIDS) {
                    grouped.getOrPut(if (usingPlaylist) item.category else item.source) { mutableListOf() }.add(item)
                }
            }
        }
        grouped.mapValues { (_, list) -> list.distinctBy { it.pageUrl.ifBlank { it.title } } }
    }

    suspend fun getSeriesBySource(forceRefresh: Boolean = false): Map<String, List<MediaItem>> = withContext(Dispatchers.Default) {
        val sections = homeSections(forceRefresh)
        val grouped = linkedMapOf<String, MutableList<MediaItem>>()
        for (sec in sections) {
            for (item in sec.items) {
                if (item.type == ContentType.SERIES) {
                    grouped.getOrPut(if (usingPlaylist) item.category else item.source) { mutableListOf() }.add(item)
                }
            }
        }
        grouped.mapValues { (_, list) -> list.distinctBy { it.pageUrl.ifBlank { it.title } } }
    }

    suspend fun search(query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isBlank()) return@withContext emptyList()
        coroutineScope {
            val vodDef = providers.map { p ->
                async { runCatching { p.search(q) }.getOrDefault(emptyList()) }
            }
            val liveDef = async { runCatching { LiveTvProvider.search(q) }.getOrDefault(emptyList()) }
            val all = vodDef.awaitAll().flatten() + liveDef.await()
            all.distinctBy { it.pageUrl.ifBlank { ":" } }
        }
    }

    suspend fun loadDetails(item: MediaItem): MediaItem {
        if (item.type == ContentType.LIVE) return item
        val p = providers.firstOrNull { it.name == item.source } ?: return item
        return runCatching { p.loadDetails(item) }.getOrDefault(item)
    }

    suspend fun loadStreamLinks(item: MediaItem): List<StreamSource> {
        if (item.type == ContentType.LIVE && item.streamUrl.isNotBlank()) {
            return listOf(StreamSource(item.streamUrl, item.title))
        }
        val p = providers.firstOrNull { it.name == item.source }
        val links = if (p != null) runCatching { p.loadStreamLinks(item) }.getOrDefault(emptyList()) else emptyList()
        if (links.isNotEmpty()) return links
        if (item.streamUrl.isNotBlank() && (item.streamUrl.contains(".m3u8", true) || item.streamUrl.contains(".mp4", true) || item.streamUrl.contains(".mpd", true))) {
            return listOf(StreamSource(item.streamUrl, "Direct", item.source))
        }
        return emptyList()
    }

    suspend fun loadStreamUrl(item: MediaItem): String = loadStreamLinks(item).firstOrNull()?.url.orEmpty()
}
