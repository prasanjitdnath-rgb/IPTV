package com.iptvsuite.core

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

/** IMDb first (OMDb), TMDB second: poster, rating, runtime, year, certificate, genres, cast, trailer. */
object MetaLookup {
    private val imdbIdRegex = Regex("tt\\d{6,10}")

    suspend fun search(omdbKey: String, tmdbKey: String, query: String): List<MediaMeta> {
        // an IMDb link or id (…/title/tt1375666/) is accepted directly
        imdbIdRegex.find(query)?.value?.let { return listOf(MediaMeta(title = it, imdbId = it)) }
        return when {
            omdbKey.isNotBlank() -> Omdb.search(omdbKey, query)
            tmdbKey.isNotBlank() -> Tmdb.search(tmdbKey, query)
            else -> throw IllegalStateException("Add an OMDb (IMDb) or TMDB API key in TV Settings first.")
        }
    }

    suspend fun complete(omdbKey: String, tmdbKey: String, pick: MediaMeta): MediaMeta {
        var m = pick
        if (omdbKey.isNotBlank() && m.imdbId.isNotBlank()) {
            Omdb.details(omdbKey, m.imdbId)?.let { m = merge(it, m) }
        }
        if (tmdbKey.isNotBlank()) {
            try {
                Tmdb.extra(tmdbKey, m)?.let { m = merge(m, it) }
            } catch (e: Exception) {
                // TMDB is only the second source: keep what we already have
            }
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
