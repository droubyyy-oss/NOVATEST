package com.novatv.app.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.novatv.app.data.MediaItem
import com.novatv.app.data.source.Repo
import com.novatv.app.databinding.ActivityUnifiedSearchBinding
import com.novatv.app.ui.adapters.SearchResultAdapter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SearchActivity : AppCompatActivity() {
    private lateinit var binding: ActivityUnifiedSearchBinding
    private lateinit var adapter: SearchResultAdapter
    private var searchJob: Job? = null
    private var allResults: List<MediaItem> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        com.novatv.app.util.ThemeManager.apply(this)
        super.onCreate(savedInstanceState)
        binding = ActivityUnifiedSearchBinding.inflate(layoutInflater)
        setContentView(binding.root)

        adapter = SearchResultAdapter { item ->
            val i = Intent(this, DetailsActivity::class.java)
            i.putExtra("item", item)
            startActivity(i)
        }
        binding.rvSearchResults.layoutManager = GridLayoutManager(this, 3)
        binding.rvSearchResults.adapter = adapter

        binding.btnSearchBack.setOnClickListener { finish() }
        binding.btnClearSearch.setOnClickListener {
            binding.etUnifiedSearch.setText("")
        }

        val presetTitle = intent.getStringExtra("section_title")
        val presetItems = intent.getParcelableArrayListExtra<MediaItem>("section_items")
        if (!presetItems.isNullOrEmpty()) {
            allResults = presetItems
            binding.etUnifiedSearch.setText(presetTitle ?: "")
            adapter.submitList(presetItems)
            binding.tvSearchCount.text = "${presetItems.size} نتيجة"
            binding.layoutSearchEmpty.visibility = View.GONE
        } else {
            binding.layoutSearchEmpty.visibility = View.VISIBLE
            binding.tvEmptyTitle.text = "لا توجد نتائج"
            binding.tvEmptySubtitle.text = "ابحث عن فيلم أو مسلسل أو قناة"
        }

        binding.etUnifiedSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString().orEmpty().trim()
                binding.btnClearSearch.visibility = if (q.isEmpty()) View.GONE else View.VISIBLE
                searchJob?.cancel()
                if (q.length < 2) {
                    if (presetItems.isNullOrEmpty()) {
                        adapter.submitList(emptyList())
                        binding.tvSearchCount.text = "0 نتيجة"
                        binding.layoutSearchEmpty.visibility = View.VISIBLE
                        binding.tvEmptyTitle.text = "لا توجد نتائج"
                        binding.tvEmptySubtitle.text = "ابحث عن فيلم أو مسلسل أو قناة"
                    } else {
                        adapter.submitList(presetItems)
                        binding.tvSearchCount.text = "${presetItems.size} نتيجة"
                        binding.layoutSearchEmpty.visibility = View.GONE
                    }
                    return
                }
                binding.layoutSearchEmpty.visibility = View.VISIBLE
                binding.tvEmptyTitle.text = "جاري البحث..."
                binding.tvEmptySubtitle.text = ""
                searchJob = lifecycleScope.launch {
                    delay(450)
                    val results = runCatching { Repo.search(q) }.getOrDefault(emptyList())
                    allResults = results
                    adapter.submitList(results)
                    binding.tvSearchCount.text = "${results.size} نتيجة"
                    binding.layoutSearchEmpty.visibility = if (results.isEmpty()) View.VISIBLE else View.GONE
                    if (results.isEmpty()) {
                        binding.tvEmptyTitle.text = "لا توجد نتائج"
                        binding.tvEmptySubtitle.text = "لم نجد نتائج لـ: $q"
                    }
                }
            }
        })
        binding.etUnifiedSearch.requestFocus()
    }
}
