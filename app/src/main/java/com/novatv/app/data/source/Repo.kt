package com.novatv.app.data.source

import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem

object Repo {
    private val providers: List<ContentProvider> = listOf(
        ShoffreeProvider(),
        AkwamProvider()
    )

    fun providerNames(): List<String> = providers.map { it.name }

    suspend fun homeSections(): List<HomeSection> {
        val out = mutableListOf<HomeSection>()
        for (p in providers) {
            runCatching { out.addAll(p.getHomeSections()) }
        }
        return out.ifEmpty { listOf(HomeSection("?? ???? ????? ??????", emptyList())) }
    }

    suspend fun search(query: String): List<MediaItem> {
        val q = query.trim()
        if (q.isBlank()) return emptyList()
        val out = mutableListOf<MediaItem>()
        for (p in providers) {
            runCatching { out.addAll(p.search(q)) }
        }
        return out.distinctBy { it.pageUrl.ifBlank { it.title + it.source } }
    }

    suspend fun loadDetails(item: MediaItem): MediaItem {
        val p = providers.firstOrNull { it.name == item.source } ?: return item
        return runCatching { p.loadDetails(item) }.getOrDefault(item)
    }

    suspend fun loadStreamUrl(item: MediaItem): String {
        val p = providers.firstOrNull { it.name == item.source } ?: return item.streamUrl
        return runCatching { p.loadStreamUrl(item) }.getOrDefault(item.streamUrl)
    }
}
