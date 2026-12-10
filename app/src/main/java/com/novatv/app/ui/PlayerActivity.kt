package com.novatv.app.ui

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.novatv.app.data.AppConfig
import com.novatv.app.data.StreamSource
import com.novatv.app.databinding.ActivityPlayerBinding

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

    /** Next episodes for auto-play (series only). */
    private val queue = ArrayDeque<com.novatv.app.data.MediaItem>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val title = intent.getStringExtra("title") ?: "ALJOUD+"
        sources = loadSources()
        sourceIndex = savedInstanceState?.getInt(KEY_INDEX, 0)?.coerceIn(0, (sources.size - 1).coerceAtLeast(0)) ?: 0

        @Suppress("DEPRECATION")
        intent.getParcelableArrayListExtra<com.novatv.app.data.MediaItem>("queue")?.let { queue.addAll(it) }
        binding.playerTitle.text = title
        binding.playerInfo.text = if (sources.isEmpty()) "لم يتم العثور على رابط تشغيل." else "جاري تجهيز المشغل..."
        binding.btnBackPlayer.setOnClickListener { finish() }

        if (sources.isEmpty()) {
            Toast.makeText(this, "رابط التشغيل غير متوفر لهذا العنصر.", Toast.LENGTH_LONG).show()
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
    }

    override fun onStart() {
        super.onStart()
        initializePlayer()
    }

    override fun onStop() {
        super.onStop()
        releasePlayer()
    }

    private fun initializePlayer() {
        if (sources.isEmpty()) return
        val exo = ExoPlayer.Builder(this)
            .setLoadControl(com.novatv.app.util.PlayerTuning.loadControl(this))
            .build()
        binding.playerView.player = exo
        binding.playerView.resizeMode = when (com.novatv.app.data.UiPrefs.playerResize(this)) {
            1 -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FILL
            2 -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            else -> androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> binding.playerInfo.text = "جاري التحميل..."
                    Player.STATE_READY -> binding.playerInfo.text = "يعمل الآن"
                    Player.STATE_ENDED -> {
                        binding.playerInfo.text = "انتهى التشغيل"
                        if (com.novatv.app.data.UiPrefs.autoNext(this@PlayerActivity) && queue.isNotEmpty()) playNext(exo)
                    }
                    Player.STATE_IDLE -> {}
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                binding.playerInfo.visibility = View.VISIBLE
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
                    Toast.makeText(this@PlayerActivity, msg, Toast.LENGTH_LONG).show()
                }
            }
        })
        player = exo
        playCurrentSource(exo)
    }

    /** Auto-play: fetch the next episode's links and continue in the same player. */
    private fun playNext(exo: ExoPlayer) {
        val next = queue.removeFirst()
        binding.playerTitle.text = next.title
        binding.playerInfo.text = "جاري تشغيل الحلقة التالية..."
        Toast.makeText(this, "الحلقة التالية: ${next.title}", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            run {
                val links = runCatching { com.novatv.app.data.source.Repo.loadStreamLinks(next) }.getOrDefault(emptyList())
                    .filter { it.url.isNotBlank() }
                if (links.isEmpty()) {
                    binding.playerInfo.text = "تعذر تشغيل الحلقة التالية"
                    if (queue.isNotEmpty()) playNext(exo)
                } else {
                    sources = links
                    sourceIndex = 0
                    currentPosition = 0L
                    playWhenReady = true
                    playCurrentSource(exo)
                }
            }
        }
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
    }
}
