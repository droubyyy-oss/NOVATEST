package com.novatv.app.data

/**
 * The episodes of the series being watched, in order (season 1 first).
 * Kept in memory instead of an Intent so long series never hit the Binder size limit.
 * Next after the last episode wraps around to the first one.
 */
object PlayQueue {
    var items: List<MediaItem> = emptyList()
        private set
    var index: Int = -1
        private set
    var seriesTitle: String = ""
        private set
    /** Season number of each item (same order as [items]). */
    var seasons: List<Int> = emptyList()
        private set
    /** Label of each item, e.g. "الجزء 1 • الحلقة 3". */
    var labels: List<String> = emptyList()
        private set

    fun set(title: String, list: List<MediaItem>, seasonOf: List<Int>, labelOf: List<String>, start: Int) {
        seriesTitle = title
        items = list
        seasons = seasonOf
        labels = labelOf
        index = start.coerceIn(0, (list.size - 1).coerceAtLeast(0))
    }

    fun clear() { items = emptyList(); seasons = emptyList(); labels = emptyList(); index = -1; seriesTitle = "" }

    val active: Boolean get() = items.isNotEmpty() && index >= 0

    fun current(): MediaItem? = items.getOrNull(index)

    /** Moves forward (or back), wrapping around both ends. */
    fun move(step: Int): MediaItem? {
        if (items.isEmpty()) return null
        index = ((index + step) % items.size + items.size) % items.size
        return items[index]
    }

    fun jump(i: Int): MediaItem? {
        if (i !in items.indices) return null
        index = i
        return items[i]
    }
}
