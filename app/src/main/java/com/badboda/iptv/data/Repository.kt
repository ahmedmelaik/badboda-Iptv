package com.badboda.iptv.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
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

    suspend fun seriesInfo(source: Source, seriesId: String): SeriesInfo {
        val key = "${source.id}|$seriesId"
        seriesCache[key]?.let { return it }
        return xtream.seriesInfo(source, seriesId).also { seriesCache[key] = it }
    }

    suspend fun episodes(source: Source, seriesId: String): List<Episode> = seriesInfo(source, seriesId).episodes

    /** Movie page info. Only Xtream has it; M3U movies get an empty Details. */
    suspend fun movieDetails(source: Source, item: Item): Details {
        if (source.type != SourceType.XTREAM || !item.id.startsWith("vod_")) return Details()
        val key = "${source.id}|${item.id}"
        movieCache[key]?.let { return it }
        return xtream.movieDetails(source, item.id.removePrefix("vod_")).also { movieCache[key] = it }
    }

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
