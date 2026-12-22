package com.iptvsuite.core

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class TmdbHit(
    val title: String,
    val year: String,
    val rating: String,
    val overview: String,
    val posterUrl: String,
    val backdropUrl: String,
)

/** Optional metadata lookup (poster, description, rating). Needs the user's own free TMDB API key. */
object Tmdb {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    suspend fun search(apiKey: String, query: String): List<TmdbHit> = withContext(Dispatchers.IO) {
        val url = "https://api.themoviedb.org/3/search/multi?api_key=${enc(apiKey.trim())}&include_adult=false&query=${enc(query.trim())}"
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 12_000
        conn.readTimeout = 15_000
        try {
            val code = conn.responseCode
            if (code == 401) throw IllegalStateException("TMDB rejected the API key")
            if (code !in 200..299) throw IllegalStateException("TMDB error $code")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONObject(body).optJSONArray("results")
            val out = ArrayList<TmdbHit>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val type = o.optString("media_type")
                    if (type != "movie" && type != "tv") continue
                    val title = o.optString("title").ifBlank { o.optString("name") }
                    if (title.isBlank()) continue
                    val date = o.optString("release_date").ifBlank { o.optString("first_air_date") }
                    val vote = o.optDouble("vote_average", 0.0)
                    val poster = o.optString("poster_path")
                    val backdrop = o.optString("backdrop_path")
                    out.add(
                        TmdbHit(
                            title = title,
                            year = date.take(4),
                            rating = if (vote > 0) "%.1f".format(vote) else "",
                            overview = o.optString("overview"),
                            posterUrl = if (poster.isNotBlank() && poster != "null") "https://image.tmdb.org/t/p/w500$poster" else "",
                            backdropUrl = if (backdrop.isNotBlank() && backdrop != "null") "https://image.tmdb.org/t/p/w1280$backdrop" else "",
                        )
                    )
                    if (out.size >= 6) break
                }
            }
            out
        } finally {
            conn.disconnect()
        }
    }
}
