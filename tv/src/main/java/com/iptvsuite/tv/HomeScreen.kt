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

private val LiveRed = Color(0xFFE53935)

private enum class Section(val label: String, val icon: Int) {
    HOME("Home", CoreR.drawable.ic_home),
    LIVE("Live TV", CoreR.drawable.ic_tv),
    MOVIES("Movies", CoreR.drawable.ic_play),
    SERIES("Web Series", CoreR.drawable.ic_list),
}

private data class HeroInfo(
    val title: String,
    val meta: String,
    val description: String,
    val imageUrl: String,
    val badge: String? = null,
    val primary: String = "",
    val onPrimary: () -> Unit = {},
    val secondary: String? = null,
    val onSecondary: () -> Unit = {},
)

private fun metaOf(v: VideoItem) = listOfNotNull(
    if (v.isSeries) "SERIES" else null,
    v.rating.takeIf { it.isNotBlank() }?.let { "★ $it" },
    v.year.takeIf { it.isNotBlank() },
    v.runtime.takeIf { it.isNotBlank() },
    v.certificate.takeIf { it.isNotBlank() },
).joinToString("   •   ")

private fun HistoryItem.asChannel() = Channel(name, imageUrl, url, "")

@Composable
fun HomeScreen(
    vm: HomeViewModel,
    onPlayChannel: (Channel) -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onPlayHistory: (HistoryItem) -> Unit,
    onMultiView: () -> Unit,
) {
    val st by vm.state.collectAsState()
    val s = st.settings
    val accent = remember(s.accentColor) { parseAccent(s.accentColor) }
    var query by remember { mutableStateOf("") }
    var hero by remember { mutableStateOf<HeroInfo?>(null) }
    var sectionChoice by remember { mutableStateOf(Section.HOME) }
    var categoryChoice by remember { mutableStateOf<String?>(null) }

    val hasSeries = st.videos.any { it.isSeries }
    val sections = remember(s.showMovies, s.showChannels, hasSeries) {
        buildList {
            add(Section.HOME)
            if (s.showChannels) add(Section.LIVE)
            if (s.showMovies) add(Section.MOVIES)
            if (s.showMovies && hasSeries) add(Section.SERIES)
        }
    }
    val section = if (sectionChoice in sections) sectionChoice else Section.HOME
    val home = section == Section.HOME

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
    // header tabs = the most common channel categories (Sports, News, Movies …)
    val categories = remember(channels) {
        channels.flatMap { it.groups }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(5).map { it.key }
    }
    val category = categoryChoice?.takeIf { it in categories }
    val shownChannels = remember(channels, category) {
        if (category == null) channels else channels.filter { category in it.groups }
    }
    val lists = remember(shownChannels) { shownChannels.groupBy { it.listName } }
    val continueItems = remember(st.history, query) {
        st.history.filter {
            !it.live && it.durationMs > 0 && it.positionMs > 5_000 && it.progress < 0.95f &&
                (query.isBlank() || it.name.contains(query, ignoreCase = true))
        }.take(10)
    }
    val recentChannels = remember(st.history, query) {
        st.history.filter { it.live && (query.isBlank() || it.name.contains(query, ignoreCase = true)) }.take(10)
    }

    val showContinue = home && s.showMovies && continueItems.isNotEmpty()
    val showMovieRow = home && s.showMovies && movieItems.isNotEmpty()
    val showSeriesRow = home && s.showMovies && seriesItems.isNotEmpty()
    val showRecent = home && s.showChannels && recentChannels.isNotEmpty() && category == null
    val showListRows = home && s.showChannels && lists.isNotEmpty()
    val firstRow = listOf(
        "continue" to showContinue, "movies" to showMovieRow, "series" to showSeriesRow,
        "recent" to showRecent, "lists" to showListRows,
    ).firstOrNull { it.second }?.first ?: ""

    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(st.loaded) {
        if (st.loaded) {
            delay(250)
            runCatching { firstFocus.requestFocus() }
        }
    }

    fun heroOfVideo(v: VideoItem) = HeroInfo(
        v.name, metaOf(v), v.description, v.backdropUrl.ifBlank { v.imageUrl },
        badge = if (v.isSeries) "WEB SERIES" else null, primary = "▶  Watch", onPrimary = { onOpenVideo(v) },
    )
    fun heroOfChannel(ch: Channel) = HeroInfo(
        ch.name, listOf("Live", ch.group.replace(";", " · ")).filter { it.isNotBlank() }.joinToString("   •   "), "", "",
        badge = "LIVE NOW", primary = "▶  Watch Live", onPrimary = { onPlayChannel(ch) },
        secondary = "Multi-View", onSecondary = onMultiView,
    )
    fun heroOfHistory(h: HistoryItem): HeroInfo = if (h.live) heroOfChannel(h.asChannel()) else HeroInfo(
        h.name, "${(h.progress * 100).toInt()}% watched", "", h.imageUrl,
    )
    val defaultHero = channels.firstOrNull()?.let { heroOfChannel(it) }
        ?: st.videos.firstOrNull()?.let { heroOfVideo(it) }
        ?: HeroInfo(s.appTitle, "Live TV  •  Movies  •  Web Series", "", "")
    val shown = hero ?: defaultHero

    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.bgTop, Palette.bgBottom)))) {
        val compact = maxHeight < 480.dp   // phones / small screens: icon-only menu, smaller cards, no hero

        Crossfade(targetState = shown.imageUrl, label = "heroBg") { url ->
            if (url.isNotBlank()) {
                AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, alpha = 0.5f, modifier = Modifier.fillMaxSize())
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0f to Palette.bgTop.copy(alpha = 0.94f), 0.65f to Palette.bgTop.copy(alpha = 0.4f), 1f to Color.Transparent)
            )
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Palette.bgBottom)))

        Column(Modifier.fillMaxSize()) {
            TopBar(
                s, accent,
                tabs = if (section == Section.HOME || section == Section.LIVE) categories else emptyList(),
                selectedTab = category, onTab = { categoryChoice = it },
                query = query, onQuery = { query = it },
            )
            Row(Modifier.fillMaxSize()) {
                Sidebar(sections, section, compact, accent, showMulti = s.showChannels, onSelect = { sectionChoice = it; hero = null }, onMulti = onMultiView)

                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when {
                        !st.loaded && st.error == null -> CenterBox { CircularProgressIndicator(color = accent) }
                        !st.loaded -> ErrorState(st.error.orEmpty(), accent, onRetry = { vm.refresh() })
                        section == Section.LIVE -> LiveGuide(
                            shownChannels, accent, compact, query, firstFocus,
                            onPlay = onPlayChannel, onMulti = onMultiView,
                            onFocusCh = { hero = heroOfChannel(it) },
                        )
                        section == Section.MOVIES || section == Section.SERIES -> {
                            val items = if (section == Section.MOVIES) movieItems else seriesItems
                            PosterGrid(
                                if (section == Section.MOVIES) s.moviesTitle else "Web Series", items, compact, accent, firstFocus, query,
                                onFocusItem = { hero = heroOfVideo(it) }, onOpen = onOpenVideo,
                            )
                        }
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 24.dp, end = 40.dp, top = 0.dp, bottom = 56.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (!compact) {
                                item(key = "hero") { HeroBlock(shown, firstFocus) }
                            }
                            if (showContinue) {
                                item(key = "cont-h") { SectionHeader("Continue watching", continueItems.size, accent) }
                                item(key = "cont") {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 14.dp)) {
                                        itemsIndexed(continueItems, key = { _, h -> h.url }) { i, h ->
                                            ContinueCard(h, accent, compact, if (compact && firstRow == "continue" && i == 0) firstFocus else null, { hero = heroOfHistory(h) }) { onPlayHistory(h) }
                                        }
                                    }
                                }
                            }
                            if (showRecent) {
                                item(key = "recent-h") { SectionHeader("Recent channels", recentChannels.size, accent) }
                                item(key = "recent") {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 14.dp)) {
                                        itemsIndexed(recentChannels, key = { _, h -> h.url }) { i, h ->
                                            val ch = h.asChannel()
                                            ChannelCard(ch, 0, accent, Modifier.width(190.dp), if (compact && firstRow == "recent" && i == 0) firstFocus else null, { hero = heroOfChannel(ch) }) { onPlayHistory(h) }
                                        }
                                    }
                                }
                            }
                            if (showListRows) {
                                lists.entries.forEachIndexed { li, entry ->
                                    val listName = entry.key
                                    val title = if (listName == DEFAULT_LIST) s.channelsTitle else listName
                                    item(key = "lh-$listName") { SectionHeader(title, entry.value.size, accent) }
                                    item(key = "l-$listName") {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 14.dp)) {
                                            itemsIndexed(entry.value, key = { i, c -> "$i-${c.streamUrl}" }) { i, ch ->
                                                ChannelCard(
                                                    ch, i + 1, accent, Modifier.width(190.dp),
                                                    if (compact && firstRow == "lists" && li == 0 && i == 0) firstFocus else null,
                                                    { hero = heroOfChannel(ch) },
                                                ) { onPlayChannel(ch) }
                                            }
                                        }
                                    }
                                }
                            }
                            if (showMovieRow) {
                                item(key = "movies-h") { SectionHeader(s.moviesTitle, movieItems.size, accent) }
                                item(key = "movies") {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 14.dp)) {
                                        itemsIndexed(movieItems, key = { _, m -> m.id }) { i, m ->
                                            PosterCard(m, posterSize(compact), if (compact && firstRow == "movies" && i == 0) firstFocus else null, { hero = heroOfVideo(m) }) { onOpenVideo(m) }
                                        }
                                    }
                                }
                            }
                            if (showSeriesRow) {
                                item(key = "series-h") { SectionHeader("Web Series", seriesItems.size, accent) }
                                item(key = "series") {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 14.dp)) {
                                        itemsIndexed(seriesItems, key = { _, m -> m.id }) { i, m ->
                                            PosterCard(m, posterSize(compact), if (compact && firstRow == "series" && i == 0) firstFocus else null, { hero = heroOfVideo(m) }) { onOpenVideo(m) }
                                        }
                                    }
                                }
                            }
                            if (!showContinue && !showRecent && !showListRows && !showMovieRow && !showSeriesRow) {
                                item(key = "empty") {
                                    EmptyHint(
                                        if (query.isBlank()) "Nothing here yet" else "No results for \"$query\"",
                                        if (query.isBlank()) "Add channels and videos from the Smart TV Controller app." else "Try a different search.",
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun posterSize(compact: Boolean): Modifier =
    if (compact) Modifier.width(100.dp).height(150.dp) else Modifier.width(150.dp).height(225.dp)

// ───────────────────────── header ─────────────────────────

/** Brand, category tabs, search and clock — no account/profile. */
@Composable
private fun TopBar(
    s: TvSettings, accent: Color,
    tabs: List<String>, selectedTab: String?, onTab: (String?) -> Unit,
    query: String, onQuery: (String) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Palette.bgTop.copy(alpha = 0.85f), Color.Transparent)))
            .padding(start = 24.dp, end = 40.dp, top = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (s.logoUrl.isNotBlank()) {
            AsyncImage(
                model = s.logoUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(42.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f)),
            )
        } else {
            Image(painter = painterResource(CoreR.drawable.pj_logo), contentDescription = "Logo", modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            s.appTitle, color = Palette.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(140.dp),
        )
        Spacer(Modifier.width(24.dp))
        if (tabs.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                TabChip("All", selectedTab == null, accent) { onTab(null) }
                tabs.forEach { t -> TabChip(t, selectedTab == t, accent) { onTab(t) } }
            }
        }
        Spacer(Modifier.weight(1f))
        SearchPill(query, onQuery, accent)
        if (s.showClock) {
            Spacer(Modifier.width(20.dp))
            Clock()
        }
    }
}

@Composable
private fun TabChip(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .clip(shape)
            .background(if (focused) Color.White.copy(alpha = 0.2f) else Color.Transparent)
            .border(if (focused) 2.dp else 0.dp, if (focused) Color.White.copy(alpha = 0.7f) else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            label, color = if (selected || focused) Color.White else Palette.textMuted, fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1,
        )
        Spacer(Modifier.height(3.dp))
        Box(Modifier.height(3.dp).width(if (selected) 22.dp else 0.dp).clip(RoundedCornerShape(2.dp)).background(accent))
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
    Text(time, color = Palette.textMuted, fontSize = 17.sp, fontWeight = FontWeight.Medium)
}

/** Glass search field that grows when focused. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SearchPill(query: String, onChange: (String) -> Unit, accent: Color) {
    var focused by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val shape = RoundedCornerShape(22.dp)
    val width by animateDpAsState(if (focused || query.isNotEmpty()) 320.dp else 190.dp, label = "searchWidth")
    Row(
        Modifier
            .width(width)
            .height(42.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = if (focused) 0.26f else 0.14f))
            .border(if (focused) 3.dp else 1.dp, if (focused) accent else Color.White.copy(alpha = 0.28f), shape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(CoreR.drawable.ic_search), null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = query,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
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
                    if (query.isEmpty()) Text("Search", color = Color.White.copy(alpha = 0.6f), fontSize = 16.sp, maxLines = 1)
                    inner()
                }
            },
        )
    }
}

// ───────────────────────── side menu ─────────────────────────

@Composable
private fun Sidebar(
    items: List<Section>, selected: Section, compact: Boolean, accent: Color,
    showMulti: Boolean, onSelect: (Section) -> Unit, onMulti: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxHeight()
            .width(if (compact) 64.dp else 176.dp)
            .background(Color.Black.copy(alpha = 0.32f))
            .padding(start = 10.dp, end = 10.dp, top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEach { sec -> SideItem(sec.label, sec.icon, sec == selected, compact, accent) { onSelect(sec) } }
        if (showMulti) SideItem("Multi-View", CoreR.drawable.ic_grid, false, compact, accent) { onMulti() }
    }
}

@Composable
private fun SideItem(label: String, icon: Int, selected: Boolean, compact: Boolean, accent: Color, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(shape)
            .background(
                when {
                    focused -> Color.White.copy(alpha = 0.22f)
                    selected -> Color.White.copy(alpha = 0.1f)
                    else -> Color.Transparent
                }
            )
            .border(if (focused) 2.dp else 0.dp, if (focused) Color.White.copy(alpha = 0.7f) else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(22.dp).clip(RoundedCornerShape(2.dp)).background(if (selected) accent else Color.Transparent))
        Spacer(Modifier.width(9.dp))
        Icon(painterResource(icon), null, tint = if (selected || focused) Color.White else Palette.textMuted, modifier = Modifier.size(22.dp))
        if (!compact) {
            Spacer(Modifier.width(12.dp))
            Text(
                label, color = if (selected || focused) Color.White else Palette.textMuted, fontSize = 16.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ───────────────────────── hero ─────────────────────────

@Composable
private fun HeroBlock(h: HeroInfo, focusRequester: FocusRequester) {
    Column(Modifier.fillMaxWidth(0.62f).padding(start = 6.dp, top = 10.dp, bottom = 8.dp).height(206.dp), verticalArrangement = Arrangement.Center) {
        h.badge?.let {
            Row(
                Modifier.clip(RoundedCornerShape(6.dp)).background(LiveRed).padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White))
                Spacer(Modifier.width(6.dp))
                Text(it, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
        }
        Text(h.title, color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (h.meta.isNotBlank()) {
            Text(h.meta, color = Palette.textMuted, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 2.dp))
        }
        if (h.description.isNotBlank()) {
            Text(h.description, color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        }
        if (h.primary.isNotBlank()) {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FocusCard(Modifier.height(44.dp).width(160.dp), RoundedCornerShape(22.dp), h.onPrimary, focusRequester) {
                    Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
                        Text(h.primary, color = Color(0xFF0B1230), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }
                h.secondary?.let { label ->
                    FocusCard(Modifier.height(44.dp).width(150.dp), RoundedCornerShape(22.dp), h.onSecondary) {
                        Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                            Text(label, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────── Live TV guide ─────────────────────────

@Composable
private fun LiveGuide(
    channels: List<Channel>, accent: Color, compact: Boolean, query: String, firstFocus: FocusRequester,
    onPlay: (Channel) -> Unit, onMulti: () -> Unit, onFocusCh: (Channel) -> Unit,
) {
    var focusedCh by remember { mutableStateOf<Channel?>(null) }
    val info = focusedCh?.takeIf { it in channels } ?: channels.firstOrNull()
    Column(Modifier.fillMaxSize()) {
        if (!compact && info != null) LiveInfo(info, channels.indexOf(info) + 1, accent, onMulti)
        if (channels.isEmpty()) {
            EmptyHint(
                if (query.isBlank()) "No live channels" else "No channels match \"$query\"",
                if (query.isBlank()) "Mark favourite channels in the Smart TV Controller app." else "Try a different search.",
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 24.dp, end = 40.dp, top = 6.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(channels, key = { i, c -> "$i-${c.streamUrl}" }) { i, ch ->
                    ChannelListRow(ch, i + 1, if (i == 0) firstFocus else null, { focusedCh = ch; onFocusCh(ch) }) { onPlay(ch) }
                }
            }
        }
    }
}

@Composable
private fun LiveInfo(ch: Channel, number: Int, accent: Color, onMulti: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 40.dp, top = 4.dp, bottom = 10.dp).height(96.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LogoPlate(ch, Modifier.width(150.dp).height(86.dp))
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "CH ${"%02d".format(number)}   ·   ${ch.groups.firstOrNull() ?: "Live"}",
                color = Palette.textMuted, fontSize = 14.sp, fontWeight = FontWeight.Medium,
            )
            Text(ch.name, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                Row(
                    Modifier.clip(RoundedCornerShape(6.dp)).background(LiveRed).padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
                    Spacer(Modifier.width(5.dp))
                    Text("LIVE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Text(ch.listName.let { if (it == DEFAULT_LIST) "Favourites" else it }, color = Palette.textMuted, fontSize = 13.sp)
            }
        }
        FocusCard(Modifier.height(42.dp).width(170.dp), RoundedCornerShape(21.dp), onMulti) {
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(CoreR.drawable.ic_grid), null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Multi-View", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Guide-style channel row: number, logo, name + category, LIVE badge. Selected row gets a red outline. */
@Composable
private fun ChannelListRow(ch: Channel, number: Int, focusRequester: FocusRequester?, onFocused: () -> Unit, onClick: () -> Unit) {
    FocusCard(
        Modifier.fillMaxWidth().height(64.dp), RoundedCornerShape(14.dp), onClick, focusRequester, onFocused,
        borderColor = LiveRed,
    ) { focused ->
        Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = if (focused) 0.18f else 0.07f)))
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(62.dp)) {
                Text("CH", color = Palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("%02d".format(number), color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            LogoPlate(ch, Modifier.width(92.dp).height(44.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(ch.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(ch.groups.firstOrNull() ?: "Live", color = Palette.textMuted, fontSize = 12.sp, maxLines = 1)
            }
            if (focused) {
                Icon(painterResource(CoreR.drawable.ic_play), null, tint = Color.White, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
            }
            Text(
                "LIVE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(LiveRed).padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

/** Light plate behind the logo so dark and coloured logos are both readable. */
@Composable
internal fun LogoPlate(ch: Channel, modifier: Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(10.dp)).background(Brush.verticalGradient(listOf(Color(0xFFF6F8FF), Color(0xFFDCE4F5)))),
        contentAlignment = Alignment.Center,
    ) {
        if (ch.logoUrl.isNotBlank()) {
            AsyncImage(model = ch.logoUrl, contentDescription = ch.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(8.dp))
        } else {
            Text(ch.name.take(1).uppercase(), color = Color(0xFF16306F), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

// ───────────────────────── movies / series grid ─────────────────────────

@Composable
private fun PosterGrid(
    title: String, items: List<VideoItem>, compact: Boolean, accent: Color, firstFocus: FocusRequester, query: String,
    onFocusItem: (VideoItem) -> Unit, onOpen: (VideoItem) -> Unit,
) {
    val cols = if (compact) 7 else 6
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 24.dp, end = 40.dp, top = 4.dp, bottom = 56.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "grid-h") { SectionHeader(title, items.size, accent) }
        if (items.isEmpty()) {
            item(key = "grid-empty") {
                EmptyHint(if (query.isBlank()) "Nothing here yet" else "No results for \"$query\"", "Add videos from the Smart TV Controller app.")
            }
        } else {
            val rows = items.chunked(cols)
            itemsIndexed(rows, key = { i, _ -> "grid-$i" }) { ri, row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEachIndexed { ci, m ->
                        PosterCard(m, Modifier.weight(1f).aspectRatio(0.667f), if (ri == 0 && ci == 0) firstFocus else null, { onFocusItem(m) }) { onOpen(m) }
                    }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

// ───────────────────────── shared pieces ─────────────────────────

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
            .padding(horizontal = 24.dp, vertical = 12.dp)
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
private fun PosterCard(item: VideoItem, modifier: Modifier, focusRequester: FocusRequester?, onFocused: () -> Unit, onClick: () -> Unit) {
    FocusCard(modifier, RoundedCornerShape(14.dp), onClick, focusRequester, onFocused) { focused ->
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
        if (focused) {
            Box(
                Modifier.align(Alignment.Center).size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(CoreR.drawable.ic_play), null, tint = Color(0xFF0B1230), modifier = Modifier.size(26.dp)) }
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

/** Channel card: glass surface, logo plate, channel number, live dot, name + category. */
@Composable
internal fun ChannelCard(
    ch: Channel, number: Int, accent: Color, modifier: Modifier,
    focusRequester: FocusRequester?, onFocused: () -> Unit, onClick: () -> Unit,
) {
    FocusCard(
        modifier.aspectRatio(1.3f), RoundedCornerShape(16.dp), onClick, focusRequester, onFocused,
        borderColor = accent,
    ) { focused ->
        Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = if (focused) 0.18f else 0.08f)))
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 10.dp)) {
                LogoPlate(ch, Modifier.fillMaxSize())
                if (focused) {
                    Box(
                        Modifier.align(Alignment.Center).size(40.dp).clip(CircleShape).background(accent.copy(alpha = 0.94f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(painterResource(CoreR.drawable.ic_play), null, tint = Color.White, modifier = Modifier.size(24.dp)) }
                }
                if (number > 0) {
                    Text(
                        "%02d".format(number), color = Color(0xFF16306F), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.TopStart).padding(5.dp).clip(RoundedCornerShape(5.dp))
                            .background(Color.White.copy(alpha = 0.85f)).padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(9.dp).clip(CircleShape).background(LiveRed))
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(ch.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(ch.groups.firstOrNull() ?: "Live", color = Palette.textMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
