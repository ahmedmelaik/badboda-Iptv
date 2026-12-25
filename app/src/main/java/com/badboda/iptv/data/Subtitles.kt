package com.badboda.iptv.data

import android.content.Context
import com.badboda.iptv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** What the player knows about a video, used to find subtitles for it online. */
data class SubtitleQuery(
    val title: String,
    val season: Int? = null,
    val episode: Int? = null,
    /** TMDB id of the movie, or of the series for an episode. */
    val tmdbId: Int? = null,
)

/**
 * Online subtitles from OpenSubtitles.com, saved on the device per video so they come back the
 * next time it plays (and don't use up the daily download limit again).
 *
 * Needs a free OpenSubtitles API key: in-app settings, or the OPENSUBTITLES_KEY build secret.
 * Without an account it allows 5 downloads a day; with a free account (username + password) 20.
 */
object Subtitles {

    class SubtitleException(val reason: Reason, message: String? = null) : Exception(message ?: reason.name)

    enum class Reason { NO_KEY, BAD_KEY, LOGIN_FAILED, LIMIT, NETWORK }

    data class Result(
        val fileId: Long,
        val language: String,
        val release: String,
        val downloads: Int,
        val hearingImpaired: Boolean,
    )

    /** A subtitle file saved on the device for one video. */
    /** A subtitle file kept on the device. [local]: picked from the device (not OpenSubtitles). */
    data class Saved(
        val path: String,
        val language: String,
        val label: String,
        val mime: String = MIME_SRT,
        val local: Boolean = false,
    )

    const val MIME_SRT = "application/x-subrip"
    const val MIME_VTT = "text/vtt"
    const val MIME_SSA = "text/x-ssa"

    private const val BASE = "https://api.opensubtitles.com/api/v1"
    private val userAgent get() = "Badboda IPTV v${BuildConfig.VERSION_NAME}"
    private val json = "application/json".toMediaType()

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private fun prefs(context: Context) = context.getSharedPreferences("subtitles", Context.MODE_PRIVATE)

    // ------------------------------------------------------------ settings

    fun apiKey(context: Context): String =
        prefs(context).getString("key", null)?.trim()?.takeIf { it.isNotEmpty() } ?: BuildConfig.OPENSUBTITLES_KEY

    fun username(context: Context): String = prefs(context).getString("user", "").orEmpty()
    fun hasPassword(context: Context): Boolean = !prefs(context).getString("pass", null).isNullOrEmpty()

    fun saveSettings(context: Context, key: String, user: String, password: String?) {
        prefs(context).edit().apply {
            putString("key", key.trim())
            putString("user", user.trim())
            if (password != null) putString("pass", password)
            remove("jwt")
        }.apply()
    }

    fun enabled(context: Context): Boolean = apiKey(context).isNotBlank()

    /** Text size for subtitles: 0 = small … 3 = very large. */
    fun sizeStep(context: Context): Int = prefs(context).getInt("size", 1)
    fun setSizeStep(context: Context, step: Int) = prefs(context).edit().putInt("size", step.coerceIn(0, 3)).apply()

    /** The subtitle language picked last ("" = subtitles off), turned on again automatically. */
    fun preferredLanguage(context: Context): String = prefs(context).getString("lang", "").orEmpty()
    fun setPreferredLanguage(context: Context, lang: String) = prefs(context).edit().putString("lang", lang).apply()

    /** Languages to search for online. */
    fun searchLanguages(context: Context): Set<String> =
        prefs(context).getStringSet("search_langs", null)?.takeIf { it.isNotEmpty() } ?: setOf("ar")

    fun setSearchLanguages(context: Context, langs: Set<String>) =
        prefs(context).edit().putStringSet("search_langs", langs).apply()

    // ------------------------------------------------------------ online

    private fun request(context: Context, path: String): Request.Builder {
        val key = apiKey(context)
        if (key.isBlank()) throw SubtitleException(Reason.NO_KEY)
        return Request.Builder()
            .url(BASE + path)
            .header("Api-Key", key)
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
    }

    private fun call(req: Request): JSONObject {
        val response = try {
            http.newCall(req).execute()
        } catch (e: java.io.IOException) {
            throw SubtitleException(Reason.NETWORK, e.message)
        }
        response.use { r ->
            val body = r.body?.string().orEmpty()
            when (r.code) {
                in 200..299 -> return runCatching { JSONObject(body) }.getOrElse { JSONObject() }
                401, 403 -> throw SubtitleException(Reason.BAD_KEY, body.take(200))
                406, 429 -> throw SubtitleException(Reason.LIMIT, messageOf(body))
                else -> throw SubtitleException(Reason.NETWORK, "HTTP ${r.code}")
            }
        }
    }

    private fun messageOf(body: String): String? =
        runCatching { JSONObject(body).optString("message").takeIf { it.isNotBlank() } }.getOrNull()

    /** Logs in when a username and password are saved (more downloads a day); null otherwise. */
    private fun token(context: Context): String? {
        val p = prefs(context)
        p.getString("jwt", null)?.let { saved ->
            val at = p.getLong("jwt_at", 0L)
            if (System.currentTimeMillis() - at < 12 * 60 * 60 * 1000L) return saved
        }
        val user = username(context)
        val pass = p.getString("pass", null)
        if (user.isBlank() || pass.isNullOrEmpty()) return null
        val body = JSONObject().put("username", user).put("password", pass).toString().toRequestBody(json)
        val res = try {
            call(request(context, "/login").post(body).build())
        } catch (e: SubtitleException) {
            if (e.reason == Reason.BAD_KEY) throw SubtitleException(Reason.LOGIN_FAILED)
            throw e
        }
        val jwt = res.optString("token").takeIf { it.isNotBlank() } ?: return null
        p.edit().putString("jwt", jwt).putLong("jwt_at", System.currentTimeMillis()).apply()
        return jwt
    }

    suspend fun search(context: Context, q: SubtitleQuery, languages: Set<String>): List<Result> =
        withContext(Dispatchers.IO) {
            val langs = languages.ifEmpty { setOf("ar") }.sorted().joinToString(",")
            val params = linkedMapOf("languages" to langs)
            val episode = q.season != null && q.episode != null
            if (episode) {
                params["season_number"] = q.season.toString()
                params["episode_number"] = q.episode.toString()
                if (q.tmdbId != null) params["parent_tmdb_id"] = q.tmdbId.toString()
                else params["query"] = TitleCleaner.clean(q.title).first.lowercase()
                params["type"] = "episode"
            } else {
                if (q.tmdbId != null) {
                    params["tmdb_id"] = q.tmdbId.toString()
                } else {
                    val (name, year) = TitleCleaner.clean(q.title)
                    params["query"] = name.lowercase()
                    if (year != null) params["year"] = year.toString()
                }
                params["type"] = "movie"
            }
            // The API wants parameters sorted by name.
            val query = params.toSortedMap().entries.joinToString("&") { (k, v) ->
                k + "=" + java.net.URLEncoder.encode(v, "UTF-8").replace("+", "%20")
            }
            val res = call(request(context, "/subtitles?$query").get().build())
            val data = res.optJSONArray("data") ?: JSONArray()
            (0 until data.length()).mapNotNull { i ->
                val a = data.optJSONObject(i)?.optJSONObject("attributes") ?: return@mapNotNull null
                val file = a.optJSONArray("files")?.optJSONObject(0) ?: return@mapNotNull null
                Result(
                    fileId = file.optLong("file_id"),
                    language = a.optString("language"),
                    release = a.optString("release").ifBlank { file.optString("file_name") },
                    downloads = a.optInt("download_count"),
                    hearingImpaired = a.optBoolean("hearing_impaired"),
                )
            }.filter { it.fileId > 0 }.sortedByDescending { it.downloads }
        }

    /** Downloads [result] for the video [videoUrl] and keeps it on the device. */
    suspend fun download(context: Context, videoUrl: String, result: Result): Saved = withContext(Dispatchers.IO) {
        val body = JSONObject().put("file_id", result.fileId).put("sub_format", "srt").toString().toRequestBody(json)
        val req = request(context, "/download").post(body)
        token(context)?.let { req.header("Authorization", "Bearer $it") }
        val res = call(req.build())
        val link = res.optString("link").takeIf { it.isNotBlank() }
            ?: throw SubtitleException(Reason.LIMIT, res.optString("message").takeIf { it.isNotBlank() })
        val bytes = try {
            http.newCall(Request.Builder().url(link).header("User-Agent", userAgent).build()).execute().use { r ->
                if (!r.isSuccessful) throw SubtitleException(Reason.NETWORK, "HTTP ${r.code}")
                r.body?.bytes() ?: ByteArray(0)
            }
        } catch (e: java.io.IOException) {
            throw SubtitleException(Reason.NETWORK, e.message)
        }
        val text = decode(bytes, result.language)
        val dir = File(context.filesDir, "subtitles").apply { mkdirs() }
        val file = File(dir, "${hash(videoUrl)}_${result.fileId}.srt")
        file.writeText(text, Charsets.UTF_8)
        val saved = Saved(file.absolutePath, result.language, languageLabel(result.language))
        remember(context, videoUrl, saved)
        saved
    }

    // ------------------------------------------------------------ a file from the device

    /**
     * Copies a subtitle file the user picked (SRT, WebVTT or ASS/SSA) into the app, as UTF-8
     * (old Arabic files are often Windows-1256), and keeps it with this video like a download.
     */
    suspend fun importLocal(context: Context, videoUrl: String, uri: android.net.Uri): Saved = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val name = runCatching {
            resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "subtitle.srt"
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                if (out.size() > 8 * 1024 * 1024) throw java.io.IOException("File too large for a subtitle")
            }
            out.toByteArray()
        } ?: throw java.io.IOException("Cannot open file")
        val language = guessLanguage(name)
        val text = decode(bytes, language)
        val head = text.trimStart('\uFEFF', ' ', '\n', '\r').take(400)
        val (mime, ext) = when {
            name.endsWith(".vtt", true) || head.startsWith("WEBVTT") -> MIME_VTT to "vtt"
            name.endsWith(".ass", true) || name.endsWith(".ssa", true) || head.contains("[Script Info]") -> MIME_SSA to "ass"
            text.contains("-->") -> MIME_SRT to "srt"
            else -> throw java.io.IOException("Not a subtitle file")
        }
        val dir = File(context.filesDir, "subtitles").apply { mkdirs() }
        val file = File(dir, "${hash(videoUrl)}_local_${hash(name + bytes.size)}.$ext")
        file.writeText(text, Charsets.UTF_8)
        val saved = Saved(file.absolutePath, language, name.substringBeforeLast('.'), mime, local = true)
        remember(context, videoUrl, saved)
        saved
    }

    /** "Movie.2019.ar.srt", "Movie_Arabic.srt" → "ar"; unknown → "und". */
    private fun guessLanguage(name: String): String {
        val words = name.lowercase().substringBeforeLast('.').split('.', '_', '-', ' ', '[', ']', '(', ')')
        val map = mapOf(
            "ar" to "ar", "ara" to "ar", "arabic" to "ar", "عربي" to "ar",
            "en" to "en", "eng" to "en", "english" to "en",
            "fr" to "fr", "fre" to "fr", "fra" to "fr", "french" to "fr",
            "es" to "es", "spa" to "es", "spanish" to "es",
            "tr" to "tr", "tur" to "tr", "turkish" to "tr",
            "de" to "de", "ger" to "de", "deu" to "de", "german" to "de",
        )
        return words.asReversed().firstNotNullOfOrNull { map[it] } ?: "und"
    }

    // ------------------------------------------------------------ saved on the device

    private fun hash(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)

    private fun savedPrefs(context: Context) = context.getSharedPreferences("subtitle_files", Context.MODE_PRIVATE)

    /** Subtitles saved for this video, newest first. */
    fun saved(context: Context, videoUrl: String): List<Saved> {
        val raw = savedPrefs(context).getString(hash(videoUrl), null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Saved(
                o.optString("p"),
                o.optString("l"),
                o.optString("n"),
                o.optString("m").ifBlank { MIME_SRT },
                o.optBoolean("o", false),
            ).takeIf { File(it.path).exists() }
        }
    }

    private fun remember(context: Context, videoUrl: String, s: Saved) {
        val list = listOf(s) + saved(context, videoUrl).filter { it.path != s.path }
        val arr = JSONArray()
        list.take(4).forEach {
            arr.put(
                JSONObject().put("p", it.path).put("l", it.language).put("n", it.label)
                    .put("m", it.mime).put("o", it.local),
            )
        }
        // Older files beyond the last four are removed.
        list.drop(4).forEach { runCatching { File(it.path).delete() } }
        savedPrefs(context).edit().putString(hash(videoUrl), arr.toString()).apply()
    }

    fun languageLabel(code: String): String = when (code.lowercase()) {
        "ar" -> "العربية"
        "en" -> "English"
        "fr" -> "Français"
        "tr" -> "Türkçe"
        "es" -> "Español"
        "de" -> "Deutsch"
        else -> java.util.Locale.forLanguageTag(code).getDisplayLanguage(java.util.Locale.getDefault()).ifBlank { code }
    }

    /** Most files are UTF-8; older Arabic ones are often Windows-1256. */
    private fun decode(bytes: ByteArray, language: String): String {
        val data = if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            bytes.copyOfRange(3, bytes.size)
        } else bytes
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(data)).toString()
        } catch (_: CharacterCodingException) {
            val fallback = when (language.lowercase()) {
                "ar", "fa" -> "windows-1256"
                "tr" -> "windows-1254"
                "ru" -> "windows-1251"
                else -> "windows-1252"
            }
            String(data, runCatching { Charset.forName(fallback) }.getOrDefault(Charsets.ISO_8859_1))
        }
    }
}
