package com.iptvsuite.mobile

import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import com.iptvsuite.core.EmbedWebPlayer

/** Test player for Facebook / Vimeo / Dailymotion links (the site's own embedded player). */
class EmbedActivity : ComponentActivity() {
    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_TITLE = "title"
    }

    private var web: EmbedWebPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        if (url.isBlank()) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val player = EmbedWebPlayer(this)
        web = player
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(player.view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)
        player.load(url)
    }

    override fun onStop() {
        super.onStop()
        web?.view?.onPause()
    }

    override fun onStart() {
        super.onStart()
        web?.view?.onResume()
    }

    override fun onDestroy() {
        web?.destroy()
        web = null
        super.onDestroy()
    }
}
