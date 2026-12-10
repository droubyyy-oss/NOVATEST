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

        chAdapter = ChannelAdapter(emptyList(), favUrlSet()) { ch ->
            playChannel(ch)
            if (receiverMode()) toggleFullscreen(true)
        }
        b.channelsRecycler.layoutManager = LinearLayoutManager(this)
        b.channelsRecycler.adapter = chAdapter
    }

    private fun setupSearchAndActions() {
        b.btnBackLive.setOnClickListener {
            if (isFullscreen) toggleFullscreen(false) else finish()
        }
        b.btnLiveFsExit.setOnClickListener { toggleFullscreen(false) }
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

        b.btnLiveFavorite.setOnClickListener {
            val ch = currentChannel ?: return@setOnClickListener
            val nowFav = FavoritesManager.toggle(this, ch)
            updateFavButton(nowFav)
            chAdapter.updateFavs(favUrlSet())
        }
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
        Toast.makeText(this, "$num  •  ${next.title}", Toast.LENGTH_SHORT).show()
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        if (receiverMode() && isFullscreen) {
            when (keyCode) {
                android.view.KeyEvent.KEYCODE_DPAD_UP, android.view.KeyEvent.KEYCODE_CHANNEL_UP -> { zap(-1); return true }
                android.view.KeyEvent.KEYCODE_DPAD_DOWN, android.view.KeyEvent.KEYCODE_CHANNEL_DOWN -> { zap(1); return true }
                android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER,
                android.view.KeyEvent.KEYCODE_PROG_GREEN -> { toggleFullscreen(false); b.channelsRecycler.requestFocus(); return true }
            }
        }
        if (keyCode == android.view.KeyEvent.KEYCODE_PROG_RED) { b.btnLiveFavorite.performClick(); return true }
        if (keyCode == android.view.KeyEvent.KEYCODE_PROG_YELLOW && receiverMode()) { toggleFullscreen(!isFullscreen); return true }
        return super.onKeyDown(keyCode, event)
    }

    @Deprecated("Back handling for receiver mode")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        when {
            isFullscreen && !receiverMode() -> toggleFullscreen(false)
            !isFullscreen && receiverMode() && currentChannel != null -> toggleFullscreen(true)
            else -> super.onBackPressed()
        }
    }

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
        b.liveFullscreenControls.visibility = if (fs) View.VISIBLE else View.GONE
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
