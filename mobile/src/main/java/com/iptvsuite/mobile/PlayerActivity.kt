package com.iptvsuite.mobile

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.lifecycle.lifecycleScope
import androidx.media3.ui.PlayerView
import com.iptvsuite.core.LinkResolver
import com.iptvsuite.core.MediaSniffer
import com.iptvsuite.core.Playable
import com.iptvsuite.core.VideoLinks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.iptvsuite.core.YouTube

/** Starts the admin test player. */
fun openPlayer(ctx: Context, title: String, url: String, live: Boolean) {
    ctx.startActivity(
        Intent(ctx, if (YouTube.isYouTube(url)) YouTubeActivity::class.java else PlayerActivity::class.java)
            .putExtra(PlayerActivity.EXTRA_TITLE, title)
            .putExtra(PlayerActivity.EXTRA_URL, url)
            .putExtra(PlayerActivity.EXTRA_LIVE, live)
    )
}

/**
 * Quick "does this link play?" check for live channels, movies and episodes.
 * Uses the standard player controls; the gear button there lets you pick audio language and subtitles.
 */
class PlayerActivity : ComponentActivity() {
    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_URL = "url"
        const val EXTRA_LIVE = "live"
    }

    private var player: ExoPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        if (url.isBlank()) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()

        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Mobile Safari/537.36")
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(http))
            .build()
        player = exo
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Toast.makeText(this@PlayerActivity, "This link can't be played (${error.errorCodeName})", Toast.LENGTH_LONG).show()
            }
        })

        val view = PlayerView(this).apply {
            player = exo
            useController = true
            setShowSubtitleButton(true)
            controllerShowTimeoutMs = 3500
            setShutterBackgroundColor(Color.BLACK)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val titleView = TextView(this).apply {
            text = title
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(48, 36, 48, 36)
            maxLines = 1
            setBackgroundColor(0x88000000.toInt())
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP)
            setOnClickListener { finish() }
        }
        view.setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility ->
            titleView.visibility = if (visibility == View.VISIBLE) View.VISIBLE else View.GONE
        })
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(view)
            addView(titleView)
        }
        setContentView(root)

        // immersive full screen
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, root).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        fun begin(playUrl: String, headers: Map<String, String>) {
            http.setDefaultRequestProperties(headers)
            exo.setMediaItem(MediaItem.fromUri(playUrl))
            exo.prepare()
            exo.playWhenReady = true
        }

        val live = intent.getBooleanExtra(EXTRA_LIVE, false)
        if (live || VideoLinks.hasMediaExtension(url)) {
            begin(url, emptyMap())
        } else {
            // a web page, Facebook / Vimeo link or unknown link: find the real video first
            Toast.makeText(this, "Looking for the video…", Toast.LENGTH_SHORT).show()
            lifecycleScope.launch {
                when (val r = withContext(Dispatchers.IO) { runCatching { LinkResolver.resolve(url) }.getOrNull() }) {
                    is Playable.Direct -> begin(r.url, r.headers)
                    is Playable.YouTubeVideo -> {
                        openPlayer(this@PlayerActivity, title, "https://www.youtube.com/watch?v=${r.id}", false)
                        finish()
                    }
                    is Playable.Embed -> {
                        startActivity(
                            Intent(this@PlayerActivity, EmbedActivity::class.java)
                                .putExtra(EmbedActivity.EXTRA_URL, r.url).putExtra(EmbedActivity.EXTRA_TITLE, title)
                        )
                        finish()
                    }
                    is Playable.NeedsSniff -> {
                        val hit = MediaSniffer.sniff(this@PlayerActivity, r.pageUrl)
                        if (hit != null) begin(hit.url, hit.headers)
                        else Toast.makeText(this@PlayerActivity, "Couldn't find a playable video on this page.", Toast.LENGTH_LONG).show()
                    }
                    null -> begin(url, emptyMap())
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        player?.pause()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}
