package com.novatv.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import com.novatv.app.data.MediaItem
import com.novatv.app.data.MockData
import com.novatv.app.databinding.ActivityDetailsBinding
import com.novatv.app.ui.mobile.MediaCardAdapter

class DetailsActivity : AppCompatActivity() {
    private lateinit var binding: ActivityDetailsBinding
    private var item: MediaItem? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDetailsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        item = intent.getParcelableExtra("item")
        val m = item ?: return

        binding.detailBackdrop.load(m.backdropUrl) { crossfade(true) }
        binding.detailPoster.load(m.imageUrl) { crossfade(true) }
        binding.detailTitle.text = m.title
        binding.detailType.text = m.category
        binding.detailMeta.text = "★ ${m.rating}   •   ${m.year}   •   ${m.duration}   •   ${m.subtitle}"
        binding.detailDesc.text = m.description + "\n\nملاحظة: هذه واجهة عرض جاهزة. سيتم ربط مصدر المحتوى الحقيقي لاحقاً."

        binding.btnBack.setOnClickListener { finish() }
        binding.btnPlay.setOnClickListener {
            val i = Intent(this, PlayerActivity::class.java)
            i.putExtra("title", m.title)
            i.putExtra("streamUrl", m.streamUrl)
            startActivity(i)
        }
        binding.btnFav.setOnClickListener {
            binding.btnFav.text = "✓ تمت الإضافة"
        }

        val similar = MockData.similarTo(m)
        binding.similarRecycler.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        binding.similarRecycler.adapter = MediaCardAdapter(similar) { next ->
            val i = Intent(this, DetailsActivity::class.java)
            i.putExtra("item", next)
            startActivity(i)
        }
    }
}
