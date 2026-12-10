package com.novatv.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import coil.load
import com.novatv.app.R
import com.novatv.app.data.MediaItem
import com.novatv.app.data.StreamSource
import com.novatv.app.data.source.Repo
import com.novatv.app.databinding.ActivityMovieDetailBinding
import com.novatv.app.data.EpisodeItem
import com.novatv.app.data.PlayQueue
import com.novatv.app.ui.adapters.EpisodeAdapter
import com.novatv.app.ui.adapters.SeasonTabAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.launch

class DetailsActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.novatv.app.util.ThemeManager.wrapScale(newBase))
    }

    private lateinit var binding: ActivityMovieDetailBinding
    private var item: MediaItem? = null
    private var selectedSeason = 1
    /** Opened from "Continue watching": ask resume / restart once the details are in. */
    private var pendingResume = false
    private lateinit var seasonAdapter: SeasonTabAdapter
    private lateinit var episodeAdapter: EpisodeAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        com.novatv.app.util.ThemeManager.apply(this)
        super.onCreate(savedInstanceState)
        binding = ActivityMovieDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        item = intent.getParcelableExtra("item")
        val m = item ?: return
        setupSeriesLists()
        render(m)
        pendingResume = intent.getBooleanExtra("resume", false)
        loadDetails(m)
        if (pendingResume && m.source.isBlank()) { pendingResume = false; playWithResume(m) }

        binding.btnBackDetail.setOnClickListener { finish() }
        binding.btnPlay.setOnClickListener { playWithResume(item ?: m) }
        binding.btnTrailer.visibility = View.GONE
        binding.btnDownloadMovie.visibility = View.GONE
        updateFavIcon(com.novatv.app.data.FavoritesManager.isFavorite(this, m))
        binding.btnMovieFavorite.setOnClickListener {
            val current = item ?: m
            val nowFav = com.novatv.app.data.FavoritesManager.toggle(this, current)
            updateFavIcon(nowFav)
            Toast.makeText(this, if (nowFav) "تمت الإضافة للمفضلة" else "تمت الإزالة من المفضلة", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateFavIcon(isFav: Boolean) {
        binding.imgMovieFavIcon.setImageResource(if (isFav) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline)
    }

    private fun render(m: MediaItem) {
        binding.imgBackdrop.load(m.backdropUrl.ifBlank { m.imageUrl }) { crossfade(true) }
        binding.imgPoster.load(m.imageUrl) { crossfade(true); placeholder(R.drawable.bg_placeholder_logo); error(R.drawable.bg_placeholder_logo) }
        binding.tvTitle.text = m.title
        binding.tvRating.text = if (m.rating > 0) String.format("%.1f", m.rating) else "-"
        binding.tvYear.text = m.year.ifBlank { "-" }
        binding.tvDuration.text = m.duration.ifBlank { "-" }
        binding.tvGenre.text = listOfNotNull(m.category.takeIf { it.isNotBlank() }, m.source.takeIf { it.isNotBlank() }).joinToString(" • ")
        binding.tvPlot.text = m.description.ifBlank { "لا يوجد وصف متاح حالياً." }
        binding.tvCastSummary.text = ""
        renderCast(m.subtitle)
        renderSeasons(m)
        binding.progressMovieDetail.visibility = View.GONE
    }

    // ---------------------------------------------------------------- cast

    private fun renderCast(cast: String) {
        val names = cast.split(",", "،", "/", "|").map { it.trim() }.filter { it.isNotBlank() }.distinct().take(25)
        binding.tvCastHeader.visibility = if (names.isEmpty()) View.GONE else View.VISIBLE
        binding.castRecycler.visibility = if (names.isEmpty()) View.GONE else View.VISIBLE
        binding.castRecycler.layoutManager = LinearLayoutManager(this, RecyclerView.HORIZONTAL, false)
        binding.castRecycler.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount() = names.size
            override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val d = resources.displayMetrics.density
                val tv = android.widget.TextView(parent.context).apply {
                    setBackgroundResource(R.drawable.bg_pill_button)
                    setTextColor(0xFFFFFFFF.toInt())
                    textSize = 12.5f
                    typeface = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.meme)
                    setPadding((16 * d).toInt(), (9 * d).toInt(), (16 * d).toInt(), (9 * d).toInt())
                    isFocusable = true
                    layoutParams = RecyclerView.LayoutParams(-2, -2).apply { marginEnd = (8 * d).toInt() }
                }
                return object : RecyclerView.ViewHolder(tv) {}
            }
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                (holder.itemView as android.widget.TextView).text = names[position]
            }
        }
    }

    // ---------------------------------------------------------------- seasons and episodes

    private fun setupSeriesLists() {
        seasonAdapter = SeasonTabAdapter(emptyList()) { s ->
            selectedSeason = s
            showEpisodes()
        }
        binding.rvSeasons.layoutManager = LinearLayoutManager(this, RecyclerView.HORIZONTAL, false)
        binding.rvSeasons.adapter = seasonAdapter
        episodeAdapter = EpisodeAdapter(emptyList()) { ep -> playEpisodeAsked(ep) }
        binding.rvEpisodes.layoutManager = LinearLayoutManager(this, RecyclerView.HORIZONTAL, false)
        binding.rvEpisodes.adapter = episodeAdapter
    }

    private fun sortedEpisodes(m: MediaItem) =
        m.episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))

    private fun renderSeasons(m: MediaItem) {
        if (m.episodes.isEmpty()) { binding.layoutSeasons.visibility = View.GONE; return }
        binding.layoutSeasons.visibility = View.VISIBLE
        val seasons = m.episodes.map { it.seasonNumber }.distinct().sorted()
        if (selectedSeason !in seasons) selectedSeason = seasons.first()
        seasonAdapter.submit(seasons)
        seasonAdapter.select(selectedSeason)
        binding.rvSeasons.visibility = if (seasons.size > 1) View.VISIBLE else View.GONE
        showEpisodes()
    }

    private fun showEpisodes() {
        val m = item ?: return
        val eps = sortedEpisodes(m).filter { it.seasonNumber == selectedSeason }
        binding.tvEpisodesHeader.text = "الحلقات (${eps.size})"
        episodeAdapter.submit(eps)
    }

    private fun loadDetails(m: MediaItem) {
        if (m.source.isBlank()) return
        binding.progressMovieDetail.visibility = View.VISIBLE
        binding.tvPlot.text = (m.description.ifBlank { "" }) + "\n\nجاري تحميل التفاصيل..."
        lifecycleScope.launch {
            val loaded = runCatching { Repo.loadDetails(m) }.getOrDefault(m)
            item = loaded
            render(loaded)
            if (pendingResume) { pendingResume = false; playWithResume(loaded) }
        }
    }

    /** Every episode of every part, in order, as playable items. */
    private fun episodesAsItems(m: MediaItem, eps: List<EpisodeItem>): List<MediaItem> =
        eps.map { ep ->
            m.copy(
                id = ep.pageUrl.hashCode(),
                title = "${m.title} — ${label(ep)}",
                pageUrl = ep.pageUrl,
                imageUrl = ep.posterUrl.ifBlank { m.imageUrl },
                streamUrl = "",
                description = "",
                subtitle = "",
                backdropUrl = "",
                episodes = emptyList(),
                streams = emptyList()
            )
        }

    private fun label(ep: EpisodeItem) = "الجزء ${ep.seasonNumber} • الحلقة ${ep.episodeNumber}"

    /** Plays this episode; the player knows the whole series for next / previous / parts. */
    private fun playFromEpisode(ep: EpisodeItem, startAt: Long = 0L) {
        val m = item ?: return
        val all = sortedEpisodes(m)
        val items = episodesAsItems(m, all)
        val start = all.indexOf(ep).coerceAtLeast(0)
        PlayQueue.set(m.title, items, all.map { it.seasonNumber }, all.map { label(it) }, start)
        playEpisode(items[start], startAt)
    }

    // ---------------------------------------------------------------- continue watching

    private fun fmt(ms: Long): String {
        val t = ms / 1000
        return if (t >= 3600) String.format(java.util.Locale.US, "%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60)
        else String.format(java.util.Locale.US, "%02d:%02d", t / 60, t % 60)
    }

    /** If we stopped part-way before, ask: carry on from there, or start again. */
    private fun askResume(what: String, position: Long, onResume: () -> Unit, onRestart: () -> Unit) {
        AjDialog.message(
            this, "أكمل المشاهدة",
            "وقفت عند ${fmt(position)} في $what.\nبدك تكمل من مكان ما وقفت ولا تبدأ من جديد؟",
            primary = "من مكان التوقف", secondary = "من البداية",
            icon = R.drawable.ic_play_filled, onPrimary = onResume, onSecondary = onRestart
        )
    }

    /** The Play button (and opening from "Continue watching"). */
    private fun playWithResume(m: MediaItem) {
        val saved = com.novatv.app.data.WatchProgress.get(this, m)
        if (m.episodes.isNotEmpty()) {
            val eps = sortedEpisodes(m)
            val ep = saved?.let { s -> eps.firstOrNull { it.pageUrl == s.episodeUrl } }
            if (ep == null || saved == null) {
                // "Play" starts the first episode of the chosen part.
                playFromEpisode(eps.firstOrNull { it.seasonNumber == selectedSeason } ?: eps.first())
            } else if (saved.position < 5000) {
                playFromEpisode(ep) // next episode was saved: start it
            } else {
                askResume(label(ep), saved.position, { playFromEpisode(ep, saved.position) }, { playFromEpisode(ep) })
            }
            return
        }
        if (saved != null && saved.position >= 5000 && m.type.name != "LIVE") {
            askResume("الفيلم", saved.position, { resolveAndPlay(m, saved.position) }, { resolveAndPlay(m) })
        } else resolveAndPlay(m)
    }

    /** An episode card: ask only when it is the one we stopped in. */
    private fun playEpisodeAsked(ep: EpisodeItem) {
        val m = item ?: return
        val saved = com.novatv.app.data.WatchProgress.get(this, m)
        if (saved != null && saved.episodeUrl == ep.pageUrl && saved.position >= 5000) {
            askResume(label(ep), saved.position, { playFromEpisode(ep, saved.position) }, { playFromEpisode(ep) })
        } else playFromEpisode(ep)
    }

    private var startAt = 0L

    private fun resolveAndPlay(m: MediaItem, from: Long = 0L) {
        startAt = from
        if (m.episodes.isNotEmpty()) { playWithResume(m); return }
        PlayQueue.clear()
        val existing = m.streamUrl
        if (existing.isNotBlank() && (existing.contains(".m3u8") || existing.contains(".mp4") || existing.contains(".mpd"))) {
            openPlayer(m.title, existing); return
        }
        if (m.type.name == "LIVE" && existing.isNotBlank()) { openPlayer(m.title, existing); return }
        if (m.source.isBlank()) {
            if (existing.isBlank()) { Toast.makeText(this, "لا يوجد رابط تشغيل لهذا العنصر حالياً.", Toast.LENGTH_LONG).show(); return }
            openPlayer(m.title, existing); return
        }
        Toast.makeText(this, "جاري استخراج رابط التشغيل من المصدر...", Toast.LENGTH_SHORT).show()
        binding.progressMovieDetail.visibility = View.VISIBLE
        lifecycleScope.launch {
            val links = runCatching { Repo.loadStreamLinks(m) }.getOrDefault(emptyList())
                .filter { it.url.isNotBlank() }
            binding.progressMovieDetail.visibility = View.GONE
            if (links.isNotEmpty()) {
                item = (item ?: m).copy(streamUrl = links.first().url)
                openPlayer(m.title, links.first().url, links)
            } else {
                Toast.makeText(this@DetailsActivity, "تعذر استخراج رابط التشغيل من هذا المصدر حالياً.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun playEpisode(ep: MediaItem, from: Long = 0L) {
        Toast.makeText(this, "جاري استخراج رابط الحلقة...", Toast.LENGTH_SHORT).show()
        binding.progressMovieDetail.visibility = View.VISIBLE
        lifecycleScope.launch {
            val links = runCatching { Repo.loadStreamLinks(ep) }.getOrDefault(emptyList()).filter { it.url.isNotBlank() }
            binding.progressMovieDetail.visibility = View.GONE
            if (links.isEmpty()) {
                Toast.makeText(this@DetailsActivity, "تعذر استخراج رابط التشغيل من هذا المصدر حالياً.", Toast.LENGTH_LONG).show()
                return@launch
            }
            val i = Intent(this@DetailsActivity, PlayerActivity::class.java)
            i.putExtra("title", ep.title)
            i.putExtra("streamUrl", links.first().url)
            i.putParcelableArrayListExtra("streams", ArrayList(links))
            i.putExtra("series", true)
            i.putExtra("startAt", from)
            item?.let { i.putExtra("show", it.copy(episodes = emptyList(), streams = emptyList(), description = it.description.take(400))) }
            startActivity(i)
        }
    }

    private fun openPlayer(title: String, url: String, links: List<StreamSource> = emptyList()) {
        val i = Intent(this, PlayerActivity::class.java)
        i.putExtra("title", title)
        i.putExtra("streamUrl", url)
        if (links.isNotEmpty()) i.putParcelableArrayListExtra("streams", ArrayList(links))
        i.putExtra("startAt", startAt)
        item?.takeIf { it.type.name != "LIVE" }?.let {
            i.putExtra("show", it.copy(episodes = emptyList(), streams = emptyList(), description = it.description.take(400)))
        }
        startAt = 0L
        startActivity(i)
    }
}
