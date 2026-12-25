package com.iptvsuite.mobile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.iptvsuite.core.Channel
import com.iptvsuite.core.Episode
import com.iptvsuite.core.KIND_MOVIE
import com.iptvsuite.core.KIND_SERIES
import com.iptvsuite.core.DEFAULT_LIST
import com.iptvsuite.core.HistoryItem
import com.iptvsuite.core.IptvSource
import com.iptvsuite.core.MediaMeta
import com.iptvsuite.core.TvSettings
import com.iptvsuite.core.VideoItem
import com.iptvsuite.core.VideoLinks
import com.iptvsuite.core.YouTube
import kotlinx.coroutines.delay
import java.net.URLEncoder
import com.iptvsuite.core.R as CoreR

private val Amber = Color(0xFFFFB300)
private val hexRegex = Regex("^#[0-9A-Fa-f]{6}$")

// ═════════════════════════ app shell ═════════════════════════

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileApp(vm: MainViewModel = viewModel()) {
    val st by vm.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf(0) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snack.showSnackbar(it) } }

    val titles = listOf("Channels", "Movies & Videos", "IPTV Links", "TV Settings")
    val labels = listOf("Channels", "Movies", "Links", "Settings")
    val icons = listOf(CoreR.drawable.ic_star, CoreR.drawable.ic_play, CoreR.drawable.ic_list, CoreR.drawable.ic_settings)

    Scaffold(
        topBar = {
            Column {
                CenterAlignedTopAppBar(
                    title = { Text(titles[tab], fontWeight = FontWeight.Bold) },
                    actions = {
                        IconButton(onClick = { vm.reload() }) {
                            Icon(painterResource(CoreR.drawable.ic_refresh), contentDescription = "Refresh")
                        }
                    },
                )
                if (st.busy) LinearProgressIndicator(Modifier.fillMaxWidth()) else Spacer(Modifier.height(4.dp))
            }
        },
        bottomBar = {
            NavigationBar {
                labels.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(painterResource(icons[i]), contentDescription = t) },
                        label = { Text(t, maxLines = 1, fontSize = 11.sp) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                !st.ready && st.error == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                !st.ready -> ErrorView(st.error.orEmpty()) { vm.reload() }
                else -> when (tab) {
                    0 -> ChannelsScreen(st, vm)
                    1 -> VideosScreen(st, vm)
                    2 -> SourcesScreen(st, vm)
                    else -> SettingsScreen(st, vm)
                }
            }
        }
    }
}

@Composable
private fun ErrorView(message: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Can't reach the database", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        Button(onClick = onRetry) { Text("Retry") }
    }
}

@Composable
private fun Thumb(url: String, w: Int, h: Int, fit: Boolean = false) {
    Box(
        Modifier
            .size(w.dp, h.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF123B8C), Color(0xFF0B6BC9)))),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = if (fit) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(if (fit) Modifier.padding(6.dp) else Modifier),
            )
        } else {
            Icon(painterResource(CoreR.drawable.ic_play), null, tint = Color.White.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ═════════════════════════ channels ═════════════════════════

@Composable
private fun ChannelsScreen(st: UiState, vm: MainViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var favOnly by rememberSaveable { mutableStateOf(false) }
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    var newList by remember { mutableStateOf(false) }
    val ctx = LocalContext.current

    val favUrls = remember(st.favorites) { st.favorites.map { it.streamUrl }.toHashSet() }
    val groups = remember(st.channels) { st.channels.flatMap { it.groups }.distinct().sorted() }
    val lists = remember(st.favorites, st.activeList) {
        (listOf(DEFAULT_LIST) + st.favorites.map { it.listName } + st.activeList).distinct()
    }
    val g = group
    val base = if (favOnly) st.favorites else st.channels
    val list = remember(base, query, g, favOnly) {
        base.filter { ch ->
            (favOnly || g == null || g in ch.groups) &&
                (query.isBlank() || ch.name.contains(query, ignoreCase = true))
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (st.sources.isNotEmpty() && !favOnly) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(st.sources, key = { it.id }) { src ->
                    FilterChip(
                        selected = st.selectedSourceId == src.id,
                        onClick = { vm.selectSource(src.id) },
                        label = { Text(src.name, maxLines = 1) },
                    )
                }
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text("Search channels") },
            leadingIcon = { Icon(painterResource(CoreR.drawable.ic_search), null) },
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        // which custom TV list a tapped star adds to
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            item { Text("Add to:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(lists, key = { it }) { name ->
                FilterChip(selected = name == st.activeList, onClick = { vm.setActiveList(name) }, label = { Text(name, maxLines = 1) })
            }
            item { FilterChip(selected = false, onClick = { newList = true }, label = { Text("+ New list") }) }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(
                    selected = favOnly,
                    onClick = { favOnly = !favOnly },
                    label = { Text("Favourites (${st.favorites.size}${if (st.settings.maxFavorites > 0) "/${st.settings.maxFavorites}" else ""})") },
                    leadingIcon = { Icon(painterResource(CoreR.drawable.ic_star), null, tint = Amber, modifier = Modifier.size(18.dp)) },
                )
            }
            if (!favOnly) {
                item { FilterChip(selected = g == null, onClick = { group = null }, label = { Text("All") }) }
                items(groups, key = { it }) { name ->
                    FilterChip(selected = g == name, onClick = { group = if (g == name) null else name }, label = { Text(name, maxLines = 1) })
                }
            }
        }
        Text(
            "${list.size} channels",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )

        when {
            !favOnly && st.channelsLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Loading playlist…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            !favOnly && st.channelsError != null -> Column(
                Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("Couldn't load this playlist", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(st.channelsError, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                st.selectedSourceId?.let { id -> Button(onClick = { vm.selectSource(id, force = true) }) { Text("Retry") } }
            }
            !favOnly && st.sources.isEmpty() -> EmptyState("No IPTV link yet", "Open the Links tab and add a playlist.")
            list.isEmpty() -> EmptyState(
                if (favOnly) "No favourites yet" else "No channels found",
                if (favOnly) "Tap the star next to a channel to show it on your TV." else "Try another search or category.",
            )
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                items(list, key = { it.streamUrl + it.name }) { ch ->
                    val fav = st.favorites.firstOrNull { it.streamUrl == ch.streamUrl }
                    ChannelRow(
                        ch = ch,
                        subtitle = if (favOnly) "${ch.listName} · ${ch.group.replace(";", " · ")}" else ch.group.replace(";", " · "),
                        isFav = ch.streamUrl in favUrls,
                        listLabel = fav?.listName,
                        onToggle = { vm.toggleFavorite(ch) },
                        onPlay = { openPlayer(ctx, ch.name, ch.streamUrl, true) },
                    )
                }
            }
        }
    }

    if (newList) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newList = false },
            title = { Text("New channel list") },
            text = {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("List name (e.g. Sports, Kids)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { vm.setActiveList(name); newList = false }) { Text("Create") } },
            dismissButton = { TextButton(onClick = { newList = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ChannelRow(
    ch: Channel, subtitle: String, isFav: Boolean, listLabel: String?,
    onToggle: () -> Unit, onPlay: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Thumb(ch.logoUrl, 56, 40, fit = true)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(ch.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = if (isFav && listLabel != null && !subtitle.startsWith(listLabel)) "★ $listLabel  ·  $subtitle" else subtitle
            if (sub.isNotBlank()) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        IconButton(onClick = onPlay) {
            Icon(painterResource(CoreR.drawable.ic_play), contentDescription = "Test play", tint = MaterialTheme.colorScheme.primary)
        }
        IconButton(onClick = onToggle) {
            Icon(
                painterResource(if (isFav) CoreR.drawable.ic_star else CoreR.drawable.ic_star_outline),
                contentDescription = if (isFav) "Remove favourite" else "Add favourite",
                tint = if (isFav) Amber else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ═════════════════════════ movies / videos ═════════════════════════

@Composable
private fun VideosScreen(st: UiState, vm: MainViewModel) {
    var managingId by rememberSaveable { mutableStateOf<Int?>(null) }
    val series = st.videos.firstOrNull { it.id == managingId }
    if (series != null) SeriesScreen(series, st, vm) { managingId = null } else VideoList(st, vm) { managingId = it.id }
}

@Composable
private fun VideoList(st: UiState, vm: MainViewModel, onManage: (VideoItem) -> Unit) {
    val ctx = LocalContext.current
    var editing by remember { mutableStateOf<VideoItem?>(null) }   // id == 0 → new
    var deleting by remember { mutableStateOf<VideoItem?>(null) }
    val max = st.settings.maxMovies

    Box(Modifier.fillMaxSize()) {
        if (st.videos.isEmpty()) {
            EmptyState("No videos yet", "Tap + to add a movie or video link for the TV home screen.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text(
                        "${st.videos.size}${if (max > 0) " of $max" else ""} videos",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(st.videos, key = { it.id }) { v ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Thumb(v.imageUrl, 64, 96)
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(v.name, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                val meta = listOfNotNull(v.rating.takeIf { it.isNotBlank() }?.let { "★ $it" }, v.year.takeIf { it.isNotBlank() }).joinToString("  ·  ")
                                if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.labelMedium, color = Amber)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    v.description.ifBlank { if (v.isSeries) "Web series · ${st.episodes.count { it.mediaId == v.id }} episodes" else v.videoUrl },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Column {
                                if (v.isSeries) {
                                    IconButton(onClick = { onManage(v) }) {
                                        Icon(painterResource(CoreR.drawable.ic_list), "Episodes", tint = MaterialTheme.colorScheme.primary)
                                    }
                                } else {
                                    IconButton(onClick = { openPlayer(ctx, v.name, v.videoUrl, false) }) {
                                        Icon(painterResource(CoreR.drawable.ic_play), "Test play", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                IconButton(onClick = { editing = v }) { Icon(painterResource(CoreR.drawable.ic_edit), "Edit") }
                                IconButton(onClick = { deleting = v }) {
                                    Icon(painterResource(CoreR.drawable.ic_delete), "Delete", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { editing = VideoItem(0, "", "", "") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        ) { Icon(painterResource(CoreR.drawable.ic_add), "Add video") }
    }

    editing?.let { item ->
        VideoDialog(item, vm, onDismiss = { editing = null }) { saved -> vm.saveVideo(saved); editing = null }
    }
    deleting?.let { item ->
        ConfirmDialog(
            title = "Delete video?",
            text = "\"${item.name}\" will be removed from the TV home screen.",
            onDismiss = { deleting = null },
        ) { vm.deleteVideo(item.id); deleting = null }
    }
}

@Composable
private fun VideoDialog(initial: VideoItem, vm: MainViewModel, onDismiss: () -> Unit, onSave: (VideoItem) -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var image by remember { mutableStateOf(initial.imageUrl) }
    var video by remember { mutableStateOf(initial.videoUrl) }
    var desc by remember { mutableStateOf(initial.description) }
    var rating by remember { mutableStateOf(initial.rating) }
    var year by remember { mutableStateOf(initial.year) }
    var backdrop by remember { mutableStateOf(initial.backdropUrl) }
    var kind by remember { mutableStateOf(initial.kind) }
    var runtime by remember { mutableStateOf(initial.runtime) }
    var cert by remember { mutableStateOf(initial.certificate) }
    var genres by remember { mutableStateOf(initial.genres) }
    var trailer by remember { mutableStateOf(initial.trailerUrl) }
    var cast by remember { mutableStateOf(initial.cast) }
    var imdbId by remember { mutableStateOf(initial.imdbId) }
    var hits by remember { mutableStateOf<List<MediaMeta>>(emptyList()) }
    var lookupMsg by remember { mutableStateOf<String?>(null) }
    var looking by remember { mutableStateOf(false) }

    val videoOk = video.trim().startsWith("http://") || video.trim().startsWith("https://")
    val valid = name.isNotBlank() && (kind == KIND_SERIES || videoOk)

    // pasting a YouTube link fills in the title and thumbnail automatically
    LaunchedEffect(video) {
        val id = YouTube.extractId(video) ?: return@LaunchedEffect
        delay(500)
        if (image.isBlank()) image = YouTube.thumbnail(id)
        if (name.isBlank()) YouTube.fetchTitle(video)?.let { name = it }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0) "Add video" else "Edit video") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = kind == KIND_MOVIE, onClick = { kind = KIND_MOVIE }, label = { Text("Movie / video") })
                    FilterChip(selected = kind == KIND_SERIES, onClick = { kind = KIND_SERIES }, label = { Text("Web series") })
                }
                OutlinedButton(
                    enabled = name.isNotBlank() && !looking,
                    onClick = {
                        looking = true; lookupMsg = null; hits = emptyList()
                        vm.searchMeta(name) { result, err ->
                            looking = false
                            hits = result.orEmpty()
                            lookupMsg = err ?: if (result.isNullOrEmpty()) "No matches found" else null
                        }
                    },
                ) { Text(if (looking) "Working…" else "Auto-fill from IMDb (type a title or paste an IMDb link)") }
                lookupMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                hits.forEach { h ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                            hits = emptyList()
                            looking = true
                            vm.completeMeta(h) { full, err ->
                                looking = false
                                if (full == null) {
                                    lookupMsg = err ?: "Couldn't load details"
                                } else {
                                    name = full.title.ifBlank { name }; image = full.posterUrl.ifBlank { image }
                                    backdrop = full.backdropUrl.ifBlank { backdrop }; desc = full.overview.ifBlank { desc }
                                    rating = full.rating.ifBlank { rating }; year = full.year.ifBlank { year }
                                    runtime = full.runtime.ifBlank { runtime }; cert = full.certificate.ifBlank { cert }
                                    genres = full.genres.ifBlank { genres }; cast = full.cast.ifBlank { cast }
                                    trailer = full.trailerUrl.ifBlank { trailer }; imdbId = full.imdbId.ifBlank { imdbId }
                                    if (full.tmdbType == "tv") kind = KIND_SERIES
                                    lookupMsg = null
                                }
                            }
                        }.padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Thumb(h.posterUrl, 36, 54)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("${h.title}${if (h.year.isNotBlank()) " (${h.year})" else ""}", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (h.rating.isNotBlank()) Text("★ ${h.rating}", style = MaterialTheme.typography.bodySmall, color = Amber)
                        }
                    }
                }
                OutlinedTextField(
                    image, { image = it }, label = { Text("Image URL (poster)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth(),
                )
                if (kind == KIND_MOVIE) {
                    OutlinedTextField(
                        video, { video = it }, label = { Text("Video URL (file, YouTube, Facebook or any page)") }, singleLine = true,
                        isError = video.isNotBlank() && !videoOk,
                        supportingText = {
                            if (video.isNotBlank() && !videoOk) Text("Must start with http:// or https://")
                            else if (YouTube.isYouTube(video)) Text("YouTube link detected")
                            else if (videoOk && !VideoLinks.hasMediaExtension(video)) Text("Web page link: the app finds the video when it plays")
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        "Save the series first, then tap its list button to add seasons and episodes (parts).",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(desc, { desc = it.take(1000) }, label = { Text("Description (optional)") }, minLines = 2, maxLines = 5, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(rating, { rating = it.take(4) }, label = { Text("Rating") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(year, { year = it.filter(Char::isDigit).take(4) }, label = { Text("Year") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(runtime, { runtime = it.take(20) }, label = { Text("Length") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(cert, { cert = it.take(20) }, label = { Text("Certificate") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(genres, { genres = it.take(150) }, label = { Text("Genres") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    trailer, { trailer = it }, label = { Text("Trailer URL (YouTube)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth(),
                )
                if (image.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Thumb(image.trim(), 56, 84)
                        Spacer(Modifier.width(10.dp))
                        Text("Poster preview", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim(), imageUrl = image.trim(), videoUrl = if (kind == KIND_SERIES) "" else video.trim(), kind = kind,
                            description = desc.trim(), rating = rating.trim(), year = year.trim(), backdropUrl = backdrop,
                            runtime = runtime.trim(), certificate = cert.trim(), genres = genres.trim(), trailerUrl = trailer.trim(),
                            cast = cast.trim(), imdbId = imdbId.trim(),
                        )
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ConfirmDialog(title: String, text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ═════════════════════════ IPTV links ═════════════════════════

@Composable
private fun SourcesScreen(st: UiState, vm: MainViewModel) {
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<IptvSource?>(null) }

    Box(Modifier.fillMaxSize()) {
        if (st.sources.isEmpty()) {
            EmptyState("No IPTV links", "Tap + to add an M3U playlist URL or Xtream Codes login.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(st.sources, key = { it.id }) { src ->
                    val selected = st.selectedSourceId == src.id
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)) else Modifier)
                            .clickable { vm.selectSource(src.id) },
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(src.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                    if (selected) {
                                        Spacer(Modifier.width(8.dp))
                                        Text("ACTIVE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                // never show Xtream passwords on screen
                                Text(
                                    src.url.replace(Regex("password=[^&]*"), "password=••••"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { deleting = src }) {
                                Icon(painterResource(CoreR.drawable.ic_delete), "Remove", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { adding = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        ) { Icon(painterResource(CoreR.drawable.ic_add), "Add IPTV link") }
    }

    if (adding) {
        SourceDialog(onDismiss = { adding = false }) { name, url -> vm.addSource(name, url); adding = false }
    }
    deleting?.let { src ->
        ConfirmDialog(
            title = "Remove IPTV link?",
            text = "\"${src.name}\" will be removed. Channels you already marked as favourites stay on the TV.",
            onDismiss = { deleting = null },
        ) { vm.deleteSource(src.id); deleting = null }
    }
}

@Composable
private fun SourceDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var xtream by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var server by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }

    fun ok(u: String) = u.trim().startsWith("http://") || u.trim().startsWith("https://")
    fun enc(s: String) = URLEncoder.encode(s.trim(), "UTF-8")
    val xtreamUrl = "${server.trim().trimEnd('/')}/get.php?username=${enc(user)}&password=${enc(pass)}&type=m3u_plus&output=m3u8"
    val valid = name.isNotBlank() && if (xtream) ok(server) && user.isNotBlank() && pass.isNotBlank() else ok(url)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add IPTV link") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !xtream, onClick = { xtream = false }, label = { Text("M3U URL") })
                    FilterChip(selected = xtream, onClick = { xtream = true }, label = { Text("Xtream login") })
                }
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (!xtream) {
                    OutlinedTextField(
                        url, { url = it }, label = { Text("M3U playlist URL") }, singleLine = true,
                        isError = url.isNotBlank() && !ok(url),
                        supportingText = { if (url.isNotBlank() && !ok(url)) Text("Must start with http:// or https://") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    OutlinedTextField(
                        server, { server = it }, label = { Text("Server (http://host:port)") }, singleLine = true,
                        isError = server.isNotBlank() && !ok(server),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(user, { user = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        pass, { pass = it }, label = { Text("Password") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onSave(name.trim(), if (xtream) xtreamUrl else url.trim()) }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ═════════════════════════ TV settings ═════════════════════════

private val langs = listOf(
    "" to "", "Hindi" to "hi", "Bengali" to "bn", "English" to "en", "Tamil" to "ta", "Telugu" to "te", "Marathi" to "mr",
    "Kannada" to "kn", "Malayalam" to "ml", "Punjabi" to "pa", "Gujarati" to "gu", "Urdu" to "ur",
)

private val swatches = listOf("#2D7BFF", "#00B8D9", "#7C4DFF", "#FF4081", "#FF9800", "#26C281", "#E53935", "#FFC107", "#00E676", "#8D6E63", "#90A4AE", "#FF6E40")

private fun parseHex(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex.trim())) }.getOrDefault(Color(0xFF2D7BFF))

@Composable
private fun SettingsScreen(st: UiState, vm: MainViewModel) {
    var draft by remember(st.settings) { mutableStateOf(st.settings) }
    var tmdb by remember(st.tmdbKey) { mutableStateOf(st.tmdbKey) }
    var omdb by remember(st.omdbKey) { mutableStateOf(st.omdbKey) }
    val hexOk = hexRegex.matches(draft.accentColor.trim())
    val changed = draft != st.settings
    val accent = parseHex(draft.accentColor)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // live preview of the TV header
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF0A1F6E), Color(0xFF0B3AA8))))
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(CoreR.drawable.pj_logo), contentDescription = null, modifier = Modifier.size(40.dp))
                Spacer(Modifier.width(12.dp))
                Text(draft.appTitle.ifBlank { "Smart TV" }, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.fillMaxWidth().height(3.dp).background(accent))
        }

        Text("Branding", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        OutlinedTextField(draft.appTitle, { draft = draft.copy(appTitle = it) }, label = { Text("App title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            draft.logoUrl, { draft = draft.copy(logoUrl = it) }, label = { Text("Logo image URL (optional)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth(),
        )

        Text("Accent colour", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(swatches) { hex ->
                val sel = draft.accentColor.equals(hex, ignoreCase = true)
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(parseHex(hex))
                        .border(if (sel) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        .clickable { draft = draft.copy(accentColor = hex) }
                )
            }
        }
        OutlinedTextField(
            draft.accentColor, { draft = draft.copy(accentColor = it) }, label = { Text("Hex colour") }, singleLine = true,
            isError = !hexOk, supportingText = { if (!hexOk) Text("Use the form #RRGGBB") }, modifier = Modifier.fillMaxWidth(),
        )

        Text("Home screen rows", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        OutlinedTextField(draft.moviesTitle, { draft = draft.copy(moviesTitle = it) }, label = { Text("Movies row title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(draft.channelsTitle, { draft = draft.copy(channelsTitle = it) }, label = { Text("Channels row title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        SwitchRow("Show movies row", draft.showMovies) { draft = draft.copy(showMovies = it) }
        SwitchRow("Show favourite channels", draft.showChannels) { draft = draft.copy(showChannels = it) }
        SwitchRow("Show clock", draft.showClock) { draft = draft.copy(showClock = it) }

        Text("Limits (0 = unlimited)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            draft.maxMovies.toString(),
            { draft = draft.copy(maxMovies = it.filter(Char::isDigit).take(3).toIntOrNull() ?: 0) },
            label = { Text("Max movies / videos (now ${st.videos.size})") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            draft.maxFavorites.toString(),
            { draft = draft.copy(maxFavorites = it.filter(Char::isDigit).take(3).toIntOrNull() ?: 0) },
            label = { Text("Max favourite channels (now ${st.favorites.size})") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
        )

        Text("Default audio language", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            "Used automatically when a video has that audio track. Viewers can still switch language in the TV player (press ▲).",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(langs) { (label, code) ->
                FilterChip(selected = draft.audioLang == code, onClick = { draft = draft.copy(audioLang = code) }, label = { Text(if (code.isEmpty()) "Automatic" else label) })
            }
        }
        Text("Default subtitles", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(langs) { (label, code) ->
                FilterChip(selected = draft.subtitleLang == code, onClick = { draft = draft.copy(subtitleLang = code) }, label = { Text(if (code.isEmpty()) "Off" else label) })
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
            OutlinedButton(onClick = { draft = TvSettings() }, modifier = Modifier.weight(1f)) { Text("Defaults") }
            Button(
                onClick = { vm.saveSettings(draft.copy(appTitle = draft.appTitle.trim(), accentColor = draft.accentColor.trim())) },
                enabled = changed && hexOk && draft.appTitle.isNotBlank(),
                modifier = Modifier.weight(1f),
            ) { Text("Save to TV") }
        }

        Text("Movie info (IMDb · optional keys)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
            "Auto-fill reads IMDb directly and needs no key. These free keys are optional: OMDb (omdbapi.com) is a fallback when IMDb blocks the request, " +
                "and TMDB (themoviedb.org) adds trailers and backdrop images. Keys stay on this phone only.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            omdb, { omdb = it }, label = { Text("OMDb API key (IMDb data)") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            tmdb, { tmdb = it }, label = { Text("TMDB API key (trailer, backdrop)") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(
            onClick = { vm.setOmdbKey(omdb); vm.setTmdbKey(tmdb) },
            enabled = omdb.trim() != st.omdbKey || tmdb.trim() != st.tmdbKey,
            modifier = Modifier.padding(bottom = 24.dp),
        ) { Text("Save keys") }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

// ═════════════════════════ web series: seasons + episodes ═════════════════════════

@Composable
private fun SeriesScreen(series: VideoItem, st: UiState, vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val eps = remember(st.episodes, series.id) {
        st.episodes.filter { it.mediaId == series.id }.sortedWith(compareBy({ it.season }, { it.number }))
    }
    var editing by remember { mutableStateOf<Episode?>(null) }
    var bulk by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Episode?>(null) }
    val lastSeason = eps.lastOrNull()?.season ?: 1
    val nextNumber = (eps.filter { it.season == lastSeason }.maxOfOrNull { it.number } ?: 0) + 1

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                IconButton(onClick = onBack) { Icon(painterResource(CoreR.drawable.ic_back), "Back") }
                Column(Modifier.weight(1f)) {
                    Text(series.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${eps.size} episodes · ${eps.map { it.season }.distinct().size} seasons",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { bulk = true }) { Text("Bulk add") }
            }
            if (eps.isEmpty()) {
                EmptyState("No episodes yet", "Tap + to add one, or Bulk add to paste many links at once.")
            } else {
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 96.dp)) {
                    eps.groupBy { it.season }.forEach { (season, list) ->
                        item(key = "season-$season") {
                            Text(
                                "Season $season", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
                            )
                        }
                        items(list, key = { it.id }) { ep ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Episode ${ep.number}${if (ep.title.isNotBlank()) " · ${ep.title}" else ""}", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(ep.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { openPlayer(ctx, "${series.name} · ${ep.display}", ep.url, false) }) {
                                    Icon(painterResource(CoreR.drawable.ic_play), "Test play", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { editing = ep }) { Icon(painterResource(CoreR.drawable.ic_edit), "Edit") }
                                IconButton(onClick = { deleting = ep }) {
                                    Icon(painterResource(CoreR.drawable.ic_delete), "Delete", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { editing = Episode(0, series.id, lastSeason, nextNumber, "", "") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        ) { Icon(painterResource(CoreR.drawable.ic_add), "Add episode") }
    }

    editing?.let { e -> EpisodeDialog(e, onDismiss = { editing = null }) { vm.saveEpisode(it); editing = null } }
    if (bulk) {
        BulkEpisodesDialog(series.id, lastSeason, nextNumber, onDismiss = { bulk = false }) { vm.addEpisodes(it); bulk = false }
    }
    deleting?.let { e ->
        ConfirmDialog("Delete episode?", "${e.display} will be removed.", onDismiss = { deleting = null }) { vm.deleteEpisode(e.id); deleting = null }
    }
}

@Composable
private fun EpisodeDialog(initial: Episode, onDismiss: () -> Unit, onSave: (Episode) -> Unit) {
    var season by remember { mutableStateOf(initial.season.toString()) }
    var number by remember { mutableStateOf(initial.number.toString()) }
    var title by remember { mutableStateOf(initial.title) }
    var url by remember { mutableStateOf(initial.url) }
    val s = season.toIntOrNull() ?: 0
    val n = number.toIntOrNull() ?: 0
    val urlOk = url.trim().startsWith("http://") || url.trim().startsWith("https://")
    LaunchedEffect(url) {
        if (YouTube.extractId(url) == null) return@LaunchedEffect
        delay(500)
        if (title.isBlank()) YouTube.fetchTitle(url)?.let { title = it }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0) "Add episode" else "Edit episode") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(season, { season = it.filter(Char::isDigit).take(2) }, label = { Text("Season") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(number, { number = it.filter(Char::isDigit).take(4) }, label = { Text("Episode / part") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                OutlinedTextField(title, { title = it }, label = { Text("Title (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    url, { url = it }, label = { Text("Video play URL") }, singleLine = true,
                    isError = url.isNotBlank() && !urlOk,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = s >= 1 && n >= 1 && urlOk, onClick = { onSave(initial.copy(season = s, number = n, title = title.trim(), url = url.trim())) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Paste many links at once: one episode per line, "Title | URL" or just the URL. */
@Composable
private fun BulkEpisodesDialog(mediaId: Int, defaultSeason: Int, startNumber: Int, onDismiss: () -> Unit, onSave: (List<Episode>) -> Unit) {
    var season by remember { mutableStateOf(defaultSeason.toString()) }
    var start by remember { mutableStateOf(startNumber.toString()) }
    var text by remember { mutableStateOf("") }
    val s = season.toIntOrNull() ?: 0
    val first = start.toIntOrNull() ?: 0
    val parsed = remember(text, s, first) {
        text.lines().map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { line ->
            val title = if ('|' in line) line.substringBefore('|').trim() else ""
            val url = (if ('|' in line) line.substringAfter('|') else line).trim()
            if (url.startsWith("http://") || url.startsWith("https://")) title to url else null
        }.mapIndexed { i, (title, url) -> Episode(0, mediaId, s, first + i, title, url) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bulk add episodes") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(season, { season = it.filter(Char::isDigit).take(2) }, label = { Text("Season") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    OutlinedTextField(start, { start = it.filter(Char::isDigit).take(4) }, label = { Text("First episode no.") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    text, { text = it }, label = { Text("One episode per line") },
                    placeholder = { Text("Part 1 | https://…/ep1.m3u8\nhttps://…/ep2.mp4") },
                    minLines = 5, maxLines = 10, modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "${parsed.size} valid episode${if (parsed.size == 1) "" else "s"} will be added" +
                        if (parsed.isNotEmpty()) " (E${parsed.first().number}–E${parsed.last().number})" else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(enabled = s >= 1 && first >= 1 && parsed.isNotEmpty(), onClick = { onSave(parsed) }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
