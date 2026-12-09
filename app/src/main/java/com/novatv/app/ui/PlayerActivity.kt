package com.novatv.app.ui

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.novatv.app.data.AppConfig
import com.novatv.app.databinding.ActivityPlayerBinding

class PlayerActivity : AppCompatActivity() {
    private lateinit var binding: ActivityPlayerBinding
    private var player: ExoPlayer? = null
    private var playWhenReady = true
    private var currentPosition = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val title = intent.getStringExtra("title") ?: "Alammna+"
        val url = intent.getStringExtra("streamUrl") ?: ""
        binding.playerTitle.text = title
        binding.playerInfo.text = if (url.isBlank()) "لم يتم العثور على رابط تشغيل." else "جاري تجهيز المشغل..."
        binding.btnBackPlayer.setOnClickListener { finish() }

        if (url.isBlank()) {
            Toast.makeText(this, "رابط التشغيل غير متوفر لهذا العنصر.", Toast.LENGTH_LONG).show()
        }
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
        val url = intent.getStringExtra("streamUrl") ?: return
        if (url.isBlank()) return

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(AppConfig.userAgent())
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(20000)
            .setReadTimeoutMs(30000)
            .setDefaultRequestProperties(mapOf("Accept" to "*/*", "Referer" to guessReferer(url)))

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(url))
            .apply {
                val lower = url.lowercase()
                when {
                    lower.contains(".m3u8") -> setMimeType(MimeTypes.APPLICATION_M3U8)
                    lower.contains(".mpd") -> setMimeType(MimeTypes.APPLICATION_MPD)
                    lower.contains(".mp4") -> setMimeType(MimeTypes.VIDEO_MP4)
                }
            }
            .build()

        val mediaSource = if (url.lowercase().contains(".m3u8")) {
            HlsMediaSource.Factory(httpFactory).createMediaSource(mediaItem)
        } else {
            ProgressiveMediaSource.Factory(httpFactory).createMediaSource(mediaItem)
        }

        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(httpFactory))
            .build()

        binding.playerView.player = exo
        exo.setMediaSource(mediaSource)
        exo.playWhenReady = playWhenReady
        exo.seekTo(currentPosition)
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> binding.playerInfo.text = "جاري التحميل..."
                    Player.STATE_READY -> binding.playerInfo.text = "يعمل الآن"
                    Player.STATE_ENDED -> binding.playerInfo.text = "انتهى التشغيل"
                    Player.STATE_IDLE -> {}
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                val msg = "فشل التشغيل: ${error.errorCodeName}"
                binding.playerInfo.text = msg
                binding.playerInfo.visibility = View.VISIBLE
                Toast.makeText(this@PlayerActivity, msg, Toast.LENGTH_LONG).show()
            }
        })
        exo.prepare()
        player = exo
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
}
