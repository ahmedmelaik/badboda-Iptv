package com.badboda.iptv.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** Loads a playlist's channels / movies / series, with a memory + disk cache for fast startup. */
class Repository(
    private val context: Context,
    private val http: OkHttpClient,
    private val json: Json,
) {
    private val xtream = XtreamApi(http, json)
    private val memory = ConcurrentHashMap<String, Library>()
    private val seriesCache = ConcurrentHashMap<String, SeriesInfo>()
    private val movieCache = ConcurrentHashMap<String, Details>()

    private fun cacheFile(id: String) = File(context.filesDir, "library_$id.bin")

    init {
        // Old JSON caches from earlier versions: replaced by the faster binary file.
        context.filesDir.listFiles()?.filter { it.name.startsWith("library_") && it.name.endsWith(".json") }
            ?.forEach { it.delete() }
    }

    suspend fun verify(source: Source) {
        if (source.type == SourceType.XTREAM) xtream.login(source)
    }

    fun invalidate(sourceId: String) {
        memory.remove(sourceId)
        cacheFile(sourceId).delete()
        seriesCache.keys.removeAll { it.startsWith("$sourceId|") }
        movieCache.keys.removeAll { it.startsWith("$sourceId|") }
        providerMovies.keys.removeAll { it.startsWith("$sourceId|") }
        providerSeries.keys.removeAll { it.startsWith("$sourceId|") }
    }

    /** The saved library, however old, for an instant start (null if there is none yet). */
    suspend fun cachedLibrary(source: Source): Library? = withContext(Dispatchers.IO) {
        memory[source.id] ?: readCache(source.id)?.also { memory[source.id] = it }
    }

    /** True when the saved library is old enough to refresh quietly in the background. */
    fun isStale(lib: Library): Boolean = System.currentTimeMillis() - lib.updatedAt > MAX_CACHE_AGE_MS

    suspend fun library(source: Source, force: Boolean): Library = withContext(Dispatchers.IO) {
        if (force) return@withContext fetchAndStore(source)

        memory[source.id]?.let { return@withContext it }
        val cached = readCache(source.id)
        if (cached != null && System.currentTimeMillis() - cached.updatedAt < MAX_CACHE_AGE_MS) {
            memory[source.id] = cached
            return@withContext cached
        }
        try {
            fetchAndStore(source)
        } catch (e: Exception) {
            // Offline or server down: an old list is better than nothing.
            if (cached == null) throw e
            memory[source.id] = cached
            cached
        }
    }

    val tmdb = TmdbApi(context, http, json)

    private val providerMovies = ConcurrentHashMap<String, Details>()
    private val providerSeries = ConcurrentHashMap<String, SeriesInfo>()

    /** The provider's own series info and episodes: one request to the user's server. */
    private suspend fun providerSeries(source: Source, item: Item): SeriesInfo {
        val key = "${source.id}|${item.id}"
        providerSeries[key]?.let { return it }
        val base = item.seriesId?.takeIf { source.type == SourceType.XTREAM }
            ?.let { xtream.seriesInfo(source, it) }
            ?: if (source.url.startsWith("asset://")) demoSeries(item) else SeriesInfo(Details(), emptyList())
        providerSeries[key] = base
        return base
    }

    /** Shown at once: the full page if it was built before, otherwise the provider's info. */
    suspend fun seriesQuick(source: Source, item: Item): SeriesInfo =
        seriesCache["${source.id}|${item.id}"] ?: providerSeries(source, item)

    /**
     * Full series page: provider episodes with TMDB names, stories and pictures.
     * The provider and TMDB are asked at the same time instead of one after the other.
     */
    suspend fun seriesInfo(source: Source, item: Item): SeriesInfo = coroutineScope {
        val key = "${source.id}|${item.id}"
        seriesCache[key]?.let { return@coroutineScope it }
        val online = async {
            runCatching {
                if (!tmdb.enabled) return@runCatching null
                val match = tmdb.match(item.name, tv = true) ?: return@runCatching null
                match to tmdb.tv(match.id)
            }.getOrNull()
        }
        val base = providerSeries(source, item)
        val merged = runCatching { withTmdbSeries(base, online.await()) }.getOrDefault(base)
        seriesCache[key] = merged
        merged
    }

    private suspend fun providerMovie(source: Source, item: Item): Details {
        val key = "${source.id}|${item.id}"
        providerMovies[key]?.let { return it }
        val info = if (source.type == SourceType.XTREAM && item.id.startsWith("vod_")) {
            runCatching { xtream.movieDetails(source, item.id.removePrefix("vod_")) }.getOrDefault(Details())
        } else {
            Details()
        }
        providerMovies[key] = info
        return info
    }

    /** Shown at once: the full page if it was built before, otherwise the provider's info. */
    suspend fun movieQuick(source: Source, item: Item): Details =
        movieCache["${source.id}|${item.id}"] ?: providerMovie(source, item)

    /** Full movie page: provider info combined with TMDB, both asked at the same time. */
    suspend fun movieDetails(source: Source, item: Item): Details = coroutineScope {
        val key = "${source.id}|${item.id}"
        movieCache[key]?.let { return@coroutineScope it }
        val online = async {
            runCatching {
                if (!tmdb.enabled) return@runCatching null
                val match = tmdb.match(item.name, tv = false) ?: return@runCatching null
                tmdb.movie(match.id)?.let { it to match.confident }
            }.getOrNull()
        }
        val provider = providerMovie(source, item)
        val found = online.await()
        val merged = when {
            found == null -> provider
            found.second -> merge(found.first, provider)
            else -> merge(provider, found.first)
        }
        movieCache[key] = merged
        merged
    }

    suspend fun recommendations(details: Details): List<TitleRef> {
        val id = details.tmdbId ?: return emptyList()
        return runCatching { tmdb.recommendations(id, details.tmdbTv) }.getOrDefault(emptyList())
    }

    suspend fun person(id: Int): PersonInfo? = runCatching { tmdb.person(id) }.getOrNull()

    suspend fun personCredits(id: Int): List<TitleRef> =
        runCatching { tmdb.personCredits(id) }.getOrDefault(emptyList())

    suspend fun tmdbSearch(query: String, tv: Boolean): List<TmdbApi.Candidate> =
        runCatching { tmdb.search(query, tv) }.getOrDefault(emptyList())

    /** The user picked the right TMDB title (or none); forget what was shown before. */
    fun setTmdbMatch(item: Item, tv: Boolean, id: Int?) {
        tmdb.setMatch(item.name, tv, id)
        movieCache.keys.removeAll { it.endsWith("|${item.id}") }
        seriesCache.keys.removeAll { it.endsWith("|${item.id}") }
    }

    private suspend fun withTmdbSeries(base: SeriesInfo, found: Pair<TmdbApi.Match, Details?>?): SeriesInfo {
        val (match, online) = found ?: return base
        val details = when {
            online == null -> base.details
            match.confident -> merge(online, base.details)
            else -> merge(base.details, online)
        }
        val seasons = base.episodes.map { it.season }.distinct()
        val tmdbSeasons = coroutineScope {
            seasons.map { s -> async { s to runCatching { tmdb.season(match.id, s) }.getOrDefault(emptyMap()) } }
                .awaitAll().toMap()
        }
        val episodes = base.episodes.map { ep ->
            val t = tmdbSeasons[ep.season]?.get(ep.number) ?: return@map ep
            if (match.confident) {
                ep.copy(
                    title = t.name ?: ep.title,
                    plot = t.plot ?: ep.plot,
                    image = t.still ?: ep.image,
                    duration = ep.duration ?: t.runtime,
                    rating = t.rating ?: ep.rating,
                )
            } else {
                ep.copy(
                    plot = ep.plot ?: t.plot,
                    image = ep.image ?: t.still,
                    duration = ep.duration ?: t.runtime,
                    rating = ep.rating ?: t.rating,
                )
            }
        }
        return SeriesInfo(details, episodes)
    }

    /** Debug demo playlist only: made-up seasons and episodes so the series page can be shown. */
    private fun demoSeries(item: Item): SeriesInfo {
        val plots = listOf(
            "A quiet morning turns into a race against time when an old map shows up at the door.",
            "Old friends meet again, and not everyone is happy about it.",
            "The storm cuts the town off. Someone inside is not who they seem.",
            "A choice made years ago finally comes back to collect its price.",
            "The truth about the lighthouse keeper comes out, one letter at a time.",
            "Everything changes at the harbour festival.",
        )
        val episodes = (1..2).flatMap { season ->
            (1..6).map { n ->
                Episode(
                    id = "${item.id}_s${season}e$n",
                    title = "Chapter ${(season - 1) * 6 + n}",
                    season = season,
                    number = n,
                    url = "${item.url}?s=$season&e=$n",
                    image = item.logo,
                    plot = plots[(n - 1) % plots.size],
                    duration = "${40 + n}m",
                    rating = "8.${n}",
                )
            }
        }
        return SeriesInfo(
            Details(
                plot = "A made-up series for screenshots: ${item.name} follows a small coastal town through two seasons.",
                genre = item.group,
                year = "2026",
                rating = "8.4",
            ),
            episodes,
        )
    }

    /** Field by field: [first] wins, [second] fills the gaps. */
    private fun merge(first: Details, second: Details) = Details(
        title = first.title ?: second.title,
        plot = first.plot ?: second.plot,
        cast = first.cast ?: second.cast,
        director = first.director ?: second.director,
        genre = first.genre ?: second.genre,
        year = first.year ?: second.year,
        duration = first.duration ?: second.duration,
        rating = first.rating ?: second.rating,
        poster = first.poster ?: second.poster,
        backdrop = first.backdrop ?: second.backdrop,
        trailer = first.trailer ?: second.trailer,
        people = first.people.ifEmpty { second.people },
        tmdbId = first.tmdbId ?: second.tmdbId,
        tmdbTv = if (first.tmdbId != null) first.tmdbTv else second.tmdbTv,
    )

    private suspend fun fetchAndStore(source: Source): Library {
        val lib = fetch(source)
        memory[source.id] = lib
        runCatching { LibraryCache.write(cacheFile(source.id), lib) }
        return lib
    }

    private fun readCache(id: String): Library? = LibraryCache.read(cacheFile(id))

    private suspend fun fetch(source: Source): Library = when (source.type) {
        SourceType.M3U -> {
            val (items, guide) = loadM3u(source)
            Library(
                sourceId = source.id,
                updatedAt = System.currentTimeMillis(),
                live = items.filter { it.kind == ContentKind.LIVE },
                movies = items.filter { it.kind == ContentKind.MOVIE },
                series = items.filter { it.kind == ContentKind.SERIES },
                epgUrl = guide,
            )
        }
        SourceType.XTREAM -> coroutineScope {
            val live = async { xtream.live(source) }
            val movies = async { runCatching { xtream.movies(source) }.getOrDefault(emptyList()) }
            val series = async { runCatching { xtream.series(source) }.getOrDefault(emptyList()) }
            Library(source.id, System.currentTimeMillis(), live.await(), movies.await(), series.await())
        }
    }

    private fun loadM3u(source: Source): Pair<List<Item>, String?> {
        val url = source.url.trim()
        if (url.startsWith("asset://")) {
            // Demo playlist bundled in the debug build.
            return context.assets.open(url.removePrefix("asset://")).bufferedReader().use { M3uParser.parseWithGuide(it) }
        }
        if (url.startsWith("content://") || url.startsWith("file://")) {
            val stream = context.contentResolver.openInputStream(Uri.parse(url))
                ?: throw IOException("Cannot open file")
            return stream.bufferedReader().use { M3uParser.parseWithGuide(it) }
        }
        val request = Request.Builder().url(url)
            .header("User-Agent", source.userAgent.ifBlank { DEFAULT_USER_AGENT })
            .build()
        http.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw HttpStatusException(resp.code)
            val body = resp.body ?: throw IOException("Empty response")
            return body.charStream().buffered().use { M3uParser.parseWithGuide(it) }
        }
    }

    companion object {
        /** Refresh from the server at most once a day (also kinder to providers' rate limits). */
        private const val MAX_CACHE_AGE_MS = 24L * 60 * 60 * 1000
    }
}
