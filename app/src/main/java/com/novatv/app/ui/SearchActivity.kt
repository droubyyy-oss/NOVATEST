package com.novatv.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.addTextChangedListener
import androidx.recyclerview.widget.LinearLayoutManager
import com.novatv.app.data.MockData
import com.novatv.app.databinding.ActivitySearchBinding
import com.novatv.app.ui.mobile.MediaListAdapter

class SearchActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySearchBinding
    private lateinit var adapter: MediaListAdapter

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
            val q = text?.toString().orEmpty()
            val results = MockData.search(q)
            adapter.update(results)
            binding.searchEmpty.visibility = if (q.isBlank()) View.VISIBLE else View.GONE
            if (q.isNotBlank() && results.isEmpty()) {
                binding.searchEmpty.visibility = View.VISIBLE
                binding.searchEmpty.text = "لا توجد نتائج لـ \"$q\""
            } else if (q.isBlank()) {
                binding.searchEmpty.text = "اكتب للبحث في الأفلام والمسلسلات والقنوات (بيانات تجريبية)"
            }
        }
        binding.searchInput.requestFocus()
    }
}
