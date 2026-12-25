package com.badboda.iptv.data

import kotlinx.serialization.Serializable

@Serializable
enum class SourceType { XTREAM, M3U }

/** A playlist the user added: an Xtream Codes account or an M3U link / local file. */
@Serializable
data class Source(
    val id: String,
    val name: String,
    val type: SourceType,
    /** Xtream server base URL, or the M3U URL / content:// uri. */
    val url: String,
    val username: String = "",
    val password: String = "",
    val userAgent: String = "",
    /** Xtream live container: "ts" or "m3u8". */
    val liveFormat: String = "ts",
    /** M3U: programme guide (XMLTV) address typed by the user; the playlist's own is used otherwise. */
    val epgUrl: String = "",
)

@Serializable
enum class ContentKind { LIVE, MOVIE, SERIES }

@Serializable
data class Item(
    val id: String,
    val name: String,
    val logo: String? = null,
    val group: String = "",
    /** Empty for Xtream series, whose episodes are loaded on demand. */
    val url: String = "",
    val kind: ContentKind,
    val seriesId: String? = null,
    val number: Int? = null,
    /** When the provider added it (unix seconds), 0 if unknown. */
    val added: Long = 0,
    /** M3U channels: the programme guide id (tvg-id), else null. */
    val epgId: String? = null,
)

@Serializable
data class Library(
    val sourceId: String,
    val updatedAt: Long,
    val live: List<Item> = emptyList(),
    val movies: List<Item> = emptyList(),
    val series: List<Item> = emptyList(),
    /** M3U: the programme guide (XMLTV) address from the playlist header, if any. */
    val epgUrl: String? = null,
)

data class Episode(
    val id: String,
    val title: String,
    val season: Int,
    val number: Int,
    val url: String,
    val image: String?,
    val plot: String? = null,
    val duration: String? = null,
    val rating: String? = null,
)

/** Info shown on a movie / series page. Every field is optional: providers fill them unevenly. */
data class Details(
    val title: String? = null,
    val plot: String? = null,
    val cast: String? = null,
    val director: String? = null,
    val genre: String? = null,
    val year: String? = null,
    val duration: String? = null,
    val rating: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    val trailer: String? = null,
    /** Cast with photos (TMDB). */
    val people: List<Person> = emptyList(),
    /** TMDB id when matched, for "similar titles". */
    val tmdbId: Int? = null,
    val tmdbTv: Boolean = false,
)

/** An actor (TMDB person). */
data class Person(val id: Int, val name: String, val role: String? = null, val photo: String? = null)

/** Actor page header. */
data class PersonInfo(val name: String, val photo: String?, val bio: String?, val known: String?)

/** A title TMDB mentions (recommendation / filmography), used to find it in the user's library. */
data class TitleRef(val title: String, val original: String?, val tv: Boolean)

data class SeriesInfo(val details: Details, val episodes: List<Episode>)

class LoginFailedException : Exception("Login failed")

/** The server answered with an error status (some IPTV panels use their own codes, e.g. 469). */
class HttpStatusException(val code: Int) : java.io.IOException("HTTP $code")

/**
 * Sent when the playlist has no User-Agent of its own. Some panels only accept browsers,
 * others only known players, so this is a mobile Chrome name and [FALLBACK_USER_AGENTS]
 * are tried when a server refuses it.
 */
const val DEFAULT_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

val FALLBACK_USER_AGENTS = listOf(
    DEFAULT_USER_AGENT,
    "VLC/3.0.20 LibVLC/3.0.20",
    "IPTVSmartersPlayer",
    "okhttp/4.12.0",
)

fun favKey(sourceId: String, item: Item): String = "$sourceId|${item.id}"

/**
 * The same subscription gets the same id on every device (from its type, server and username),
 * so favorites synced between devices point at the right one. Passwords aren't part of it.
 */
fun stableSourceId(s: Source): String {
    if (s.id == "demo") return s.id
    val key = s.type.name + "|" + s.url.trim().trimEnd('/').lowercase() + "|" + s.username.trim().lowercase()
    return "s" + java.security.MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
        .joinToString("") { "%02x".format(it) }.take(16)
}
