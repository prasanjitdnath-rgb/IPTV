package com.iptvsuite.tv

import android.content.Intent
import android.database.sqlite.SQLiteException
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.iptvsuite.core.HistoryItem
import com.iptvsuite.core.LinkResolver
import com.iptvsuite.core.MediaSniffer
import com.iptvsuite.core.Playable
import com.iptvsuite.core.VideoLinks
import com.iptvsuite.core.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.iptvsuite.core.R as CoreR

/**
 * Full-screen player.
 *  OK / Play-Pause: play or pause        BACK: return (closes the options panel first)
 *  Movies/episodes: LEFT/RIGHT = 10 s (double-tap 5 min), CH+/CH− or Next/Prev = next/previous episode
 *  Live: LEFT/RIGHT or CH+/CH− = previous/next favourite channel
 *  UP or MENU: options — aspect ratio, audio language, subtitles, speed, sleep timer
 */
class PlayerActivity : ComponentActivity() {

    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_URL = "url"
        const val EXTRA_LIVE = "live"
        const val EXTRA_ACCENT = "accent"
        const val EXTRA_IMAGE = "image"
        const val EXTRA_RESTART = "restart"
        const val EXTRA_START_AT = "start_at"
        const val EXTRA_MEDIA_ID = "media_id"
        const val EXTRA_QUEUE = "queue"
        const val EXTRA_QUEUE_INDEX = "queue_index"
        const val EXTRA_TRAILER = "trailer"
        private const val TAG = "PlayerActivity"
        private const val SEEK_INTERVAL_MS = 5 * 60 * 1000L
        private const val FINE_SEEK_INTERVAL_MS = 10_000L
        private val DOUBLE_PRESS_TIMEOUT_MS = ViewConfiguration.getDoubleTapTimeout().toLong()
        private val speeds = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
        private val sleepSteps = listOf(0, 15, 30, 60, 90)
    }

    private var player: ExoPlayer? = null
    private lateinit var progressStore: PlaybackProgressStore

    // UI state
    private var title by mutableStateOf("")
    private var live by mutableStateOf(true)
    private var accent by mutableStateOf(DefaultAccent)
    private var playing by mutableStateOf(true)
    private var buffering by mutableStateOf(true)
    private var error by mutableStateOf<String?>(null)
    private var hudTick by mutableIntStateOf(0)
    private var tracksTick by mutableIntStateOf(0)
    private var panelOpen by mutableStateOf(false)
    private var panelMode by mutableStateOf("main")   // main | audio | text
    private var resizeIdx by mutableIntStateOf(0)
    private var speed by mutableFloatStateOf(1f)
    private var sleepMinutes by mutableIntStateOf(0)

    // media state
    private var videoUrl = ""
    private var imageUrl = ""
    private var mediaId = 0
    private var queue: List<QueueItem> = emptyList()
    private var queueIndex = 0
    private var resumePositionMs = 0L
    private var resumePending = false
    private var progressSaveJob: Job? = null
    private var resolveJob: Job? = null
    private lateinit var httpFactory: DefaultHttpDataSource.Factory
    private var sleepJob: Job? = null
    private val seekHandler = Handler(Looper.getMainLooper())
    private var pendingArrowDirection: Int? = null
    private val commitSingleArrowSeek = Runnable {
        pendingArrowDirection?.let { direction ->
            pendingArrowDirection = null
            seekBy(direction.toLong() * FINE_SEEK_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        if (url.isBlank()) {
            finish()
            return
        }
        progressStore = PlaybackProgressStore.getInstance(applicationContext)
        accent = parseAccent(intent.getStringExtra(EXTRA_ACCENT).orEmpty())
        mediaId = intent.getIntExtra(EXTRA_MEDIA_ID, 0)
        queue = parseQueue(intent.getStringExtra(EXTRA_QUEUE).orEmpty())
        queueIndex = intent.getIntExtra(EXTRA_QUEUE_INDEX, 0)

        httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("Mozilla/5.0 (Linux; Android 12; SmartTV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Safari/537.36")
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)

        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(httpFactory))
            .build()
        player = exo

        // admin-chosen default languages (used automatically when the file has that audio/subtitle)
        val aLang = TvPrefs.audioLang(this)
        val sLang = TvPrefs.subLang(this)
        if (aLang.isNotBlank() || sLang.isNotBlank()) {
            val b = exo.trackSelectionParameters.buildUpon()
            if (aLang.isNotBlank()) b.setPreferredAudioLanguage(aLang)
            if (sLang.isNotBlank()) b.setPreferredTextLanguage(sLang)
            exo.trackSelectionParameters = b.build()
        }

        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
                if (!live && playbackState == Player.STATE_READY && resumePending) {
                    if (resumePositionMs > 0 &&
                        (exo.duration <= 0 || resumePositionMs < exo.duration - 10_000)
                    ) {
                        exo.seekTo(resumePositionMs)
                    }
                    resumePending = false
                    exo.playWhenReady = true
                }
                if (playbackState == Player.STATE_ENDED && !live) onFinished()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                playing = playWhenReady
            }

            override fun onTracksChanged(tracks: Tracks) {
                tracksTick++
            }

            override fun onPlayerError(e: PlaybackException) {
                if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                    exo.seekToDefaultPosition()
                    exo.prepare()
                    return
                }
                error = "This stream isn't available right now."
            }
        })

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    panelOpen && panelMode != "main" -> panelMode = "main"
                    panelOpen -> panelOpen = false
                    else -> finish()
                }
            }
        })

        startMedia(
            intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            url,
            intent.getBooleanExtra(EXTRA_LIVE, true),
            intent.getStringExtra(EXTRA_IMAGE).orEmpty(),
            restart = intent.getBooleanExtra(EXTRA_RESTART, false),
            startAt = intent.getLongExtra(EXTRA_START_AT, 0L),
        )

        setContent { PlayerScreen(exo) }
    }

    private fun parseQueue(json: String): List<QueueItem> = try {
        val a = JSONArray(json)
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            QueueItem(o.optString("t"), o.optString("u")).takeIf { it.url.isNotBlank() }
        }
    } catch (e: Exception) {
        emptyList()
    }

    // ───────── media control ─────────

    private fun readSavedPosition(url: String): Long? = try {
        progressStore.getPosition(url)
    } catch (e: SQLiteException) {
        Log.e(TAG, "Could not read saved playback position", e)
        null
    }

    private fun startMedia(
        newTitle: String, url: String, isLive: Boolean, image: String,
        restart: Boolean = false, startAt: Long = 0L,
    ) {
        if (YouTube.isYouTube(url)) {
            // YouTube links play in the official embedded player, in their own screen
            flushPendingArrowSeek()
            if (!live && videoUrl.isNotBlank()) savePlaybackPosition()
            startActivity(
                playerIntent(
                    this, newTitle, url, isLive, image, startAt = startAt, restart = restart,
                    mediaId = mediaId, queue = queue, queueIndex = queueIndex,
                )
            )
            finish()
            return
        }
        val exo = player ?: return
        if (!live && videoUrl.isNotBlank() && videoUrl != url) savePlaybackPosition()
        flushPendingArrowSeek()
        videoUrl = url
        title = newTitle
        live = isLive
        imageUrl = image
        error = null
        buffering = true
        playing = true
        resumePending = !isLive
        resumePositionMs = if (isLive || restart) 0L else (readSavedPosition(url) ?: startAt)
        resolveJob?.cancel()
        if (!isLive && !VideoLinks.hasMediaExtension(url)) {
            // a web page, Facebook / Vimeo link or unknown link: find the real video first
            exo.stop()
            resolveJob = lifecycleScope.launch { resolveAndPlay(newTitle, url, image, restart, startAt) }
            hudTick++
            return
        }
        beginPlayback(exo, url, emptyMap(), isLive)
    }

    private fun beginPlayback(exo: ExoPlayer, playUrl: String, headers: Map<String, String>, isLive: Boolean) {
        httpFactory.setDefaultRequestProperties(headers)   // Referer / cookies some sites require
        exo.setMediaItem(MediaItem.fromUri(playUrl))
        exo.prepare()
        exo.playWhenReady = isLive
        if (isLive) recordHistory()   // channels appear under "Recently watched" right away
        hudTick++
    }

    /** Finds the real video behind a pasted link (page, Facebook, Vimeo, YouTube embed …) and plays it. */
    private suspend fun resolveAndPlay(newTitle: String, url: String, image: String, restart: Boolean, startAt: Long) {
        val r = withContext(Dispatchers.IO) { runCatching { LinkResolver.resolve(url) }.getOrNull() }
        val exo = player ?: return
        when (r) {
            is Playable.Direct -> beginPlayback(exo, r.url, r.headers, false)
            is Playable.YouTubeVideo -> {
                startActivity(
                    playerIntent(
                        this, newTitle, "https://www.youtube.com/watch?v=${r.id}", false, image,
                        startAt = startAt, restart = restart, mediaId = mediaId, queue = queue, queueIndex = queueIndex,
                    )
                )
                finish()
            }
            is Playable.Embed -> {
                startActivity(
                    Intent(this, EmbedActivity::class.java)
                        .putExtra(EmbedActivity.EXTRA_URL, r.url).putExtra(EmbedActivity.EXTRA_TITLE, newTitle)
                )
                finish()
            }
            is Playable.NeedsSniff -> {
                val hit = MediaSniffer.sniff(this, r.pageUrl)
                if (hit != null) {
                    beginPlayback(exo, hit.url, hit.headers, false)
                } else {
                    buffering = false
                    error = "Couldn't find a playable video on this page."
                }
            }
            null -> beginPlayback(exo, url, emptyMap(), false)   // could not analyse it: just try it as a file
        }
    }

    private fun zap(delta: Int) {
        val list = TvLink.zapList
        if (list.isEmpty()) return
        val cur = list.indexOfFirst { it.streamUrl == videoUrl }
        val next = list[if (cur < 0) 0 else (cur + delta + list.size) % list.size]
        startMedia(next.name, next.streamUrl, true, next.logoUrl)
    }

    /** Next / previous episode of a series. Returns false when there is none. */
    private fun stepQueue(delta: Int): Boolean {
        val i = queueIndex + delta
        if (i !in queue.indices) return false
        queueIndex = i
        startMedia(queue[i].title, queue[i].url, false, imageUrl)
        return true
    }

    private fun onFinished() {
        savePlaybackPositionOf(videoUrl, 0L)   // finished → next time starts from the beginning
        if (!stepQueue(1)) finish()
    }

    private fun seekBy(offsetMs: Long) {
        val p = player ?: return
        val target = (p.currentPosition + offsetMs).coerceAtLeast(0)
        val duration = p.duration
        p.seekTo(if (offsetMs > 0 && duration > 0) target.coerceAtMost(duration) else target)
    }

    private fun handleArrowSeek(direction: Int): Boolean {
        if (live) {
            zap(direction)
            return true
        }
        val pendingDirection = pendingArrowDirection
        if (pendingDirection == direction) {
            seekHandler.removeCallbacks(commitSingleArrowSeek)
            pendingArrowDirection = null
            seekBy(direction.toLong() * SEEK_INTERVAL_MS)
        } else {
            if (pendingDirection != null) {
                seekHandler.removeCallbacks(commitSingleArrowSeek)
                pendingArrowDirection = null
                seekBy(pendingDirection.toLong() * FINE_SEEK_INTERVAL_MS)
            }
            pendingArrowDirection = direction
            seekHandler.postDelayed(commitSingleArrowSeek, DOUBLE_PRESS_TIMEOUT_MS)
        }
        hudTick++
        return true
    }

    private fun flushPendingArrowSeek() {
        val direction = pendingArrowDirection ?: return
        seekHandler.removeCallbacks(commitSingleArrowSeek)
        pendingArrowDirection = null
        seekBy(direction.toLong() * FINE_SEEK_INTERVAL_MS)
    }

    // ───────── remote control keys ─────────

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (panelOpen) return super.dispatchKeyEvent(event)   // the options panel handles its own keys
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode != KeyEvent.KEYCODE_BACK) {
            if (
                event.repeatCount > 0 &&
                (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)
            ) {
                return true
            }
            if (event.repeatCount == 0 && handleKey(event.keyCode)) return true
            hudTick++
        }
        return super.dispatchKeyEvent(event)
    }

    private fun handleKey(code: Int): Boolean {
        val p = player ?: return false
        if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) {
            flushPendingArrowSeek()
        }
        return when (code) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> {
                if (error != null) {
                    error = null
                    startMedia(title, videoUrl, live, imageUrl)   // looks the video up again
                } else if (p.playWhenReady) p.pause() else p.play()
                hudTick++
                true
            }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { p.play(); hudTick++; true }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { p.pause(); hudTick++; true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> handleArrowSeek(1)
            KeyEvent.KEYCODE_DPAD_LEFT -> handleArrowSeek(-1)
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_MEDIA_NEXT -> {
                if (live) zap(1) else stepQueue(1); true
            }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                if (live) zap(-1) else stepQueue(-1); true
            }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (!live) p.seekTo(p.currentPosition + FINE_SEEK_INTERVAL_MS); hudTick++; true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { if (!live) p.seekTo((p.currentPosition - FINE_SEEK_INTERVAL_MS).coerceAtLeast(0)); hudTick++; true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MENU -> { panelMode = "main"; panelOpen = true; true }
            else -> false
        }
    }

    // ───────── audio / subtitle tracks ─────────

    private fun groupsOf(type: Int): List<Tracks.Group> =
        player?.currentTracks?.groups?.filter { it.type == type } ?: emptyList()

    private fun codecName(mime: String?): String = when {
        mime == null -> ""
        mime.contains("eac3") -> "E-AC3"
        mime.contains("ac3") -> "AC3"
        mime.contains("mp4a") || mime.contains("aac") -> "AAC"
        mime.contains("opus") -> "Opus"
        mime.contains("dts") -> "DTS"
        mime.contains("truehd") -> "TrueHD"
        mime.contains("mpeg") || mime.contains("mp3") -> "MP3"
        else -> ""
    }

    private fun groupLabel(g: Tracks.Group, index: Int, audio: Boolean): String {
        val f = g.getTrackFormat(0)
        val lang = f.language?.takeIf { it.isNotBlank() && it != "und" }
            ?.let { code -> Locale(code).displayLanguage.replaceFirstChar { it.uppercase() }.ifBlank { code } }
        val name = f.label ?: lang ?: "Track ${index + 1}"
        val extra = if (audio) listOf(codecName(f.sampleMimeType), if (f.channelCount > 2) "${f.channelCount} ch" else "").filter { it.isNotBlank() } else emptyList()
        val tail = (extra + if (!g.isSupported) listOf("not supported on this TV") else emptyList()).joinToString(" · ")
        return if (tail.isBlank()) name else "$name  ·  $tail"
    }

    private fun audioSummary(): String {
        val g = groupsOf(C.TRACK_TYPE_AUDIO)
        if (g.isEmpty()) return "Default"
        val i = g.indexOfFirst { it.isSelected }.coerceAtLeast(0)
        return groupLabel(g[i], i, true).substringBefore("  ·") + if (g.size > 1) "  (${g.size})" else ""
    }

    private fun textSummary(): String {
        val g = groupsOf(C.TRACK_TYPE_TEXT)
        if (g.isEmpty()) return "None available"
        val off = player?.trackSelectionParameters?.disabledTrackTypes?.contains(C.TRACK_TYPE_TEXT) == true
        val i = g.indexOfFirst { it.isSelected }
        return if (off || i < 0) "Off  (${g.size})" else groupLabel(g[i], i, false).substringBefore("  ·")
    }

    private fun selectAudio(g: Tracks.Group) {
        val p = player ?: return
        if (!g.isSupported) return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, 0)).build()
        tracksTick++
    }

    /** null = subtitles off. */
    private fun selectText(g: Tracks.Group?) {
        val p = player ?: return
        val b = p.trackSelectionParameters.buildUpon()
        if (g == null) {
            b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else if (g.isSupported) {
            b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, 0))
        }
        p.trackSelectionParameters = b.build()
        tracksTick++
    }

    private fun cycleSpeed() {
        val p = player ?: return
        speed = speeds[(speeds.indexOf(speed).coerceAtLeast(0) + 1) % speeds.size]
        p.setPlaybackSpeed(speed)
    }

    private fun cycleSleep() {
        sleepMinutes = sleepSteps[(sleepSteps.indexOf(sleepMinutes).coerceAtLeast(0) + 1) % sleepSteps.size]
        sleepJob?.cancel()
        sleepJob = null
        if (sleepMinutes > 0) {
            val minutes = sleepMinutes
            sleepJob = lifecycleScope.launch {
                delay(minutes * 60_000L)
                finish()
            }
        }
    }

    // ───────── history + progress (stored on this TV only) ─────────

    private fun recordHistory() {
        val p = player
        if (videoUrl.isBlank()) return
        LocalHistory.upsert(
            applicationContext,
            HistoryItem(
                url = videoUrl, name = title, imageUrl = imageUrl, live = live,
                positionMs = if (live) 0L else (p?.currentPosition ?: 0L).coerceAtLeast(0L),
                durationMs = if (live) 0L else (p?.duration ?: 0L).coerceAtLeast(0L),
                mediaId = mediaId,
            )
        )
    }

    override fun onStart() {
        super.onStart()
        progressSaveJob = lifecycleScope.launch {
            while (isActive) {
                delay(5_000)
                if (!live) {
                    savePlaybackPositionOnIoThread()
                    recordHistory()
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        flushPendingArrowSeek()
        progressSaveJob?.cancel(); progressSaveJob = null
        player?.pause()
        if (!live) {
            savePlaybackPosition()
            recordHistory()
        }
    }

    override fun onDestroy() {
        seekHandler.removeCallbacks(commitSingleArrowSeek)
        sleepJob?.cancel()
        player?.release()
        player = null
        super.onDestroy()
    }

    private suspend fun savePlaybackPositionOnIoThread() {
        val position = player?.currentPosition ?: return
        if (position <= 0) return
        val url = videoUrl
        withContext(Dispatchers.IO) {
            try {
                progressStore.savePosition(url, position)
            } catch (e: SQLiteException) {
                Log.e(TAG, "Could not save playback position", e)
            }
        }
    }

    private fun savePlaybackPosition() {
        if (live) return
        val position = player?.currentPosition ?: return
        savePlaybackPositionOf(videoUrl, position)
    }

    private fun savePlaybackPositionOf(url: String, position: Long) {
        try {
            if (position > 0) progressStore.savePosition(url, position)
            else progressStore.savePositionOrClear(url)
        } catch (e: SQLiteException) {
            Log.e(TAG, "Could not save playback position", e)
        }
    }

    // ───────── UI ─────────

    @Composable
    private fun PlayerScreen(exo: ExoPlayer) {
        var hudVisible by remember { mutableStateOf(true) }
        var position by remember { mutableLongStateOf(0L) }
        var duration by remember { mutableLongStateOf(0L) }
        val resizeModes = remember {
            listOf(AspectRatioFrameLayout.RESIZE_MODE_FIT, AspectRatioFrameLayout.RESIZE_MODE_FILL, AspectRatioFrameLayout.RESIZE_MODE_ZOOM)
        }

        LaunchedEffect(hudTick, playing, error, panelOpen) {
            hudVisible = true
            if (playing && error == null && !panelOpen) {
                delay(3500)
                hudVisible = false
            }
        }
        LaunchedEffect(hudVisible) {
            while (hudVisible && !live) {
                position = exo.currentPosition
                duration = exo.duration.coerceAtLeast(0L)
                delay(500)
            }
        }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        keepScreenOn = true
                        isFocusable = false
                        this.player = exo
                    }
                },
                update = { it.resizeMode = resizeModes[resizeIdx % resizeModes.size] },
            )

            AnimatedVisibility(
                visible = hudVisible, enter = fadeIn(), exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopStart),
            ) {
                val tt = tracksTick
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent)))
                        .padding(horizontal = 48.dp, vertical = 26.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(painter = painterResource(CoreR.drawable.pj_logo), contentDescription = null, modifier = Modifier.size(38.dp))
                    Spacer(Modifier.weight(1f))
                    if (live && tt >= 0) {
                        val q = qualityLabel()
                        if (q.isNotBlank()) InfoChip(q)
                        InfoChip("Audio: ${audioSummary()}")
                        InfoChip(if (subtitlesOn()) "Subtitles: On" else "Subtitles: Off")
                        Spacer(Modifier.width(16.dp))
                    }
                    PlayerClock()
                }
            }

            if (buffering && error == null) {
                CircularProgressIndicator(Modifier.align(Alignment.Center).size(60.dp), color = Color.White)
            }
            if (!playing && error == null && !buffering && !panelOpen) {
                Box(
                    Modifier.align(Alignment.Center).size(96.dp).clip(CircleShape).background(Color(0x99000000)),
                    contentAlignment = Alignment.Center,
                ) { Icon(painterResource(CoreR.drawable.ic_play), null, tint = Color.White, modifier = Modifier.size(58.dp)) }
            }
            error?.let { msg ->
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xE6101A3A))
                        .padding(horizontal = 40.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(msg, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    Text("Press OK to retry  •  BACK to return", color = Color(0xFF9FB0D9), fontSize = 16.sp)
                }
            }

            AnimatedVisibility(
                visible = hudVisible && !panelOpen, enter = fadeIn(), exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomStart),
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 48.dp, vertical = 28.dp)) {
                    if (live) ChannelSwitcher()
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xD9091029))
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (live) {
                                Row(
                                    Modifier.clip(RoundedCornerShape(6.dp)).background(Color(0xFFE53935)).padding(horizontal = 10.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White))
                                    Spacer(Modifier.width(6.dp))
                                    Text("LIVE", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                                Spacer(Modifier.width(14.dp))
                            }
                            Text(
                                title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                            )
                            if (!live && duration > 0) {
                                Text("${formatTime(position)} / ${formatTime(duration)}", color = Color(0xFFD5E0FF), fontSize = 16.sp)
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.22f))) {
                            val frac = if (live) 1f else if (duration > 0) (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f
                            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(if (live) Color(0xFFE53935) else accent))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            KeyChip("OK", if (playing) "Pause" else "Play")
                            if (live) KeyChip("◀ ▶", "Channels") else KeyChip("◀ ▶", "Seek 10 s")
                            if (!live && queue.size > 1) KeyChip("CH+ / CH−", "Episodes")
                            KeyChip("▲", "Audio · Subtitles · Options")
                            KeyChip("BACK", "Exit")
                        }
                    }
                }
            }

            if (panelOpen) OptionsPanel(Modifier.align(Alignment.CenterEnd))
        }
    }

    @Composable
    private fun InfoChip(text: String) {
        Text(
            text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(8.dp))
                .background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }

    @Composable
    private fun KeyChip(key: String, label: String) {
        Row(
            Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.1f)).padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                key, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.22f)).padding(horizontal = 6.dp, vertical = 1.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(label, color = Color(0xFFB8C6EE), fontSize = 13.sp, maxLines = 1)
        }
    }

    /** Current channel + the next two, like a mini channel guide. */
    @Composable
    private fun ChannelSwitcher() {
        val list = TvLink.zapList
        if (list.size < 2) return
        val cur = list.indexOfFirst { it.streamUrl == videoUrl }.coerceAtLeast(0)
        Column(Modifier.width(300.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (k in 0..2) {
                val i = (cur + k) % list.size
                if (k > 0 && i == cur) break
                val ch = list[i]
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (k == 0) Color(0xE6101A3A) else Color(0x99000000)).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(3.dp).height(22.dp).clip(RoundedCornerShape(2.dp)).background(if (k == 0) accent else Color.Transparent))
                    Spacer(Modifier.width(8.dp))
                    Text("CH ${"%02d".format(i + 1)}", color = Color(0xFF9FB0D9), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Text(ch.name, color = Color.White, fontSize = 15.sp, fontWeight = if (k == 0) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (k == 1) {
                        Spacer(Modifier.weight(1f))
                        Text("NEXT", color = Color(0xFF9FB0D9), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    private fun qualityLabel(): String {
        val h = player?.videoFormat?.height ?: 0
        return when {
            h >= 2160 -> "4K UHD"
            h >= 1080 -> "FHD 1080p"
            h >= 720 -> "HD 720p"
            h > 0 -> "${h}p"
            else -> ""
        }
    }

    private fun subtitlesOn(): Boolean {
        val g = groupsOf(C.TRACK_TYPE_TEXT)
        if (g.isEmpty()) return false
        val off = player?.trackSelectionParameters?.disabledTrackTypes?.contains(C.TRACK_TYPE_TEXT) == true
        return !off && g.any { it.isSelected }
    }

    @Composable
    private fun PlayerClock() {
        val time by produceState("") {
            val fmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
            while (true) {
                value = fmt.format(Date())
                delay(15_000)
            }
        }
        Text(time, color = Color(0xFFD5E0FF), fontSize = 20.sp, fontWeight = FontWeight.Medium)
    }

    @Composable
    private fun OptionsPanel(modifier: Modifier) {
        val mode = panelMode
        val first = remember(mode) { FocusRequester() }
        LaunchedEffect(mode) {
            delay(120)
            runCatching { first.requestFocus() }
        }
        val tt = tracksTick   // re-read labels when tracks change
        val aspectNames = listOf("Fit", "Stretch", "Zoom")
        Column(
            modifier
                .padding(end = 48.dp)
                .width(440.dp)
                .heightIn(max = 460.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xF0101A3A))
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (mode) {
                "audio" -> {
                    Text("Audio language", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    val groups = groupsOf(C.TRACK_TYPE_AUDIO)
                    if (groups.isEmpty()) PanelRow("Default audio", "", first) { panelMode = "main" }
                    groups.forEachIndexed { i, g ->
                        PanelRow((if (g.isSelected && tt >= 0) "✓  " else "") + groupLabel(g, i, true), "", if (i == 0) first else null) {
                            selectAudio(g); panelMode = "main"
                        }
                    }
                    PanelRow("Back", "", null) { panelMode = "main" }
                }
                "text" -> {
                    Text("Subtitles", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    val groups = groupsOf(C.TRACK_TYPE_TEXT)
                    val off = player?.trackSelectionParameters?.disabledTrackTypes?.contains(C.TRACK_TYPE_TEXT) == true || groups.none { it.isSelected }
                    PanelRow((if (off && tt >= 0) "✓  " else "") + "Off", "", first) { selectText(null); panelMode = "main" }
                    groups.forEachIndexed { i, g ->
                        PanelRow((if (!off && g.isSelected) "✓  " else "") + groupLabel(g, i, false), "", null) {
                            selectText(g); panelMode = "main"
                        }
                    }
                    PanelRow("Back", "", null) { panelMode = "main" }
                }
                else -> {
                    Text("Options", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    PanelRow("Audio language", if (tt >= 0) audioSummary() else "", first) { panelMode = "audio" }
                    PanelRow("Subtitles", if (tt >= 0) textSummary() else "", null) { panelMode = "text" }
                    PanelRow("Aspect ratio", aspectNames[resizeIdx % 3], null) { resizeIdx = (resizeIdx + 1) % 3 }
                    if (!live) PanelRow("Speed", "${speed}x", null) { cycleSpeed() }
                    PanelRow("Sleep timer", if (sleepMinutes == 0) "Off" else "$sleepMinutes min", null) { cycleSleep() }
                    PanelRow("Close", "", null) { panelOpen = false }
                }
            }
        }
    }

    @Composable
    private fun PanelRow(label: String, value: String, focusRequester: FocusRequester?, onClick: () -> Unit) {
        var focused by remember { mutableStateOf(false) }
        val base = if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier
        Row(
            base
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(if (focused) accent else Color(0x33FFFFFF))
                .onFocusChanged { focused = it.isFocused }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (value.isNotBlank()) {
                Spacer(Modifier.width(12.dp))
                Text(value, color = Color.White.copy(alpha = 0.85f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    private fun formatTime(ms: Long): String {
        val total = ms / 1000
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}
