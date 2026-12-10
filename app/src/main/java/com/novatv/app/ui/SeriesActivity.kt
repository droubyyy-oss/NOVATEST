package com.novatv.app.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.novatv.app.R
import com.novatv.app.data.ContentType
import com.novatv.app.data.FavoritesManager
import com.novatv.app.data.MediaItem
import com.novatv.app.data.source.Repo
import com.novatv.app.databinding.ActivitySeriesBinding
import com.novatv.app.ui.adapters.VodAdapter
import kotlinx.coroutines.launch

class SeriesActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.novatv.app.util.ThemeManager.wrapScale(newBase))
    }

    private lateinit var b: ActivitySeriesBinding
    private lateinit var adapter: VodAdapter
    private var grouped: Map<String, List<MediaItem>> = emptyMap()
    private var currentList: List<MediaItem> = emptyList()
    private var selectedKey: String = "all"
    private var sortAlpha = false

    override fun onCreate(savedInstanceState: Bundle?) {
        com.novatv.app.util.ThemeManager.apply(this)
        super.onCreate(savedInstanceState)
        b = ActivitySeriesBinding.inflate(layoutInflater)
        setContentView(b.root)

        intent.getStringExtra("filterSource")?.takeIf { it.isNotBlank() }?.let { selectedKey = it }

        val cols = if (resources.configuration.screenWidthDp >= 750) 5 else 4
        adapter = VodAdapter(emptyList()) { item ->
            // From "Continue watching" the details page asks: resume or start again.
            startActivity(Intent(this, DetailsActivity::class.java).putExtra("item", item).putExtra("resume", selectedKey == "cw"))
        }
        b.seriesRecycler.layoutManager = GridLayoutManager(this, cols)
        b.seriesRecycler.adapter = adapter

        setupHeader()
        loadSeries()
    }

    private lateinit var searchNav: VodSearchNav

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean =
        (::searchNav.isInitialized && searchNav.onKey(event)) || super.dispatchKeyEvent(event)

    private fun setupHeader() {
        searchNav = VodSearchNav(this, b.btnBackSeries, b.btnSeriesSearchToggle, b.layoutSeriesSearchExpanded, b.etSearchSeries,
            b.btnSeriesSearchClose, b.spacerSeriesHeader, b.btnSortSeries, b.seriesRecycler).also { it.setup() }

        b.btnCatSearchToggleSeries.setOnClickListener {
            b.layoutCatHeaderSeries.visibility = View.GONE
            b.layoutCatSearchExpandedSeries.visibility = View.VISIBLE
            b.etSearchCategorySeries.requestFocus()
        }
        b.btnCatSearchCloseSeries.setOnClickListener {
            b.etSearchCategorySeries.setText("")
            b.layoutCatSearchExpandedSeries.visibility = View.GONE
            b.layoutCatHeaderSeries.visibility = View.VISIBLE
        }
        b.etSearchCategorySeries.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { renderCategories(s?.toString().orEmpty()) }
        })

        b.etSearchSeries.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { applyFilterAndSort() }
        })

        b.btnSortSeries.setOnClickListener {
            sortAlpha = !sortAlpha
            (b.btnSortSeries.getChildAt(0) as? TextView)?.text = if (sortAlpha) "ترتيب أبجدي" else "حسب ما تم إضافته"
            applyFilterAndSort()
        }
    }

    /** Coming back from a details page: favorites may have changed. */
    override fun onResume() {
        super.onResume()
        run {
            renderCategories(b.etSearchCategorySeries.text?.toString().orEmpty())
            if (selectedKey == "fav" || selectedKey == "cw") selectCategory(selectedKey)
        }
    }

    private fun loadSeries() {
        b.progressSeries.visibility = View.VISIBLE
        lifecycleScope.launch {
            grouped = runCatching { Repo.getSeriesBySource() }.getOrDefault(emptyMap())
            b.progressSeries.visibility = View.GONE
            renderCategories("")
            selectCategory(selectedKey)
            if (grouped.isEmpty()) {
                Toast.makeText(this@SeriesActivity, "تعذر جلب المسلسلات من المصادر — جرّب تفعيل VPN أو تحديث المصادر", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun renderCategories(filter: String) {
        b.seriesCatList.removeAllViews()
        val allItems = grouped.values.flatten().distinctBy { it.pageUrl }
        val favs = FavoritesManager.getAll(this).filter { it.type == ContentType.SERIES }
        val rows = buildList {
            add(Triple("all", "الكل (جميع المصادر)", allItems.size))
            add(Triple("fav", "المفضلة", favs.size))
            add(Triple("cw", "أكمل المشاهدة", continueList().size))
            // sources (free content) or the subscription's own categories
            grouped.forEach { (key, list) -> if (list.isNotEmpty()) add(Triple(key, key, list.size)) }
        }.filter { filter.isBlank() || it.second.lowercase().contains(filter.trim().lowercase()) }

        val inflater = LayoutInflater.from(this)
        rows.forEach { (id, title, count) ->
            val v = inflater.inflate(R.layout.item_category, b.seriesCatList, false) as LinearLayout
            v.findViewById<TextView>(R.id.tvCategoryName).text = title
            v.findViewById<TextView>(R.id.tvCategoryCount).text = count.toString()
            v.setBackgroundResource(if (id == selectedKey) R.drawable.bg_category_selected else R.drawable.bg_category_normal)
            v.setOnClickListener {
                selectCategory(id)
                renderCategories(b.etSearchCategorySeries.text?.toString().orEmpty())
            }
            b.seriesCatList.addView(v)
        }
    }

    /** Started but not finished; the latest first. */
    private fun continueList() =
        com.novatv.app.data.WatchProgress.list(this, setOf(ContentType.SERIES)).map { it.show }

    private fun selectCategory(key: String) {
        selectedKey = key
        currentList = when (key) {
            "all" -> grouped.values.flatten().distinctBy { it.pageUrl }
            "fav" -> FavoritesManager.getAll(this).filter { it.type == ContentType.SERIES }
            "cw" -> continueList()
            else -> grouped[key].orEmpty()
        }
        applyFilterAndSort()
    }

    private fun applyFilterAndSort() {
        val q = b.etSearchSeries.text?.toString().orEmpty().trim().lowercase()
        var list = if (q.isBlank()) currentList else currentList.filter { it.title.lowercase().contains(q) }
        if (sortAlpha) list = list.sortedBy { it.title }
        adapter.submit(list)
    }
}
