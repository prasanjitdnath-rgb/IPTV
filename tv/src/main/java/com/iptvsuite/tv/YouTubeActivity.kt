package com.iptvsuite.tv

import android.database.sqlite.SQLiteException
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.iptvsuite.core.HistoryItem
import com.iptvsuite.core.YouTube
import com.iptvsuite.core.YouTubeWebPlayer
import kotlinx.coroutines.delay
import org.json.JSONArray
import com.iptvsuite.core.R as CoreR

/**
 * Plays YouTube links with YouTube's official embedded player.
 *  OK = play / pause · ◀ ▶ = 10 s (live: previous / next channel) · CH+/CH− = next / previous episode · BACK = return
 */
class YouTubeActivity : ComponentActivity() {

    private lateinit var web: YouTubeWebPlayer
    private lateinit var progressStore: PlaybackProgressStore

    private var title by mutableStateOf("")
    private var accent by mutableStateOf(DefaultAccent)
    private var playing by mutableStateOf(false)
    private var buffering by mutableStateOf(true)
    private var error by mutableStateOf<String?>(null)
    private var position by mutableFloatStateOf(0f)
    private var duration by mutableFloatStateOf(0f)
    private var hudTick by mutableIntStateOf(0)

    private var live by mutableStateOf(false)
    private var videoUrl = ""
    private var videoId = ""
    private var imageUrl = ""
    private var mediaId = 0
    private var queue: List<QueueItem> = emptyList()
    private var queueIndex = 0
    private var ticks = 0
    private var noHistory = false   // trailers are not added to Continue watching

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val url = intent.getStringExtra(PlayerActivity.EXTRA_URL).orEmpty()
        if (YouTube.extractId(url) == null) {
            finish()
            return
        }
        progressStore = PlaybackProgressStore.getInstance(applicationContext)
        accent = parseAccent(intent.getStringExtra(PlayerActivity.EXTRA_ACCENT).orEmpty())
        mediaId = intent.getIntExtra(PlayerActivity.EXTRA_MEDIA_ID, 0)
        noHistory = intent.getBooleanExtra(PlayerActivity.EXTRA_TRAILER, false)
        queueIndex = intent.getIntExtra(PlayerActivity.EXTRA_QUEUE_INDEX, 0)
        queue = try {
            val a = JSONArray(intent.getStringExtra(PlayerActivity.EXTRA_QUEUE).orEmpty())
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                QueueItem(o.optString("t"), o.optString("u")).takeIf { it.url.isNotBlank() }
            }
        } catch (e: Exception) {
            emptyList()
        }

        web = YouTubeWebPlayer(this, false, object : YouTubeWebPlayer.Listener {
            override fun onState(state: Int) {
                when (state) {
                    1 -> { playing = true; buffering = false; error = null }
                    2 -> { playing = false; buffering = false }
                    3, -1, 5 -> buffering = true
                    0 -> onEnded()
                }
                hudTick++
            }

            override fun onTime(positionSec: Float, durationSec: Float) {
                position = positionSec
                duration = durationSec
                // saved every ~5 s while playing a normal (non-live) video
                if (!live && playing && ++ticks % 5 == 0) saveProgress()
            }

            override fun onError(code: Int) {
                error = YouTube.errorMessage(code)
                buffering = false
            }
        })
        web.view.isFocusable = false
        web.view.isFocusableInTouchMode = false

        loadItem(
            intent.getStringExtra(PlayerActivity.EXTRA_TITLE).orEmpty(), url,
            intent.getBooleanExtra(PlayerActivity.EXTRA_LIVE, false),
            intent.getStringExtra(PlayerActivity.EXTRA_IMAGE).orEmpty(),
            restart = intent.getBooleanExtra(PlayerActivity.EXTRA_RESTART, false),
            startAtMs = intent.getLongExtra(PlayerActivity.EXTRA_START_AT, 0L),
        )

        // WebView video must not be wrapped in Compose layers (that gives a black picture on some TVs),
        // so the WebView sits directly in the window and Compose only draws the overlay on top.
        val root = FrameLayout(this).apply { setBackgroundColor(android.graphics.Color.BLACK) }
        root.addView(web.view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(
            ComposeView(this).apply { setContent { Screen() } },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        setContentView(root)
    }

    private fun loadItem(newTitle: String, url: String, isLive: Boolean, image: String, restart: Boolean = false, startAtMs: Long = 0L) {
        val id = YouTube.extractId(url) ?: return
        if (!live && videoUrl.isNotBlank() && videoUrl != url) saveProgress()
        videoUrl = url
        videoId = id
        title = newTitle
        live = isLive
        imageUrl = image.ifBlank { YouTube.thumbnail(id) }
        error = null
        buffering = true
        playing = false
        position = 0f
        duration = 0f
        val savedMs = if (isLive || restart) 0L else (readSaved(url) ?: startAtMs)
        web.load(id, (savedMs / 1000).toInt().let { if (it < 5) 0 else it })
        if (isLive) record()
    }

    /** Opens another item: YouTube links stay in this screen, anything else goes to the normal player. */
    private fun openItem(newTitle: String, url: String, isLive: Boolean, image: String, newQueueIndex: Int = queueIndex) {
        if (YouTube.isYouTube(url)) {
            queueIndex = newQueueIndex
            loadItem(newTitle, url, isLive, image)
        } else {
            startActivity(playerIntent(this, newTitle, url, isLive, image, mediaId = mediaId, queue = queue, queueIndex = newQueueIndex))
            finish()
        }
    }

    private fun stepQueue(delta: Int): Boolean {
        val i = queueIndex + delta
        if (i !in queue.indices) return false
        openItem(queue[i].title, queue[i].url, false, imageUrl, i)
        return true
    }

    private fun zap(delta: Int) {
        val list = TvLink.zapList
        if (list.isEmpty()) return
        val cur = list.indexOfFirst { it.streamUrl == videoUrl }
        val next = list[if (cur < 0) 0 else (cur + delta + list.size) % list.size]
        openItem(next.name, next.streamUrl, true, next.logoUrl)
    }

    private fun onEnded() {
        try { progressStore.savePositionOrClear(videoUrl) } catch (e: SQLiteException) { Log.e("YouTubeActivity", "progress", e) }
        if (!stepQueue(1)) finish()
    }

    // ───────── progress + history (on this TV only) ─────────

    private fun readSaved(url: String): Long? = try {
        progressStore.getPosition(url)
    } catch (e: SQLiteException) {
        null
    }

    private fun saveProgress() {
        if (noHistory || live || position <= 0f) return
        try { progressStore.savePosition(videoUrl, (position * 1000).toLong()) } catch (e: SQLiteException) { Log.e("YouTubeActivity", "progress", e) }
        record()
    }

    private fun record() {
        if (noHistory || videoUrl.isBlank()) return
        LocalHistory.upsert(
            applicationContext,
            HistoryItem(
                url = videoUrl, name = title, imageUrl = imageUrl, live = live,
                positionMs = if (live) 0L else (position * 1000).toLong(),
                durationMs = if (live) 0L else (duration * 1000).toLong(),
                mediaId = mediaId,
            )
        )
    }

    // ───────── remote ─────────

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode != KeyEvent.KEYCODE_BACK) {
            val handled = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> {
                    if (error != null) { error = null; loadItem(title, videoUrl, live, imageUrl) }
                    else if (playing) web.pause() else web.play()
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY -> { web.play(); true }
                KeyEvent.KEYCODE_MEDIA_PAUSE -> { web.pause(); true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { if (live) zap(1) else web.seekBy(10f); true }
                KeyEvent.KEYCODE_DPAD_LEFT -> { if (live) zap(-1) else web.seekBy(-10f); true }
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (!live) web.seekBy(10f); true }
                KeyEvent.KEYCODE_MEDIA_REWIND -> { if (!live) web.seekBy(-10f); true }
                KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_MEDIA_NEXT -> { if (live) zap(1) else stepQueue(1); true }
                KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { if (live) zap(-1) else stepQueue(-1); true }
                else -> false
            }
            hudTick++
            if (handled) return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStop() {
        super.onStop()
        if (::web.isInitialized) web.pause()
        saveProgress()
    }

    override fun onDestroy() {
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }

    // ───────── UI ─────────

    @Composable
    private fun Screen() {
        var hudVisible by remember { mutableStateOf(true) }
        LaunchedEffect(hudTick, playing, error) {
            hudVisible = true
            if (playing && error == null) {
                delay(3500)
                hudVisible = false
            }
        }
        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(visible = hudVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopStart)) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                        .padding(horizontal = 48.dp, vertical = 28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFFFF0033)).padding(horizontal = 10.dp, vertical = 3.dp)) {
                        Text(if (live) "YOUTUBE LIVE" else "YOUTUBE", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(14.dp))
                    Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (buffering && error == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center).size(60.dp), color = Color.White)
            }
            if (!playing && !buffering && error == null) {
                Box(
                    Modifier.align(Alignment.Center).size(96.dp).clip(CircleShape).background(Color(0x99000000)),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(CoreR.drawable.ic_play), null, tint = Color.White, modifier = Modifier.size(58.dp)) }
            }
            error?.let { msg ->
                Column(
                    Modifier.align(Alignment.Center).clip(RoundedCornerShape(18.dp)).background(Color(0xE6101A3A))
                        .padding(horizontal = 40.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(msg, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    Text("Press OK to retry  •  BACK to return", color = Color(0xFF9FB0D9), fontSize = 16.sp)
                }
            }

            AnimatedVisibility(visible = hudVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomStart)) {
                Column(
                    Modifier.fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))))
                        .padding(horizontal = 48.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!live && duration > 0f) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(fmt(position), color = Color.White, fontSize = 15.sp)
                            Spacer(Modifier.width(14.dp))
                            Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.25f))) {
                                Box(Modifier.fillMaxWidth((position / duration).coerceIn(0f, 1f)).fillMaxHeight().background(accent))
                            }
                            Spacer(Modifier.width(14.dp))
                            Text(fmt(duration), color = Color.White, fontSize = 15.sp)
                        }
                    }
                    Text(
                        if (live) "OK  Play / Pause     ◀ ▶  Change channel     BACK  Return"
                        else "OK  Play / Pause     ◀ ▶  10 s     BACK  Return",
                        color = Color(0xFFB8C6EE), fontSize = 15.sp,
                    )
                }
            }
        }
    }

    private fun fmt(sec: Float): String {
        val t = sec.toLong()
        val h = t / 3600
        val m = (t % 3600) / 60
        val s = t % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}
