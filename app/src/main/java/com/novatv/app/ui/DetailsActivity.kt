package com.novatv.app.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import com.novatv.app.data.MediaItem
import com.novatv.app.data.MockData
import com.novatv.app.data.source.Repo
import com.novatv.app.databinding.ActivityDetailsBinding
import com.novatv.app.ui.mobile.MediaCardAdapter
import kotlinx.coroutines.launch

class DetailsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityDetailsBinding
    private var item: MediaItem? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        item = intent.getParcelableExtra("item")
        val m = item ?: return
        render(m)
        loadDetails(m)

        binding.btnBack.setOnClickListener { finish() }
        binding.btnPlay.setOnClickListener {
            val current = item ?: return@setOnClickListener
            resolveAndPlay(current)
        }
        binding.btnFav.setOnClickListener {
            binding.btnFav.text = "? " + "\u062a\u0645\u062a \u0627\u0644\u0625\u0636\u0627\u0641\u0629"
        }

        val similar = MockData.similarTo(m)
        binding.similarRecycler.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.similarRecycler.adapter = MediaCardAdapter(similar) { next ->
            val i = Intent(this, DetailsActivity::class.java)
            i.putExtra("item", next)
            startActivity(i)
        }
    }

    private fun render(m: MediaItem) {
        binding.detailBackdrop.load(m.backdropUrl.ifBlank { m.imageUrl }) { crossfade(true) }
        binding.detailPoster.load(m.imageUrl) { crossfade(true) }
        binding.detailTitle.text = m.title
        binding.detailType.text = listOfNotNull(m.category.takeIf { it.isNotBlank() }, m.source.takeIf { it.isNotBlank() }).joinToString(" ? ")
        val ratingPart = if (m.rating > 0) "?  ? " else ""
        binding.detailMeta.text = ratingPart + listOf(m.year, m.duration, m.subtitle).filter { it.isNotBlank() }.joinToString(" ? ")
        binding.detailDesc.text = m.description
    }

    private fun loadDetails(m: MediaItem) {
        if (m.source.isBlank()) return
        binding.detailDesc.text = m.description + "\n\n" + "\u062c\u0627\u0631\u064a \u062a\u062d\u0645\u064a\u0644 \u0627\u0644\u062a\u0641\u0627\u0635\u064a\u0644..."
        lifecycleScope.launch {
            val loaded = Repo.loadDetails(m)
            item = loaded
            render(loaded)
        }
    }

    private fun resolveAndPlay(m: MediaItem) {
        val existing = m.streamUrl
        if (existing.isNotBlank() && (existing.contains(".m3u8") || existing.contains(".mp4"))) {
            openPlayer(m.title, existing)
            return
        }
        if (m.source.isBlank()) {
            if (existing.isBlank()) {
                Toast.makeText(this, "?? ???? ???? ????? ???? ??????.", Toast.LENGTH_LONG).show()
                return
            }
            openPlayer(m.title, existing)
            return
        }
        Toast.makeText(this, "\u062c\u0627\u0631\u064a \u0627\u0633\u062a\u062e\u0631\u0627\u062c \u0631\u0627\u0628\u0637 \u0627\u0644\u062a\u0634\u063a\u064a\u0644 \u0645\u0646 \u0627\u0644\u0645\u0635\u062f\u0631...", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val url = Repo.loadStreamUrl(m)
            if (url.isNotBlank()) {
                item = (item ?: m).copy(streamUrl = url)
                openPlayer(m.title, url)
            } else {
                Toast.makeText(this@DetailsActivity, "\u062a\u0639\u0630\u0631 \u0627\u0633\u062a\u062e\u0631\u0627\u062c \u0631\u0627\u0628\u0637 \u0627\u0644\u062a\u0634\u063a\u064a\u0644 \u0645\u0646 \u0647\u0630\u0627 \u0627\u0644\u0645\u0635\u062f\u0631 \u062d\u0627\u0644\u064a\u0627\u064b", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun openPlayer(title: String, url: String) {
        val i = Intent(this, PlayerActivity::class.java)
        i.putExtra("title", title)
        i.putExtra("streamUrl", url)
        startActivity(i)
    }
}
