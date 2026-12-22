package com.iptvsuite.tv

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.iptvsuite.core.Channel
import com.iptvsuite.core.DEFAULT_LIST
import com.iptvsuite.core.HistoryItem
import com.iptvsuite.core.TvSettings
import com.iptvsuite.core.VideoItem
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.iptvsuite.core.R as CoreR

private const val COLUMNS = 5

private enum class HomeTab(val label: String) { HOME("Home"), MOVIES("Movies"), SERIES("Web Series"), LIVE("Live TV") }

private data class HeroInfo(val title: String, val meta: String, val description: String, val imageUrl: String)

private fun VideoItem.hero() = HeroInfo(
    title = name,
    meta = listOfNotNull(if (isSeries) "SERIES" else null, rating.takeIf { it.isNotBlank() }?.let { "★ $it" }, year.takeIf { it.isNotBlank() }).joinToString("   •   "),
    description = description,
    imageUrl = backdropUrl.ifBlank { imageUrl },
)

private fun Channel.hero() = HeroInfo(
    title = name,
    meta = listOf("LIVE", group.replace(";", " · ")).filter { it.isNotBlank() }.joinToString("   •   "),
    description = "",
    imageUrl = "",
)

private fun HistoryItem.hero() = HeroInfo(
    title = name,
    meta = if (live) "LIVE" else "${(progress * 100).toInt()}% watched",
    description = "",
    imageUrl = if (live) "" else imageUrl,
)

private fun HistoryItem.asChannel() = Channel(name, imageUrl, url, "")

@Composable
fun HomeScreen(
    vm: HomeViewModel,
    onPlayChannel: (Channel) -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onPlayHistory: (HistoryItem) -> Unit,
) {
    val st by vm.state.collectAsState()
    val s = st.settings
    val accent = remember(s.accentColor) { parseAccent(s.accentColor) }
    var query by remember { mutableStateOf("") }
    var hero by remember { mutableStateOf<HeroInfo?>(null) }
    var tabChoice by remember { mutableStateOf(HomeTab.HOME) }

    val hasSeries = st.videos.any { it.isSeries }
    val tabs = remember(s.showMovies, s.showChannels, hasSeries) {
        buildList {
            add(HomeTab.HOME)
            if (s.showMovies) add(HomeTab.MOVIES)
            if (s.showMovies && hasSeries) add(HomeTab.SERIES)
            if (s.showChannels) add(HomeTab.LIVE)
        }
    }
    val tab = if (tabChoice in tabs) tabChoice else HomeTab.HOME
    val home = tab == HomeTab.HOME

    val videos = remember(st.videos, query, s.maxMovies) {
        st.videos
            .let { if (s.maxMovies > 0) it.take(s.maxMovies) else it }
            .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
    }
    val movieItems = remember(videos) { videos.filter { !it.isSeries } }
    val seriesItems = remember(videos) { videos.filter { it.isSeries } }
    val channels = remember(st.favorites, query, s.maxFavorites) {
        st.favorites
            .let { if (s.maxFavorites > 0) it.take(s.maxFavorites) else it }
            .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
    }
    val continueItems = remember(st.history, query) {
        st.history.filter {
            !it.live && it.durationMs > 0 && it.positionMs > 5_000 && it.progress < 0.95f &&
                (query.isBlank() || it.name.contains(query, ignoreCase = true))
        }.take(12)
    }
    val recentChannels = remember(st.history, query) {
        st.history.filter { it.live && (query.isBlank() || it.name.contains(query, ignoreCase = true)) }.take(10)
    }
    val lists = remember(channels) { channels.groupBy { it.listName } }

    val showContinue = home && s.showMovies && continueItems.isNotEmpty()
    val showMovies = s.showMovies && (tab == HomeTab.MOVIES || (home && (movieItems.isNotEmpty() || seriesItems.isEmpty())))
    val showSeries = s.showMovies && seriesItems.isNotEmpty() && (tab == HomeTab.SERIES || home)
    val showRecent = s.showChannels && recentChannels.isNotEmpty() && (home || tab == HomeTab.LIVE)
    val showLists = s.showChannels && (home || tab == HomeTab.LIVE)

    val firstSection = listOf(
        "continue" to showContinue,
        "movies" to (showMovies && movieItems.isNotEmpty()),
        "series" to showSeries,
        "recent" to showRecent,
        "lists" to (showLists && channels.isNotEmpty()),
    ).firstOrNull { it.second }?.first ?: ""
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(st.loaded) {
        if (st.loaded) {
            delay(250)
            runCatching { firstFocus.requestFocus() }
        }
    }

    val defaultHero = remember(st.videos, s.appTitle) {
        st.videos.firstOrNull()?.hero() ?: HeroInfo(s.appTitle, "Live TV  •  Movies  •  Web Series", "", "")
    }
    val shown = hero ?: defaultHero

    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.bgTop, Palette.bgBottom)))) {
        val compact = maxHeight < 480.dp   // phones / small screens: smaller cards, no hero text

        // background art follows the focused title
        Crossfade(targetState = shown.imageUrl, label = "heroBg") { url ->
            if (url.isNotBlank()) {
                AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, alpha = 0.5f, modifier = Modifier.fillMaxSize())
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to Palette.bgTop.copy(alpha = 0.92f),
                    0.65f to Palette.bgTop.copy(alpha = 0.35f),
                    1f to Color.Transparent,
                )
            )
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Palette.bgBottom)))

        Column(Modifier.fillMaxSize()) {
            TopBar(s, accent, tabs, tab, { tabChoice = it }, query) { query = it }

            when {
                !st.loaded && st.error == null -> CenterBox { CircularProgressIndicator(color = accent) }
                !st.loaded -> ErrorState(st.error.orEmpty(), accent, onRetry = { vm.refresh() })
                else -> {
                    if (!compact) HeroText(shown)
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 0.dp, bottom = 56.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (showContinue) {
                            item(key = "cont-h") { SectionHeader("Continue watching", continueItems.size, accent) }
                            item(key = "cont") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 14.dp)) {
                                    itemsIndexed(continueItems, key = { _, h -> h.url }) { i, h ->
                                        ContinueCard(h, accent, compact, if (firstSection == "continue" && i == 0) firstFocus else null, { hero = h.hero() }) { onPlayHistory(h) }
                                    }
                                }
                            }
                        }

                        if (showMovies) {
                            item(key = "movies-h") { SectionHeader(s.moviesTitle, movieItems.size, accent) }
                            item(key = "movies") {
                                if (movieItems.isEmpty()) {
                                    EmptyHint(
                                        if (query.isBlank()) "No movies yet" else "No movies match \"$query\"",
                                        if (query.isBlank()) "Add videos from the Smart TV Controller app." else "Try a different search.",
                                    )
                                } else {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 14.dp)) {
                                        itemsIndexed(movieItems, key = { _, m -> m.id }) { i, m ->
                                            PosterCard(m, compact, if (firstSection == "movies" && i == 0) firstFocus else null, { hero = m.hero() }) { onOpenVideo(m) }
                                        }
                                    }
                                }
                            }
                        }

                        if (showSeries) {
                            item(key = "series-h") { SectionHeader("Web Series", seriesItems.size, accent) }
                            item(key = "series") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 14.dp)) {
                                    itemsIndexed(seriesItems, key = { _, m -> m.id }) { i, m ->
                                        PosterCard(m, compact, if (firstSection == "series" && i == 0) firstFocus else null, { hero = m.hero() }) { onOpenVideo(m) }
                                    }
                                }
                            }
                        }

                        if (showRecent) {
                            item(key = "recent-h") { SectionHeader("Recently watched", recentChannels.size, accent) }
                            item(key = "recent") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 14.dp)) {
                                    itemsIndexed(recentChannels, key = { _, h -> h.url }) { i, h ->
                                        val ch = h.asChannel()
                                        ChannelCard(ch, 0, accent, Modifier.width(190.dp), if (firstSection == "recent" && i == 0) firstFocus else null, { hero = ch.hero() }) { onPlayHistory(h) }
                                    }
                                }
                            }
                        }

                        if (showLists) {
                            if (lists.isEmpty()) {
                                item(key = "ch-h") { SectionHeader(s.channelsTitle, 0, accent) }
                                item(key = "ch-empty") {
                                    EmptyHint(
                                        if (query.isBlank()) "No favourite channels yet" else "No channels match \"$query\"",
                                        if (query.isBlank()) "Mark channels as favourites in the Smart TV Controller app." else "Try a different search.",
                                    )
                                }
                            } else {
                                lists.entries.forEachIndexed { li, entry ->
                                    val listName = entry.key
                                    val title = if (listName == DEFAULT_LIST) s.channelsTitle else listName
                                    item(key = "lh-$listName") { SectionHeader(title, entry.value.size, accent) }
                                    val rows = entry.value.chunked(COLUMNS)
                                    itemsIndexed(rows, key = { ri, _ -> "l-$listName-$ri" }) { ri, row ->
                                        Row(
                                            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        ) {
                                            row.forEachIndexed { ci, ch ->
                                                ChannelCard(
                                                    ch, ri * COLUMNS + ci + 1, accent, Modifier.weight(1f),
                                                    if (firstSection == "lists" && li == 0 && ri == 0 && ci == 0) firstFocus else null,
                                                    { hero = ch.hero() },
                                                ) { onPlayChannel(ch) }
                                            }
                                            repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────── header ─────────────────────────

@Composable
private fun TopBar(
    s: TvSettings, accent: Color,
    tabs: List<HomeTab>, selected: HomeTab, onTab: (HomeTab) -> Unit,
    query: String, onQuery: (String) -> Unit,
) {
    // transparent header: logo + title, section tabs, search and clock; only a soft fade behind it
    Row(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Palette.bgTop.copy(alpha = 0.82f), Color.Transparent)))
            .padding(start = 48.dp, end = 48.dp, top = 12.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (s.logoUrl.isNotBlank()) {
            AsyncImage(
                model = s.logoUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)),
            )
        } else {
            Image(painter = painterResource(CoreR.drawable.pj_logo), contentDescription = "Logo", modifier = Modifier.size(46.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(
            s.appTitle, color = Palette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(150.dp),
        )
        Spacer(Modifier.width(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            tabs.forEach { t -> TabChip(t.label, t == selected, accent) { onTab(t) } }
        }
        Spacer(Modifier.weight(1f))
        SearchPill(query, onQuery, accent)
        if (s.showClock) {
            Spacer(Modifier.width(22.dp))
            Clock()
        }
    }
}

@Composable
private fun TabChip(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .clip(shape)
            .background(if (focused) Color.White.copy(alpha = 0.2f) else Color.Transparent)
            .border(if (focused) 2.dp else 0.dp, if (focused) Color.White.copy(alpha = 0.7f) else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            label,
            color = if (selected || focused) Color.White else Palette.textMuted,
            fontSize = 17.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
        Spacer(Modifier.height(4.dp))
        Box(Modifier.height(3.dp).width(if (selected) 24.dp else 0.dp).clip(RoundedCornerShape(2.dp)).background(accent))
    }
}

@Composable
private fun HeroText(h: HeroInfo) {
    Column(Modifier.padding(horizontal = 48.dp, vertical = 8.dp).fillMaxWidth(0.62f).height(128.dp)) {
        Text(h.title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (h.meta.isNotBlank()) {
            Text(h.meta, color = Palette.textMuted, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 2.dp))
        }
        if (h.description.isNotBlank()) {
            Text(
                h.description, color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp,
                maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun Clock() {
    val time by produceState("") {
        val fmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
        while (true) {
            value = fmt.format(Date())
            delay(15_000)
        }
    }
    Text(time, color = Palette.textMuted, fontSize = 18.sp, fontWeight = FontWeight.Medium)
}

/** Glass search field that grows when focused. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SearchPill(query: String, onChange: (String) -> Unit, accent: Color) {
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val shape = RoundedCornerShape(24.dp)
    val width by animateDpAsState(if (focused || query.isNotEmpty()) 340.dp else 210.dp, label = "searchWidth")
    Row(
        Modifier
            .width(width)
            .height(46.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = if (focused) 0.26f else 0.14f))
            .border(if (focused) 3.dp else 1.dp, if (focused) accent else Color.White.copy(alpha = 0.28f), shape)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(CoreR.drawable.ic_search), null, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
            cursorBrush = SolidColor(Color.White),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused }
                .onKeyEvent {
                    if (it.type == KeyEventType.KeyUp && (it.key == Key.DirectionCenter || it.key == Key.Enter)) {
                        keyboard?.show(); true
                    } else false
                },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text("Search", color = Color.White.copy(alpha = 0.6f), fontSize = 17.sp, maxLines = 1)
                    inner()
                }
            },
        )
    }
}

// ───────────────────────── sections ─────────────────────────

@Composable
private fun SectionHeader(title: String, count: Int, accent: Color) {
    Row(Modifier.padding(top = 12.dp, start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(5.dp).height(24.dp).clip(RoundedCornerShape(3.dp)).background(accent))
        Spacer(Modifier.width(12.dp))
        Text(title, color = Palette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(12.dp))
        Text(
            "$count", color = Palette.textMuted, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.12f)).padding(horizontal = 9.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun EmptyHint(title: String, subtitle: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .padding(24.dp)
    ) {
        Text(title, color = Palette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, color = Palette.textMuted, fontSize = 16.sp)
    }
}

@Composable
private fun CenterBox(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center, content = content)
}

@Composable
private fun ErrorState(message: String, accent: Color, onRetry: () -> Unit) {
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(200)
        runCatching { retryFocus.requestFocus() }
    }
    CenterBox {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Can't reach the server", color = Palette.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(message, color = Palette.textMuted, fontSize = 16.sp, textAlign = TextAlign.Center, modifier = Modifier.width(560.dp))
            Spacer(Modifier.height(24.dp))
            FocusCard(Modifier.width(200.dp).height(54.dp), RoundedCornerShape(27.dp), onRetry, retryFocus) {
                Box(Modifier.fillMaxSize().background(accent), contentAlignment = Alignment.Center) {
                    Text("Retry", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ───────────────────────── cards ─────────────────────────

@Composable
private fun PosterCard(item: VideoItem, compact: Boolean, focusRequester: FocusRequester?, onFocused: () -> Unit, onClick: () -> Unit) {
    FocusCard(Modifier.width(if (compact) 100.dp else 150.dp).height(if (compact) 150.dp else 225.dp), RoundedCornerShape(14.dp), onClick, focusRequester, onFocused) { focused ->
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.cardTop, Palette.cardBottom))))
        if (item.imageUrl.isNotBlank()) {
            AsyncImage(model = item.imageUrl, contentDescription = item.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Palette.scrim)))
        if (item.isSeries) {
            Text(
                "SERIES", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF7C4DFF)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (item.rating.isNotBlank()) {
            Text(
                "★ ${item.rating}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(6.dp))
                    .background(Color(0xAA000000)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Text(
            item.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
        )
    }
}

@Composable
private fun ContinueCard(h: HistoryItem, accent: Color, compact: Boolean, focusRequester: FocusRequester?, onFocused: () -> Unit, onClick: () -> Unit) {
    FocusCard(Modifier.width(if (compact) 180.dp else 250.dp).height(if (compact) 101.dp else 141.dp), RoundedCornerShape(14.dp), onClick, focusRequester, onFocused) { focused ->
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.cardTop, Palette.cardBottom))))
        if (h.imageUrl.isNotBlank()) {
            AsyncImage(model = h.imageUrl, contentDescription = h.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Palette.scrim)))
        if (focused) {
            Box(
                Modifier.align(Alignment.Center).size(48.dp).clip(CircleShape).background(accent.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(CoreR.drawable.ic_play), null, tint = Color.White, modifier = Modifier.size(28.dp)) }
        }
        Text(
            h.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, end = 10.dp, bottom = 12.dp),
        )
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.25f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(h.progress).background(accent))
        }
    }
}

/**
 * Channel card: glass surface, logo on a soft light plate (so dark and coloured logos both read),
 * channel number, live dot, and name + category underneath. Focus adds an accent ring and a play button.
 */
@Composable
private fun ChannelCard(
    ch: Channel, number: Int, accent: Color, modifier: Modifier,
    focusRequester: FocusRequester?, onFocused: () -> Unit, onClick: () -> Unit,
) {
    FocusCard(
        modifier.aspectRatio(1.3f), RoundedCornerShape(16.dp), onClick, focusRequester, onFocused,
        borderColor = accent,
    ) { focused ->
        Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = if (focused) 0.18f else 0.08f)))
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 10.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(11.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFFF6F8FF), Color(0xFFDCE4F5)))),
                    contentAlignment = Alignment.Center,
                ) {
                    if (ch.logoUrl.isNotBlank()) {
                        AsyncImage(
                            model = ch.logoUrl, contentDescription = ch.name, contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(10.dp),
                        )
                    } else {
                        Text(ch.name.take(1).uppercase(), color = Color(0xFF16306F), fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    if (focused) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(accent.copy(alpha = 0.94f)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(painterResource(CoreR.drawable.ic_play), null, tint = Color.White, modifier = Modifier.size(24.dp)) }
                    }
                }
                if (number > 0) {
                    Text(
                        "%02d".format(number), color = Color(0xFF16306F), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.TopStart).padding(5.dp).clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.85f)).padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                Box(
                    Modifier.align(Alignment.TopEnd).padding(8.dp).size(9.dp).clip(CircleShape).background(Color(0xFFE53935))
                )
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(ch.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = ch.groups.firstOrNull().orEmpty()
                Text(
                    if (sub.isNotBlank()) sub else "Live", color = Palette.textMuted, fontSize = 11.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
