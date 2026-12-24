package com.iptvsuite.core

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import androidx.core.text.HtmlCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Everything the apps can fill in automatically for a movie or series. */
data class MediaMeta(
    val title: String,
    val year: String = "",
    val rating: String = "",
    val overview: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val runtime: String = "",
    val certificate: String = "",
    val genres: String = "",
    val cast: String = "",
    val imdbId: String = "",
    val trailerUrl: String = "",
    val tmdbId: Int = 0,
    val tmdbType: String = "",
)

private fun enc(s: String) = URLEncoder.encode(s.trim(), "UTF-8")

private suspend fun httpJson(url: String): JSONObject = withContext(Dispatchers.IO) {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 12_000
    conn.readTimeout = 15_000
    try {
        val code = conn.responseCode
        if (code == 401) throw IllegalStateException("The API key was rejected")
        if (code !in 200..299) throw IllegalStateException("Lookup failed (HTTP $code)")
        JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
    } finally {
        conn.disconnect()
    }
}

private fun JSONObject.str(key: String): String {
    val v = optString(key).trim()
    return if (v.isEmpty() || v.equals("N/A", true) || v == "null") "" else v
}

/**
 * IMDb data (rating, poster, runtime, certificate, genres, cast) through OMDb, a free API
 * that serves IMDb's information. imdb.com itself can't be read directly by apps.
 */
object Omdb {
    private const val BASE = "https://www.omdbapi.com/"

    suspend fun search(key: String, query: String): List<MediaMeta> {
        val o = httpJson("$BASE?apikey=${enc(key)}&s=${enc(query)}")
        if (!o.optString("Response").equals("True", true)) {
            if (o.optString("Error").contains("API key", true)) throw IllegalStateException("OMDb rejected the API key")
            return emptyList()
        }
        val arr = o.optJSONArray("Search") ?: return emptyList()
        val out = ArrayList<MediaMeta>()
        for (i in 0 until arr.length()) {
            val x = arr.optJSONObject(i) ?: continue
            val type = x.optString("Type")
            if (type != "movie" && type != "series") continue
            out.add(
                MediaMeta(
                    title = x.str("Title"), year = x.str("Year").take(4), posterUrl = x.str("Poster"),
                    imdbId = x.str("imdbID"), tmdbType = if (type == "series") "tv" else "movie",
                )
            )
            if (out.size >= 8) break
        }
        return out
    }

    suspend fun details(key: String, imdbId: String): MediaMeta? {
        val o = httpJson("$BASE?apikey=${enc(key)}&i=${enc(imdbId)}&plot=full")
        if (!o.optString("Response").equals("True", true)) return null
        val rated = o.str("Rated").let { if (it.equals("Not Rated", true) || it.equals("Unrated", true)) "" else it }
        return MediaMeta(
            title = o.str("Title"), year = o.str("Year").take(4), rating = o.str("imdbRating"),
            overview = o.str("Plot"), posterUrl = o.str("Poster"), runtime = o.str("Runtime"),
            certificate = rated, genres = o.str("Genre"), cast = o.str("Actors"),
            imdbId = o.str("imdbID").ifBlank { imdbId }, tmdbType = if (o.optString("Type") == "series") "tv" else "movie",
        )
    }
}

/**
 * IMDb without any API key: the public autosuggest endpoint for searching, and the structured data
 * (JSON-LD / Next.js data) that every title page embeds for details. One request per title, only when
 * the user taps a result. IMDb's terms don't allow automated access, so it can be blocked at any time;
 * the OMDb / TMDB keys are the fallback.
 */
object Imdb {
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
    private val ldRegex = Regex("<script[^>]*type=\"application/ld\\+json\"[^>]*>(.*?)</script>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val nextRegex = Regex("<script id=\"__NEXT_DATA__\" type=\"application/json\">(.*?)</script>", RegexOption.DOT_MATCHES_ALL)
    private val durationRegex = Regex("^PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?$")
    private val imgSuffix = Regex("\\._V1_.*\\.(jpg|jpeg|png)$", RegexOption.IGNORE_CASE)

    private suspend fun get(url: String, json: Boolean = false): String = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 12_000
        conn.readTimeout = 20_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", UA)
        conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        conn.setRequestProperty("Accept", if (json) "application/json" else "text/html,application/xhtml+xml")
        try {
            val code = conn.responseCode
            if (code == 202 || code == 403 || code == 405 || code == 429 || code == 503) {
                throw IllegalStateException("IMDb refused the request (HTTP $code) — its bot protection blocked it")
            }
            if (code !in 200..299) throw IllegalStateException("IMDb answered HTTP $code")
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun decode(s: String): String = HtmlCompat.fromHtml(s, HtmlCompat.FROM_HTML_MODE_LEGACY).toString().trim()

    private fun resize(url: String, width: Int = 500): String = imgSuffix.replace(url) { "._V1_UX${width}_.${it.groupValues[1]}" }

    private fun isoMinutes(d: String): String {
        val m = durationRegex.find(d) ?: return ""
        var min = (m.groupValues[1].toIntOrNull() ?: 0) * 60 + (m.groupValues[2].toIntOrNull() ?: 0)
        if (min == 0 && (m.groupValues[3].toIntOrNull() ?: 0) > 0) min = 1
        return if (min > 0) "$min min" else ""
    }

    /** Title search without a key. */
    suspend fun suggest(query: String): List<MediaMeta> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val first = if (q[0] in 'a'..'z' || q[0] in '0'..'9') q[0] else 'x'
        val o = JSONObject(get("https://v3.sg.media-imdb.com/suggestion/$first/${URLEncoder.encode(q, "UTF-8").replace("+", "%20")}.json", true))
        val arr = o.optJSONArray("d") ?: return emptyList()
        val out = ArrayList<MediaMeta>()
        for (i in 0 until arr.length()) {
            val x = arr.optJSONObject(i) ?: continue
            val id = x.optString("id")
            val qid = x.optString("qid")
            if (!id.startsWith("tt") || qid !in setOf("movie", "tvSeries", "tvMiniSeries", "tvMovie", "video", "tvSpecial")) continue
            out.add(
                MediaMeta(
                    title = x.optString("l").ifBlank { id }, year = if (x.has("y")) x.optInt("y").toString() else "",
                    posterUrl = x.optJSONObject("i")?.optString("imageUrl").orEmpty(), imdbId = id,
                    tmdbType = if (qid == "tvSeries" || qid == "tvMiniSeries") "tv" else "movie",
                )
            )
            if (out.size >= 8) break
        }
        return out
    }

    /** Reads a title page. Throws with a readable message when IMDb blocks the request or changes its layout. */
    suspend fun scrape(imdbId: String): MediaMeta = parse(get("https://www.imdb.com/title/$imdbId/"), imdbId)

    internal fun parse(html: String, imdbId: String): MediaMeta {
        var ld: JSONObject? = null
        for (m in ldRegex.findAll(html)) {
            val raw = m.groupValues[1].trim()
            val j = try {
                if (raw.startsWith("[")) JSONArray(raw).optJSONObject(0) else JSONObject(raw)
            } catch (e: Exception) { null }
            if (j != null && j.has("name")) { ld = j; break }
        }
        val nd: JSONObject? = nextRegex.find(html)?.let {
            try {
                JSONObject(it.groupValues[1]).optJSONObject("props")?.optJSONObject("pageProps")?.optJSONObject("aboveTheFoldData")
            } catch (e: Exception) { null }
        }
        if (ld == null && nd == null) throw IllegalStateException("The IMDb page layout was not recognised")

        var title = ""; var overview = ""; var poster = ""; var rating = ""; var cert = ""; var genres = ""
        var year = ""; var runtime = ""; var cast = ""; var series = false

        if (ld != null) {
            title = decode(ld.optString("name"))
            overview = decode(ld.optString("description"))
            val img = ld.opt("image")
            val imgUrl = when (img) {
                is String -> img
                is JSONObject -> img.optString("url")
                is JSONArray -> img.optString(0)
                else -> ""
            }
            if (imgUrl.isNotBlank()) poster = resize(imgUrl)
            ld.optJSONObject("aggregateRating")?.let { r ->
                val v = r.optDouble("ratingValue", 0.0)
                if (v > 0) rating = "%.1f".format(v)
            }
            cert = decode(ld.optString("contentRating"))
            val g = ld.opt("genre")
            genres = decode(
                when (g) {
                    is JSONArray -> (0 until g.length()).joinToString(", ") { g.optString(it) }
                    is String -> g
                    else -> ""
                }
            )
            year = ld.optString("datePublished").take(4)
            runtime = isoMinutes(ld.optString("duration"))
            ld.optJSONArray("actor")?.let { a ->
                cast = (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("name")?.takeIf { n -> n.isNotBlank() } }
                    .take(4).joinToString(", ") { decode(it) }
            }
            val type = ld.optString("@type")
            series = type == "TVSeries" || type == "TVMiniSeries"
        }
        if (nd != null) {
            if (title.isBlank()) title = decode(nd.optJSONObject("titleText")?.optString("text").orEmpty())
            if (overview.isBlank()) overview = decode(nd.optJSONObject("plot")?.optJSONObject("plotText")?.optString("plainText").orEmpty())
            if (poster.isBlank()) nd.optJSONObject("primaryImage")?.optString("url")?.takeIf { it.isNotBlank() }?.let { poster = resize(it) }
            if (rating.isBlank()) nd.optJSONObject("ratingsSummary")?.optDouble("aggregateRating", 0.0)?.takeIf { it > 0 }?.let { rating = "%.1f".format(it) }
            if (cert.isBlank()) cert = decode(nd.optJSONObject("certificate")?.optString("rating").orEmpty())
            if (year.isBlank()) nd.optJSONObject("releaseYear")?.optInt("year", 0)?.takeIf { it > 0 }?.let { year = it.toString() }
            if (runtime.isBlank()) nd.optJSONObject("runtime")?.optInt("seconds", 0)?.takeIf { it > 0 }?.let { runtime = "${maxOf(1, Math.round(it / 60f))} min" }
            if (genres.isBlank()) {
                nd.optJSONObject("genres")?.optJSONArray("genres")?.let { a ->
                    genres = (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("text")?.takeIf { t -> t.isNotBlank() } }.joinToString(", ")
                }
            }
            if (ld == null) {
                val tid = nd.optJSONObject("titleType")?.optString("id").orEmpty()
                series = tid == "tvSeries" || tid == "tvMiniSeries"
            }
        }
        if (title.isBlank()) throw IllegalStateException("No details found on the IMDb page")
        return MediaMeta(
            title = title, year = year, rating = rating, overview = overview, posterUrl = poster, runtime = runtime,
            certificate = cert, genres = genres, cast = cast, imdbId = imdbId, tmdbType = if (series) "tv" else "movie",
        )
    }

    /** Best-effort trailer: the first result of a YouTube search (flagged to the user so it gets checked). */
    suspend fun youtubeTrailer(title: String, year: String): String {
        val html = get("https://www.youtube.com/results?search_query=" + URLEncoder.encode("$title $year official trailer".trim(), "UTF-8"))
        val id = Regex("\"videoId\":\"([A-Za-z0-9_-]{11})\"").find(html)?.groupValues?.get(1) ?: return ""
        return "https://www.youtube.com/watch?v=$id"
    }
}

/** Trailer, backdrop and fallback details from TMDB (needs the user's own free key). */
object Tmdb {
    private const val BASE = "https://api.themoviedb.org/3"

    suspend fun search(key: String, query: String): List<MediaMeta> {
        val o = httpJson("$BASE/search/multi?api_key=${enc(key)}&include_adult=false&query=${enc(query)}")
        val arr = o.optJSONArray("results") ?: return emptyList()
        val out = ArrayList<MediaMeta>()
        for (i in 0 until arr.length()) {
            val x = arr.optJSONObject(i) ?: continue
            val type = x.optString("media_type")
            if (type != "movie" && type != "tv") continue
            val title = x.str("title").ifBlank { x.str("name") }
            if (title.isBlank()) continue
            val vote = x.optDouble("vote_average", 0.0)
            out.add(
                MediaMeta(
                    title = title, year = x.str("release_date").ifBlank { x.str("first_air_date") }.take(4),
                    rating = if (vote > 0) "%.1f".format(vote) else "", overview = x.str("overview"),
                    posterUrl = x.str("poster_path").let { if (it.isBlank()) "" else "https://image.tmdb.org/t/p/w500$it" },
                    backdropUrl = x.str("backdrop_path").let { if (it.isBlank()) "" else "https://image.tmdb.org/t/p/w1280$it" },
                    tmdbId = x.optInt("id"), tmdbType = type,
                )
            )
            if (out.size >= 8) break
        }
        return out
    }

    /** Details + trailer for a title. Finds the TMDB id from the IMDb id when needed. Null if not found. */
    suspend fun extra(key: String, m: MediaMeta): MediaMeta? {
        var id = m.tmdbId
        var type = m.tmdbType.ifBlank { "movie" }
        if (id == 0 && m.imdbId.isNotBlank()) {
            val f = httpJson("$BASE/find/${enc(m.imdbId)}?api_key=${enc(key)}&external_source=imdb_id")
            val movie = f.optJSONArray("movie_results")?.optJSONObject(0)
            val tv = f.optJSONArray("tv_results")?.optJSONObject(0)
            val hit = movie ?: tv ?: return null
            type = if (movie != null) "movie" else "tv"
            id = hit.optInt("id")
        }
        if (id == 0) return null
        val d = httpJson("$BASE/$type/$id?api_key=${enc(key)}&append_to_response=videos")

        var trailer = ""
        val vids = d.optJSONObject("videos")?.optJSONArray("results")
        if (vids != null) {
            var best = -1
            for (i in 0 until vids.length()) {
                val v = vids.optJSONObject(i) ?: continue
                if (v.optString("site") != "YouTube" || v.optString("key").isBlank()) continue
                val score = (if (v.optString("type") == "Trailer") 2 else if (v.optString("type") == "Teaser") 1 else 0) * 2 +
                    (if (v.optBoolean("official")) 1 else 0)
                if (score > best) { best = score; trailer = "https://www.youtube.com/watch?v=" + v.optString("key") }
            }
        }
        val minutes = if (type == "movie") d.optInt("runtime") else d.optJSONArray("episode_run_time")?.optInt(0) ?: 0
        val genres = d.optJSONArray("genres")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.str("name")?.ifBlank { null } } }.orEmpty()
        val vote = d.optDouble("vote_average", 0.0)
        return MediaMeta(
            title = d.str("title").ifBlank { d.str("name") },
            year = d.str("release_date").ifBlank { d.str("first_air_date") }.take(4),
            rating = if (vote > 0) "%.1f".format(vote) else "", overview = d.str("overview"),
            posterUrl = d.str("poster_path").let { if (it.isBlank()) "" else "https://image.tmdb.org/t/p/w500$it" },
            backdropUrl = d.str("backdrop_path").let { if (it.isBlank()) "" else "https://image.tmdb.org/t/p/w1280$it" },
            runtime = if (minutes > 0) "$minutes min" else "", genres = genres.joinToString(", "),
            imdbId = d.str("imdb_id"), trailerUrl = trailer, tmdbId = id, tmdbType = type,
        )
    }
}

/** IMDb first (read directly, no key), OMDb / TMDB (keys optional) as fallback and for trailer + backdrop. */
object MetaLookup {
    private val imdbIdRegex = Regex("tt\\d{6,10}")

    suspend fun search(omdbKey: String, tmdbKey: String, query: String): List<MediaMeta> {
        // an IMDb link or id (…/title/tt1375666/) is accepted directly
        imdbIdRegex.find(query)?.value?.let { return listOf(MediaMeta(title = it, imdbId = it)) }
        val haveKeys = omdbKey.isNotBlank() || tmdbKey.isNotBlank()
        try {
            val r = Imdb.suggest(query)
            if (r.isNotEmpty()) return r
        } catch (e: Exception) {
            if (!haveKeys) throw e
        }
        return when {
            omdbKey.isNotBlank() -> Omdb.search(omdbKey, query)
            tmdbKey.isNotBlank() -> Tmdb.search(tmdbKey, query)
            else -> emptyList()
        }
    }

    suspend fun complete(omdbKey: String, tmdbKey: String, pick: MediaMeta): MediaMeta {
        var m = pick
        var imdbError: String? = null
        if (m.imdbId.isNotBlank()) {
            try {
                m = merge(Imdb.scrape(m.imdbId), m)
            } catch (e: Exception) {
                imdbError = e.message ?: "IMDb could not be read"
            }
            if (omdbKey.isNotBlank()) {
                try { Omdb.details(omdbKey, m.imdbId)?.let { m = merge(m, it) } } catch (e: Exception) { /* optional */ }
            }
        }
        if (tmdbKey.isNotBlank()) {
            try { Tmdb.extra(tmdbKey, m)?.let { m = merge(m, it) } } catch (e: Exception) { /* optional */ }
        }
        if (m.trailerUrl.isBlank() && m.title.isNotBlank() && !imdbIdRegex.matches(m.title)) {
            try { m = m.copy(trailerUrl = Imdb.youtubeTrailer(m.title, m.year)) } catch (e: Exception) { /* optional */ }
        }
        if (imdbIdRegex.matches(m.title) || (m.overview.isBlank() && m.rating.isBlank() && m.posterUrl.isBlank())) {
            throw IllegalStateException(
                (imdbError?.let { "IMDb: $it. " } ?: "No details were found. ") +
                    "Add an OMDb or TMDB key in TV Settings as a fallback, or fill the details by hand."
            )
        }
        return m
    }

    /** [a] wins; blanks are filled from [b]. */
    private fun merge(a: MediaMeta, b: MediaMeta) = MediaMeta(
        title = a.title.takeIf { it.isNotBlank() && !imdbIdRegex.matches(it) } ?: b.title,
        year = a.year.ifBlank { b.year }, rating = a.rating.ifBlank { b.rating }, overview = a.overview.ifBlank { b.overview },
        posterUrl = a.posterUrl.ifBlank { b.posterUrl }, backdropUrl = a.backdropUrl.ifBlank { b.backdropUrl },
        runtime = a.runtime.ifBlank { b.runtime }, certificate = a.certificate.ifBlank { b.certificate },
        genres = a.genres.ifBlank { b.genres }, cast = a.cast.ifBlank { b.cast }, imdbId = a.imdbId.ifBlank { b.imdbId },
        trailerUrl = a.trailerUrl.ifBlank { b.trailerUrl }, tmdbId = if (a.tmdbId != 0) a.tmdbId else b.tmdbId,
        tmdbType = a.tmdbType.ifBlank { b.tmdbType },
    )
}
