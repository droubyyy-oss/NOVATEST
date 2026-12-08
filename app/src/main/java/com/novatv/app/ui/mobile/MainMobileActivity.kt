package com.novatv.app.ui.mobile

import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.novatv.app.R
import com.novatv.app.data.Category
import com.novatv.app.data.ContentType
import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem
import com.novatv.app.data.MockData
import com.novatv.app.databinding.ActivityMainMobileBinding
import com.novatv.app.ui.DetailsActivity
import com.novatv.app.ui.SearchActivity
import com.novatv.app.ui.SettingsActivity

class MainMobileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainMobileBinding
    private var selectedCategory = "all"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainMobileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupHero()
        setupChips()
        setupSections(MockData.homeSections())
        setupBottomNav()

        binding.btnSearchTop.setOnClickListener {
            startActivity(Intent(this, SearchActivity::class.java))
        }
    }

    private fun setupHero() {
        val items = MockData.featured
        binding.heroPager.adapter = HeroAdapter(items) { openDetails(it) }
        binding.heroPager.offscreenPageLimit = 2
        renderDots(items.size, 0)
        binding.heroPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                renderDots(items.size, position)
            }
        })
    }

    private fun renderDots(count: Int, selected: Int) {
        binding.dotsContainer.removeAllViews()
        repeat(count) { i ->
            val dot = TextView(this).apply {
                text = "●"
                textSize = if (i == selected) 10f else 8f
                setTextColor(ContextCompat.getColor(context, if (i == selected) R.color.accent else R.color.text_muted))
                setPadding(8, 0, 8, 0)
            }
            binding.dotsContainer.addView(dot)
        }
    }

    private fun setupChips() {
        binding.chipsRow.removeAllViews()
        MockData.categories.forEach { cat ->
            val chip = TextView(this).apply {
                text = "${cat.icon}  ${cat.name}"
                setPadding(40, 22, 40, 22)
                textSize = 14f
                setTextColor(ContextCompat.getColor(context, R.color.white))
                background = ContextCompat.getDrawable(context, R.drawable.bg_chip_selector)
                isSelected = cat.id == selectedCategory
                setOnClickListener { onCategorySelected(cat) }
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.marginEnd = 18
            chip.layoutParams = lp
            binding.chipsRow.addView(chip)
        }
    }

    private fun onCategorySelected(cat: Category) {
        selectedCategory = cat.id
        for (i in 0 until binding.chipsRow.childCount) {
            val v = binding.chipsRow.getChildAt(i)
            v.isSelected = (MockData.categories.getOrNull(i)?.id == cat.id)
        }
        val sections = when (cat.id) {
            "live" -> listOf(HomeSection("القنوات المباشرة", MockData.byType(ContentType.LIVE)))
            "movies" -> listOf(HomeSection("الأفلام", MockData.byType(ContentType.MOVIE)))
            "series" -> listOf(HomeSection("المسلسلات", MockData.byType(ContentType.SERIES)))
            "sports" -> listOf(HomeSection("الرياضة", MockData.byType(ContentType.SPORT)))
            "kids" -> listOf(HomeSection("أطفال", MockData.byType(ContentType.KIDS)))
            else -> MockData.homeSections()
        }
        setupSections(sections)
    }

    private fun setupSections(sections: List<HomeSection>) {
        binding.sectionsContainer.removeAllViews()
        sections.forEach { section ->
            val sectionView = layoutInflater.inflate(R.layout.section_row, binding.sectionsContainer, false)
            val title = sectionView.findViewById<TextView>(R.id.sectionTitle)
            val rv = sectionView.findViewById<RecyclerView>(R.id.sectionRecycler)
            title.text = section.title
            rv.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
            rv.adapter = MediaCardAdapter(section.items) { openDetails(it) }
            binding.sectionsContainer.addView(sectionView)
        }
    }

    private fun setupBottomNav() {
        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> { onCategorySelected(MockData.categories[0]); binding.scrollHome.smoothScrollTo(0,0); true }
                R.id.nav_live -> { onCategorySelected(MockData.categories[1]); true }
                R.id.nav_movies -> { onCategorySelected(MockData.categories[2]); true }
                R.id.nav_series -> { onCategorySelected(MockData.categories[3]); true }
                R.id.nav_settings -> { startActivity(Intent(this, SettingsActivity::class.java)); false }
                else -> false
            }
        }
    }

    private fun openDetails(item: MediaItem) {
        val i = Intent(this, DetailsActivity::class.java)
        i.putExtra("item", item)
        startActivity(i)
    }
}
