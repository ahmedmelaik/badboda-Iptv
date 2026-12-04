package com.badboda.iptv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder

/** Minimal Xtream Codes "player_api.php" client. Providers return loosely typed JSON, so everything is read defensively. */
class XtreamApi(private val http: OkHttpClient, private val json: Json) {

    fun base(s: Source): String {
        val u = s.url.trim().trimEnd('/')
        return if (u.startsWith("http://") || u.startsWith("https://")) u else "http://$u"
    }

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8").replace("+", "%20")

    private suspend fun get(s: Source, action: String?, extra: String = ""): JsonElement = withContext(Dispatchers.IO) {
        val url = buildString {
            append(base(s)).append("/player_api.php?username=").append(enc(s.username))
            append("&password=").append(enc(s.password))
            if (action != null) append("&action=").append(action)
            append(extra)
        }
        val request = Request.Builder().url(url).apply {
            if (s.userAgent.isNotBlank()) header("User-Agent", s.userAgent)
        }.build()
        http.newCall(request).execute().use { resp ->
            if (resp.code == 401 || resp.code == 403) throw LoginFailedException()
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body?.string().orEmpty().trim()
            if (body.isEmpty()) JsonNull else json.parseToJsonElement(body)
        }
    }

    suspend fun login(s: Source) {
        val info = get(s, null).obj()?.get("user_info").obj()
        val auth = info?.str("auth")
        if (auth != "1") throw LoginFailedException()
    }

    private suspend fun categories(s: Source, action: String): Map<String, String> =
        get(s, action).arr().orEmpty().mapNotNull { it.obj() }
            .associate { (it.str("category_id") ?: "") to (it.str("category_name") ?: "") }

    suspend fun live(s: Source): List<Item> {
        val cats = categories(s, "get_live_categories")
        val root = "${base(s)}/live/${enc(s.username)}/${enc(s.password)}"
        val ext = if (s.liveFormat == "m3u8") "m3u8" else "ts"
        return get(s, "get_live_streams").arr().orEmpty().mapNotNull { el ->
            val o = el.obj() ?: return@mapNotNull null
            val id = o.str("stream_id") ?: return@mapNotNull null
            Item(
                id = "live_$id",
                name = o.str("name") ?: id,
                logo = o.str("stream_icon"),
                group = cats[o.str("category_id") ?: ""] ?: "",
                url = "$root/$id.$ext",
                kind = ContentKind.LIVE,
                number = o.str("num")?.toIntOrNull(),
            )
        }
    }

    suspend fun movies(s: Source): List<Item> {
        val cats = categories(s, "get_vod_categories")
        val root = "${base(s)}/movie/${enc(s.username)}/${enc(s.password)}"
        return get(s, "get_vod_streams").arr().orEmpty().mapNotNull { el ->
            val o = el.obj() ?: return@mapNotNull null
            val id = o.str("stream_id") ?: return@mapNotNull null
            val ext = o.str("container_extension") ?: "mp4"
            Item(
                id = "vod_$id",
                name = o.str("name") ?: id,
                logo = o.str("stream_icon"),
                group = cats[o.str("category_id") ?: ""] ?: "",
                url = "$root/$id.$ext",
                kind = ContentKind.MOVIE,
                added = o.str("added")?.toLongOrNull() ?: 0,
            )
        }
    }

    suspend fun series(s: Source): List<Item> {
        val cats = categories(s, "get_series_categories")
        return get(s, "get_series").arr().orEmpty().mapNotNull { el ->
            val o = el.obj() ?: return@mapNotNull null
            val id = o.str("series_id") ?: return@mapNotNull null
            Item(
                id = "series_$id",
                name = o.str("name") ?: id,
                logo = o.str("cover"),
                group = cats[o.str("category_id") ?: ""] ?: "",
                kind = ContentKind.SERIES,
                seriesId = id,
                added = o.str("last_modified")?.toLongOrNull() ?: 0,
            )
        }
    }

    /** Plot, cast, director… for one movie ("get_vod_info"). */
    suspend fun movieDetails(s: Source, vodId: String): Details {
        val root = get(s, "get_vod_info", "&vod_id=${enc(vodId)}").obj() ?: return Details()
        val info = root["info"].obj() ?: return Details()
        val data = root["movie_data"].obj()
        return info.toDetails().let { d -> if (d.title == null) d.copy(title = data?.str("name")) else d }
    }

    /** Series info plus every episode, with each episode's plot, picture and duration. */
    suspend fun seriesInfo(s: Source, seriesId: String): SeriesInfo {
        val root = get(s, "get_series_info", "&series_id=${enc(seriesId)}").obj()
            ?: return SeriesInfo(Details(), emptyList())
        val details = root["info"].obj()?.toDetails() ?: Details()
        val base = "${base(s)}/series/${enc(s.username)}/${enc(s.password)}"
        // "episodes" is usually {"1":[...],"2":[...]} but some panels send an array.
        val seasons: List<Pair<String, JsonArray>> = when (val eps = root["episodes"]) {
            is JsonObject -> eps.entries.mapNotNull { (k, v) -> (v as? JsonArray)?.let { k to it } }
            is JsonArray ->
                if (eps.firstOrNull() is JsonArray) eps.mapIndexedNotNull { i, v -> (v as? JsonArray)?.let { (i + 1).toString() to it } }
                else listOf("1" to eps)
            else -> emptyList()
        }
        val episodes = seasons.flatMap { (seasonKey, list) ->
            list.mapNotNull { el ->
                val e = el.obj() ?: return@mapNotNull null
                val id = e.str("id") ?: return@mapNotNull null
                val ext = e.str("container_extension") ?: "mp4"
                val info = e["info"].obj()
                Episode(
                    id = id,
                    title = e.str("title") ?: "Episode",
                    season = e.str("season")?.toIntOrNull() ?: seasonKey.toIntOrNull() ?: 1,
                    number = e.str("episode_num")?.toIntOrNull() ?: 0,
                    url = "$base/$id.$ext",
                    image = info?.str("movie_image") ?: info?.str("cover_big"),
                    plot = info?.str("plot") ?: info?.str("overview") ?: info?.str("description"),
                    duration = info?.str("duration") ?: info?.str("duration_secs")?.toLongOrNull()?.let { formatSeconds(it) },
                    rating = info?.str("rating")?.takeIf { it != "0" && it != "0.0" },
                )
            }
        }.sortedWith(compareBy({ it.season }, { it.number }))
        return SeriesInfo(details, episodes)
    }

    /** Programme guide for one live channel: what's on now and the next [limit] - 1 shows. */
    suspend fun shortEpg(s: Source, streamId: String, limit: Int): List<Programme> {
        val root = get(s, "get_short_epg", "&stream_id=${enc(streamId)}&limit=$limit").obj() ?: return emptyList()
        return root["epg_listings"].arr().orEmpty().mapNotNull { it.obj() }.mapNotNull { o ->
            val start = o.str("start_timestamp")?.toLongOrNull() ?: return@mapNotNull null
            val end = (o.str("stop_timestamp") ?: o.str("end_timestamp"))?.toLongOrNull() ?: return@mapNotNull null
            Programme(
                title = base64(o.str("title")) ?: "",
                description = base64(o.str("description")),
                start = start * 1000,
                end = end * 1000,
            )
        }.sortedBy { it.start }
    }

    /** Xtream sends guide text base64-encoded; fall back to the raw text if it isn't. */
    private fun base64(v: String?): String? {
        if (v.isNullOrBlank()) return null
        val decoded = runCatching {
            String(android.util.Base64.decode(v, android.util.Base64.DEFAULT), Charsets.UTF_8)
        }.getOrNull()
        return (decoded ?: v).trim().takeIf { it.isNotEmpty() }
    }

    private fun JsonObject.toDetails(): Details {
        val backdrop = when (val b = this["backdrop_path"]) {
            is JsonArray -> (b.firstOrNull() as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
            is JsonPrimitive -> if (b is JsonNull) null else b.content
            else -> null
        }?.takeIf { it.isNotBlank() }
        val release = str("releasedate") ?: str("releaseDate") ?: str("release_date") ?: str("year")
        return Details(
            title = str("name") ?: str("o_name"),
            plot = str("plot") ?: str("description"),
            cast = str("cast") ?: str("actors"),
            director = str("director"),
            genre = str("genre"),
            year = release?.take(4)?.takeIf { y -> y.all { it.isDigit() } },
            duration = str("duration") ?: str("duration_secs")?.toLongOrNull()?.let { formatSeconds(it) },
            rating = (str("rating") ?: str("rating_5based"))?.takeIf { it != "0" && it != "0.0" },
            poster = str("movie_image") ?: str("cover_big") ?: str("cover"),
            backdrop = backdrop,
            trailer = str("youtube_trailer"),
        )
    }

    private fun formatSeconds(sec: Long): String {
        val h = sec / 3600
        val m = (sec % 3600) / 60
        return if (h > 0) "%d:%02d:00".format(h, m) else "%02d:%02d".format(m, sec % 60)
    }
}

internal fun JsonElement?.obj(): JsonObject? = this as? JsonObject
internal fun JsonElement?.arr(): JsonArray? = this as? JsonArray
internal fun JsonObject.str(key: String): String? {
    val p = this[key] as? JsonPrimitive ?: return null
    if (p is JsonNull) return null
    return p.content.takeIf { it.isNotBlank() }
}
