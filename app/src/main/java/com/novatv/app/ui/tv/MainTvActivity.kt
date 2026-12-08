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
        setupSections(listOf(HomeSection("???? ????? ???????...", emptyList())))
        setupNav()
        loadContent()
    }

    private fun loadContent() {
        lifecycleScope.launch {
            val sections = Repo.homeSections()
            loadedSections = sections
            val first = sections.flatMap { it.items }.firstOrNull()
            if (first != null) setupHero(first)
            setupSections(sections)
            if (sections.all { it.items.isEmpty() }) {
                Toast.makeText(this@MainTvActivity, "???? ????? ??????? ??????", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun setupHero(item: MediaItem) {
        binding.tvHeroImage.load(item.backdropUrl.ifBlank { item.imageUrl }) { crossfade(true) }
        binding.tvHeroBadge.text = when {
            item.source.isNotBlank() -> item.source
            item.type == ContentType.LIVE -> "?????"
            item.type == ContentType.SPORT -> "?????"
            else -> "????"
        }
        binding.tvHeroTitle.text = item.title
        val ratingPart = if (item.rating > 0) "   ?   ? ${item.rating}" else ""
        binding.tvHeroMeta.text = "${item.subtitle}   ?   ${item.year}$ratingPart"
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
                when (key) {
                    "all" -> {
                        val first = loadedSections.flatMap { it.items }.firstOrNull()
                        if (first != null) setupHero(first)
                        setupSections(loadedSections)
                    }
                    "movies" -> showFiltered("????", "???????")
                    "series" -> showFiltered("?????", "?????????")
                    "live", "sports", "kids" -> { Toast.makeText(this, "??? ????? ??? ????? ?? ??????? ???????", Toast.LENGTH_SHORT).show() }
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

    private fun showFiltered(keyword: String, title: String) {
        val sections = loadedSections.filter { it.title.contains(keyword) || it.title.contains(title.replace("??", "")) }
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
