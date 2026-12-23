package com.iptvsuite.tv

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.iptvsuite.core.Channel
import com.iptvsuite.core.HistoryItem
import com.iptvsuite.core.VideoItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private val vm: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Reload whenever the screen is shown, and notice admin changes (checked every 30 s).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.refresh()
                vm.reloadHistory()
                while (true) {
                    delay(30_000)
                    val rev = TvLink.revision() ?: continue
                    if (TvLink.lastRev != -1L && rev != TvLink.lastRev) vm.refresh()
                    TvLink.lastRev = rev
                }
            }
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = DefaultAccent, background = Palette.bgTop, surface = Palette.bgTop)) {
                HomeScreen(
                    vm = vm,
                    onPlayChannel = ::playChannel,
                    onOpenVideo = ::openVideo,
                    onPlayHistory = ::playHistory,
                    onMultiView = ::openMultiView,
                )
            }
        }
    }

    private fun openMultiView() {
        TvLink.zapList = vm.state.value.favorites
        startActivity(Intent(this, MultiViewActivity::class.java))
    }

    private fun playChannel(ch: Channel) {
        TvLink.zapList = vm.state.value.favorites
        startActivity(playerIntent(this, ch.name, ch.streamUrl, true, ch.logoUrl))
    }

    private fun openVideo(v: VideoItem) {
        val eps = vm.state.value.episodes.filter { it.mediaId == v.id }
        val arr = JSONArray()
        eps.forEach {
            arr.put(JSONObject().put("id", it.id).put("s", it.season).put("n", it.number).put("t", it.title).put("u", it.url))
        }
        startActivity(
            Intent(this, DetailsActivity::class.java)
                .putExtra(DetailsActivity.EXTRA_MEDIA_ID, v.id)
                .putExtra(DetailsActivity.EXTRA_TITLE, v.name)
                .putExtra(DetailsActivity.EXTRA_URL, v.videoUrl)
                .putExtra(DetailsActivity.EXTRA_IMAGE, v.imageUrl)
                .putExtra(DetailsActivity.EXTRA_BACKDROP, v.backdropUrl)
                .putExtra(DetailsActivity.EXTRA_DESC, v.description)
                .putExtra(DetailsActivity.EXTRA_RATING, v.rating)
                .putExtra(DetailsActivity.EXTRA_YEAR, v.year)
                .putExtra(DetailsActivity.EXTRA_RUNTIME, v.runtime)
                .putExtra(DetailsActivity.EXTRA_CERT, v.certificate)
                .putExtra(DetailsActivity.EXTRA_GENRES, v.genres)
                .putExtra(DetailsActivity.EXTRA_CAST, v.cast)
                .putExtra(DetailsActivity.EXTRA_TRAILER, v.trailerUrl)
                .putExtra(DetailsActivity.EXTRA_SERIES, v.isSeries)
                .putExtra(DetailsActivity.EXTRA_EPISODES, arr.toString())
                .putExtra(DetailsActivity.EXTRA_ACCENT, TvPrefs.accent(this))
        )
    }

    private fun playHistory(h: HistoryItem) {
        // an episode of a series → open the series page so "next episode" and seasons work
        if (h.mediaId > 0) {
            vm.state.value.videos.firstOrNull { it.id == h.mediaId }?.let { openVideo(it); return }
        }
        if (h.live) TvLink.zapList = vm.state.value.favorites
        startActivity(playerIntent(this, h.name, h.url, h.live, h.imageUrl, startAt = h.positionMs))
    }
}
