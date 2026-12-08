package com.novatv.app.data

object MockData {

    // Demo public sample streams (for player UI demo). Replace later with your real sources.
    private const val DEMO_STREAM_1 = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"
    private const val DEMO_STREAM_2 = "https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8"
    private const val DEMO_STREAM_3 = "https://storage.googleapis.com/shaka-demo-assets/angel-one-hls/hls.m3u8"

    val categories = listOf(
        Category("all", "الكل", "🔥"),
        Category("live", "مباشر", "📺"),
        Category("movies", "أفلام", "🎬"),
        Category("series", "مسلسلات", "🎞️"),
        Category("sports", "رياضة", "⚽"),
        Category("kids", "أطفال", "🧸")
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
        MediaItem(
            1, "رحلة بلا حدود", "فيلم أكشن • مغامرة",
            "قصة ملحمية مليئة بالإثارة والمغامرات حول بطل يخوض رحلة استثنائية لإنقاذ عالمه. تجربة بصرية مذهلة تناسب كل أفراد العائلة.",
            posters[0], backdrops[0], ContentType.MOVIE, "أكشن", 8.7, "2025", "2س 10د", DEMO_STREAM_2, true
        ),
        MediaItem(
            2, "ليالي المدينة", "دراما • تشويق",
            "دراما اجتماعية مشوقة تكشف خفايا المدينة وأسرار سكانها في قالب درامي متقن وأداء تمثيلي قوي.",
            posters[1], backdrops[1], ContentType.SERIES, "دراما", 8.4, "2025", "45د", DEMO_STREAM_1, true
        ),
        MediaItem(
            3, "المباراة الكبرى", "رياضة • مباشر",
            "تابع أهم المباريات والأحداث الرياضية مباشرة بجودة عالية وتجربة مشاهدة سلسة.",
            posters[4], backdrops[4], ContentType.SPORT, "رياضة", 9.1, "مباشر", "LIVE", DEMO_STREAM_3, true
        )
    )

    val liveChannels = listOf(
        ch(100, "Nova News", "أخبار", posters[5], 9.0),
        ch(101, "Nova Sport 1", "رياضة", posters[4], 9.2),
        ch(102, "Nova Movies", "أفلام", posters[0], 8.8),
        ch(103, "Nova Kids", "أطفال", posters[7], 8.9),
        ch(104, "Nova Drama", "دراما", posters[2], 8.6),
        ch(105, "Nova Action", "أكشن", posters[3], 8.7),
        ch(106, "Nova Music", "موسيقى", posters[6], 8.5),
        ch(107, "Nova Doc", "وثائقي", posters[1], 8.4)
    )

    val movies = listOf(
        movie(200, "الظل الأخير", "أكشن • إثارة", posters[0], backdrops[0], 8.5, "2025", "1س 55د"),
        movie(201, "خلف الأبواب", "غموض • تشويق", posters[1], backdrops[1], 8.1, "2024", "2س 05د"),
        movie(202, "ضحكة القدر", "كوميديا", posters[2], backdrops[2], 7.9, "2024", "1س 40د"),
        movie(203, "المد الأحمر", "مغامرة", posters[3], backdrops[3], 8.3, "2025", "2س 15د"),
        movie(204, "قلب الأسد", "دراما", posters[6], backdrops[5], 8.0, "2023", "2س 00د"),
        movie(205, "سماء بعيدة", "خيال علمي", posters[5], backdrops[4], 8.6, "2025", "2س 20د")
    )

    val series = listOf(
        series(300, "بيت العائلة", "دراما اجتماعية", posters[2], backdrops[2], 8.8, "2025", "30 حلقة"),
        series(301, "الطريق الطويل", "تشويق", posters[3], backdrops[3], 8.2, "2024", "20 حلقة"),
        series(302, "أيامنا الحلوة", "كوميديا", posters[7], backdrops[5], 8.0, "2024", "25 حلقة"),
        series(303, "حكاية وطن", "تاريخي", posters[1], backdrops[1], 9.0, "2025", "12 حلقة"),
        series(304, "نقطة تحول", "دراما", posters[6], backdrops[0], 8.4, "2023", "18 حلقة"),
        series(305, "الملف السري", "جريمة", posters[0], backdrops[4], 8.7, "2025", "10 حلقات")
    )

    val sports = listOf(
        sport(400, "دوري الأبطال", "مباشر الآن", posters[4], backdrops[4], 9.3),
        sport(401, "الدوري المحلي", "مباشر", posters[5], backdrops[5], 8.9),
        sport(402, "ملخص المباريات", "أبرز اللقطات", posters[6], backdrops[0], 8.5),
        sport(403, "ستوديو التحليل", "تحليل", posters[3], backdrops[1], 8.2)
    )

    val kids = listOf(
        kidsItem(500, "عالم المغامرات", "كرتون", posters[7], backdrops[5], 9.0),
        kidsItem(501, "أصدقاء الغابة", "عائلي", posters[2], backdrops[2], 8.8),
        kidsItem(502, "رحلة النجوم", "تعليمي", posters[5], backdrops[4], 8.7),
        kidsItem(503, "البطل الصغير", "مغامرة", posters[0], backdrops[0], 8.9)
    )

    fun homeSections(): List<HomeSection> = listOf(
        HomeSection("القنوات المباشرة", liveChannels),
        HomeSection("أحدث الأفلام", movies),
        HomeSection("أحدث المسلسلات", series),
        HomeSection("رياضة", sports),
        HomeSection("أطفال", kids)
    )

    fun all(): List<MediaItem> = (featured + liveChannels + movies + series + sports + kids).distinctBy { it.id }

    fun byType(type: ContentType): List<MediaItem> = all().filter { it.type == type }

    fun search(query: String): List<MediaItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return all().filter {
            it.title.lowercase().contains(q) ||
                it.subtitle.lowercase().contains(q) ||
                it.category.lowercase().contains(q)
        }
    }

    fun similarTo(item: MediaItem): List<MediaItem> = all().filter { it.type == item.type && it.id != item.id }.take(6)

    private fun ch(id: Int, title: String, cat: String, img: String, rating: Double) = MediaItem(
        id, title, "بث مباشر • $cat", "شاهد قناة $title بجودة عالية وبث مستقر. (سيتم ربط البث الحقيقي لاحقاً).",
        img, img, ContentType.LIVE, cat, rating, "مباشر", "24/7", DEMO_STREAM_1
    )

    private fun movie(id: Int, title: String, sub: String, img: String, backdrop: String, rating: Double, year: String, dur: String) = MediaItem(
        id, title, sub, "وصف تجريبي لفيلم $title. هنا يظهر وصف المحتوى والقصة والتفاصيل بشكل أنيق. سيتم استبدال هذا المحتوى عند ربط مصدر البيانات.",
        img, backdrop, ContentType.MOVIE, sub.substringBefore("•").trim(), rating, year, dur, DEMO_STREAM_2
    )

    private fun series(id: Int, title: String, sub: String, img: String, backdrop: String, rating: Double, year: String, dur: String) = MediaItem(
        id, title, sub, "وصف تجريبي لمسلسل $title. مسلسل مميز بقصة جذابة وحلقات مشوقة. سيتم استبدال هذا المحتوى عند ربط مصدر البيانات.",
        img, backdrop, ContentType.SERIES, "مسلسل", rating, year, dur, DEMO_STREAM_1
    )

    private fun sport(id: Int, title: String, sub: String, img: String, backdrop: String, rating: Double) = MediaItem(
        id, title, sub, "تابع $title مع تغطية مميزة وتجربة مشاهدة ممتعة. سيتم ربط البث/المحتوى الحقيقي لاحقاً.",
        img, backdrop, ContentType.SPORT, "رياضة", rating, "2026", "LIVE", DEMO_STREAM_3
    )

    private fun kidsItem(id: Int, title: String, sub: String, img: String, backdrop: String, rating: Double) = MediaItem(
        id, title, sub, "محتوى آمن وممتع للأطفال: $title. سيتم ربط المحتوى الحقيقي لاحقاً.",
        img, backdrop, ContentType.KIDS, "أطفال", rating, "2025", "30د", DEMO_STREAM_2
    )
}
