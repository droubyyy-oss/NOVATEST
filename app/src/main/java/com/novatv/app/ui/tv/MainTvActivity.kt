package com.novatv.app.ui.tv

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.novatv.app.R
import com.novatv.app.data.ContentType
import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem
import com.novatv.app.data.MockData
import com.novatv.app.data.source.Repo
import com.novatv.app.databinding.ActivityMainTvBinding
import com.novatv.app.ui.DetailsActivity
import com.novatv.app.ui.SearchActivity
import com.novatv.app.ui.SettingsActivity
import com.novatv.app.ui.mobile.MediaCardAdapter
import kotlinx.coroutines.launch

class MainTvActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainTvBinding
    private var selectedNav: TextView? = null
    private var loadedSections: List<HomeSection> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainTvBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupHero(MockData.featured.first())
        setupSections(listOf(HomeSection("\u062c\u0627\u0631\u064a \u062a\u062d\u0645\u064a\u0644 \u0627\u0644\u0645\u062d\u062a\u0648\u0649...", emptyList())))
        setupNav()
        loadContent()
    }

    private fun loadContent() {
        lifecycleScope.launch {
            val sections = runCatching { Repo.homeSections() }.getOrDefault(emptyList())
            loadedSections = sections
            val source = if (sections.isNotEmpty()) sections else MockData.homeSections()
            val first = source.flatMap { it.items }.firstOrNull()
            if (first != null) setupHero(first)
            setupSections(source)
            if (sections.isEmpty()) {
                Toast.makeText(this@MainTvActivity, "\u062a\u0639\u0630\u0631 \u062a\u062d\u0645\u064a\u0644 \u0627\u0644\u0645\u0635\u0627\u062f\u0631 \u062d\u0627\u0644\u064a\u0627\u064b\u060c \u062a\u0645 \u0639\u0631\u0636 \u0645\u062d\u062a\u0648\u0649 \u062a\u062c\u0631\u064a\u0628\u064a.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun setupHero(item: MediaItem) {
        binding.tvHeroImage.load(item.backdropUrl.ifBlank { item.imageUrl }) { crossfade(true) }
        binding.tvHeroBadge.text = when {
            item.source.isNotBlank() -> item.source
            item.type == ContentType.LIVE -> "\u0645\u0628\u0627\u0634\u0631"
            item.type == ContentType.SPORT -> "\u0631\u064a\u0627\u0636\u0629"
            else -> "\u0645\u0645\u064a\u0632"
        }
        binding.tvHeroTitle.text = item.title
        val ratingPart = if (item.rating > 0) "   ?   ? " else ""
        binding.tvHeroMeta.text = "   ?   "
        binding.tvHeroDesc.text = item.description
        val open = {
            val i = Intent(this, DetailsActivity::class.java)
            i.putExtra("item", item)
            startActivity(i)
        }
        binding.tvHeroContainer.setOnClickListener { open() }
        binding.tvHeroPlay.setOnClickListener { open() }
    }

    private fun setupSections(sections: List<HomeSection>) {
        binding.tvSectionsContainer.removeAllViews()
        sections.forEach { section ->
            val sectionView = layoutInflater.inflate(R.layout.section_row, binding.tvSectionsContainer, false)
            val title = sectionView.findViewById<TextView>(R.id.sectionTitle)
            val rv = sectionView.findViewById<RecyclerView>(R.id.sectionRecycler)
            title.text = section.title
            title.textSize = 22f
            rv.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
            rv.adapter = MediaCardAdapter(section.items) { openDetails(it) }
            binding.tvSectionsContainer.addView(sectionView)
        }
    }

    private fun setupNav() {
        val navs = listOf(
            binding.tvNavHome to "all",
            binding.tvNavLive to "live",
            binding.tvNavMovies to "movies",
            binding.tvNavSeries to "series",
            binding.tvNavSports to "sports",
            binding.tvNavKids to "kids",
            binding.tvNavSearch to "search",
            binding.tvNavSettings to "settings"
        )
        fun select(tv: TextView) {
            selectedNav?.setBackgroundColor(ContextCompat.getColor(this, android.R.color.transparent))
            selectedNav?.setTextColor(ContextCompat.getColor(this, R.color.white))
            tv.setBackgroundResource(R.drawable.bg_button_primary)
            selectedNav = tv
        }
        select(binding.tvNavHome)

        navs.forEach { (view, key) ->
            view.setOnClickListener {
                select(view)
                val source = if (loadedSections.isNotEmpty()) loadedSections else MockData.homeSections()
                when (key) {
                    "all" -> {
                        val first = source.flatMap { it.items }.firstOrNull()
                        if (first != null) setupHero(first)
                        setupSections(source)
                    }
                    "movies" -> showFiltered(source, "\u0623\u0641\u0644\u0627\u0645", "\u0627\u0644\u0623\u0641\u0644\u0627\u0645")
                    "series" -> showFiltered(source, "\u0645\u0633\u0644\u0633\u0644", "\u0627\u0644\u0645\u0633\u0644\u0633\u0644\u0627\u062a")
                    "live", "sports", "kids" -> {
                        val filtered = source.filter { s -> s.title.contains("\u0631\u064a\u0627\u0636") || s.title.contains("\u0645\u0628\u0627\u0634\u0631") || s.title.contains("\u0623\u0637\u0641\u0627\u0644") }
                        if (filtered.isNotEmpty()) { setupSections(filtered); setupHero(filtered.flatMap{it.items}.first()) }
                        else Toast.makeText(this, "\u0644\u0627 \u062a\u0648\u062c\u062f \u0639\u0646\u0627\u0635\u0631 \u0644\u0647\u0630\u0627 \u0627\u0644\u0642\u0633\u0645 \u062d\u0627\u0644\u064a\u0627\u064b", Toast.LENGTH_SHORT).show()
                    }
                    "search" -> startActivity(Intent(this, SearchActivity::class.java))
                    "settings" -> startActivity(Intent(this, SettingsActivity::class.java))
                }
            }
            view.setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) view.setBackgroundResource(R.drawable.bg_button_primary)
                else if (view != selectedNav) view.setBackgroundResource(R.drawable.bg_card_selector)
            }
        }
    }

    private fun showFiltered(source: List<HomeSection>, keyword: String, title: String) {
        val sections = source.filter { it.title.contains(keyword) || it.title.contains(title.replace("\u0627\u0644", "")) }
        val items = sections.flatMap { it.items }
        if (items.isNotEmpty()) setupHero(items.first())
        setupSections(if (sections.isNotEmpty()) sections else listOf(HomeSection(title, emptyList())))
    }

    private fun openDetails(item: MediaItem) {
        val i = Intent(this, DetailsActivity::class.java)
        i.putExtra("item", item)
        startActivity(i)
    }
}
