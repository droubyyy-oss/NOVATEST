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
import kotlinx.coroutines.launch

class DetailsActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.novatv.app.util.ThemeManager.wrapScale(newBase))
    }

    private lateinit var binding: ActivityMovieDetailBinding
    private var item: MediaItem? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        com.novatv.app.util.ThemeManager.apply(this)
        super.onCreate(savedInstanceState)
        binding = ActivityMovieDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        item = intent.getParcelableExtra("item")
        val m = item ?: return
        render(m)
        loadDetails(m)

        binding.btnBackDetail.setOnClickListener { finish() }
        binding.btnPlay.setOnClickListener { resolveAndPlay(item ?: m) }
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
        binding.tvCastSummary.text = m.subtitle.ifBlank { "" }
        binding.progressMovieDetail.visibility = View.GONE
    }

    private fun loadDetails(m: MediaItem) {
        if (m.source.isBlank()) return
        binding.progressMovieDetail.visibility = View.VISIBLE
        binding.tvPlot.text = (m.description.ifBlank { "" }) + "\n\nجاري تحميل التفاصيل..."
        lifecycleScope.launch {
            val loaded = runCatching { Repo.loadDetails(m) }.getOrDefault(m)
            item = loaded
            render(loaded)
        }
    }

    /** Series: play the first episode and queue the rest for auto-play. */
    private fun episodesAsItems(m: MediaItem): List<MediaItem> =
        m.episodes.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber })).map { ep ->
            m.copy(
                id = ep.pageUrl.hashCode(),
                title = "${m.title} — ${ep.title}",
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

    private fun resolveAndPlay(m: MediaItem) {
        if (m.type.name == "SERIES" && m.episodes.isNotEmpty()) {
            val eps = episodesAsItems(m)
            playEpisode(eps.first(), ArrayList(eps.drop(1).take(80)))
            return
        }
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

    private fun playEpisode(ep: MediaItem, rest: ArrayList<MediaItem>) {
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
            i.putParcelableArrayListExtra("queue", rest)
            startActivity(i)
        }
    }

    private fun openPlayer(title: String, url: String, links: List<StreamSource> = emptyList()) {
        val i = Intent(this, PlayerActivity::class.java)
        i.putExtra("title", title)
        i.putExtra("streamUrl", url)
        if (links.isNotEmpty()) i.putParcelableArrayListExtra("streams", ArrayList(links))
        startActivity(i)
    }
}
