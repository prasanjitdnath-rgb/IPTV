package com.iptvsuite.mobile

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.iptvsuite.core.YouTube
import com.iptvsuite.core.YouTubeWebPlayer

/** Test player for YouTube links (official embedded player, with its own touch controls). */
class YouTubeActivity : ComponentActivity() {
    private var web: YouTubeWebPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(PlayerActivity.EXTRA_URL).orEmpty()
        val id = YouTube.extractId(url)
        if (id == null) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val player = YouTubeWebPlayer(this, true, object : YouTubeWebPlayer.Listener {
            override fun onState(state: Int) {}
            override fun onTime(positionSec: Float, durationSec: Float) {}
            override fun onError(code: Int) {
                Toast.makeText(this@YouTubeActivity, YouTube.errorMessage(code), Toast.LENGTH_LONG).show()
            }
        })
        web = player
        player.view.layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

        val titleView = TextView(this).apply {
            text = intent.getStringExtra(PlayerActivity.EXTRA_TITLE).orEmpty()
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(48, 36, 48, 36)
            maxLines = 1
            setBackgroundColor(0x88000000.toInt())
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP)
            setOnClickListener { finish() }
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(player.view)
            addView(titleView)
        }
        setContentView(root)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, root).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        player.load(id, 0)
    }

    override fun onStop() {
        super.onStop()
        web?.pause()
    }

    override fun onDestroy() {
        web?.destroy()
        web = null
        super.onDestroy()
    }
}
