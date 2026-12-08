package com.novatv.app.ui

import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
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

        val title = intent.getStringExtra("title") ?: "NovaTV"
        val url = intent.getStringExtra("streamUrl") ?: ""
        binding.playerTitle.text = title
        binding.playerInfo.text = if (url.isBlank()) "لم يتم ربط مصدر البث بعد" else "بث تجريبي (Demo Stream)"
        binding.btnBackPlayer.setOnClickListener { finish() }

        if (url.isBlank()) {
            Toast.makeText(this, "لا يوجد مصدر بث. سيتم الربط لاحقاً.", Toast.LENGTH_LONG).show()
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
        val exo = ExoPlayer.Builder(this).build()
        binding.playerView.player = exo
        val mediaItem = MediaItem.fromUri(Uri.parse(url))
        exo.setMediaItem(mediaItem)
        exo.playWhenReady = playWhenReady
        exo.seekTo(currentPosition)
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                binding.playerInfo.text = "تعذر تشغيل البث التجريبي: ${error.errorCodeName}"
                binding.playerInfo.visibility = View.VISIBLE
            }
        })
        exo.prepare()
        player = exo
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
