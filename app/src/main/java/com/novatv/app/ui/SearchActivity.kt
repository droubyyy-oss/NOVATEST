package com.novatv.app.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.novatv.app.data.MediaItem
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

        val presetTitle = intent.getStringExtra("section_title")
        val presetItems = intent.getParcelableArrayListExtra<MediaItem>("section_items")
        if (!presetItems.isNullOrEmpty()) {
            binding.searchInput.setText(presetTitle ?: "")
            adapter.update(presetItems)
            binding.searchEmpty.visibility = View.GONE
        } else {
            binding.searchEmpty.visibility = View.VISIBLE
            binding.searchEmpty.text = "ابحث في المصادر المفعّلة"
        }

        binding.searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString().orEmpty().trim()
                searchJob?.cancel()
                if (q.length < 2) {
                    if (presetItems.isNullOrEmpty()) {
                        adapter.update(emptyList())
                        binding.searchEmpty.visibility = View.VISIBLE
                        binding.searchEmpty.text = "ابحث في المصادر المفعّلة"
                    } else {
                        adapter.update(presetItems)
                        binding.searchEmpty.visibility = View.GONE
                    }
                    return
                }
                binding.searchEmpty.visibility = View.VISIBLE
                binding.searchEmpty.text = "جاري البحث..."
                searchJob = lifecycleScope.launch {
                    delay(450)
                    val results = runCatching { Repo.search(q) }.getOrDefault(emptyList())
                    adapter.update(results)
                    binding.searchEmpty.visibility = if (results.isEmpty()) View.VISIBLE else View.GONE
                    if (results.isEmpty()) binding.searchEmpty.text = "لا توجد نتائج لـ: " + q
                }
            }
        })
        binding.searchInput.requestFocus()
    }
}
