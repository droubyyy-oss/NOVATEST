package com.novatv.app.ui

import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import com.novatv.app.R
import com.novatv.app.data.AppConfig
import com.novatv.app.data.ContentType
import com.novatv.app.data.FavoritesManager
import com.novatv.app.data.MediaItem
import com.novatv.app.data.source.Http
import com.novatv.app.data.source.LiveCategory
import com.novatv.app.data.source.LiveTvProvider
import com.novatv.app.databinding.ActivityLiveTvBinding
import com.novatv.app.ui.adapters.CategoryAdapter
import com.novatv.app.ui.adapters.CategoryRow
import com.novatv.app.ui.adapters.ChannelAdapter
import kotlinx.coroutines.launch

class LiveTvActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.novatv.app.util.ThemeManager.wrapScale(newBase))
    }

    private lateinit var b: ActivityLiveTvBinding
    private var player: ExoPlayer? = null
    private var categories: List<LiveCategory> = emptyList()
    private var currentChannels: List<MediaItem> = emptyList()
    private var currentChannel: MediaItem? = null
    private var isFullscreen = false

    private lateinit var catAdapter: CategoryAdapter
    private lateinit var chAdapter: ChannelAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        com.novatv.app.util.ThemeManager.apply(this)
        super.onCreate(savedInstanceState)
        b = ActivityLiveTvBinding.inflate(layoutInflater)
        setContentView(b.root)

        runCatching {
            setupRecyclerViews()
            setupSearchAndActions()
            com.novatv.app.util.PlayerRatio.follow(b.livePlayerView) { liveRatio }
            b.livePlayerView.post { com.novatv.app.util.PlayerRatio.apply(b.livePlayerView, liveRatio) }
            loadLiveChannels()
        }.onFailure { showError("تعذر فتح البث المباشر", it) }
    }

    private fun showError(title: String, e: Throwable) {
        android.util.Log.e("LiveTv", title, e)
        Toast.makeText(this, "$title: ${e.javaClass.simpleName} ${e.message.orEmpty()}".take(200), Toast.LENGTH_LONG).show()
    }

    override fun onStop() {
        super.onStop()
        releasePlayer()
    }

    override fun onStart() {
        super.onStart()
        currentChannel?.let { playChannel(it) }
    }

    private fun setupRecyclerViews() {
        catAdapter = CategoryAdapter(emptyList()) { row ->
            selectCategory(row.id)
        }
        b.categoriesRecycler.layoutManager = LinearLayoutManager(this)
        b.categoriesRecycler.adapter = catAdapter

        chAdapter = ChannelAdapter(emptyList(), favUrlSet(), onLongPress = { ch -> toggleFavorite(ch) }) { ch, again ->
            // First press: watch it in the small screen. Second press on the same channel: full screen.
            if (!again) playChannel(ch)
            if (again || receiverMode()) toggleFullscreen(true)
        }
        b.channelsRecycler.layoutManager = LinearLayoutManager(this)
        b.channelsRecycler.adapter = chAdapter
    }

    private fun setupSearchAndActions() {
        b.btnBackLive.setOnClickListener {
            if (isFullscreen) toggleFullscreen(false) else finish()
        }
        b.btnLiveFsExit.setOnClickListener { toggleFullscreen(false); focusCurrentChannel() }
        b.playerFrame.setOnClickListener { toggleFullscreen(!isFullscreen) }
        b.overlayLiveFullscreen.setOnClickListener { toggleFullscreen(true) }

        b.btnCatSearchToggle.setOnClickListener {
            b.layoutCatHeaderNormal.visibility = View.GONE
            b.layoutCatSearchExpanded.visibility = View.VISIBLE
            b.etSearchCategory.requestFocus()
        }
        b.btnCatSearchClose.setOnClickListener {
            b.etSearchCategory.setText("")
            b.layoutCatSearchExpanded.visibility = View.GONE
            b.layoutCatHeaderNormal.visibility = View.VISIBLE
        }
        b.etSearchCategory.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filterCategoryRows(s?.toString().orEmpty())
            }
        })

        b.btnChSearchToggle.setOnClickListener {
            b.btnChSearchToggle.visibility = View.GONE
            b.layoutChSearchExpanded.visibility = View.VISIBLE
            b.etSearchChannels.requestFocus()
        }
        b.btnChSearchClose.setOnClickListener {
            b.etSearchChannels.setText("")
            b.layoutChSearchExpanded.visibility = View.GONE
            b.btnChSearchToggle.visibility = View.VISIBLE
        }
        b.etSearchChannels.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString().orEmpty().trim().lowercase()
                val filtered = if (q.isBlank()) currentChannels
                else currentChannels.filter { it.title.lowercase().contains(q) }
                chAdapter.submit(filtered, favUrlSet())
            }
        })

        b.btnLiveFavorite.setOnClickListener { currentChannel?.let { toggleFavorite(it) } }
    }

    /** Long press on a channel, the heart button or the red key. */
    private fun toggleFavorite(ch: MediaItem) {
        val nowFav = FavoritesManager.toggle(this, ch)
        if (ch.streamUrl == currentChannel?.streamUrl) updateFavButton(nowFav)
        chAdapter.updateFavs(favUrlSet())
        val favs = FavoritesManager.getAll(this).filter { it.type == ContentType.LIVE }
        categories = categories.map { if (it.id == "fav") LiveCategory("fav", "المفضلة", favs) else it }
        filterCategoryRows(b.etSearchCategory.text?.toString().orEmpty())
        Toast.makeText(this, if (nowFav) "تمت إضافة ${ch.title} للمفضلة" else "تمت إزالة ${ch.title} من المفضلة", Toast.LENGTH_SHORT).show()
    }

    private fun loadLiveChannels() {
        b.progressLiveTv.visibility = View.VISIBLE
        lifecycleScope.launch {
          runCatching {
            val loaded = runCatching { LiveTvProvider.loadCategories() }.getOrDefault(emptyList())
            val favs = FavoritesManager.getAll(this@LiveTvActivity).filter { it.type == ContentType.LIVE }
            categories = listOf(LiveCategory("fav", "المفضلة", favs)) + loaded
            b.progressLiveTv.visibility = View.GONE
            filterCategoryRows("")
            val firstCat = categories.firstOrNull { it.channels.isNotEmpty() }
            if (firstCat != null) {
                catAdapter.setSelected(firstCat.id)
                selectCategory(firstCat.id)
                firstCat.channels.firstOrNull()?.let { playChannel(it) }
                if (receiverMode()) toggleFullscreen(true)
            }
          }.onFailure {
            b.progressLiveTv.visibility = View.GONE
            showError("تعذر تحميل القنوات", it)
          }
        }
    }

    private fun filterCategoryRows(query: String) {
        val q = query.trim().lowercase()
        val rows = categories.filter { q.isBlank() || it.name.lowercase().contains(q) }
            .map { CategoryRow(it.id, it.name, it.channels.size) }
        catAdapter.submit(rows)
    }

    private fun selectCategory(catId: String) {
        val list = if (catId == "fav") {
            FavoritesManager.getAll(this).filter { it.type == ContentType.LIVE }
        } else {
            categories.firstOrNull { it.id == catId }?.channels.orEmpty()
        }
        currentChannels = list
        chAdapter.submit(list, favUrlSet())
    }

    private fun playChannel(ch: MediaItem) {
        runCatching { playChannelInternal(ch) }
            .onFailure { showError("تعذر تشغيل القناة", it) }
    }

    private fun playChannelInternal(ch: MediaItem) {
        currentChannel = ch
        chAdapter.setSelectedUrl(ch.streamUrl)
        b.nowPlayingTitle.text = ch.title
        b.tvLiveFsTitle.text = ch.title
        b.tvWatchingPath.text = "LIVE TV >> ${ch.category} | ${ch.title}"
        if (ch.imageUrl.isNotBlank()) {
            b.nowPlayingIcon.visibility = View.VISIBLE
            b.nowPlayingIcon.load(ch.imageUrl) { crossfade(true) }
        } else {
            b.nowPlayingIcon.visibility = View.GONE
        }
        updateFavButton(FavoritesManager.isFavorite(this, ch))

        val url = ch.streamUrl
        if (url.isBlank()) return
        b.livePlayerLoading.visibility = View.VISIBLE

        val okFactory = OkHttpDataSource.Factory(Http.client)
            .setUserAgent(AppConfig.userAgent())
            .setDefaultRequestProperties(mapOf("Accept" to "*/*"))

        val exo = player ?: ExoPlayer.Builder(this)
            .setLoadControl(com.novatv.app.util.PlayerTuning.loadControl(this))
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(okFactory))
            .build().also { p ->
                player = p
                b.livePlayerView.player = p
                p.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        b.livePlayerLoading.visibility =
                            if (playbackState == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        b.livePlayerLoading.visibility = View.GONE
                        Toast.makeText(
                            this@LiveTvActivity,
                            "تعذر تشغيل القناة حالياً — جرّب قناة أخرى أو فعّل VPN",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                })
            }

        val mediaItem = ExoMediaItem.Builder()
            .setUri(Uri.parse(url))
            .apply { if (url.contains(".m3u8", true)) setMimeType(MimeTypes.APPLICATION_M3U8) }
            .build()

        if (url.contains(".m3u8", true)) {
            exo.setMediaSource(HlsMediaSource.Factory(okFactory).setAllowChunklessPreparation(true).createMediaSource(mediaItem))
        } else {
            exo.setMediaItem(mediaItem)
        }
        exo.playWhenReady = true
        exo.prepare()
    }

    // ---------- Smart receiver mode (Settings > طريقة عرض البث المباشر) ----------

    private fun receiverMode() = com.novatv.app.data.UiPrefs.liveView(this) == 1

    /** Moves to the previous/next channel in the current category. */
    private fun zap(step: Int) {
        if (currentChannels.isEmpty()) return
        val idx = currentChannels.indexOfFirst { it.streamUrl == currentChannel?.streamUrl }
        val next = currentChannels[((if (idx < 0) 0 else idx + step) + currentChannels.size) % currentChannels.size]
        playChannel(next)
        val num = currentChannels.indexOf(next) + 1
        flashFsBar("$num  •  ${next.title}")
    }

    private val hideFsBar = Runnable {
        val hadFocus = b.liveFullscreenControls.hasFocus()
        b.liveFullscreenControls.visibility = View.GONE
        if (hadFocus && isFullscreen) b.playerFrame.requestFocus()
    }

    /** In full screen the channel name shows for a few seconds only, then the picture is clean. */
    private fun flashFsBar(text: String? = null, ms: Long = 3000) {
        if (!isFullscreen) return
        text?.let { b.tvLiveFsTitle.text = it }
        b.liveFullscreenControls.visibility = View.VISIBLE
        b.liveFullscreenControls.removeCallbacks(hideFsBar)
        b.liveFullscreenControls.postDelayed(hideFsBar, ms)
    }

    /** Up key: channel name and the back button at the top of the screen. */
    private fun showTopBar() {
        hideRatioBar()
        val ch = currentChannel ?: return
        val num = currentChannels.indexOfFirst { it.streamUrl == ch.streamUrl } + 1
        flashFsBar(if (num > 0) "$num  •  ${ch.title}" else ch.title, 6000)
        b.btnLiveFsExit.requestFocus()
    }

    // ---------- Down key: picture size (same choices as movies and series) ----------

    private val prefs by lazy { getSharedPreferences("aljoud_ui", MODE_PRIVATE) }
    private var liveRatio: Int
        get() = prefs.getInt("live_ratio", 0)
        set(v) { prefs.edit().putInt("live_ratio", v).apply() }

    private val hideRatio = Runnable { hideRatioBar() }

    private fun buildRatioBar() {
        val bar = b.liveRatioBar
        bar.removeAllViews()
        val d = resources.displayMetrics.density
        com.novatv.app.util.PlayerRatio.LABELS.forEachIndexed { i, label ->
            val chip = android.widget.TextView(this).apply {
                text = if (i == liveRatio) "✓  $label" else label
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 13f
                typeface = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.meme)
                gravity = android.view.Gravity.CENTER
                setBackgroundResource(R.drawable.bg_aj_ctrl)
                setPadding((16 * d).toInt(), 0, (16 * d).toInt(), 0)
                isFocusable = true
                isClickable = true
                layoutParams = android.widget.LinearLayout.LayoutParams(-2, (40 * d).toInt()).apply { marginEnd = (8 * d).toInt() }
                setOnClickListener {
                    liveRatio = i
                    com.novatv.app.util.PlayerRatio.apply(b.livePlayerView, i)
                    buildRatioBar()
                    bar.getChildAt(i)?.requestFocus()
                    keepRatioBar()
                }
            }
            bar.addView(chip)
        }
    }

    private fun showRatioBar() {
        b.liveFullscreenControls.visibility = View.GONE
        buildRatioBar()
        b.liveRatioScroll.visibility = View.VISIBLE
        b.liveRatioBar.getChildAt(liveRatio)?.requestFocus()
        keepRatioBar()
    }

    private fun keepRatioBar() {
        b.liveRatioScroll.removeCallbacks(hideRatio)
        b.liveRatioScroll.postDelayed(hideRatio, 6000)
    }

    private fun hideRatioBar() {
        if (b.liveRatioScroll.visibility != View.VISIBLE) return
        b.liveRatioScroll.removeCallbacks(hideRatio)
        b.liveRatioScroll.visibility = View.GONE
        if (isFullscreen) b.playerFrame.requestFocus()
    }

    /** Back from full screen: the remote returns to the channel that is playing. */
    private fun focusCurrentChannel() {
        val url = currentChannel?.streamUrl ?: return
        val pos = chAdapter.positionOf(url)
        if (pos < 0) { b.channelsRecycler.requestFocus(); return }
        b.channelsRecycler.scrollToPosition(pos)
        b.channelsRecycler.post {
            b.channelsRecycler.findViewHolderForAdapterPosition(pos)?.itemView?.requestFocus()
                ?: b.channelsRecycler.requestFocus()
        }
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.action != android.view.KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(event)
        when (event.keyCode) {
            android.view.KeyEvent.KEYCODE_PROG_RED -> { currentChannel?.let { toggleFavorite(it) }; return true }
            android.view.KeyEvent.KEYCODE_PROG_YELLOW -> if (receiverMode()) { toggleFullscreen(!isFullscreen); return true }
        }
        if (!isFullscreen) return super.dispatchKeyEvent(event)

        val code = event.keyCode
        // The picture-size bar is open: arrows move between choices, OK picks, Up closes it.
        if (b.liveRatioScroll.visibility == View.VISIBLE) {
            keepRatioBar()
            return when (code) {
                android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_DPAD_DOWN -> { hideRatioBar(); true }
                else -> super.dispatchKeyEvent(event)
            }
        }
        // The top bar has focus: OK presses its back button, Down closes it.
        if (b.liveFullscreenControls.visibility == View.VISIBLE && b.btnLiveFsExit.hasFocus()) {
            when (code) {
                android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER -> return super.dispatchKeyEvent(event)
                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> { hideFsBar.run(); return true }
                android.view.KeyEvent.KEYCODE_DPAD_UP -> { flashFsBar(ms = 6000); return true }
            }
        }
        when (code) {
            // Right = next channel of the same category, Left = previous one.
            android.view.KeyEvent.KEYCODE_DPAD_RIGHT, android.view.KeyEvent.KEYCODE_CHANNEL_UP,
            android.view.KeyEvent.KEYCODE_MEDIA_NEXT -> { zap(1); return true }
            android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_CHANNEL_DOWN,
            android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { zap(-1); return true }
            android.view.KeyEvent.KEYCODE_DPAD_UP -> { showTopBar(); return true }
            android.view.KeyEvent.KEYCODE_DPAD_DOWN -> { showRatioBar(); return true }
            // OK in the middle: back to the channel list.
            android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER,
            android.view.KeyEvent.KEYCODE_PROG_GREEN -> { toggleFullscreen(false); focusCurrentChannel(); return true }
        }
        return super.dispatchKeyEvent(event)
    }

    @Deprecated("Back handling for receiver mode")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        when {
            isFullscreen && b.liveRatioScroll.visibility == View.VISIBLE -> hideRatioBar()
            isFullscreen && !receiverMode() -> { toggleFullscreen(false); focusCurrentChannel() }
            !isFullscreen && receiverMode() && currentChannel != null -> toggleFullscreen(true)
            else -> super.onBackPressed()
        }
    }

    private var normalPadding: IntArray? = null

    private fun toggleFullscreen(fs: Boolean) {
        isFullscreen = fs
        val v = if (fs) View.GONE else View.VISIBLE
        b.paneLeft.visibility = v
        b.paneSplitterGap.visibility = v
        b.liveTopBar.visibility = v
        b.tvLiveFullscreenHint.visibility = v
        b.nowPlayingBox.visibility = v
        b.liveActionsLayout.visibility = v
        b.overlayLiveFullscreen.visibility = v
        b.liveFullscreenControls.visibility = View.GONE
        b.liveFullscreenControls.removeCallbacks(hideFsBar)
        b.liveRatioScroll.removeCallbacks(hideRatio)
        b.liveRatioScroll.visibility = View.GONE

        // Full screen: black edges, no app colour around the picture.
        val box = b.mainContentContainer
        if (normalPadding == null) normalPadding = intArrayOf(box.paddingLeft, box.paddingTop, box.paddingRight, box.paddingBottom)
        if (fs) {
            box.setPadding(0, 0, 0, 0)
            b.liveRootLayout.setBackgroundColor(android.graphics.Color.BLACK)
            b.playerFrame.setBackgroundColor(android.graphics.Color.BLACK)
        } else {
            normalPadding?.let { box.setPadding(it[0], it[1], it[2], it[3]) }
            b.liveRootLayout.background = androidx.core.content.ContextCompat.getDrawable(this, themeBackground())
            b.playerFrame.setBackgroundResource(R.drawable.bg_panel_card)
        }
        if (fs) { b.playerFrame.requestFocus(); flashFsBar(currentChannel?.title) }
        val ctl = androidx.core.view.WindowInsetsControllerCompat(window, b.root)
        if (fs) {
            ctl.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            ctl.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else ctl.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
    }

    /** The theme's own page background (?attr/ajBackground). */
    private fun themeBackground(): Int {
        val tv = android.util.TypedValue()
        theme.resolveAttribute(R.attr.ajBackground, tv, true)
        return tv.resourceId
    }

    private fun updateFavButton(isFav: Boolean) {
        b.ivLiveFavoriteIcon.setImageResource(if (isFav) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline)
        b.tvLiveFavoriteText.text = if (isFav) "إزالة من المفضلة" else "إضافة للمفضلة"
    }

    private fun favUrlSet(): Set<String> =
        FavoritesManager.getAll(this).filter { it.type == ContentType.LIVE }
            .map { it.streamUrl.ifBlank { it.pageUrl } }.toSet()

    private fun releasePlayer() {
        player?.release()
        player = null
    }
}
