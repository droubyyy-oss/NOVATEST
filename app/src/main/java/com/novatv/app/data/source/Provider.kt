package com.novatv.app.data.source

import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem

interface ContentProvider {
    val name: String
    val mainUrl: String
    suspend fun getHomeSections(): List<HomeSection>
    suspend fun search(query: String): List<MediaItem>
    suspend fun loadDetails(item: MediaItem): MediaItem
    suspend fun loadStreamUrl(item: MediaItem): String
}
