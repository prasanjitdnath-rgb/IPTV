package com.iptvsuite.core

const val DEFAULT_LIST = "Favourites"
const val KIND_MOVIE = "movie"
const val KIND_SERIES = "series"

data class IptvSource(val id: Int, val name: String, val url: String)

data class Channel(
    val name: String,
    val logoUrl: String,
    val streamUrl: String,
    val group: String,
    /** Custom channel list this favourite belongs to. */
    val listName: String = DEFAULT_LIST,
) {
    /** iptv-org lists several categories separated by ';' */
    val groups: List<String>
        get() = group.split(';').map { it.trim() }.filter { it.isNotEmpty() }
}

data class VideoItem(
    val id: Int,
    val name: String,
    val imageUrl: String,
    val videoUrl: String,
    val description: String = "",
    val rating: String = "",
    val year: String = "",
    val backdropUrl: String = "",
    /** "movie" or "series" (a series has episodes grouped in seasons). */
    val kind: String = KIND_MOVIE,
    val trailerUrl: String = "",
    val runtime: String = "",
    val certificate: String = "",
    val genres: String = "",
    val imdbId: String = "",
    val cast: String = "",
) {
    val isSeries: Boolean get() = kind == KIND_SERIES
}

/** One part of a web series. */
data class Episode(
    val id: Int,
    val mediaId: Int,
    val season: Int,
    val number: Int,
    val title: String,
    val url: String,
) {
    val label: String get() = "S$season E$number"
    val display: String get() = if (title.isBlank()) label else "$label · $title"
}

/** Something this TV played (kept on each TV, never shared): movies with a resume position, or recently watched channels. */
data class HistoryItem(
    val url: String,
    val name: String,
    val imageUrl: String,
    val live: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long = 0,
    /** Series this episode belongs to (0 = not a series). */
    val mediaId: Int = 0,
) {
    val progress: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/** Every value here can be changed from the mobile app and is applied by the TV app. */
data class TvSettings(
    val appTitle: String = "Smart TV",
    val logoUrl: String = "",
    val accentColor: String = "#2D7BFF",
    val moviesTitle: String = "Movies & Videos",
    val channelsTitle: String = "Favourite Channels",
    val showMovies: Boolean = true,
    val showChannels: Boolean = true,
    val showClock: Boolean = true,
    /** Maximum number of movies/videos and favourite channels. 0 = unlimited. */
    val maxMovies: Int = 30,
    val maxFavorites: Int = 60,
    /** Preferred audio / subtitle language as ISO code ("hi", "bn", "en"…). Empty = automatic / off. */
    val audioLang: String = "",
    val subtitleLang: String = "",
) {
    fun toMap(): Map<String, String> = mapOf(
        "app_title" to appTitle,
        "logo_url" to logoUrl,
        "accent_color" to accentColor,
        "movies_title" to moviesTitle,
        "channels_title" to channelsTitle,
        "show_movies" to if (showMovies) "1" else "0",
        "show_channels" to if (showChannels) "1" else "0",
        "show_clock" to if (showClock) "1" else "0",
        "max_movies" to maxMovies.toString(),
        "max_favorites" to maxFavorites.toString(),
        "audio_lang" to audioLang,
        "subtitle_lang" to subtitleLang,
    )

    companion object {
        fun fromMap(m: Map<String, String>): TvSettings {
            val d = TvSettings()
            fun flag(key: String, def: Boolean) = m[key]?.let { it == "1" } ?: def
            return TvSettings(
                appTitle = m["app_title"] ?: d.appTitle,
                logoUrl = m["logo_url"] ?: d.logoUrl,
                accentColor = m["accent_color"] ?: d.accentColor,
                moviesTitle = m["movies_title"] ?: d.moviesTitle,
                channelsTitle = m["channels_title"] ?: d.channelsTitle,
                showMovies = flag("show_movies", d.showMovies),
                showChannels = flag("show_channels", d.showChannels),
                showClock = flag("show_clock", d.showClock),
                maxMovies = m["max_movies"]?.toIntOrNull()?.coerceAtLeast(0) ?: d.maxMovies,
                maxFavorites = m["max_favorites"]?.toIntOrNull()?.coerceAtLeast(0) ?: d.maxFavorites,
                audioLang = m["audio_lang"] ?: d.audioLang,
                subtitleLang = m["subtitle_lang"] ?: d.subtitleLang,
            )
        }
    }
}

/** What the TV home screen needs, fetched over a single DB connection. */
data class HomeData(
    val settings: TvSettings,
    val videos: List<VideoItem>,
    val favorites: List<Channel>,
    val episodes: List<Episode>,
)

/** What the mobile (admin) app needs. */
data class AdminData(
    val sources: List<IptvSource>,
    val videos: List<VideoItem>,
    val favorites: List<Channel>,
    val settings: TvSettings,
    val episodes: List<Episode>,
)
