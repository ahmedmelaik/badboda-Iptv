package com.badboda.iptv.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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

    private fun cacheFile(id: String) = File(context.filesDir, "library_$id.json")

    suspend fun verify(source: Source) {
        if (source.type == SourceType.XTREAM) xtream.login(source)
    }

    fun invalidate(sourceId: String) {
        memory.remove(sourceId)
        cacheFile(sourceId).delete()
        seriesCache.keys.removeAll { it.startsWith("$sourceId|") }
        movieCache.keys.removeAll { it.startsWith("$sourceId|") }
    }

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

    private val epgCache = ConcurrentHashMap<String, Pair<Long, List<Programme>>>()
    private val epgGate = Semaphore(4) // don't flood the server while the user scrolls

    /** Guide for a live channel (Xtream only), cached for 15 minutes. */
    suspend fun epg(source: Source, item: Item, limit: Int): List<Programme> {
        if (source.type != SourceType.XTREAM || !item.id.startsWith("live_")) return emptyList()
        val key = "${source.id}|${item.id}|$limit"
        epgCache[key]?.let { (time, list) -> if (System.currentTimeMillis() - time < 15 * 60_000) return list }
        val list = epgGate.withPermit {
            runCatching { xtream.shortEpg(source, item.id.removePrefix("live_"), limit) }.getOrDefault(emptyList())
        }
        epgCache[key] = System.currentTimeMillis() to list
        return list
    }

    /** Series page data: the provider's episodes, with TMDB filling in names, stories and pictures. */
    suspend fun seriesInfo(source: Source, item: Item): SeriesInfo {
        val key = "${source.id}|${item.id}"
        seriesCache[key]?.let { return it }
        val base = item.seriesId?.takeIf { source.type == SourceType.XTREAM }
            ?.let { xtream.seriesInfo(source, it) }
            ?: SeriesInfo(Details(), emptyList())
        val merged = runCatching { withTmdbSeries(item, base) }.getOrDefault(base)
        seriesCache[key] = merged
        return merged
    }

    /** Movie page data: provider info (Xtream) combined with TMDB. */
    suspend fun movieDetails(source: Source, item: Item): Details {
        val key = "${source.id}|${item.id}"
        movieCache[key]?.let { return it }
        val provider = if (source.type == SourceType.XTREAM && item.id.startsWith("vod_")) {
            runCatching { xtream.movieDetails(source, item.id.removePrefix("vod_")) }.getOrDefault(Details())
        } else {
            Details()
        }
        val merged = runCatching {
            val match = tmdb.takeIf { it.enabled }?.match(item.name, tv = false)
            val online = match?.let { tmdb.movie(it.id) }
            when {
                online == null -> provider
                match?.confident == true -> merge(online, provider)
                else -> merge(provider, online)
            }
        }.getOrDefault(provider)
        movieCache[key] = merged
        return merged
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

    private suspend fun withTmdbSeries(item: Item, base: SeriesInfo): SeriesInfo {
        if (!tmdb.enabled) return base
        val match = tmdb.match(item.name, tv = true) ?: return base
        val online = tmdb.tv(match.id)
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
        runCatching { cacheFile(source.id).writeText(json.encodeToString(lib)) }
        return lib
    }

    private fun readCache(id: String): Library? = runCatching {
        val f = cacheFile(id)
        if (f.exists()) json.decodeFromString<Library>(f.readText()) else null
    }.getOrNull()

    private suspend fun fetch(source: Source): Library = when (source.type) {
        SourceType.M3U -> {
            val items = loadM3u(source)
            Library(
                sourceId = source.id,
                updatedAt = System.currentTimeMillis(),
                live = items.filter { it.kind == ContentKind.LIVE },
                movies = items.filter { it.kind == ContentKind.MOVIE },
                series = items.filter { it.kind == ContentKind.SERIES },
            )
        }
        SourceType.XTREAM -> coroutineScope {
            val live = async { xtream.live(source) }
            val movies = async { runCatching { xtream.movies(source) }.getOrDefault(emptyList()) }
            val series = async { runCatching { xtream.series(source) }.getOrDefault(emptyList()) }
            Library(source.id, System.currentTimeMillis(), live.await(), movies.await(), series.await())
        }
    }

    private fun loadM3u(source: Source): List<Item> {
        val url = source.url.trim()
        if (url.startsWith("asset://")) {
            // Demo playlist bundled in the debug build.
            return context.assets.open(url.removePrefix("asset://")).bufferedReader().use { M3uParser.parse(it) }
        }
        if (url.startsWith("content://") || url.startsWith("file://")) {
            val stream = context.contentResolver.openInputStream(Uri.parse(url))
                ?: throw IOException("Cannot open file")
            return stream.bufferedReader().use { M3uParser.parse(it) }
        }
        val request = Request.Builder().url(url).apply {
            if (source.userAgent.isNotBlank()) header("User-Agent", source.userAgent)
        }.build()
        http.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body ?: throw IOException("Empty response")
            return body.charStream().buffered().use { M3uParser.parse(it) }
        }
    }

    companion object {
        private const val MAX_CACHE_AGE_MS = 12L * 60 * 60 * 1000
    }
}
