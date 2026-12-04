package com.badboda.iptv.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.badboda.iptv.BadbodaApp
import com.badboda.iptv.data.Details
import com.badboda.iptv.data.Episode
import com.badboda.iptv.data.SeriesInfo
import com.badboda.iptv.data.TmdbApi
import com.badboda.iptv.data.Item
import com.badboda.iptv.data.Library
import com.badboda.iptv.data.Programme
import com.badboda.iptv.data.Source
import com.badboda.iptv.data.favKey
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

data class UiState(
    val initialized: Boolean = false,
    val sources: List<Source> = emptyList(),
    val active: Source? = null,
    val library: Library? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val favorites: Set<String> = emptySet(),
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val store = (app as BadbodaApp).store
    private val repo = (app as BadbodaApp).repo

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    var selectedSeries by mutableStateOf<Item?>(null)
        private set

    var selectedMovie by mutableStateOf<Item?>(null)
        private set

    private var loadedFor: String? = null
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            combine(store.sources, store.activeId, store.favorites) { s, id, f -> Triple(s, id, f) }
                .collect { (sources, id, favs) ->
                    val active = sources.firstOrNull { it.id == id } ?: sources.firstOrNull()
                    _state.update { it.copy(initialized = true, sources = sources, active = active, favorites = favs) }
                    if (active == null) {
                        loadedFor = null
                        loadJob?.cancel()
                        _state.update { it.copy(library = null, loading = false, error = null) }
                    } else if (active.id != loadedFor) {
                        load(active, force = false)
                    }
                }
        }
    }

    private fun load(source: Source, force: Boolean) {
        loadedFor = source.id
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    loading = true,
                    error = null,
                    library = it.library?.takeIf { lib -> lib.sourceId == source.id },
                )
            }
            try {
                val lib = repo.library(source, force)
                _state.update { it.copy(library = lib, loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.message ?: e.javaClass.simpleName) }
            }
        }
    }

    fun refresh() {
        _state.value.active?.let { load(it, force = true) }
    }

    /** Checks the login (Xtream), saves the playlist and makes it active. */
    fun saveSource(source: Source, onResult: (Throwable?) -> Unit) {
        viewModelScope.launch {
            try {
                repo.verify(source)
                repo.invalidate(source.id)
                loadedFor = null
                store.save(source)
                onResult(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onResult(e)
            }
        }
    }

    fun deleteSource(source: Source) {
        viewModelScope.launch {
            repo.invalidate(source.id)
            store.delete(source.id)
        }
    }

    fun selectSource(source: Source) {
        viewModelScope.launch { store.setActive(source.id) }
    }

    fun isFavorite(item: Item): Boolean {
        val id = _state.value.active?.id ?: return false
        return favKey(id, item) in _state.value.favorites
    }

    fun toggleFavorite(item: Item) {
        val id = _state.value.active?.id ?: return
        viewModelScope.launch { store.toggleFavorite(favKey(id, item)) }
    }

    fun openSeries(item: Item) {
        selectedSeries = item
    }

    fun openMovie(item: Item) {
        selectedMovie = item
    }

    suspend fun movieDetails(item: Item): Details {
        val source = _state.value.active ?: return Details()
        return repo.movieDetails(source, item)
    }

    suspend fun seriesInfo(item: Item): SeriesInfo {
        val source = _state.value.active ?: return SeriesInfo(Details(), emptyList())
        return repo.seriesInfo(source, item)
    }

    suspend fun epg(item: Item, limit: Int): List<Programme> {
        val source = _state.value.active ?: return emptyList()
        return repo.epg(source, item, limit)
    }

    // --- TMDB (online movie / series info) ---

    var tmdbToken by mutableStateOf(repo.tmdb.token)
        private set

    fun saveTmdbToken(token: String) {
        repo.tmdb.token = token
        tmdbToken = repo.tmdb.token
    }

    suspend fun tmdbSearch(query: String, tv: Boolean): List<TmdbApi.Candidate> = repo.tmdbSearch(query, tv)

    fun setTmdbMatch(item: Item, tv: Boolean, id: Int?) = repo.setTmdbMatch(item, tv, id)
}
