package com.novatv.app.ui.tv

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.novatv.app.R
import com.novatv.app.data.ContentType
import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem
import com.novatv.app.data.MockData
import com.novatv.app.databinding.ActivityMainTvBinding
import com.novatv.app.ui.DetailsActivity
import com.novatv.app.ui.SearchActivity
import com.novatv.app.ui.SettingsActivity
import com.novatv.app.ui.mobile.MediaCardAdapter

class MainTvActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainTvBinding
    private var selectedNav: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainTvBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupHero(MockData.featured.first())
        setupSections(MockData.homeSections())
        setupNav()
    }

    private fun setupHero(item: MediaItem) {
        binding.tvHeroImage.load(item.backdropUrl) { crossfade(true) }
        binding.tvHeroBadge.text = when (item.type) {
            ContentType.LIVE -> "مباشر"
            ContentType.SPORT -> "رياضة"
            else -> "مميز"
        }
        binding.tvHeroTitle.text = item.title
        binding.tvHeroMeta.text = "${item.subtitle}   •   ★ ${item.rating}   •   ${item.year}   •   ${item.duration}"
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
                    "all" -> { setupHero(MockData.featured.first()); setupSections(MockData.homeSections()) }
                    "live" -> showCategory(ContentType.LIVE, "القنوات المباشرة")
                    "movies" -> showCategory(ContentType.MOVIE, "الأفلام")
                    "series" -> showCategory(ContentType.SERIES, "المسلسلات")
                    "sports" -> showCategory(ContentType.SPORT, "الرياضة")
                    "kids" -> showCategory(ContentType.KIDS, "أطفال")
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

    private fun showCategory(type: ContentType, title: String) {
        val items = MockData.byType(type)
        if (items.isNotEmpty()) setupHero(items.first())
        setupSections(listOf(HomeSection(title, items)))
    }

    private fun openDetails(item: MediaItem) {
        val i = Intent(this, DetailsActivity::class.java)
        i.putExtra("item", item)
        startActivity(i)
    }
}
