package com.novatv.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.addTextChangedListener
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.novatv.app.data.source.Repo
import com.novatv.app.databinding.ActivitySearchBinding
import com.novatv.app.ui.mobile.MediaListAdapter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SearchActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySearchBinding
    private lateinit var adapter: MediaListAdapter
    private var searchJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySearchBinding.inflate(layoutInflater)
        setContentView(binding.root)

        adapter = MediaListAdapter(emptyList()) { item ->
            val i = Intent(this, DetailsActivity::class.java)
            i.putExtra("item", item)
            startActivity(i)
        }
        binding.searchResults.layoutManager = LinearLayoutManager(this)
        binding.searchResults.adapter = adapter

        binding.btnBackSearch.setOnClickListener { finish() }
        binding.searchInput.addTextChangedListener { text ->
            val q = text?.toString().orEmpty().trim()
            searchJob?.cancel()
            if (q.isBlank()) {
                adapter.update(emptyList())
                binding.searchEmpty.visibility = View.VISIBLE
                binding.searchEmpty.text = "ابحث في Shoffree و Akwam"
                return@addTextChangedListener
            }
            binding.searchEmpty.visibility = View.VISIBLE
            binding.searchEmpty.text = "جاري البحث..."
            searchJob = lifecycleScope.launch {
                delay(450)
                val results = runCatching { Repo.search(q) }.getOrDefault(emptyList())
                adapter.update(results)
                binding.searchEmpty.visibility = if (results.isEmpty()) View.VISIBLE else View.GONE
                if (results.isEmpty()) binding.searchEmpty.text = "لا توجد نتائج لـ "{q}"".replace("{q}", q)
            }
        }
        binding.searchEmpty.text = "ابحث في Shoffree و Akwam"
        binding.searchInput.requestFocus()
    }
}
