package com.novatv.app.data

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

enum class ContentType { MOVIE, SERIES, LIVE, SPORT, KIDS }

@Parcelize
data class StreamSource(
    val url: String,
    val label: String,
    val referer: String = "",
    val headers: Map<String, String> = emptyMap(),
    val isHls: Boolean = url.contains(".m3u8", ignoreCase = true)
) : Parcelable

@Parcelize
data class EpisodeItem(
    val title: String,
    val episodeNumber: Int,
    val seasonNumber: Int = 1,
    val pageUrl: String,
    val posterUrl: String = ""
) : Parcelable

@Parcelize
data class MediaItem(
    val id: Int,
    val title: String,
    val subtitle: String,
    val description: String,
    val imageUrl: String,
    val backdropUrl: String,
    val type: ContentType,
    val category: String,
    val rating: Double,
    val year: String,
    val duration: String,
    val streamUrl: String = "",
    val featured: Boolean = false,
    val pageUrl: String = "",
    val source: String = "",
    val episodes: List<EpisodeItem> = emptyList(),
    val streams: List<StreamSource> = emptyList()
) : Parcelable

data class Category(
    val id: String,
    val name: String,
    val icon: String
)

data class HomeSection(
    val title: String,
    val items: List<MediaItem>
)
