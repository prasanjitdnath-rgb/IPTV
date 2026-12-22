package com.iptvsuite.tv

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.iptvsuite.core.Channel
import com.iptvsuite.core.Episode
import com.iptvsuite.core.HistoryItem
import com.iptvsuite.core.Repo
import com.iptvsuite.core.TvSettings
import com.iptvsuite.core.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HomeState(
    val loaded: Boolean = false,
    val error: String? = null,
    val settings: TvSettings = TvSettings(),
    val videos: List<VideoItem> = emptyList(),
    val episodes: List<Episode> = emptyList(),
    val favorites: List<Channel> = emptyList(),
    val history: List<HistoryItem> = emptyList(),
)

class HomeViewModel(private val app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state

    @Volatile private var busy = false

    /** Reloads this TV's own watch history (cheap, local). */
    fun reloadHistory() {
        viewModelScope.launch {
            val h = withContext(Dispatchers.IO) { LocalHistory.load(app) }
            _state.update { it.copy(history = h) }
        }
    }

    /** Pulls the latest content and settings from MySQL. Safe to call often. */
    fun refresh() {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                val d = Repo.loadHome()
                val h = withContext(Dispatchers.IO) { LocalHistory.load(app) }
                TvPrefs.save(app, d.settings)
                _state.value = HomeState(
                    loaded = true, settings = d.settings, videos = d.videos,
                    episodes = d.episodes, favorites = d.favorites, history = h,
                )
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "Could not reach the server") }
            } finally {
                busy = false
            }
        }
    }
}
