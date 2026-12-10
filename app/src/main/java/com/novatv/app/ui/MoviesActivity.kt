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
import com.novatv.app.databinding.ActivityMoviesBinding
import com.novatv.app.ui.adapters.VodAdapter
import kotlinx.coroutines.launch

class MoviesActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.novatv.app.util.ThemeManager.wrapScale(newBase))
    }

    private lateinit var b: ActivityMoviesBinding
    private lateinit var adapter: VodAdapter
    private var grouped: Map<String, List<MediaItem>> = emptyMap()
    private var currentList: List<MediaItem> = emptyList()
    private var selectedKey: String = "all"
    private var sortAlpha = false

    override fun onCreate(savedInstanceState: Bundle?) {
        com.novatv.app.util.ThemeManager.apply(this)
        super.onCreate(savedInstanceState)
        b = ActivityMoviesBinding.inflate(layoutInflater)
        setContentView(b.root)

        intent.getStringExtra("filterSource")?.takeIf { it.isNotBlank() }?.let { selectedKey = it }

        val cols = if (resources.configuration.screenWidthDp >= 750) 5 else 4
        adapter = VodAdapter(emptyList()) { item ->
            // From "Continue watching" the details page asks: resume or start again.
            startActivity(Intent(this, DetailsActivity::class.java).putExtra("item", item).putExtra("resume", selectedKey == "cw"))
        }
        b.moviesRecycler.layoutManager = GridLayoutManager(this, cols)
        b.moviesRecycler.adapter = adapter

        setupHeader()
        loadMovies()
    }

    private lateinit var searchNav: VodSearchNav

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean =
        (::searchNav.isInitialized && searchNav.onKey(event)) || super.dispatchKeyEvent(event)

    private fun setupHeader() {
        searchNav = VodSearchNav(this, b.btnBackMovies, b.btnMovieSearchToggle, b.layoutMovieSearchExpanded, b.etSearchMovies,
            b.btnMovieSearchClose, b.spacerMovieHeader, b.btnSortMovies, b.moviesRecycler).also { it.setup() }

        b.btnCatSearchToggleMovies.setOnClickListener {
            b.layoutCatHeaderMovies.visibility = View.GONE
            b.layoutCatSearchExpandedMovies.visibility = View.VISIBLE
            b.etSearchCategoryMovies.requestFocus()
        }
        b.btnCatSearchCloseMovies.setOnClickListener {
            b.etSearchCategoryMovies.setText("")
            b.layoutCatSearchExpandedMovies.visibility = View.GONE
            b.layoutCatHeaderMovies.visibility = View.VISIBLE
        }
        b.etSearchCategoryMovies.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                renderCategories(s?.toString().orEmpty())
            }
        })

        b.etSearchMovies.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                applyFilterAndSort()
            }
        })

        b.btnSortMovies.setOnClickListener {
            sortAlpha = !sortAlpha
            (b.btnSortMovies.getChildAt(0) as? TextView)?.text =
                if (sortAlpha) "ترتيب أبجدي" else "بحسب ما تم اضافته"
            applyFilterAndSort()
        }
    }

    /** Coming back from a details page: favorites may have changed. */
    override fun onResume() {
        super.onResume()
        run {
            renderCategories(b.etSearchCategoryMovies.text?.toString().orEmpty())
            if (selectedKey == "fav" || selectedKey == "cw") selectCategory(selectedKey)
        }
    }

    private fun loadMovies() {
        b.progressMovies.visibility = View.VISIBLE
        lifecycleScope.launch {
            grouped = runCatching { Repo.getMoviesBySource() }.getOrDefault(emptyMap())
            b.progressMovies.visibility = View.GONE
            renderCategories("")
            selectCategory(selectedKey)
            if (grouped.isEmpty()) {
                Toast.makeText(
                    this@MoviesActivity,
                    "تعذر جلب الأفلام من المصادر — جرّب تفعيل VPN أو تبديل المصدر",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun renderCategories(filter: String) {
        b.movieCatList.removeAllViews()
        val allItems = grouped.values.flatten().distinctBy { it.pageUrl }
        val favs = FavoritesManager.getAll(this).filter { it.type == ContentType.MOVIE || it.type == ContentType.KIDS }
        val rows = buildList {
            add(Triple("all", "الكل (جميع المصادر)", allItems.size))
            add(Triple("fav", "المفضلة", favs.size))
            add(Triple("cw", "أكمل المشاهدة", continueList().size))
            // sources (free content) or the subscription's own categories
            grouped.forEach { (key, list) -> if (list.isNotEmpty()) add(Triple(key, key, list.size)) }
        }.filter { filter.isBlank() || it.second.lowercase().contains(filter.trim().lowercase()) }

        val inflater = LayoutInflater.from(this)
        rows.forEach { (id, title, count) ->
            val v = inflater.inflate(R.layout.item_category, b.movieCatList, false) as LinearLayout
            v.findViewById<TextView>(R.id.tvCategoryName).text = title
            v.findViewById<TextView>(R.id.tvCategoryCount).text = count.toString()
            v.setBackgroundResource(if (id == selectedKey) R.drawable.bg_category_selected else R.drawable.bg_category_normal)
            v.setOnClickListener {
                selectCategory(id)
                renderCategories(b.etSearchCategoryMovies.text?.toString().orEmpty())
            }
            b.movieCatList.addView(v)
        }
    }

    /** Started but not finished; the latest first. */
    private fun continueList() =
        com.novatv.app.data.WatchProgress.list(this, setOf(ContentType.MOVIE, ContentType.KIDS)).map { it.show }

    private fun selectCategory(key: String) {
        selectedKey = key
        currentList = when (key) {
            "all" -> grouped.values.flatten().distinctBy { it.pageUrl }
            "fav" -> FavoritesManager.getAll(this).filter { it.type == ContentType.MOVIE || it.type == ContentType.KIDS }
            "cw" -> continueList()
            else -> grouped[key].orEmpty()
        }
        applyFilterAndSort()
    }

    private fun applyFilterAndSort() {
        val q = b.etSearchMovies.text?.toString().orEmpty().trim().lowercase()
        var list = if (q.isBlank()) currentList else currentList.filter { it.title.lowercase().contains(q) }
        if (sortAlpha) list = list.sortedBy { it.title }
        adapter.submit(list)
    }
}
