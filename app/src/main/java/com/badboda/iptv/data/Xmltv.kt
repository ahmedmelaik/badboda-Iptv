package com.badboda.iptv.data

import android.content.Context
import android.util.Xml
import com.badboda.iptv.BadbodaApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.GZIPInputStream

/**
 * Programme guide for M3U playlists, from an XMLTV file (the playlist's `x-tvg-url`, or the
 * address typed in its settings). Those files can be tens of MB, so the file is read as a stream
 * in the background, only the playlist's own channels are kept (yesterday evening to tomorrow),
 * and the result is saved in a small file that is reused for 12 hours.
 */
object Xmltv {
    private const val MAX_AGE_MS = 12L * 60 * 60 * 1000
    private const val KEEP_BEFORE_MS = 3L * 60 * 60 * 1000
    private const val KEEP_AFTER_MS = 36L * 60 * 60 * 1000

    /** Guide by channel key (tvg-id, or the lower-case channel name). */
    @Volatile private var guide: Map<String, List<Epg.Programme>> = emptyMap()
    @Volatile private var loadedUrl: String? = null

    /** Stream address → channel keys, for the playlist in use. */
    @Volatile private var keysByUrl: Map<String, List<String>> = emptyMap()

    private val mutex = Mutex()

    /** Whether there's a guide entry for the channel at [url]. */
    fun has(url: String): Boolean = programmes(url).isNotEmpty()

    /** Known for this channel (the playlist was registered). */
    fun covers(url: String): Boolean = keysByUrl.containsKey(url)

    fun programmes(url: String): List<Epg.Programme> {
        val keys = keysByUrl[url] ?: return emptyList()
        val g = guide
        return keys.firstNotNullOfOrNull { g[it] } ?: emptyList()
    }

    /**
     * Loads the guide for an M3U [lib] (cached file if fresh, else downloads it). Safe to call on
     * every library load; does nothing without a guide address. Never throws.
     */
    suspend fun load(context: Context, lib: Library, manualUrl: String, userAgent: String) {
        val url = manualUrl.trim().ifBlank { lib.epgUrl.orEmpty() }.trim()
        val channels = lib.live.filter { it.epgId != null }
        if (url.isBlank() || channels.isEmpty()) {
            keysByUrl = emptyMap()
            return
        }
        keysByUrl = channels.associate { it.url to listOf(it.epgId!!, it.epgId.lowercase(), it.name.lowercase().trim()).distinct() }
        mutex.withLock {
            if (loadedUrl == url && guide.isNotEmpty() && cacheFresh(context, url)) return
            runCatching {
                withContext(Dispatchers.IO) {
                    val file = cacheFile(context, url)
                    val fromCache = if (file.exists() && System.currentTimeMillis() - file.lastModified() < MAX_AGE_MS) {
                        readCache(file)
                    } else {
                        null
                    }
                    val wanted = HashSet<String>().apply { keysByUrl.values.forEach { addAll(it) } }
                    val result = fromCache ?: download(context, url, userAgent, wanted).also { writeCache(file, it) }
                    guide = result
                    loadedUrl = url
                }
                Epg.version.intValue++
            }
        }
    }

    private fun cacheFresh(context: Context, url: String): Boolean {
        val f = cacheFile(context, url)
        return f.exists() && System.currentTimeMillis() - f.lastModified() < MAX_AGE_MS
    }

    private fun cacheFile(context: Context, url: String): File =
        File(File(context.cacheDir, "xmltv").apply { mkdirs() }, Integer.toHexString(url.hashCode()) + ".bin")

    private fun download(context: Context, url: String, userAgent: String, wanted: Set<String>): Map<String, List<Epg.Programme>> {
        val app = context.applicationContext as BadbodaApp
        val request = Request.Builder().url(url)
            .header("User-Agent", userAgent.ifBlank { DEFAULT_USER_AGENT })
            .build()
        app.http.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("HTTP ${resp.code}")
            val raw = BufferedInputStream(resp.body?.byteStream() ?: throw java.io.IOException("Empty"), 1 shl 16)
            // .gz files (by magic bytes, whatever the name says).
            raw.mark(2)
            val gz = raw.read() == 0x1f && raw.read() == 0x8b
            raw.reset()
            val input: InputStream = if (gz) GZIPInputStream(raw, 1 shl 16) else raw
            return parse(input, wanted)
        }
    }

    private val timeFormats = ThreadLocal.withInitial {
        listOf(
            SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US),
            SimpleDateFormat("yyyyMMddHHmmss", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") },
        )
    }

    private fun time(v: String?): Long? {
        if (v.isNullOrBlank()) return null
        val s = v.trim()
        for (f in timeFormats.get()!!) runCatching { return f.parse(s)!!.time }
        return null
    }

    /** Streams through the XMLTV file, keeping only [wanted] channels in the time window. */
    private fun parse(input: InputStream, wanted: Set<String>): Map<String, List<Epg.Programme>> {
        val now = System.currentTimeMillis()
        val from = now - KEEP_BEFORE_MS
        val to = now + KEEP_AFTER_MS
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(input, null)
        // Channel id → the keys the playlist uses for it (its id and its display names).
        val channelKeys = HashMap<String, MutableList<String>>()
        val out = HashMap<String, MutableList<Epg.Programme>>()
        var channelId: String? = null
        var progChannel: String? = null
        var progStart = 0L
        var progStop = 0L
        var title: String? = null
        var desc: String? = null
        var keep = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "channel" -> channelId = parser.getAttributeValue(null, "id")
                    "display-name" -> if (channelId != null) {
                        val name = parser.nextText().trim().lowercase()
                        if (name.isNotEmpty()) channelKeys.getOrPut(channelId) { mutableListOf() } += name
                    }
                    "programme" -> {
                        progChannel = parser.getAttributeValue(null, "channel")
                        progStart = time(parser.getAttributeValue(null, "start")) ?: 0L
                        progStop = time(parser.getAttributeValue(null, "stop")) ?: 0L
                        title = null; desc = null
                        keep = progChannel != null && progStop > from && progStart < to && progStop > progStart
                    }
                    "title" -> if (keep && title == null) title = parser.nextText().trim()
                    "desc" -> if (keep && desc == null) desc = parser.nextText().trim()
                }
            } else if (event == XmlPullParser.END_TAG) {
                when (parser.name) {
                    "channel" -> channelId = null
                    "programme" -> {
                        val ch = progChannel
                        val t = title
                        if (keep && ch != null && !t.isNullOrBlank()) {
                            val keys = buildList {
                                add(ch); add(ch.lowercase())
                                channelKeys[ch]?.let { addAll(it) }
                            }.filter { it in wanted }
                            if (keys.isNotEmpty()) {
                                val p = Epg.Programme(t, progStart, progStop, desc.orEmpty())
                                keys.distinct().forEach { k -> out.getOrPut(k) { mutableListOf() } += p }
                            }
                        }
                        keep = false
                    }
                }
            }
            event = parser.next()
        }
        return out.mapValues { (_, v) -> v.sortedBy { it.start }.distinctBy { it.start } }
    }

    // ---------------------------------------------------------------- small cache file

    private fun writeCache(file: File, data: Map<String, List<Epg.Programme>>) {
        runCatching {
            DataOutputStream(file.outputStream().buffered(1 shl 16)).use { out ->
                out.writeInt(1)
                out.writeInt(data.size)
                for ((k, list) in data) {
                    out.writeUTF(k.take(200))
                    out.writeInt(list.size)
                    for (p in list) {
                        out.writeUTF(p.title.take(300))
                        out.writeLong(p.start)
                        out.writeLong(p.end)
                        out.writeUTF(p.description.take(1500))
                    }
                }
            }
        }
    }

    private fun readCache(file: File): Map<String, List<Epg.Programme>>? = runCatching {
        DataInputStream(file.inputStream().buffered(1 shl 16)).use { input ->
            if (input.readInt() != 1) return null
            val n = input.readInt()
            val map = HashMap<String, List<Epg.Programme>>(n * 2)
            repeat(n) {
                val k = input.readUTF()
                val m = input.readInt()
                map[k] = List(m) { Epg.Programme(input.readUTF(), input.readLong(), input.readLong(), input.readUTF()) }
            }
            map
        }
    }.getOrNull()
}
