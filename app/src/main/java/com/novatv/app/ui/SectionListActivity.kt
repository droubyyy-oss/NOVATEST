package com.novatv.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import com.novatv.app.data.MediaItem
import com.novatv.app.databinding.ActivityUnifiedSearchBinding
import com.novatv.app.ui.adapters.SearchResultAdapter

class SectionListActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.novatv.app.util.ThemeManager.wrapScale(newBase))
    }

    private lateinit var binding: ActivityUnifiedSearchBinding
    override fun onCreate(savedInstanceState: Bundle?) {
        com.novatv.app.util.ThemeManager.apply(this)
        super.onCreate(savedInstanceState)
        binding = ActivityUnifiedSearchBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val title = intent.getStringExtra("title") ?: "القائمة"
        val items = intent.getParcelableArrayListExtra<MediaItem>("items") ?: arrayListOf()

        binding.etUnifiedSearch.setText(title)
        binding.etUnifiedSearch.isEnabled = false
        binding.btnSearchBack.setOnClickListener { finish() }
        binding.layoutSearchEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        binding.tvSearchCount.text = "${items.size} نتيجة"

        val adapter = SearchResultAdapter { item ->
            val i = Intent(this, DetailsActivity::class.java)
            i.putExtra("item", item)
            startActivity(i)
        }
        binding.rvSearchResults.layoutManager = GridLayoutManager(this, (resources.configuration.screenWidthDp / 125).coerceIn(3, 8))
        binding.rvSearchResults.adapter = adapter
        adapter.submitList(items)
    }
}
