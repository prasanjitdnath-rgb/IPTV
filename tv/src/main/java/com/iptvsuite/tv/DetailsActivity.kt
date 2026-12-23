package com.iptvsuite.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.iptvsuite.core.Episode
import kotlinx.coroutines.delay
import org.json.JSONArray

/** Movie / web-series page: poster, rating, description, Play / Resume, and seasons + episodes. */
class DetailsActivity : ComponentActivity() {

    companion object {
        const val EXTRA_MEDIA_ID = "media_id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_URL = "url"
        const val EXTRA_IMAGE = "image"
        const val EXTRA_BACKDROP = "backdrop"
        const val EXTRA_DESC = "desc"
        const val EXTRA_RATING = "rating"
        const val EXTRA_YEAR = "year"
        const val EXTRA_RUNTIME = "runtime"
        const val EXTRA_CERT = "cert"
        const val EXTRA_GENRES = "genres"
        const val EXTRA_CAST = "cast"
        const val EXTRA_TRAILER = "trailer"
        const val EXTRA_SERIES = "series"
        const val EXTRA_EPISODES = "episodes"
        const val EXTRA_ACCENT = "accent"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isSeries = intent.getBooleanExtra(EXTRA_SERIES, false)
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        val mediaId = intent.getIntExtra(EXTRA_MEDIA_ID, 0)
        val episodes: List<Episode> = if (isSeries) parseEpisodes(mediaId, intent.getStringExtra(EXTRA_EPISODES).orEmpty()) else emptyList()
        if ((!isSeries && url.isBlank()) || (isSeries && episodes.isEmpty())) {
            finish()
            return
        }
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val image = intent.getStringExtra(EXTRA_IMAGE).orEmpty()
        val backdrop = intent.getStringExtra(EXTRA_BACKDROP).orEmpty()
        val desc = intent.getStringExtra(EXTRA_DESC).orEmpty()
        val rating = intent.getStringExtra(EXTRA_RATING).orEmpty()
        val year = intent.getStringExtra(EXTRA_YEAR).orEmpty()
        val runtime = intent.getStringExtra(EXTRA_RUNTIME).orEmpty()
        val cert = intent.getStringExtra(EXTRA_CERT).orEmpty()
        val genres = intent.getStringExtra(EXTRA_GENRES).orEmpty()
        val cast = intent.getStringExtra(EXTRA_CAST).orEmpty()
        val trailer = intent.getStringExtra(EXTRA_TRAILER).orEmpty()
        val accent = parseAccent(intent.getStringExtra(EXTRA_ACCENT).orEmpty())
        val store = PlaybackProgressStore.getInstance(applicationContext)
        fun saved(u: String): Long = runCatching { store.getPosition(u) }.getOrNull() ?: 0L

        val savedByUrl: Map<String, Long> =
            if (isSeries) episodes.associate { it.url to saved(it.url) } else mapOf(url to saved(url))

        val queue = episodes.map { QueueItem("$title · ${it.display}", it.url) }

        fun play(index: Int, restart: Boolean) {
            if (isSeries) {
                val ep = episodes[index]
                startActivity(playerIntent(this, "$title · ${ep.display}", ep.url, false, image, restart = restart, mediaId = mediaId, queue = queue, queueIndex = index))
            } else {
                startActivity(playerIntent(this, title, url, false, image, restart = restart, mediaId = mediaId))
            }
            finish()
        }

        // which episode the main button resumes: the last one with progress, else the first
        val resumeIndex = if (isSeries) episodes.indexOfLast { (savedByUrl[it.url] ?: 0L) > 5_000 }.coerceAtLeast(0) else 0
        val resumeUrl = if (isSeries) episodes[resumeIndex].url else url
        val resumeMs = savedByUrl[resumeUrl] ?: 0L
        val primaryLabel = buildString {
            append(if (resumeMs > 5_000) "▶  Resume" else "▶  Play")
            if (isSeries) append("  ${episodes[resumeIndex].label}")
            if (resumeMs > 5_000) append("  ${mmss(resumeMs)}")
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = accent, background = Palette.bgTop, surface = Palette.bgTop)) {
                DetailsScreen(
                    title, image, backdrop, desc, rating, year, accent, primaryLabel,
                    runtime = runtime, cert = cert, genres = genres, cast = cast, hasTrailer = trailer.isNotBlank(),
                    onTrailer = { startActivity(playerIntent(this, "$title — Trailer", trailer, false, image, trailer = true)) },
                    showRestart = resumeMs > 5_000, episodes = episodes, savedByUrl = savedByUrl,
                    initialSeason = if (isSeries) episodes[resumeIndex].season else 1,
                    onPrimary = { play(resumeIndex, false) },
                    onRestart = { play(resumeIndex, true) },
                    onEpisode = { play(it, false) },
                )
            }
        }
    }

    private fun parseEpisodes(mediaId: Int, json: String): List<Episode> = try {
        val a = JSONArray(json)
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            Episode(o.optInt("id"), mediaId, o.optInt("s", 1), o.optInt("n", i + 1), o.optString("t"), o.optString("u"))
                .takeIf { it.url.isNotBlank() }
        }.sortedWith(compareBy({ it.season }, { it.number }))
    } catch (e: Exception) {
        emptyList()
    }
}

private fun mmss(ms: Long): String {
    val t = ms / 1000
    val h = t / 3600
    val m = (t % 3600) / 60
    val s = t % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
private fun DetailsScreen(
    title: String, image: String, backdrop: String, desc: String, rating: String, year: String,
    accent: Color, primaryLabel: String,
    runtime: String, cert: String, genres: String, cast: String, hasTrailer: Boolean, onTrailer: () -> Unit,
    showRestart: Boolean,
    episodes: List<Episode>, savedByUrl: Map<String, Long>, initialSeason: Int,
    onPrimary: () -> Unit, onRestart: () -> Unit, onEpisode: (Int) -> Unit,
) {
    val primary = remember { FocusRequester() }
    var season by remember { mutableIntStateOf(initialSeason) }
    val seasons = remember(episodes) { episodes.map { it.season }.distinct().sorted() }
    LaunchedEffect(Unit) {
        delay(250)
        runCatching { primary.requestFocus() }
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.bgTop, Palette.bgBottom)))) {
        val bg = backdrop.ifBlank { image }
        if (bg.isNotBlank()) {
            AsyncImage(model = bg, contentDescription = null, contentScale = ContentScale.Crop, alpha = 0.45f, modifier = Modifier.fillMaxSize())
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0f to Palette.bgTop.copy(alpha = 0.95f), 0.7f to Palette.bgTop.copy(alpha = 0.5f), 1f to Color.Transparent)
            )
        )
        Row(Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 36.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.width(200.dp).height(300.dp).clip(RoundedCornerShape(16.dp))
                    .background(Brush.verticalGradient(listOf(Palette.cardTop, Palette.cardBottom)))
            ) {
                if (image.isNotBlank()) {
                    AsyncImage(model = image, contentDescription = title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.width(36.dp))
            Column(Modifier.fillMaxHeight().weight(1f), verticalArrangement = Arrangement.Center) {
                Text(title, color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                val meta = listOfNotNull(
                    if (episodes.isNotEmpty()) "${seasons.size} season${if (seasons.size > 1) "s" else ""} · ${episodes.size} episodes" else null,
                    rating.takeIf { it.isNotBlank() }?.let { "★ $it" }, year.takeIf { it.isNotBlank() },
                    runtime.takeIf { it.isNotBlank() },
                ).joinToString("   •   ")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (meta.isNotBlank()) Text(meta, color = Palette.textMuted, fontSize = 19.sp, fontWeight = FontWeight.Medium)
                    if (cert.isNotBlank()) {
                        Text(
                            cert, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 14.dp).clip(RoundedCornerShape(5.dp))
                                .background(Color.White.copy(alpha = 0.22f)).padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                if (genres.isNotBlank()) Text(genres, color = Color.White.copy(alpha = 0.8f), fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(12.dp))
                if (desc.isNotBlank()) {
                    Text(desc, color = Color.White.copy(alpha = 0.88f), fontSize = 17.sp, maxLines = if (episodes.isEmpty()) 6 else 3, overflow = TextOverflow.Ellipsis, lineHeight = 24.sp)
                }
                if (cast.isNotBlank()) Text("Cast: $cast", color = Palette.textMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    FocusCard(Modifier.height(54.dp).width(300.dp), RoundedCornerShape(27.dp), onPrimary, primary) {
                        Box(Modifier.fillMaxSize().background(accent), contentAlignment = Alignment.Center) {
                            Text(primaryLabel, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (hasTrailer) {
                        FocusCard(Modifier.height(54.dp).width(170.dp), RoundedCornerShape(27.dp), onTrailer) {
                            Box(Modifier.fillMaxSize().background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                                Text("▶  Trailer", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (showRestart) {
                        FocusCard(Modifier.height(54.dp).width(190.dp), RoundedCornerShape(27.dp), onRestart) {
                            Box(Modifier.fillMaxSize().background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                                Text("Start over", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                if (episodes.isNotEmpty()) {
                    Spacer(Modifier.height(22.dp))
                    if (seasons.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp)) {
                            itemsIndexed(seasons) { _, sn ->
                                FocusCard(Modifier.height(40.dp).width(130.dp), RoundedCornerShape(20.dp), { season = sn }) {
                                    Box(
                                        Modifier.fillMaxSize().background(if (sn == season) accent else Color(0x33FFFFFF)),
                                        contentAlignment = Alignment.Center,
                                    ) { Text("Season $sn", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                                }
                            }
                        }
                    }
                    val seasonEpisodes = episodes.withIndex().filter { it.value.season == season }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(vertical = 10.dp, horizontal = 4.dp)) {
                        itemsIndexed(seasonEpisodes) { _, iv ->
                            val ep = iv.value
                            val pos = savedByUrl[ep.url] ?: 0L
                            FocusCard(Modifier.width(210.dp).height(92.dp), RoundedCornerShape(14.dp), { onEpisode(iv.index) }) {
                                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Palette.cardTop, Palette.cardBottom))))
                                Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.Center) {
                                    Text("Episode ${ep.number}", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                    if (ep.title.isNotBlank()) {
                                        Text(ep.title, color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (pos > 5_000) Text("▶ ${mmss(pos)}", color = Color(0xFF9FE0FF), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
