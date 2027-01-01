package com.badboda.iptv.data

import android.content.Context
import com.badboda.iptv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * The Movie Database (TMDB): story, cast, pictures and episode info looked up by title.
 * The token comes from the in-app settings, or from the TMDB_TOKEN build secret.
 * Responses are cached on disk for a week so the same title is not fetched twice.
 */
class TmdbApi(context: Context, private val http: OkHttpClient, private val json: Json) {

    data class Candidate(val id: Int, val title: String, val year: String?, val poster: String?)
    data class Match(val id: Int, val confident: Boolean)
    data class TmdbEpisode(
        val name: String?,
        val plot: String?,
        val still: String?,
        val runtime: String?,
        val rating: String?,
    )

    private val prefs = context.getSharedPreferences("tmdb", Context.MODE_PRIVATE)
    private val cacheDir = File(context.cacheDir, "tmdb").apply { mkdirs() }

    var token: String
        get() = prefs.getString("token", null)?.trim()?.takeIf { it.isNotEmpty() } ?: BuildConfig.TMDB_TOKEN
        set(value) {
            prefs.edit().putString("token", value.trim()).apply()
        }

    /** The user's on/off switch in Settings (on by default). Off: no TMDB requests at all. */
    var switchedOn: Boolean
        get() = prefs.getBoolean("on", true)
        set(value) {
            prefs.edit().putBoolean("on", value).apply()
        }

    val enabled: Boolean get() = switchedOn && token.isNotBlank()

    private val arabic: Boolean get() = AppLanguage.effective() == "ar"

    /** TMDB texts in the app's language (English when TMDB has none in it). */
    private val lang: String get() = when (AppLanguage.effective()) {
        "ar" -> "ar-SA"
        "fr" -> "fr-FR"
        "es" -> "es-ES"
        "tr" -> "tr-TR"
        "de" -> "de-DE"
        else -> "en-US"
    }
    /** Not English: a missing story / biography / episode name is filled from English. */
    private val needsEnglishFallback: Boolean get() = lang != "en-US"
    private val listSeparator: String get() = if (arabic) "، " else ", "

    private suspend fun get(path: String, params: Map<String, String>): JsonObject? = withContext(Dispatchers.IO) {
        val t = token
        if (t.isBlank()) return@withContext null
        // A read access token (long, with dots) goes in the header; a short v3 API key goes in the URL.
        val isBearer = t.contains('.')
        val url = "https://api.themoviedb.org/3/$path".toHttpUrl().newBuilder().apply {
            params.forEach { (k, v) -> addQueryParameter(k, v) }
            if (!isBearer) addQueryParameter("api_key", t)
        }.build()
        val file = File(cacheDir, md5(url.newBuilder().removeAllQueryParameters("api_key").build().toString()) + ".json")
        if (file.exists() && System.currentTimeMillis() - file.lastModified() < CACHE_MS) {
            runCatching { return@withContext json.parseToJsonElement(file.readText()).obj() }
        }
        val request = Request.Builder().url(url)
            .apply { if (isBearer) header("Authorization", "Bearer $t") }
            .header("Accept", "application/json")
            .build()
        http.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext null
            val body = resp.body?.string() ?: return@withContext null
            runCatching { file.writeText(body) }
            json.parseToJsonElement(body).obj()
        }
    }

    suspend fun search(query: String, tv: Boolean, year: Int? = null): List<Candidate> {
        if (query.isBlank()) return emptyList()
        val params = mutableMapOf("query" to query, "language" to lang, "include_adult" to "false")
        if (year != null) params[if (tv) "first_air_date_year" else "year"] = year.toString()
        val results = get(if (tv) "search/tv" else "search/movie", params)?.get("results").arr().orEmpty()
        return results.mapNotNull { it.obj() }.mapNotNull { o ->
            val id = o.str("id")?.toIntOrNull() ?: return@mapNotNull null
            Candidate(
                id = id,
                title = o.str(if (tv) "name" else "title") ?: o.str(if (tv) "original_name" else "original_title") ?: "",
                year = o.str(if (tv) "first_air_date" else "release_date")?.take(4),
                poster = img(o.str("poster_path"), "w185"),
            )
        }
    }

    /** TMDB id for a playlist title. A title the user picked by hand always wins. */
    suspend fun match(rawTitle: String, tv: Boolean): Match? {
        when (val picked = prefs.getInt(overrideKey(rawTitle, tv), 0)) {
            0 -> Unit
            -1 -> return null // the user chose "no online info"
            else -> return Match(picked, confident = true)
        }
        val (title, year) = TitleCleaner.clean(rawTitle)
        if (title.isBlank()) return null
        var results = search(title, tv, year)
        if (results.isEmpty() && year != null) results = search(title, tv, null)
        val wanted = norm(title)
        val exact = results.firstOrNull { norm(it.title) == wanted && (year == null || it.year == year.toString()) }
            ?: results.firstOrNull { norm(it.title) == wanted }
        return when {
            exact != null -> Match(exact.id, confident = true)
            results.isNotEmpty() -> Match(results.first().id, confident = false)
            else -> null
        }
    }

    /** Remember the user's choice for this title; null means "don't use online info". */
    fun setMatch(rawTitle: String, tv: Boolean, id: Int?) {
        prefs.edit().putInt(overrideKey(rawTitle, tv), id ?: -1).apply()
    }

    suspend fun movie(id: Int): Details? {
        val o = get("movie/$id", detailParams()) ?: return null
        val plot = o.str("overview") ?: if (needsEnglishFallback) get("movie/$id", mapOf("language" to "en-US"))?.str("overview") else null
        val credits = o["credits"].obj()
        return Details(
            title = o.str("title"),
            plot = plot,
            cast = castOf(credits),
            director = credits?.get("crew").arr().orEmpty().mapNotNull { it.obj() }
                .filter { it.str("job") == "Director" }.mapNotNull { it.str("name") }
                .joinToString(listSeparator).takeIf { it.isNotBlank() },
            genre = genresOf(o),
            year = o.str("release_date")?.take(4),
            duration = o.str("runtime")?.toIntOrNull()?.takeIf { it > 0 }?.let { minutes(it) },
            rating = ratingOf(o),
            poster = img(o.str("poster_path"), "w500"),
            backdrop = img(o.str("backdrop_path"), "w1280"),
            trailer = trailerOf(o),
            people = peopleOf(credits),
            tmdbId = id,
            tmdbTv = false,
        )
    }

    suspend fun tv(id: Int): Details? {
        val o = get("tv/$id", detailParams()) ?: return null
        val plot = o.str("overview") ?: if (needsEnglishFallback) get("tv/$id", mapOf("language" to "en-US"))?.str("overview") else null
        return Details(
            title = o.str("name"),
            plot = plot,
            cast = castOf(o["credits"].obj()),
            director = o["created_by"].arr().orEmpty().mapNotNull { it.obj()?.str("name") }
                .joinToString(listSeparator).takeIf { it.isNotBlank() },
            genre = genresOf(o),
            year = o.str("first_air_date")?.take(4),
            duration = o["episode_run_time"].arr()?.firstOrNull()?.let { (it as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() }
                ?.takeIf { it > 0 }?.let { minutes(it) },
            rating = ratingOf(o),
            poster = img(o.str("poster_path"), "w500"),
            backdrop = img(o.str("backdrop_path"), "w1280"),
            trailer = trailerOf(o),
            people = peopleOf(o["credits"].obj()),
            tmdbId = id,
            tmdbTv = true,
        )
    }

    /** Titles TMDB recommends for this one (English and Arabic names, to match more playlists). */
    suspend fun recommendations(id: Int, tv: Boolean): List<TitleRef> {
        val kind = if (tv) "tv" else "movie"
        return listOf("en-US", "ar-SA").flatMap { language ->
            listOf("recommendations", "similar").flatMap { list ->
                get("$kind/$id/$list", mapOf("language" to language))?.get("results").arr().orEmpty()
                    .mapNotNull { it.obj()?.let { o -> titleRef(o, tv) } }
            }
        }
    }

    suspend fun person(id: Int): PersonInfo? {
        val o = get("person/$id", mapOf("language" to lang)) ?: return null
        val bio = o.str("biography") ?: if (needsEnglishFallback) get("person/$id", mapOf("language" to "en-US"))?.str("biography") else null
        return PersonInfo(
            name = o.str("name") ?: "",
            photo = img(o.str("profile_path"), "w342"),
            bio = bio,
            known = o.str("known_for_department"),
        )
    }

    /** Everything an actor appeared in (or directed), most popular first. */
    suspend fun personCredits(id: Int): List<TitleRef> =
        listOf("en-US", "ar-SA").flatMap { language ->
            val o = get("person/$id/combined_credits", mapOf("language" to language)) ?: return@flatMap emptyList()
            (o["cast"].arr().orEmpty() + o["crew"].arr().orEmpty().filter { it.obj()?.str("job") == "Director" })
                .mapNotNull { it.obj() }
                .sortedByDescending { it.str("popularity")?.toDoubleOrNull() ?: 0.0 }
                .mapNotNull { o2 -> titleRef(o2, tv = o2.str("media_type") == "tv") }
        }

    private fun titleRef(o: JsonObject, tv: Boolean): TitleRef? {
        val title = o.str(if (tv) "name" else "title") ?: return null
        return TitleRef(title, o.str(if (tv) "original_name" else "original_title"), tv)
    }

    private fun peopleOf(credits: JsonObject?): List<Person> =
        credits?.get("cast").arr().orEmpty().mapNotNull { it.obj() }.mapNotNull { c ->
            val pid = c.str("id")?.toIntOrNull() ?: return@mapNotNull null
            Person(pid, c.str("name") ?: return@mapNotNull null, c.str("character"), img(c.str("profile_path"), "w185"))
        }.take(20)

    /** Episodes of one season by episode number, with English filling in untranslated names / stories. */
    suspend fun season(id: Int, season: Int): Map<Int, TmdbEpisode> {
        val main = parseSeason(get("tv/$id/season/$season", mapOf("language" to lang)))
        if (!needsEnglishFallback) return main
        val needsEnglish = main.values.any { it.plot == null || it.name == null || isGenericName(it.name) }
        if (!needsEnglish) return main
        val english = parseSeason(get("tv/$id/season/$season", mapOf("language" to "en-US")))
        return (main.keys + english.keys).associateWith { n ->
            val a = main[n]
            val b = english[n]
            TmdbEpisode(
                name = a?.name?.takeUnless { isGenericName(it) } ?: b?.name ?: a?.name,
                plot = a?.plot ?: b?.plot,
                still = a?.still ?: b?.still,
                runtime = a?.runtime ?: b?.runtime,
                rating = a?.rating ?: b?.rating,
            )
        }
    }

    private fun parseSeason(o: JsonObject?): Map<Int, TmdbEpisode> =
        o?.get("episodes").arr().orEmpty().mapNotNull { it.obj() }.mapNotNull { e ->
            val n = e.str("episode_number")?.toIntOrNull() ?: return@mapNotNull null
            n to TmdbEpisode(
                name = e.str("name"),
                plot = e.str("overview"),
                still = img(e.str("still_path"), "w300"),
                runtime = e.str("runtime")?.toIntOrNull()?.takeIf { it > 0 }?.let { minutes(it) },
                rating = ratingOf(e),
            )
        }.toMap()

    private fun detailParams() = mapOf(
        "language" to lang,
        "append_to_response" to "credits,videos",
        // Trailers in the app's language, else English, else with no language set.
        "include_video_language" to listOf(AppLanguage.effective(), "en", "null").distinct().joinToString(","),
    )

    private fun castOf(credits: JsonObject?): String? =
        credits?.get("cast").arr().orEmpty().mapNotNull { it.obj()?.str("name") }
            .take(10).joinToString(listSeparator).takeIf { it.isNotBlank() }

    private fun genresOf(o: JsonObject): String? =
        o["genres"].arr().orEmpty().mapNotNull { it.obj()?.str("name") }
            .joinToString(" · ").takeIf { it.isNotBlank() }

    private fun ratingOf(o: JsonObject): String? =
        o.str("vote_average")?.toDoubleOrNull()?.takeIf { it > 0 }?.let { String.format(Locale.US, "%.1f", it) }

    private fun trailerOf(o: JsonObject): String? {
        val videos = o["videos"].obj()?.get("results").arr().orEmpty().mapNotNull { it.obj() }
            .filter { it.str("site") == "YouTube" }
        val pick = videos.firstOrNull { it.str("type") == "Trailer" } ?: videos.firstOrNull()
        return pick?.str("key")
    }

    private fun minutes(m: Int): String =
        if (m >= 60) "${m / 60}h ${(m % 60).toString().padStart(2, '0')}m" else "${m}m"

    private fun img(path: String?, size: String): String? =
        path?.takeIf { it.startsWith("/") }?.let { "https://image.tmdb.org/t/p/$size$it" }

    private fun isGenericName(name: String): Boolean =
        Regex("""^\s*(Episode|Épisode|Episodio|Bölüm|Folge|الحلقة|حلقة)\s*\d+\s*$""", RegexOption.IGNORE_CASE).matches(name)

    private fun overrideKey(rawTitle: String, tv: Boolean) = (if (tv) "tv:" else "movie:") + rawTitle.trim()

    private fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        private const val CACHE_MS = 7L * 24 * 60 * 60 * 1000

        fun norm(s: String): String = s.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
    }
}

/** Turns playlist names like "044-Friends", "AR | Dark (2017) 4K" or "قيامة ارطغرل مترجم" into a clean search title + year. */
object TitleCleaner {
    private val yearAtEnd = Regex("""[\s(\[\-]((?:19|20)\d{2})[)\]]?\s*$""")
    private val yearInBrackets = Regex("""[(\[]((?:19|20)\d{2})[)\]]""")
    private val langPrefix = Regex("""^\s*[A-Za-z]{2,3}\s*[|:\-]\s*""")
    private val numberPrefix = Regex("""^\s*\d{1,4}\s*[-.)]\s*""")
    private val brackets = Regex("""[\[(][^\])]*[\])]""")
    private val season = Regex("""(?i)\bS\d{1,2}(\s*E\d{1,3})?\b""")
    private val quality = Regex(
        """(?i)\b(4k|uhd|fhd|hd|sd|hevc|x26[45]|h26[45]|1080p|720p|2160p|480p|multi[- ]?subs?|vip|dubbed|subbed|vostfr|bluray|web[- ]?dl|webrip)\b""",
    )
    private val arabicTags = Regex("""مترجم[ةه]?|مدبلج[ةه]?|كامل[ةه]?|جودة عالية|نسخة أصلية""")

    fun clean(raw: String): Pair<String, Int?> {
        val year = (yearInBrackets.find(raw) ?: yearAtEnd.find(raw))?.groupValues?.get(1)?.toIntOrNull()
        var s = raw
        repeat(2) { s = s.replace(langPrefix, "").replace(numberPrefix, "") }
        s = s.replace(brackets, " ")
        if (year != null) s = s.replace(yearAtEnd, " ")
        s = s.replace(season, " ").replace(quality, " ").replace(arabicTags, " ")
        s = s.replace(Regex("""[|_]+"""), " ").replace(Regex("""\s+"""), " ").trim(' ', '-', ':', '.', '|')
        // Never clean a title down to nothing (e.g. the film "1917").
        if (s.isBlank()) s = raw.trim()
        return s to year
    }
}
