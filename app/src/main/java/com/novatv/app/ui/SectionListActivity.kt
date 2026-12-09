package com.novatv.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import com.novatv.app.data.MediaItem
import com.novatv.app.databinding.ActivitySearchBinding
import com.novatv.app.ui.mobile.MediaGridAdapter

class SectionListActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySearchBinding
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySearchBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val title = intent.getStringExtra("title") ?: "القائمة"
        val items = intent.getParcelableArrayListExtra<MediaItem>("items") ?: arrayListOf()

        binding.searchInput.setText(title)
        binding.searchInput.isEnabled = false
        binding.searchEmpty.visibility = android.view.View.GONE
        binding.btnBackSearch.setOnClickListener { finish() }

        binding.searchResults.layoutManager = GridLayoutManager(this, 3)
        binding.searchResults.adapter = MediaGridAdapter(items) { item ->
            val i = Intent(this, DetailsActivity::class.java)
            i.putExtra("item", item)
            startActivity(i)
        }
    }
}
