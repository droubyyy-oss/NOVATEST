package com.novatv.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object FavoritesManager {
    private const val PREF = "novatv_favorites_v2"
    private const val KEY_ITEMS = "items"

    fun getAll(ctx: Context): List<MediaItem> {
        val raw = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_ITEMS, "[]") ?: "[]"
        val out = mutableListOf<MediaItem>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val type = runCatching { ContentType.valueOf(o.optString("type", "MOVIE")) }.getOrDefault(ContentType.MOVIE)
                out.add(
                    MediaItem(
                        id = o.optInt("id"),
                        title = o.optString("title"),
                        subtitle = o.optString("subtitle"),
                        description = o.optString("description"),
                        imageUrl = o.optString("imageUrl"),
                        backdropUrl = o.optString("backdropUrl"),
                        type = type,
                        category = o.optString("category"),
                        rating = o.optDouble("rating", 0.0),
                        year = o.optString("year"),
                        duration = o.optString("duration"),
                        streamUrl = o.optString("streamUrl"),
                        pageUrl = o.optString("pageUrl"),
                        source = o.optString("source")
                    )
                )
            }
        }
        return out
    }

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().remove(KEY_ITEMS).apply()
    }

    fun isFavorite(ctx: Context, item: MediaItem): Boolean {
        val key = keyOf(item)
        return getAll(ctx).any { keyOf(it) == key }
    }

    fun toggle(ctx: Context, item: MediaItem): Boolean {
        val current = getAll(ctx).toMutableList()
        val key = keyOf(item)
        val idx = current.indexOfFirst { keyOf(it) == key }
        val nowFav = if (idx >= 0) {
            current.removeAt(idx)
            false
        } else {
            current.add(0, item)
            true
        }
        save(ctx, current)
        return nowFav
    }

    private fun keyOf(item: MediaItem): String =
        item.pageUrl.ifBlank { item.streamUrl.ifBlank { "${item.source}:${item.title}" } }

    private fun save(ctx: Context, items: List<MediaItem>) {
        val arr = JSONArray()
        for (m in items.take(200)) {
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("title", m.title)
                put("subtitle", m.subtitle)
                put("description", m.description)
                put("imageUrl", m.imageUrl)
                put("backdropUrl", m.backdropUrl)
                put("type", m.type.name)
                put("category", m.category)
                put("rating", m.rating)
                put("year", m.year)
                put("duration", m.duration)
                put("streamUrl", m.streamUrl)
                put("pageUrl", m.pageUrl)
                put("source", m.source)
            })
        }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY_ITEMS, arr.toString()).apply()
    }
}
