package com.iptvsuite.mobile

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.iptvsuite.core.Channel
import com.iptvsuite.core.DEFAULT_LIST
import com.iptvsuite.core.Episode
import com.iptvsuite.core.IptvSource
import com.iptvsuite.core.M3uParser
import com.iptvsuite.core.Repo
import com.iptvsuite.core.MediaMeta
import com.iptvsuite.core.MetaLookup
import com.iptvsuite.core.TvSettings
import com.iptvsuite.core.VideoItem
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val ready: Boolean = false,
    val error: String? = null,
    val busy: Boolean = false,
    val sources: List<IptvSource> = emptyList(),
    val videos: List<VideoItem> = emptyList(),
    val favorites: List<Channel> = emptyList(),
    val settings: TvSettings = TvSettings(),
    val selectedSourceId: Int? = null,
    val channels: List<Channel> = emptyList(),
    val channelsLoading: Boolean = false,
    val channelsError: String? = null,
    /** Custom list that newly starred channels are added to. */
    val activeList: String = DEFAULT_LIST,
    /** Your own free TMDB key, kept only on this phone. */
    val tmdbKey: String = "",
    val omdbKey: String = "",
    val episodes: List<Episode> = emptyList(),
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("controller", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(
        UiState(
            activeList = prefs.getString("active_list", DEFAULT_LIST) ?: DEFAULT_LIST,
            tmdbKey = prefs.getString("tmdb_key", "") ?: "",
            omdbKey = prefs.getString("omdb_key", "") ?: "",
        )
    )
    val state: StateFlow<UiState> = _state.asStateFlow()

    /** One-off messages for the snackbar. */
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    private val cache = HashMap<Int, List<Channel>>()

    init {
        reload()
    }

    // ───────── loading ─────────

    fun reload() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            try {
                refreshData()
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = e.message ?: "Connection failed") }
            }
        }
    }

    private suspend fun refreshData() {
        val d = Repo.loadAll()
        _state.update {
            it.copy(
                ready = true, busy = false, error = null,
                sources = d.sources, videos = d.videos, favorites = d.favorites, settings = d.settings,
                episodes = d.episodes,
            )
        }
        val cur = _state.value.selectedSourceId
        if (cur == null || d.sources.none { it.id == cur }) {
            val next = d.sources.firstOrNull()?.id
            if (next == null) {
                _state.update { it.copy(selectedSourceId = null, channels = emptyList(), channelsLoading = false) }
            } else {
                selectSource(next)
            }
        }
    }

    fun selectSource(id: Int, force: Boolean = false) {
        val src = _state.value.sources.firstOrNull { it.id == id } ?: return
        _state.update { it.copy(selectedSourceId = id, channelsLoading = true, channelsError = null) }
        viewModelScope.launch {
            try {
                val list = (if (force) null else cache[id]) ?: M3uParser.fetch(src.url).also { cache[id] = it }
                _state.update {
                    if (it.selectedSourceId == id) it.copy(channels = list, channelsLoading = false) else it
                }
            } catch (e: Exception) {
                _state.update {
                    if (it.selectedSourceId == id) {
                        it.copy(channels = emptyList(), channelsLoading = false, channelsError = e.message ?: "Could not load playlist")
                    } else it
                }
            }
        }
    }

    private fun act(okMessage: String?, block: suspend () -> Unit) = viewModelScope.launch {
        _state.update { it.copy(busy = true) }
        try {
            block()
            okMessage?.let { messages.tryEmit(it) }
            refreshData()
        } catch (e: Exception) {
            messages.tryEmit("Failed: ${e.message ?: "unknown error"}")
            _state.update { it.copy(busy = false) }
        }
    }

    // ───────── IPTV sources ─────────

    fun addSource(name: String, url: String) {
        act("IPTV link added") { Repo.addSource(name, url) }.invokeOnCompletion { cause ->
            if (cause == null) _state.value.sources.lastOrNull()?.let { selectSource(it.id) }
        }
    }

    fun deleteSource(id: Int) {
        act("IPTV link removed") {
            Repo.deleteSource(id)
            cache.remove(id)
        }
    }

    // ───────── favourites + custom lists ─────────

    fun setActiveList(name: String) {
        val n = name.trim().ifBlank { DEFAULT_LIST }.take(80)
        prefs.edit().putString("active_list", n).apply()
        _state.update { it.copy(activeList = n) }
    }

    fun toggleFavorite(ch: Channel) {
        val isFav = _state.value.favorites.any { it.streamUrl == ch.streamUrl }
        val max = _state.value.settings.maxFavorites
        if (!isFav && max > 0 && _state.value.favorites.size >= max) {
            messages.tryEmit("Favourite limit reached ($max). Remove one or raise the limit in TV Settings.")
            return
        }
        val toAdd = ch.copy(listName = _state.value.activeList)
        _state.update { s ->
            s.copy(favorites = if (isFav) s.favorites.filterNot { it.streamUrl == ch.streamUrl } else s.favorites + toAdd)
        }
        viewModelScope.launch {
            try {
                if (isFav) Repo.removeFavorite(ch.streamUrl) else Repo.addFavorite(toAdd)
            } catch (e: Exception) {
                messages.tryEmit("Couldn't update favourite: ${e.message ?: "unknown error"}")
                runCatching { refreshData() }
            }
        }
    }

    // ───────── movies / videos ─────────

    fun saveVideo(v: VideoItem) {
        val max = _state.value.settings.maxMovies
        if (v.id == 0 && max > 0 && _state.value.videos.size >= max) {
            messages.tryEmit("Video limit reached ($max). Delete one or raise the limit in TV Settings.")
            return
        }
        act(if (v.id == 0) "Video added" else "Video updated") { Repo.saveVideo(v) }
    }

    fun deleteVideo(id: Int) {
        act("Video deleted") { Repo.deleteVideo(id) }
    }

    fun setTmdbKey(key: String) {
        prefs.edit().putString("tmdb_key", key.trim()).apply()
        _state.update { it.copy(tmdbKey = key.trim()) }
    }

    fun setOmdbKey(key: String) {
        prefs.edit().putString("omdb_key", key.trim()).apply()
        _state.update { it.copy(omdbKey = key.trim()) }
    }

    /** Searches IMDb (via OMDb) first, TMDB second. [query] may also be an IMDb link. Calls back on the main thread. */
    fun searchMeta(query: String, done: (List<MediaMeta>?, String?) -> Unit) {
        val st = _state.value
        viewModelScope.launch {
            try {
                done(MetaLookup.search(st.omdbKey, st.tmdbKey, query), null)
            } catch (e: Exception) {
                done(null, e.message ?: "Lookup failed")
            }
        }
    }

    /** Fetches the full details (rating, runtime, certificate, cast, trailer …) for a chosen result. */
    fun completeMeta(pick: MediaMeta, done: (MediaMeta?, String?) -> Unit) {
        val st = _state.value
        viewModelScope.launch {
            try {
                done(MetaLookup.complete(st.omdbKey, st.tmdbKey, pick), null)
            } catch (e: Exception) {
                done(null, e.message ?: "Lookup failed")
            }
        }
    }

    // ───────── TV settings ─────────

    fun saveSettings(s: TvSettings) {
        act("Saved — the TV updates within seconds") { Repo.saveSettings(s) }
    }

    // ───────── web-series episodes ─────────

    fun saveEpisode(e: Episode) {
        act(if (e.id == 0) "Episode added" else "Episode updated") { Repo.saveEpisode(e) }
    }

    fun addEpisodes(list: List<Episode>) {
        if (list.isEmpty()) return
        act("${list.size} episodes added") { Repo.addEpisodes(list) }
    }

    fun deleteEpisode(id: Int) {
        act("Episode deleted") { Repo.deleteEpisode(id) }
    }
}
