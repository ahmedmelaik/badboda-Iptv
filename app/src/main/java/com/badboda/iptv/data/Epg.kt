package com.badboda.iptv.data

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.mutableIntStateOf
import com.badboda.iptv.BadbodaApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Programme guide (what's on now / next) for live channels of Xtream accounts.
 * Asked for one channel at a time with "get_short_epg", only when it's shown, and kept for a
 * few minutes, so it costs almost nothing. M3U playlists have no such per-channel guide.
 */
object Epg {
    data class Programme(val title: String, val start: Long, val end: Long, val description: String = "") {
        /** 0..1 of the way through, at [now] (ms). */
        fun progress(now: Long): Float =
            if (end <= start) 0f else ((now - start).toFloat() / (end - start)).coerceIn(0f, 1f)
    }

    data class NowNext(val now: Programme?, val next: Programme?)

    private data class Entry(val at: Long, val list: List<Programme>)

    private val cache = ConcurrentHashMap<String, Entry>()
    private val failed = ConcurrentHashMap<String, Long>()
    private val limit = Semaphore(3)

    /** Bumped when new guide data arrives, so the screens showing it redraw. */
    val version = mutableIntStateOf(0)

    private val streamUrl = Regex("""^(https?://[^?#]+?)/live/([^/]+)/([^/]+)/(\d+)(?:\.[A-Za-z0-9]+)?$""")

    /** Whether [url] is an Xtream live stream we can ask about, or an M3U channel with an XMLTV guide. */
    fun supports(url: String): Boolean = streamUrl.matches(url) || Xmltv.covers(url)

    /** Every known programme of the channel (for the guide grid), oldest first. */
    fun programmes(url: String): List<Programme> =
        if (streamUrl.matches(url)) cache[url]?.list.orEmpty() else Xmltv.programmes(url)

    /** What's on now and next, from the cache (null when not known yet). */
    fun cached(url: String, now: Long = System.currentTimeMillis()): NowNext? {
        if (!streamUrl.matches(url)) {
            val list = Xmltv.programmes(url)
            return if (list.isEmpty()) null else pick(list, now)
        }
        val e = cache[url] ?: return null
        return pick(e.list, now)
    }

    private fun pick(list: List<Programme>, now: Long): NowNext {
        val i = list.indexOfFirst { now in it.start until it.end }
        if (i < 0) return NowNext(null, list.firstOrNull { it.start > now })
        return NowNext(list[i], list.getOrNull(i + 1))
    }

    /** Loads the guide for [url] when it isn't cached (or is old). Never throws. */
    suspend fun load(context: Context, url: String, userAgent: String = ""): NowNext? {
        val now = System.currentTimeMillis()
        cache[url]?.let { e ->
            val current = pick(e.list, now)
            // Still fresh and still covering "now": no need to ask again.
            if (now - e.at < 10 * 60_000L && (current.now != null || e.list.isEmpty())) return current
        }
        failed[url]?.let { if (now - it < 5 * 60_000L) return null }
        // M3U channels: the XMLTV guide is loaded with the playlist, nothing to ask here.
        val m = streamUrl.matchEntire(url) ?: return cached(url, now)
        val (base, user, pass, id) = m.destructured
        // The channel list row, the title and the overlay all ask at once when a channel
        // starts: one request, the others wait for its answer.
        val mine = CompletableDeferred<NowNext?>()
        inFlight.putIfAbsent(url, mine)?.let { other ->
            return try {
                other.await()
            } catch (e: CancellationException) {
                // The one asking was cancelled (scrolled away), not us: ask ourselves.
                currentCoroutineContext().ensureActive()
                load(context, url, userAgent)
            }
        }
        try {
            val result = limit.withPermit {
                try {
                    val list = fetch(context, base, user, pass, id, userAgent)
                    cache[url] = Entry(System.currentTimeMillis(), list)
                    version.intValue++
                    pick(list, System.currentTimeMillis())
                } catch (e: CancellationException) {
                    throw e // scrolled away: not a failure, so no 5-minute wait before asking again
                } catch (e: Exception) {
                    failed[url] = now
                    null
                }
            }
            mine.complete(result)
            return result
        } catch (e: CancellationException) {
            mine.cancel()
            throw e
        } finally {
            inFlight.remove(url, mine)
        }
    }

    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<NowNext?>>()

    private suspend fun fetch(
        context: Context,
        base: String,
        user: String,
        pass: String,
        id: String,
        userAgent: String,
    ): List<Programme> = withContext(Dispatchers.IO) {
        val app = context.applicationContext as BadbodaApp
        fun enc(v: String) = URLEncoder.encode(java.net.URLDecoder.decode(v, "UTF-8"), "UTF-8").replace("+", "%20")
        val url = "$base/player_api.php?username=${enc(user)}&password=${enc(pass)}" +
            "&action=get_short_epg&stream_id=$id&limit=12"
        val request = Request.Builder().url(url)
            .header("User-Agent", userAgent.ifBlank { DEFAULT_USER_AGENT })
            .build()
        app.http.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val root = app.json.parseToJsonElement(resp.body?.string().orEmpty()).obj()
            val listings = root?.get("epg_listings").arr().orEmpty()
            listings.mapNotNull { el ->
                val o = el.obj() ?: return@mapNotNull null
                val start = o.time("start_timestamp") ?: return@mapNotNull null
                val end = o.time("stop_timestamp") ?: o.time("end_timestamp") ?: return@mapNotNull null
                val title = decode(o.str("title")).ifBlank { return@mapNotNull null }
                Programme(title, start, end, decode(o.str("description")))
            }.sortedBy { it.start }
        }
    }

    private fun JsonObject.time(key: String): Long? = str(key)?.toLongOrNull()?.times(1000)

    /** Titles come base64-encoded from most panels, plain from a few. */
    private fun decode(v: String?): String {
        if (v.isNullOrBlank()) return ""
        val t = v.trim()
        val looksBase64 = t.length % 4 == 0 && Regex("^[A-Za-z0-9+/=]+$").matches(t)
        if (!looksBase64) return t
        return runCatching { String(Base64.decode(t, Base64.DEFAULT), Charsets.UTF_8).trim() }
            .getOrNull()?.takeIf { it.isNotBlank() && it.none { c -> c == '�' } } ?: t
    }

    /** "20:00 – 21:30" in the phone's 12/24 h style. */
    fun timeRange(context: Context, p: Programme): String {
        val f = android.text.format.DateFormat.getTimeFormat(context)
        return f.format(java.util.Date(p.start)) + " – " + f.format(java.util.Date(p.end))
    }
}
