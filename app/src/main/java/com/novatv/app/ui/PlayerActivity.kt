package com.novatv.app.ui

import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import com.novatv.app.R
import com.novatv.app.data.AppConfig
import com.novatv.app.data.PlayQueue
import com.novatv.app.data.StreamSource
import com.novatv.app.databinding.ActivityPlayerBinding
import kotlinx.coroutines.launch
import java.util.Locale

class PlayerActivity : AppCompatActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.novatv.app.util.ThemeManager.wrapScale(newBase))
    }

    private lateinit var binding: ActivityPlayerBinding
    private var player: ExoPlayer? = null
    private var playWhenReady = true
    private var currentPosition = 0L

    /** All candidate links; when one fails we move to the next. */
    private var sources: List<StreamSource> = emptyList()
    private var sourceIndex = 0

    /** True when playing an episode of a series (PlayQueue holds the whole series). */
    private var episodeMode = false
    private var loadingEpisode = false
    private var nextFloatDismissed = false

    // Choices kept while the screen is open (also across episodes).
    private var ratioIndex = 0
    private var speedIndex = 3

    private val ui = Handler(Looper.getMainLooper())
    private var ticks = 0
    private val ticker = object : Runnable {
        override fun run() {
            updateNextFloat()
            if (++ticks % 5 == 0) saveProgress()
            ui.postDelayed(this, 1000)
        }
    }

    /** The movie / series being watched (for "Continue watching"); null for live channels. */
    private var show: com.novatv.app.data.MediaItem? = null

    private fun ctrl(id: Int): View? = binding.playerView.findViewById(id)

    override fun onCreate(savedInstanceState: Bundle?) {
        com.novatv.app.util.ThemeManager.apply(this)
        super.onCreate(savedInstanceState)
        binding = ActivityPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        goImmersive()

        episodeMode = intent.getBooleanExtra("series", false) && PlayQueue.active
        @Suppress("DEPRECATION")
        show = intent.getParcelableExtra("show")
        if (savedInstanceState == null) currentPosition = intent.getLongExtra("startAt", 0L).coerceAtLeast(0L)
        val title = intent.getStringExtra("title") ?: "ALJOUD+"
        sources = loadSources()
        sourceIndex = savedInstanceState?.getInt(KEY_INDEX, 0)?.coerceIn(0, (sources.size - 1).coerceAtLeast(0)) ?: 0
        ratioIndex = savedInstanceState?.getInt(KEY_RATIO) ?: com.novatv.app.data.UiPrefs.playerResize(this).coerceIn(0, 2)
        speedIndex = savedInstanceState?.getInt(KEY_SPEED) ?: 3

        binding.playerTitle.text = title
        binding.playerInfo.text = if (sources.isEmpty()) "لم يتم العثور على رابط تشغيل." else "جاري تجهيز المشغل..."
        binding.btnBackPlayer.setOnClickListener { finish() }

        // The title bar only shows together with the controls: full screen stays clean.
        binding.playerView.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { vis ->
            binding.playerTopOverlay.visibility = vis
            if (vis != View.VISIBLE) goImmersive()
        })

        setupControls()
        if (sources.isEmpty()) {
            Toast.makeText(this, "رابط التشغيل غير متوفر لهذا العنصر.", Toast.LENGTH_LONG).show()
        }
    }

    private fun goImmersive() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, binding.root).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    @Suppress("DEPRECATION")
    private fun loadSources(): List<StreamSource> {
        val list = intent.getParcelableArrayListExtra<StreamSource>("streams")
            ?.filter { it.url.isNotBlank() }
            .orEmpty()
        if (list.isNotEmpty()) return list
        val url = intent.getStringExtra("streamUrl").orEmpty()
        return if (url.isBlank()) emptyList() else listOf(StreamSource(url, "Direct"))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_INDEX, sourceIndex)
        outState.putInt(KEY_RATIO, ratioIndex)
        outState.putInt(KEY_SPEED, speedIndex)
    }

    override fun onStart() {
        super.onStart()
        initializePlayer()
        ui.post(ticker)
    }

    override fun onStop() {
        super.onStop()
        ui.removeCallbacks(ticker)
        saveProgress()
        releasePlayer()
    }

    // ---------------------------------------------------------------- controls

    private fun setupControls() {
        ctrl(R.id.btnCtrlRatio)?.setOnClickListener { pickRatio() }
        ctrl(R.id.btnCtrlSpeed)?.setOnClickListener { pickSpeed() }
        ctrl(R.id.btnCtrlAudio)?.setOnClickListener { pickTrack(C.TRACK_TYPE_AUDIO) }
        ctrl(R.id.btnCtrlSubs)?.setOnClickListener { pickTrack(C.TRACK_TYPE_TEXT) }
        ctrl(R.id.btnCtrlNext)?.setOnClickListener { playQueued(PlayQueue.move(1)) }
        ctrl(R.id.btnCtrlEpisodes)?.setOnClickListener { pickEpisode() }
        binding.btnNextFloat.setOnClickListener { playQueued(PlayQueue.move(1)) }
        binding.btnSwitchServer.setOnClickListener { pickServer() }

        // On the progress bar too, each Left / Right is 10 seconds.
        (ctrl(androidx.media3.ui.R.id.exo_progress) as? androidx.media3.ui.DefaultTimeBar)?.setKeyTimeIncrement(10_000)

        val ep = if (episodeMode) View.VISIBLE else View.GONE
        ctrl(R.id.btnCtrlNext)?.visibility = ep
        ctrl(R.id.btnCtrlEpisodes)?.visibility = ep
        updateLabels()

        // Fixed ratios depend on the screen size: redo them after rotation.
        com.novatv.app.util.PlayerRatio.follow(binding.playerView) { ratioIndex }
    }

    private fun setLabel(textId: Int, text: String) {
        (ctrl(textId) as? TextView)?.text = text
    }

    private fun updateLabels() {
        setLabel(R.id.btnCtrlRatioText, "الأبعاد: " + RATIOS[ratioIndex])
        setLabel(R.id.btnCtrlSpeedText, "السرعة: " + speedLabel(SPEEDS[speedIndex]))
        binding.btnSwitchServer.visibility = if (sources.size > 1) View.VISIBLE else View.GONE
        if (episodeMode && PlayQueue.items.isNotEmpty()) {
            val n = (PlayQueue.index + 1) % PlayQueue.items.size
            val nextLabel = PlayQueue.labels.getOrNull(n).orEmpty()
            binding.tvNextFloat.text = if (nextLabel.isBlank()) "الحلقة التالية" else "الحلقة التالية • $nextLabel"
        }
    }

    private fun speedLabel(s: Float) = if (s == 1f) "عادي" else s.toString().removeSuffix(".0") + "x"

    private fun pickRatio() {
        AjDialog.choose(this, "أبعاد الصورة", RATIOS, ratioIndex, R.drawable.ic_player_aspect_ratio) { i ->
            ratioIndex = i
            applyRatio()
            updateLabels()
        }
    }

    private fun applyRatio() = com.novatv.app.util.PlayerRatio.apply(binding.playerView, ratioIndex)

    private fun pickSpeed() {
        AjDialog.choose(this, "سرعة التشغيل", SPEEDS.map { speedLabel(it) }, speedIndex) { i ->
            speedIndex = i
            player?.setPlaybackSpeed(SPEEDS[i])
            updateLabels()
        }
    }

    /** Audio language or subtitles: Auto, (Off for subtitles) and each track of the file. */
    private fun pickTrack(type: Int) {
        val exo = player ?: return
        val isText = type == C.TRACK_TYPE_TEXT
        val title = if (isText) "الترجمة" else "الصوت"
        val icon = if (isText) R.drawable.ic_player_subtitles else R.drawable.ic_player_audio_track
        val tracks = mutableListOf<Pair<Tracks.Group, Int>>()
        exo.currentTracks.groups.filter { it.type == type }.forEach { g ->
            for (i in 0 until g.length) if (g.isTrackSupported(i)) tracks.add(g to i)
        }
        if (tracks.isEmpty() || (!isText && tracks.size == 1)) {
            AjDialog.message(this, title,
                if (isText) "لا توجد ترجمة مرفقة مع هذا المحتوى." else "هذا المحتوى فيه مسار صوت واحد فقط.",
                icon = icon)
            return
        }

        val labels = mutableListOf("تلقائي")
        if (isText) labels.add("إيقاف الترجمة")
        tracks.forEachIndexed { n, (g, i) -> labels.add(trackName(g.getTrackFormat(i), n + 1, isText)) }
        val offset = if (isText) 2 else 1

        val params = exo.trackSelectionParameters
        val overridden = tracks.indexOfFirst { (g, i) -> params.overrides[g.mediaTrackGroup]?.trackIndices?.contains(i) == true }
        val current = when {
            isText && params.disabledTrackTypes.contains(type) -> 1
            overridden >= 0 -> overridden + offset
            else -> 0
        }
        AjDialog.choose(this, title, labels, current, icon) { pick ->
            val b = exo.trackSelectionParameters.buildUpon().clearOverridesOfType(type).setTrackTypeDisabled(type, false)
            when {
                pick == 0 -> {}
                isText && pick == 1 -> b.setTrackTypeDisabled(type, true)
                else -> tracks.getOrNull(pick - offset)?.let { (g, i) -> b.setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, i)) }
            }
            exo.trackSelectionParameters = b.build()
            setLabel(if (isText) R.id.btnCtrlSubsText else R.id.btnCtrlAudioText,
                "$title: " + if (pick == 0) "تلقائي" else if (isText && pick == 1) "إيقاف" else labels[pick])
        }
    }

    private fun trackName(f: androidx.media3.common.Format, n: Int, isText: Boolean): String {
        val lang = f.language?.takeIf { it.isNotBlank() && it != "und" }?.let {
            Locale(it).getDisplayLanguage(Locale("ar")).ifBlank { it }
        }
        val name = listOfNotNull(f.label?.takeIf { it.isNotBlank() }, lang).distinct().joinToString(" • ")
        val extra = if (!isText && f.channelCount > 0) {
            " (" + when { f.channelCount >= 6 -> "5.1"; f.channelCount == 2 -> "ستيريو"; else -> "${f.channelCount}ch" } + ")"
        } else ""
        return name.ifBlank { (if (isText) "ترجمة " else "مسار صوت ") + n } + extra
    }

    private fun pickServer() {
        AjDialog.choose(this, "السيرفرات", sources.mapIndexed { i, s -> "سيرفر ${i + 1} — ${s.label}" }, sourceIndex) { i ->
            val exo = player ?: return@choose
            sourceIndex = i
            currentPosition = exo.currentPosition
            playCurrentSource(exo)
        }
    }

    /** Pick a season (when there is more than one), then an episode. */
    private fun pickEpisode() {
        if (!episodeMode) return
        val seasons = PlayQueue.seasons.distinct()
        fun episodesOf(season: Int?) {
            val idx = PlayQueue.items.indices.filter { season == null || PlayQueue.seasons.getOrNull(it) == season }
            val cur = idx.indexOf(PlayQueue.index)
            AjDialog.choose(this, if (season == null) "الحلقات" else "الجزء $season",
                idx.map { PlayQueue.labels.getOrNull(it).orEmpty() }, cur, R.drawable.ic_playlist) { p ->
                playQueued(PlayQueue.jump(idx[p]))
            }
        }
        if (seasons.size <= 1) { episodesOf(null); return }
        val curSeason = PlayQueue.seasons.getOrNull(PlayQueue.index)
        AjDialog.menu(this, "اختر الجزء", seasons.map { s -> "الجزء $s" + if (s == curSeason) "  (الحالي)" else "" }, R.drawable.ic_playlist) { i ->
            episodesOf(seasons[i])
        }
    }

    // ---------------------------------------------------------------- next episode

    private fun updateNextFloat() {
        val exo = player
        val show = episodeMode && exo != null && !loadingEpisode && !nextFloatDismissed &&
            exo.duration > 0 && exo.duration != C.TIME_UNSET &&
            exo.duration - exo.currentPosition in 1..45_000
        val was = binding.btnNextFloat.visibility == View.VISIBLE
        binding.btnNextFloat.visibility = if (show) View.VISIBLE else View.GONE
        if (show && !was && !binding.playerView.isControllerFullyVisible) binding.btnNextFloat.requestFocus()
    }

    /** Plays an episode from the queue in this same player. */
    private fun playQueued(next: com.novatv.app.data.MediaItem?, attempts: Int = 0) {
        val exo = player ?: return
        next ?: return
        loadingEpisode = true
        nextFloatDismissed = false
        binding.btnNextFloat.visibility = View.GONE
        val label = PlayQueue.labels.getOrNull(PlayQueue.index).orEmpty()
        binding.playerTitle.text = next.title
        binding.playerInfo.text = "جاري تشغيل $label..."
        binding.playerLoading.visibility = View.VISIBLE
        exo.stop()
        lifecycleScope.launch {
            val links = runCatching { com.novatv.app.data.source.Repo.loadStreamLinks(next) }.getOrDefault(emptyList())
                .filter { it.url.isNotBlank() }
            loadingEpisode = false
            val p = player ?: return@launch
            if (links.isEmpty()) {
                binding.playerLoading.visibility = View.GONE
                binding.playerInfo.text = "تعذر تشغيل $label"
                // Skip a broken episode, but never loop forever.
                if (attempts < 3 && PlayQueue.items.size > 1) playQueued(PlayQueue.move(1), attempts + 1)
                else Toast.makeText(this@PlayerActivity, "تعذر تشغيل الحلقة", Toast.LENGTH_LONG).show()
                return@launch
            }
            sources = links
            sourceIndex = 0
            currentPosition = 0L
            playWhenReady = true
            updateLabels()
            playCurrentSource(p)
        }
    }

    // ---------------------------------------------------------------- remote keys

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val pv = binding.playerView
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (!pv.isControllerFullyVisible && binding.btnNextFloat.visibility != View.VISIBLE) {
                when (event.keyCode) {
                    // Controls hidden: every press jumps 10 seconds at once, the controls stay closed.
                    KeyEvent.KEYCODE_DPAD_LEFT -> { jump(-10_000); return true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { jump(10_000); return true }
                }
            }
            if (episodeMode && event.keyCode == KeyEvent.KEYCODE_MEDIA_NEXT) { playQueued(PlayQueue.move(1)); return true }
            if (episodeMode && event.keyCode == KeyEvent.KEYCODE_MEDIA_PREVIOUS) { playQueued(PlayQueue.move(-1)); return true }
        }
        return super.dispatchKeyEvent(event)
    }

    /**
     * Remembers where we stopped. A finished movie (or the last episode of a series)
     * leaves "Continue watching"; a finished episode saves the next one from its start.
     */
    private fun saveProgress() {
        val s = show ?: return
        val exo = player ?: return
        if (loadingEpisode) return
        val dur = exo.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        val pos = exo.currentPosition
        val done = pos >= dur * 0.95 || exo.playbackState == Player.STATE_ENDED
        if (!episodeMode) {
            if (done) com.novatv.app.data.WatchProgress.remove(this, s)
            else if (pos >= 5000) com.novatv.app.data.WatchProgress.save(this, s, "", "", pos, dur)
            return
        }
        val i = PlayQueue.index
        val last = i == PlayQueue.items.size - 1
        when {
            done && last -> com.novatv.app.data.WatchProgress.remove(this, s)
            done -> PlayQueue.items.getOrNull(i + 1)?.let {
                com.novatv.app.data.WatchProgress.save(this, s, it.pageUrl, PlayQueue.labels.getOrNull(i + 1).orEmpty(), 0L, 0L)
            }
            pos >= 5000 -> PlayQueue.current()?.let {
                com.novatv.app.data.WatchProgress.save(this, s, it.pageUrl, PlayQueue.labels.getOrNull(i).orEmpty(), pos, dur)
            }
        }
    }

    private val hideSeek = Runnable { binding.tvSeekIndicator.visibility = View.GONE }

    /**
     * 10 seconds back / forward. At the very start "back" stays on this episode;
     * near the end of an episode "forward" moves on to the next one.
     */
    private fun jump(delta: Long) {
        val exo = player ?: return
        val dur = exo.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        val target = exo.currentPosition + delta
        if (delta > 0 && dur > 0 && target >= dur - 1000) {
            if (episodeMode) { playQueued(PlayQueue.move(1)); return }
            exo.seekTo(dur); return
        }
        exo.seekTo(target.coerceAtLeast(0L).let { if (dur > 0) it.coerceAtMost(dur) else it })
        binding.tvSeekIndicator.text = (if (delta > 0) "⏩  " else "⏪  ") + fmt(exo.currentPosition) +
            (if (dur > 0) "  /  " + fmt(dur) else "")
        binding.tvSeekIndicator.visibility = View.VISIBLE
        binding.tvSeekIndicator.removeCallbacks(hideSeek)
        binding.tvSeekIndicator.postDelayed(hideSeek, 1500)
    }

    private fun fmt(ms: Long): String {
        val t = ms / 1000
        return if (t >= 3600) String.format(Locale.US, "%d:%02d:%02d", t / 3600, t / 60 % 60, t % 60)
        else String.format(Locale.US, "%02d:%02d", t / 60, t % 60)
    }

    @Deprecated("Back closes the controls first")
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        when {
            binding.btnNextFloat.visibility == View.VISIBLE -> { nextFloatDismissed = true; binding.btnNextFloat.visibility = View.GONE }
            binding.playerView.isControllerFullyVisible -> binding.playerView.hideController()
            else -> super.onBackPressed()
        }
    }

    // ---------------------------------------------------------------- player

    private fun initializePlayer() {
        if (sources.isEmpty()) return
        val exo = ExoPlayer.Builder(this)
            .setLoadControl(com.novatv.app.util.PlayerTuning.loadControl(this))
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
        // Subtitles on "Auto": show Arabic ones when the file has them.
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setPreferredTextLanguages("ar")
            .build()
        exo.setPlaybackSpeed(SPEEDS[speedIndex])
        binding.playerView.player = exo
        binding.playerView.post { applyRatio() }
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                binding.playerLoading.visibility = if (playbackState == Player.STATE_BUFFERING) View.VISIBLE else View.GONE
                when (playbackState) {
                    Player.STATE_BUFFERING -> binding.playerInfo.text = "جاري التحميل..."
                    Player.STATE_READY -> binding.playerInfo.text =
                        if (episodeMode) PlayQueue.labels.getOrNull(PlayQueue.index).orEmpty() else "يعمل الآن"
                    Player.STATE_ENDED -> {
                        binding.playerInfo.text = "انتهى التشغيل"
                        saveProgress()
                        // After the last episode of the last season it wraps to the first episode.
                        if (episodeMode && com.novatv.app.data.UiPrefs.autoNext(this@PlayerActivity)) playQueued(PlayQueue.move(1))
                    }
                    Player.STATE_IDLE -> {}
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                binding.playerLoading.visibility = View.GONE
                if (sourceIndex + 1 < sources.size) {
                    sourceIndex++
                    currentPosition = 0L
                    val msg = "الرابط لم يعمل، جاري تجربة رابط آخر (${sourceIndex + 1}/${sources.size})..."
                    binding.playerInfo.text = msg
                    Toast.makeText(this@PlayerActivity, msg, Toast.LENGTH_SHORT).show()
                    playCurrentSource(exo)
                } else {
                    val msg = "فشل التشغيل من كل الروابط: ${error.errorCodeName}"
                    binding.playerInfo.text = msg
                    binding.playerView.showController()
                    Toast.makeText(this@PlayerActivity, msg, Toast.LENGTH_LONG).show()
                }
            }
        })
        player = exo
        playCurrentSource(exo)
    }

    private fun playCurrentSource(exo: ExoPlayer) {
        exo.setMediaSource(buildMediaSource(sources[sourceIndex]))
        exo.playWhenReady = playWhenReady
        if (currentPosition > 0) exo.seekTo(currentPosition)
        exo.prepare()
    }

    private fun buildMediaSource(src: StreamSource): MediaSource {
        val url = src.url
        val headers = buildMap {
            put("Accept", "*/*")
            put("Referer", src.referer.ifBlank { guessReferer(url) })
            putAll(src.headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) })
        }
        val userAgent = src.headers.entries
            .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
            ?: AppConfig.userAgent()

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20000)
            .setReadTimeoutMs(30000)
            .setDefaultRequestProperties(headers)

        val lower = url.lowercase()
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(url))
            .apply {
                when {
                    lower.contains(".m3u8") -> setMimeType(MimeTypes.APPLICATION_M3U8)
                    lower.contains(".mpd") -> setMimeType(MimeTypes.APPLICATION_MPD)
                    lower.contains(".mp4") -> setMimeType(MimeTypes.VIDEO_MP4)
                }
            }
            .build()

        return if (src.isHls || lower.contains(".m3u8")) {
            HlsMediaSource.Factory(httpFactory).createMediaSource(mediaItem)
        } else {
            ProgressiveMediaSource.Factory(httpFactory).createMediaSource(mediaItem)
        }
    }

    private fun guessReferer(url: String): String {
        return when {
            url.contains("shoffree", true) -> "https://shoffree.cc/"
            url.contains("arabseed", true) -> "https://arabseed.show/"
            url.contains("cima4u", true) -> "https://cima4u.mov/"
            url.contains("topcinema", true) -> "https://topcinema.cam/"
            url.contains("ifilm", true) || url.contains("presstv", true) -> "https://ifilmtv.ir/"
            else -> try { val u = Uri.parse(url); "${u.scheme}://${u.host}/" } catch (_: Exception) { "https://google.com/" }
        }
    }

    private fun releasePlayer() {
        player?.let {
            currentPosition = it.currentPosition
            playWhenReady = it.playWhenReady
            it.release()
        }
        player = null
    }

    companion object {
        private const val KEY_INDEX = "source_index"
        private const val KEY_RATIO = "ratio"
        private const val KEY_SPEED = "speed"
        private val RATIOS = com.novatv.app.util.PlayerRatio.LABELS
        private val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
    }
}
