package com.novatv.app.data

object MockData {

    private const val DEMO_STREAM_1 = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
    private const val DEMO_STREAM_2 = "https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8"
    private const val DEMO_STREAM_3 = "https://storage.googleapis.com/shaka-demo-assets/angel-one-hls/hls.m3u8"

    val categories = listOf(
        Category("all", "\u0627\u0644\u0643\u0644", "\uD83C\uDFE0"),
        Category("live", "\u0645\u0628\u0627\u0634\u0631", "\uD83D\uDCE1"),
        Category("movies", "\u0623\u0641\u0644\u0627\u0645", "\uD83C\uDFAC"),
        Category("series", "\u0645\u0633\u0644\u0633\u0644\u0627\u062A", "\uD83D\uDCFA"),
        Category("sports", "\u0631\u064A\u0627\u0636\u0629", "\u26BD"),
        Category("kids", "\u0623\u0637\u0641\u0627\u0644", "\uD83E\uDDD2")
    )

    private val posters = listOf(
        "https://images.unsplash.com/photo-1524985069026-dd778a71c7b4?w=600&q=80&auto=format&fit=crop",
        "https://images.unsplash.com/photo-1489599849927-2ee91cede3ba?w=600&q=80&auto=format&fit=crop",
        "https://images.unsplash.com/photo-1536440136628-849c177e76a1?w=600&q=80&auto=format&fit=crop",
        "https://images.unsplash.com/photo-1478720568477-152d9b164e26?w=600&q=80&auto=format&fit=crop",
        "https://images.unsplash.com/photo-1594909122845-11baa439b7bf?w=600&q=80&auto=format&fit=crop",
        "https://images.unsplash.com/photo-1517604931442-7e0c8ed2963c?w=600&q=80&auto=format&fit=crop",
        "https://images.unsplash.com/photo-1626814026160-2237a95fc5a0?w=600&q=80&auto=format&fit=crop",
        "https://images.unsplash.com/photo-1440404653325-ab127d49abc1?w=600&q=80&auto=format&fit=crop"
    )

    private val backdrops = listOf(
        "https://images.unsplash.com/photo-1574267432553-4b4628081c31?w=1400&q=80&auto=format&fit=crop",
        "https://images.unsplash.com/photo-1489599849927-2ee91cede3ba?w=1400&q=80&auto=format&fit=crop",
        "https://images.unsplash.com/photo-1478720568477-152d9b164e26?w=1400&q=80&auto=format&fit=crop",
        "https://images.unsplash.com/photo-1536440136628-849c177e76a1?w=1400&q=80&auto=format&fit=crop",
        "https://images.unsplash.com/photo-1512149177596-f817c7ef5d4c?w=1400&q=80&auto=format&fit=crop",
        "https://images.unsplash.com/photo-1503095396549-807759245b35?w=1400&q=80&auto=format&fit=crop"
    )

    val featured = listOf(
        MediaItem(1, "\u0631\u062D\u0644\u0629 \u0628\u0644\u0627 \u062D\u062F\u0648\u062F", "\u0641\u064A\u0644\u0645 \u0623\u0643\u0634\u0646 \u2022 \u0645\u063A\u0627\u0645\u0631\u0629",
            "\u0642\u0635\u0629 \u0645\u0644\u062D\u0645\u064A\u0629 \u0645\u0644\u064A\u0626\u0629 \u0628\u0627\u0644\u0625\u062B\u0627\u0631\u0629 \u0648\u0627\u0644\u0645\u063A\u0627\u0645\u0631\u0627\u062A.", posters[0], backdrops[0], ContentType.MOVIE, "\u0623\u0643\u0634\u0646", 8.7, "2025", "2\u0633 10\u062F", "", true),
        MediaItem(2, "\u0644\u064A\u0627\u0644\u064A \u0627\u0644\u0645\u062F\u064A\u0646\u0629", "\u062F\u0631\u0627\u0645\u0627 \u2022 \u062A\u0634\u0648\u064A\u0642",
            "\u062F\u0631\u0627\u0645\u0627 \u0627\u062C\u062A\u0645\u0627\u0639\u064A\u0629 \u0645\u0634\u0648\u0642\u0629 \u062A\u0643\u0634\u0641 \u062E\u0641\u0627\u064A\u0627 \u0627\u0644\u0645\u062F\u064A\u0646\u0629.", posters[1], backdrops[1], ContentType.SERIES, "\u062F\u0631\u0627\u0645\u0627", 8.4, "2025", "45\u062F", "", true),
        MediaItem(3, "\u0627\u0644\u0645\u0628\u0627\u0631\u0627\u0629 \u0627\u0644\u0643\u0628\u0631\u0649", "\u0631\u064A\u0627\u0636\u0629 \u2022 \u0645\u0628\u0627\u0634\u0631",
            "\u062A\u0627\u0628\u0639 \u0623\u0647\u0645 \u0627\u0644\u0645\u0628\u0627\u0631\u064A\u0627\u062A \u0648\u0627\u0644\u0623\u062D\u062F\u0627\u062B \u0627\u0644\u0631\u064A\u0627\u0636\u064A\u0629 \u0645\u0628\u0627\u0634\u0631\u0629.", posters[4], backdrops[4], ContentType.SPORT, "\u0631\u064A\u0627\u0636\u0629", 9.1, "\u0645\u0628\u0627\u0634\u0631", "LIVE", "", true)
    )

    val liveChannels = listOf(
        ch(100, "\u0642\u0646\u0627\u0629 \u0627\u0644\u0623\u062E\u0628\u0627\u0631", "\u0623\u062E\u0628\u0627\u0631", posters[5], 9.0),
        ch(101, "\u0642\u0646\u0627\u0629 \u0627\u0644\u0631\u064A\u0627\u0636\u0629 1", "\u0631\u064A\u0627\u0636\u0629", posters[4], 9.2),
        ch(102, "\u0642\u0646\u0627\u0629 \u0627\u0644\u0623\u0641\u0644\u0627\u0645", "\u0623\u0641\u0644\u0627\u0645", posters[0], 8.8),
        ch(103, "\u0642\u0646\u0627\u0629 \u0627\u0644\u0645\u0633\u0644\u0633\u0644\u0627\u062A", "\u0645\u0633\u0644\u0633\u0644\u0627\u062A", posters[1], 8.7),
        ch(104, "\u0642\u0646\u0627\u0629 \u0627\u0644\u0623\u0637\u0641\u0627\u0644", "\u0623\u0637\u0641\u0627\u0644", posters[7], 8.5),
        ch(105, "\u0642\u0646\u0627\u0629 \u0648\u062B\u0627\u0626\u0642\u064A\u0629", "\u0648\u062B\u0627\u0626\u0642\u064A", posters[3], 8.6)
    )

    val movies = listOf(
        mov(200, "\u0633\u0645\u0627\u0621 \u0627\u0644\u0646\u0627\u0631", "\u0623\u0643\u0634\u0646", posters[2], backdrops[2], 8.1, "2024", "2\u0633 05\u062F"),
        mov(201, "\u0627\u0644\u0638\u0644 \u0627\u0644\u0623\u062E\u064A\u0631", "\u063A\u0645\u0648\u0636", posters[3], backdrops[3], 7.9, "2024", "1\u0633 58\u062F"),
        mov(202, "\u0637\u0631\u064A\u0642 \u0627\u0644\u0646\u062C\u0648\u0645", "\u062F\u0631\u0627\u0645\u0627", posters[6], backdrops[5], 8.5, "2025", "2\u0633 12\u062F"),
        mov(203, "\u0636\u062D\u0643\u0629 \u0627\u0644\u0639\u0645\u0631", "\u0643\u0648\u0645\u064A\u062F\u064A\u0627", posters[7], backdrops[0], 7.6, "2023", "1\u0633 44\u062F"),
        mov(204, "\u0645\u062F\u064A\u0646\u0629 \u0627\u0644\u0623\u062D\u0644\u0627\u0645", "\u0631\u0648\u0645\u0627\u0646\u0633\u064A", posters[5], backdrops[1], 7.8, "2024", "1\u0633 50\u062F"),
        mov(205, "\u0627\u0644\u0645\u0647\u0645\u0629 \u0627\u0644\u0623\u062E\u064A\u0631\u0629", "\u0625\u062B\u0627\u0631\u0629", posters[0], backdrops[4], 8.3, "2025", "2\u0633 00\u062F")
    )

    val series = listOf(
        ser(300, "\u0628\u064A\u062A \u0627\u0644\u0639\u0627\u0626\u0644\u0629", "\u062F\u0631\u0627\u0645\u0627 \u0627\u062C\u062A\u0645\u0627\u0639\u064A\u0629", posters[1], backdrops[1], 8.4, "2025", "8 \u062D\u0644\u0642\u0627\u062A"),
        ser(301, "\u062D\u0643\u0627\u064A\u0629 \u0634\u0639\u0628", "\u062A\u0627\u0631\u064A\u062E\u064A", posters[6], backdrops[5], 8.2, "2024", "30 \u062D\u0644\u0642\u0629"),
        ser(302, "\u0627\u0644\u0645\u0644\u0641 \u0627\u0644\u0633\u0631\u064A", "\u062A\u0634\u0648\u064A\u0642", posters[3], backdrops[3], 8.6, "2025", "10 \u062D\u0644\u0642\u0627\u062A"),
        ser(303, "\u0636\u062D\u0643\u0627\u062A \u0627\u0644\u0645\u0648\u0633\u0645", "\u0643\u0648\u0645\u064A\u062F\u064A\u0627", posters[7], backdrops[0], 7.7, "2024", "15 \u062D\u0644\u0642\u0629"),
        ser(304, "\u0623\u064A\u0627\u0645 \u0627\u0644\u0645\u062F\u0631\u0633\u0629", "\u0639\u0627\u0626\u0644\u064A", posters[5], backdrops[2], 7.9, "2023", "20 \u062D\u0644\u0642\u0629"),
        ser(305, "\u062E\u0644\u0641 \u0627\u0644\u0623\u0628\u0648\u0627\u0628", "\u063A\u0645\u0648\u0636", posters[2], backdrops[4], 8.0, "2025", "12 \u062D\u0644\u0642\u0629")
    )

    val sports = listOf(
        ch(400, "\u062F\u0648\u0631\u064A \u0627\u0644\u0646\u062C\u0648\u0645", "\u0631\u064A\u0627\u0636\u0629", posters[4], 9.3),
        ch(401, "\u0645\u0644\u0639\u0628 \u0627\u0644\u0639\u0627\u0644\u0645", "\u0631\u064A\u0627\u0636\u0629", posters[2], 9.0),
        ch(402, "\u0645\u0628\u0627\u0631\u0627\u0629 \u0627\u0644\u064A\u0648\u0645", "\u0631\u064A\u0627\u0636\u0629", posters[6], 8.9),
        ch(403, "\u0631\u064A\u0627\u0636\u0629 \u0628\u0644\u0633", "\u0631\u064A\u0627\u0636\u0629", posters[0], 8.7)
    )

    val kids = listOf(
        kid(500, "\u0645\u063A\u0627\u0645\u0631\u0627\u062A \u0646\u0648\u0646\u0648", posters[7], 8.1),
        kid(501, "\u0639\u0627\u0644\u0645 \u0627\u0644\u0623\u0644\u0648\u0627\u0646", posters[5], 8.3),
        kid(502, "\u0631\u062D\u0644\u0629 \u0627\u0644\u0641\u0636\u0627\u0621 \u0627\u0644\u0635\u063A\u064A\u0631\u0629", posters[1], 8.0),
        kid(503, "\u0623\u0635\u062F\u0642\u0627\u0621 \u0627\u0644\u063A\u0627\u0628\u0629", posters[3], 8.4)
    )

    fun homeSections(): List<HomeSection> = listOf(
        HomeSection("\u0642\u0646\u0648\u0627\u062A \u0645\u0628\u0627\u0634\u0631\u0629", liveChannels),
        HomeSection("\u0623\u062D\u062F\u062B \u0627\u0644\u0623\u0641\u0644\u0627\u0645", movies),
        HomeSection("\u0623\u062D\u062F\u062B \u0627\u0644\u0645\u0633\u0644\u0633\u0644\u0627\u062A", series),
        HomeSection("\u0631\u064A\u0627\u0636\u0629", sports),
        HomeSection("\u0623\u0637\u0641\u0627\u0644", kids)
    )

    fun all(): List<MediaItem> = (featured + liveChannels + movies + series + sports + kids).distinctBy { it.id }

    fun search(query: String): List<MediaItem> {
        if (query.isBlank()) return emptyList()
        val q = query.trim().lowercase()
        return all().filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.category.lowercase().contains(q)
        }
    }

    fun similarTo(item: MediaItem): List<MediaItem> =
        all().filter { it.id != item.id && (it.category == item.category || it.type == item.type) }.take(8)

    private fun ch(id: Int, title: String, subtitle: String, image: String, rating: Double) = MediaItem(
        id = id, title = title, subtitle = subtitle,
        description = "\u0642\u0646\u0627\u0629 \u0645\u0628\u0627\u0634\u0631\u0629 \u062A\u062C\u0631\u064A\u0628\u064A\u0629.",
        imageUrl = image, backdropUrl = image, type = ContentType.LIVE, category = "\u0645\u0628\u0627\u0634\u0631",
        rating = rating, year = "\u0645\u0628\u0627\u0634\u0631", duration = "LIVE", streamUrl = "", isFeatured = id % 2 == 0
    )

    private fun mov(id: Int, title: String, subtitle: String, image: String, backdrop: String, rating: Double, year: String, duration: String) = MediaItem(
        id = id, title = title, subtitle = "\u0641\u064A\u0644\u0645 \u2022 ",
        description = "\u0648\u0635\u0641 \u062A\u062C\u0631\u064A\u0628\u064A \u0644\u0644\u0641\u064A\u0644\u0645 .",
        imageUrl = image, backdropUrl = backdrop, type = ContentType.MOVIE, category = "\u0623\u0641\u0644\u0627\u0645",
        rating = rating, year = year, duration = duration, streamUrl = ""
    )

    private fun ser(id: Int, title: String, subtitle: String, image: String, backdrop: String, rating: Double, year: String, duration: String) = MediaItem(
        id = id, title = title, subtitle = "\u0645\u0633\u0644\u0633\u0644 \u2022 ",
        description = "\u0648\u0635\u0641 \u062A\u062C\u0631\u064A\u0628\u064A \u0644\u0644\u0645\u0633\u0644\u0633\u0644 .",
        imageUrl = image, backdropUrl = backdrop, type = ContentType.SERIES, category = "\u0645\u0633\u0644\u0633\u0644\u0627\u062A",
        rating = rating, year = year, duration = duration, streamUrl = ""
    )

    private fun kid(id: Int, title: String, image: String, rating: Double) = MediaItem(
        id = id, title = title, subtitle = "\u0623\u0637\u0641\u0627\u0644 \u2022 \u0631\u0633\u0648\u0645 \u0645\u062A\u062D\u0631\u0643\u0629",
        description = "\u0645\u062D\u062A\u0648\u0649 \u0623\u0637\u0641\u0627\u0644 \u062A\u062C\u0631\u064A\u0628\u064A.",
        imageUrl = image, backdropUrl = image, type = ContentType.KIDS, category = "\u0623\u0637\u0641\u0627\u0644",
        rating = rating, year = "2024", duration = "30\u062F", streamUrl = ""
    )
}
