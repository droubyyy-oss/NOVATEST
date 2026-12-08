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
            binding.btnFav.text = "? ??? ???????"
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
        binding.detailMeta.text = "?    ?      ?      ?   "
        binding.detailDesc.text = m.description
    }

    private fun loadDetails(m: MediaItem) {
        if (m.source.isBlank()) return
        binding.detailDesc.text = m.description + "\n\n???? ????? ????????..."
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
            openPlayer(m.title, existing)
            return
        }
        Toast.makeText(this, "???? ??????? ???? ???????...", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val url = Repo.loadStreamUrl(m)
            if (url.isNotBlank()) {
                item = (item ?: m).copy(streamUrl = url)
                openPlayer(m.title, url)
            } else {
                Toast.makeText(this@DetailsActivity, "???? ??????? ???? ??????? ?? ?????? ??????", Toast.LENGTH_LONG).show()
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
