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
import com.badboda.iptv.data.ContentKind
import com.badboda.iptv.data.Person
import com.badboda.iptv.data.PersonInfo
import com.badboda.iptv.data.TitleCleaner
import com.badboda.iptv.data.TitleRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.badboda.iptv.data.Source
import com.badboda.iptv.data.SourceType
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

    // --- In-app updates (sideloaded build) ---

    data class UpdateUi(
        val release: com.badboda.iptv.data.Updater.Release? = null,
        val downloadId: Long? = null,
        val progress: Float? = null,
        val checking: Boolean = false,
        val message: String? = null,
        val needsPermission: Boolean = false,
    )

    private val updater = (app as BadbodaApp).updater
    val updatesEnabled: Boolean get() = updater.enabled
    var update by mutableStateOf(UpdateUi())
        private set

    fun checkForUpdate(manual: Boolean) {
        viewModelScope.launch {
            update = update.copy(checking = true, message = null)
            try {
                val r = updater.check()
                update = when {
                    r == null -> update.copy(
                        checking = false,
                        message = if (manual) getApplication<Application>().getString(com.badboda.iptv.R.string.update_none) else null,
                    )
                    !manual && updater.skipped(r.versionCode) -> update.copy(checking = false)
                    else -> update.copy(checking = false, release = r)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                update = update.copy(checking = false, message = if (manual) describeError(getApplication(), e) else null)
            }
        }
    }

    fun skipUpdate() {
        update.release?.let { updater.skip(it.versionCode) }
        update = UpdateUi()
    }

    fun dismissUpdate() {
        update = UpdateUi(message = update.message)
    }

    /** Downloads the new APK, then opens Android's installer. */
    fun startUpdate() {
        val r = update.release ?: return
        val id = updater.startDownload(r)
        update = update.copy(downloadId = id, progress = 0f)
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(700)
                val p = withContext(Dispatchers.IO) { updater.progress(id) }
                update = update.copy(progress = p)
                if (p == 1f) {
                    update = update.copy(needsPermission = !updater.install(id))
                    break
                }
                if (p == -1f) break
            }
        }
    }

    fun installDownloadedUpdate() {
        val id = update.downloadId ?: return
        update = update.copy(needsPermission = !updater.install(id))
    }

    private var loadedFor: String? = null
    private var loadJob: Job? = null

    init {
        if (updater.dueForCheck()) checkForUpdate(manual = false)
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
        if (!force) {
            loadJob = viewModelScope.launch {
                val cached = repo.cachedLibrary(source)
                if (cached == null) {
                    fetch(source, force = false)
                    return@launch
                }
                // Instant start from the saved list; a day-old list is refreshed quietly behind it.
                _state.update { it.copy(library = cached, loading = false, error = null) }
                loadGuide(source, cached)
                if (repo.isStale(cached)) {
                    _state.update { it.copy(loading = true) }
                    try {
                        val fresh = repo.library(source, force = true)
                        _state.update { it.copy(library = fresh, loading = false) }
                        loadGuide(source, fresh)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // Keep showing the saved list; the next start will try again.
                        _state.update { it.copy(loading = false) }
                    }
                }
            }
            return
        }
        loadJob = viewModelScope.launch { fetch(source, force = true) }
    }

    private var guideJob: kotlinx.coroutines.Job? = null

    /** M3U playlists: the XMLTV programme guide, loaded in the background (cached for 12 h). */
    private fun loadGuide(source: Source, lib: com.badboda.iptv.data.Library) {
        if (source.type != com.badboda.iptv.data.SourceType.M3U) return
        guideJob?.cancel()
        guideJob = viewModelScope.launch {
            com.badboda.iptv.data.Xmltv.load(getApplication(), lib, source.epgUrl, source.userAgent)
        }
    }

    private suspend fun fetch(source: Source, force: Boolean) {
        run {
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
                loadGuide(source, lib)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = describeError(getApplication(), e)) }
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
                val checked = verifyWithUserAgents(source)
                repo.invalidate(checked.id)
                loadedFor = null
                val saved = store.save(checked)
                repo.invalidate(saved.id)
                onResult(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onResult(e)
            }
        }
    }

    /**
     * Logs in with the playlist's own User-Agent (or the default). If the server refuses it with
     * its own error code, tries the other well-known names and keeps the first one it accepts,
     * so playback and downloads use it too. A wrong password is reported at once.
     */
    private suspend fun verifyWithUserAgents(source: Source): Source {
        if (source.type != com.badboda.iptv.data.SourceType.XTREAM) return source
        val candidates = (listOf(source.userAgent.ifBlank { com.badboda.iptv.data.DEFAULT_USER_AGENT }) +
            com.badboda.iptv.data.FALLBACK_USER_AGENTS).distinct()
        var firstError: Exception? = null
        for (ua in candidates) {
            val attempt = source.copy(userAgent = ua)
            try {
                repo.verify(attempt)
                // Keep the field empty when the default works, so future default changes apply.
                return if (ua == com.badboda.iptv.data.DEFAULT_USER_AGENT && source.userAgent.isBlank()) source else attempt
            } catch (e: CancellationException) {
                throw e
            } catch (e: com.badboda.iptv.data.LoginFailedException) {
                throw e
            } catch (e: com.badboda.iptv.data.HttpStatusException) {
                if (firstError == null) firstError = e
            }
        }
        throw firstError ?: IllegalStateException("Login failed")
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

    /**
     * Debug / screenshots: a made-up playlist bundled in the debug build's assets, plus a few
     * favorites and "continue watching" entries so every home section shows up.
     */
    fun installDemo() {
        viewModelScope.launch {
            val demo = Source(id = "demo", name = "Demo", type = SourceType.M3U, url = "asset://demo/demo.m3u")
            if (_state.value.sources.none { it.id == demo.id }) store.save(demo) else store.setActive(demo.id)
            val lib = runCatching { repo.library(demo, force = false) }.getOrNull() ?: return@launch
            // Made-up titles: never look them up online.
            (lib.movies + lib.series).forEach { repo.setTmdbMatch(it, it.kind == ContentKind.SERIES, null) }
            val favs = _state.value.favorites
            (lib.movies.take(2) + lib.series.take(1) + lib.live.take(2)).forEach { item ->
                val key = favKey(demo.id, item)
                if (key !in favs) store.toggleFavorite(key)
            }
            val ctx = getApplication<Application>()
            val positions = com.badboda.iptv.data.ResumeStore.positions(ctx)
            lib.movies.drop(3).take(3).forEachIndexed { i, m ->
                val duration = 6_000_000L
                positions.edit().putLong(m.url, duration * (i + 2) / 6).apply()
                com.badboda.iptv.data.ResumeStore.save(ctx, m.url, m.name, m.logo, duration)
            }
        }
    }

    fun openMovie(item: Item) {
        selectedMovie = item
    }

    suspend fun movieDetails(item: Item): Details {
        val source = _state.value.active ?: return Details()
        return repo.movieDetails(source, item)
    }

    /** Provider info only (or the finished page if built before): instant. */
    suspend fun movieQuick(item: Item): Details {
        val source = _state.value.active ?: return Details()
        return repo.movieQuick(source, item)
    }

    suspend fun seriesQuick(item: Item): SeriesInfo {
        val source = _state.value.active ?: return SeriesInfo(Details(), emptyList())
        return repo.seriesQuick(source, item)
    }

    suspend fun seriesInfo(item: Item): SeriesInfo {
        val source = _state.value.active ?: return SeriesInfo(Details(), emptyList())
        return repo.seriesInfo(source, item)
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

    // --- Finding TMDB titles in the user's own library ---

    var selectedPerson by mutableStateOf<Person?>(null)
        private set

    fun openPerson(person: Person) {
        selectedPerson = person
    }

    private var indexedLibrary: Library? = null
    private var titleIndex: Map<String, List<Item>> = emptyMap()

    /** Movies + series by cleaned, normalised name; rebuilt only when the library changes. */
    private suspend fun titleIndex(lib: Library): Map<String, List<Item>> {
        if (indexedLibrary === lib) return titleIndex
        val index = withContext(Dispatchers.Default) {
            (lib.movies + lib.series).groupBy { TmdbApi.norm(TitleCleaner.clean(it.name).first) }
        }
        titleIndex = index
        indexedLibrary = lib
        return index
    }

    private suspend fun findInLibrary(refs: List<TitleRef>, exclude: Item? = null): List<Item> {
        val lib = _state.value.library ?: return emptyList()
        val index = titleIndex(lib)
        return withContext(Dispatchers.Default) {
            refs.asSequence().flatMap { ref ->
                listOfNotNull(ref.title, ref.original)
                    .map { TmdbApi.norm(TitleCleaner.clean(it).first) }
                    .filter { it.length >= 2 }
                    .distinct()
                    .flatMap { key -> index[key].orEmpty() }
                    .filter { (it.kind == ContentKind.SERIES) == ref.tv }
            }.filter { it.id != exclude?.id }.distinctBy { it.id }.take(30).toList()
        }
    }

    /** "More like this" that the user can actually watch. */
    suspend fun similarInLibrary(details: Details, item: Item): List<Item> =
        findInLibrary(repo.recommendations(details), exclude = item)

    /** Actor page: info + their movies / series found in the library. */
    suspend fun personPage(person: Person): Pair<PersonInfo?, List<Item>> {
        val info = repo.person(person.id)
        val works = findInLibrary(repo.personCredits(person.id))
        return info to works
    }
}
