package com.novatv.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * "Continue watching": where each movie / series was stopped.
 * A movie leaves the list when it is watched to the end;
 * a series leaves it when its last episode is finished.
 */
object WatchProgress {
    private const val PREF = "aljoud_progress"
    private const val KEY = "items"
    private const val MAX = 60

    data class Entry(
        val show: MediaItem,
        val episodeUrl: String,
        val label: String,
        val position: Long,
        val duration: Long,
        val updated: Long
    )

    private fun keyOf(m: MediaItem) = m.pageUrl.ifBlank { m.streamUrl.ifBlank { "${m.source}:${m.title}" } }

    private fun load(ctx: Context): MutableList<Entry> {
        val raw = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        val out = mutableListOf<Entry>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val type = runCatching { ContentType.valueOf(o.optString("type")) }.getOrDefault(ContentType.MOVIE)
                val show = MediaItem(
                    id = o.optInt("id"), title = o.optString("title"), subtitle = "", description = o.optString("description"),
                    imageUrl = o.optString("imageUrl"), backdropUrl = o.optString("backdropUrl"), type = type,
                    category = o.optString("category"), rating = o.optDouble("rating", 0.0), year = o.optString("year"),
                    duration = "", streamUrl = o.optString("streamUrl"), pageUrl = o.optString("pageUrl"), source = o.optString("source")
                )
                out.add(Entry(show, o.optString("episodeUrl"), o.optString("label"), o.optLong("position"), o.optLong("dur"), o.optLong("updated")))
            }
        }
        return out
    }

    private fun store(ctx: Context, list: List<Entry>) {
        val arr = JSONArray()
        list.sortedByDescending { it.updated }.take(MAX).forEach { e ->
            val m = e.show
            arr.put(JSONObject().apply {
                put("id", m.id); put("title", m.title); put("description", m.description.take(400))
                put("imageUrl", m.imageUrl); put("backdropUrl", m.backdropUrl); put("type", m.type.name)
                put("category", m.category); put("rating", m.rating); put("year", m.year)
                put("streamUrl", m.streamUrl); put("pageUrl", m.pageUrl); put("source", m.source)
                put("episodeUrl", e.episodeUrl); put("label", e.label)
                put("position", e.position); put("dur", e.duration); put("updated", e.updated)
            })
        }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }

    fun get(ctx: Context, show: MediaItem): Entry? = load(ctx).firstOrNull { keyOf(it.show) == keyOf(show) }

    fun save(ctx: Context, show: MediaItem, episodeUrl: String, label: String, position: Long, duration: Long) {
        val list = load(ctx).filterNot { keyOf(it.show) == keyOf(show) }.toMutableList()
        list.add(Entry(show.copy(episodes = emptyList(), streams = emptyList()), episodeUrl, label, position, duration, System.currentTimeMillis()))
        store(ctx, list)
    }

    fun remove(ctx: Context, show: MediaItem) {
        store(ctx, load(ctx).filterNot { keyOf(it.show) == keyOf(show) })
    }

    /** Latest first. */
    fun list(ctx: Context, types: Set<ContentType>): List<Entry> =
        load(ctx).filter { it.show.type in types }.sortedByDescending { it.updated }
}
