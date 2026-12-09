package com.novatv.app.ui.mobile

import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.novatv.app.R
import com.novatv.app.data.Category
import com.novatv.app.data.ContentType
import com.novatv.app.data.HomeSection
import com.novatv.app.data.MediaItem
import com.novatv.app.data.MockData
import com.novatv.app.data.source.Repo
import com.novatv.app.databinding.ActivityMainMobileBinding
import com.novatv.app.ui.DetailsActivity
import com.novatv.app.ui.SearchActivity
import com.novatv.app.ui.SettingsActivity
import kotlinx.coroutines.launch

class MainMobileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainMobileBinding
    private var selectedCategory = "all"
    private var loadedSections: List<HomeSection> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainMobileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupHero(MockData.featured)
        setupChips()
        setupSections(emptyList(), loading = true)
        setupBottomNav()

        binding.btnSearchTop.setOnClickListener {
            startActivity(Intent(this, SearchActivity::class.java))
        }

        loadContent()
    }

    private fun loadContent() {
        lifecycleScope.launch {
            val sections = runCatching { Repo.homeSections() }.getOrDefault(emptyList())
            loadedSections = sections
            val featured = sections.flatMap { it.items }.filter { it.imageUrl.isNotBlank() }.take(5)
            if (featured.isNotEmpty()) {
                setupHero(featured)
            } else {
                binding.heroPager.adapter = HeroAdapter(MockData.featured) { openDetails(it) }
            }
            if (sections.isNotEmpty()) {
                setupSections(sections)
            } else {
                setupSections(emptyList())
                Toast.makeText(this@MainMobileActivity, "???? ????? ??????? ?? ??????? ??????. ???? ?????? ?? ???? DNS ????? ?? ?????????.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun setupHero(items: List<MediaItem>) {
        if (items.isEmpty()) return
        binding.heroPager.adapter = HeroAdapter(items) { openDetails(it) }
        binding.heroPager.offscreenPageLimit = 2
        renderDots(items.size, 0)
        binding.heroPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) { renderDots(items.size, position) }
        })
    }

    private fun renderDots(count: Int, selected: Int) {
        binding.dotsContainer.removeAllViews()
        repeat(count) { i ->
            val dot = TextView(this).apply {
                text = "?"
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
                text = cat.icon + " " + cat.name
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
        val source = if (loadedSections.isNotEmpty()) loadedSections else MockData.homeSections()
        val sections = when (cat.id) {
            "movies" -> source.filter { s -> s.title.contains("\u0623\u0641\u0644\u0627\u0645") || s.title.contains("\u0641\u0644\u0627\u0645") || s.items.any { it.type == ContentType.MOVIE } }
            "series" -> source.filter { s -> s.title.contains("\u0645\u0633\u0644\u0633\u0644") || s.items.any { it.type == ContentType.SERIES } }
            "live" -> source.filter { s -> s.title.contains("\u0645\u0628\u0627\u0634\u0631") || s.items.any { it.type == ContentType.LIVE } }
            "sports" -> source.filter { s -> s.title.contains("\u0631\u064a\u0627\u0636") || s.items.any { it.type == ContentType.SPORT } }
            "kids" -> source.filter { s -> s.title.contains("\u0623\u0637\u0641\u0627\u0644") || s.items.any { it.type == ContentType.KIDS } }
            else -> source
        }
        setupSections(if (sections.isNotEmpty()) sections else source)
    }

    private fun setupSections(sections: List<HomeSection>, loading: Boolean = false) {
        binding.sectionsContainer.removeAllViews()
        if (loading) {
            val tv = TextView(this).apply {
                text = "\u062c\u0627\u0631\u064a \u062a\u062d\u0645\u064a\u0644 \u0627\u0644\u0645\u062d\u062a\u0648\u0649 \u0645\u0646 \u0627\u0644\u0645\u0635\u0627\u062f\u0631..."
                setTextColor(ContextCompat.getColor(context, R.color.text_muted))
                textSize = 16f
                setPadding(24, 40, 24, 24)
            }
            binding.sectionsContainer.addView(tv)
            return
        }
        if (sections.isEmpty()) {
            val tv = TextView(this).apply {
                text = "\u0644\u0627 \u064a\u0648\u062c\u062f \u0645\u062d\u062a\u0648\u0649 \u0644\u0644\u0639\u0631\u0636 \u062d\u0627\u0644\u064a\u0627\u064b"
                setTextColor(ContextCompat.getColor(context, R.color.text_muted))
                textSize = 16f
                setPadding(24, 40, 24, 24)
            }
            binding.sectionsContainer.addView(tv)
            return
        }
        sections.forEach { section ->
            val sectionView = layoutInflater.inflate(R.layout.section_row, binding.sectionsContainer, false)
            val title = sectionView.findViewById<TextView>(R.id.sectionTitle)
            val more = sectionView.findViewById<TextView>(R.id.sectionMore)
            val rv = sectionView.findViewById<RecyclerView>(R.id.sectionRecycler)
            title.text = section.title
            rv.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
            rv.adapter = MediaCardAdapter(section.items) { openDetails(it) }
            more.setOnClickListener {
                val i = Intent(this, com.novatv.app.ui.SectionListActivity::class.java)
                i.putExtra("title", section.title)
                i.putParcelableArrayListExtra("items", ArrayList(section.items))
                startActivity(i)
            }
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
