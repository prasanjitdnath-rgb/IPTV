package com.iptvsuite.tv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.iptvsuite.core.Channel
import com.iptvsuite.core.YouTube
import kotlinx.coroutines.delay

/**
 * Multi-View: watch 2–4 live channels side by side. The focused tile has the sound;
 * OK expands a tile to full screen (and back); BACK leaves.
 */
class MultiViewActivity : ComponentActivity() {

    private val players = mutableListOf<ExoPlayer>()
    private val candidates: List<Channel> = TvLink.zapList.filter { !YouTube.isYouTube(it.streamUrl) }
    private var chosen by mutableStateOf<List<Channel>>(emptyList())
    private var playing by mutableStateOf(false)
    private var expanded by mutableStateOf<Int?>(null)
    private val errors = mutableStateMapOf<Int, Boolean>()
    private var accent by mutableStateOf(DefaultAccent)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        accent = parseAccent(TvPrefs.accent(this))

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (expanded != null) collapse() else finish()
            }
        })

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = accent, background = Palette.bgTop, surface = Palette.bgTop)) {
                if (playing) Grid() else Picker()
            }
        }
    }

    // ───────── playback ─────────

    private fun start(list: List<Channel>) {
        val http = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("Mozilla/5.0 (Linux; Android 12; SmartTV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Safari/537.36")
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
        list.forEachIndexed { i, ch ->
            val exo = ExoPlayer.Builder(this)
                .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(http))
                .build()
            // several streams at once: keep each one modest so the TV can cope
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon().setMaxVideoSize(960, 540).build()
            exo.volume = if (i == 0) 1f else 0f
            exo.addListener(object : Player.Listener {
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    errors[i] = true
                }
            })
            exo.setMediaItem(MediaItem.fromUri(ch.streamUrl))
            exo.prepare()
            exo.playWhenReady = true
            players.add(exo)
        }
        chosen = list
        playing = true
    }

    private fun setActive(i: Int) {
        players.forEachIndexed { j, p -> p.volume = if (j == i) 1f else 0f }
    }

    private fun toggleExpand(i: Int) {
        if (expanded == null) {
            expanded = i
            players.forEachIndexed { j, p -> if (j != i) p.pause() }
            setActive(i)
        } else {
            collapse()
        }
    }

    private fun collapse() {
        expanded = null
        players.forEach { it.play() }
    }

    override fun onStop() {
        super.onStop()
        players.forEach { it.pause() }
    }

    override fun onStart() {
        super.onStart()
        if (playing) players.forEachIndexed { j, p -> if (expanded == null || expanded == j) p.play() }
    }

    override fun onDestroy() {
        players.forEach { it.release() }
        players.clear()
        super.onDestroy()
    }

    // ───────── channel picker ─────────

    @Composable
    private fun Picker() {
        val selected = remember { mutableStateListOf<Channel>() }
        val first = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            delay(250)
            runCatching { first.requestFocus() }
        }
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.bgTop, Palette.bgBottom)))
                .padding(horizontal = 48.dp, vertical = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Multi-View", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        "Choose 2 to 4 channels. They play side by side — the highlighted one has the sound.",
                        color = Palette.textMuted, fontSize = 16.sp,
                    )
                }
                val ready = selected.size >= 2
                FocusCard(
                    Modifier.height(48.dp).width(240.dp), RoundedCornerShape(24.dp),
                    { if (ready) start(selected.toList()) },
                ) {
                    Box(
                        Modifier.fillMaxSize().background(if (ready) accent else Color.White.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (ready) "▶  Start  (${selected.size})" else "Pick ${2 - selected.size} more",
                            color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (candidates.size < 2) {
                Text(
                    "You need at least two favourite channels. Add some in the Smart TV Controller app.",
                    color = Palette.textMuted, fontSize = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 60.dp),
                )
            } else {
                val cols = 5
                LazyColumn(contentPadding = PaddingValues(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(candidates.chunked(cols), key = { i, _ -> "pick-$i" }) { ri, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            row.forEachIndexed { ci, ch ->
                                val idx = selected.indexOfFirst { it.streamUrl == ch.streamUrl }
                                Box(Modifier.weight(1f)) {
                                    ChannelCard(ch, 0, accent, Modifier.fillMaxWidth(), if (ri == 0 && ci == 0) first else null, {}) {
                                        if (idx >= 0) selected.removeAt(idx) else if (selected.size < 4) selected.add(ch)
                                    }
                                    if (idx >= 0) {
                                        Box(
                                            Modifier.align(Alignment.TopEnd).padding(10.dp).size(30.dp).clip(CircleShape).background(accent),
                                            contentAlignment = Alignment.Center,
                                        ) { Text("${idx + 1}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                                    }
                                }
                            }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }

    // ───────── the grid ─────────

    @Composable
    private fun Grid() {
        val first = remember { FocusRequester() }
        val exp = expanded
        LaunchedEffect(exp) {
            delay(200)
            runCatching { first.requestFocus() }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (exp != null) {
                Tile(exp, Modifier.fillMaxSize().padding(6.dp), first)
            } else {
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    chosen.indices.toList().chunked(2).forEach { rowIdx ->
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowIdx.forEach { i -> Tile(i, Modifier.weight(1f).fillMaxHeight(), if (i == 0) first else null) }
                        }
                    }
                }
            }
            Text(
                "◀ ▶ ▲ ▼  Move      OK  ${if (exp == null) "Full screen" else "Back to grid"}      BACK  ${if (exp == null) "Exit" else "Grid"}",
                color = Color(0xFFB8C6EE), fontSize = 13.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)).padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }

    @Composable
    private fun Tile(i: Int, modifier: Modifier, focusRequester: FocusRequester?) {
        var focused by remember { mutableStateOf(false) }
        val ch = chosen[i]
        val shape = RoundedCornerShape(12.dp)
        val base = if (focusRequester != null) modifier.focusRequester(focusRequester) else modifier
        Box(
            base
                .clip(shape)
                .border(if (focused) 3.dp else 1.dp, if (focused) Color(0xFFE53935) else Color(0x33FFFFFF), shape)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) setActive(i)
                }
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { toggleExpand(i) }
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        isFocusable = false
                        player = players[i]
                    }
                },
            )
            if (errors[i] == true) {
                Text("Channel unavailable", color = Color.White, fontSize = 16.sp, modifier = Modifier.align(Alignment.Center))
            }
            Row(
                Modifier.align(Alignment.BottomStart).padding(10.dp).clip(RoundedCornerShape(8.dp))
                    .background(Color(0xAA000000)).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFE53935)))
                Spacer(Modifier.width(6.dp))
                Text(ch.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (focused) {
                Text(
                    "🔊 Audio active", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFE53935)).padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }
    }
}
