package com.badboda.iptv.data

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Movie / episode downloads, one at a time (IPTV accounts often allow only a couple of
 * connections), with pause / resume and an optional "Wi-Fi only" setting.
 *
 * The work runs in [DownloadWorker] (WorkManager), so it keeps going when the app is closed,
 * waits for Wi-Fi when asked to, and carries on after a restart from where it stopped.
 * Files go to Downloads/bodtv/<movie or series>/ (Android 10+, no storage permission) or to
 * the app's own Movies folder on older versions.
 *
 * Downloads started by older versions of the app went through Android's DownloadManager; those
 * are still listed, played and deleted through it.
 */
object Downloads {

    sealed interface Status {
        data object None : Status
        data class Queued(val progress: Float?) : Status
        data class Running(val progress: Float?) : Status
        data class Paused(val progress: Float?) : Status
        data object Done : Status
        data object Failed : Status
    }

    internal const val ST_QUEUED = "q"
    internal const val ST_RUNNING = "r"
    internal const val ST_PAUSED = "p"
    internal const val ST_DONE = "d"
    internal const val ST_FAILED = "x"

    private const val PREFS = "downloads"
    private const val WORK = "badboda-downloads"
    private val lock = Any()

    /** Bytes received so far by the running download (saved to disk only every few seconds). */
    internal val liveBytes = ConcurrentHashMap<String, Long>()

    /** Downloads the user paused or deleted while they were running. */
    internal val stopRequests = ConcurrentHashMap.newKeySet<String>()

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun settings(context: Context) = context.getSharedPreferences("download_settings", Context.MODE_PRIVATE)
    private fun manager(context: Context) = context.getSystemService(DownloadManager::class.java)

    internal fun meta(context: Context, url: String): JSONObject? =
        prefs(context).getString(url, null)?.let { runCatching { JSONObject(it) }.getOrNull() }

    internal fun saveMeta(context: Context, url: String, meta: JSONObject) = synchronized(lock) {
        // Don't bring back a download that was deleted meanwhile.
        if (prefs(context).contains(url)) prefs(context).edit().putString(url, meta.toString()).apply()
    }

    private fun isLegacy(meta: JSONObject) = meta.optInt("e", 0) == 0 && meta.has("id")

    /** Removes characters that aren't allowed in file / folder names. */
    private fun safeName(s: String, max: Int = 90): String =
        s.replace(Regex("""[\\/:*?"<>|]"""), " ").replace(Regex("""\s+"""), " ").trim().trim('.').take(max)

    // ------------------------------------------------------------ settings

    fun wifiOnly(context: Context): Boolean = settings(context).getBoolean("wifi_only", false)

    // ------------------------------------------------------------ the download folder

    /** A folder the user picked (Storage Access Framework tree), or null for Downloads/bodtv. */
    fun customFolder(context: Context): Uri? {
        val s = settings(context).getString("tree", null) ?: return null
        val uri = Uri.parse(s)
        // Still allowed to write there? (The permission goes if the folder or the card is gone.)
        val granted = context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }
        return uri.takeIf { granted }
    }

    fun setCustomFolder(context: Context, tree: Uri?) {
        val resolver = context.contentResolver
        settings(context).getString("tree", null)?.let { old ->
            if (old != tree?.toString()) runCatching {
                resolver.releasePersistableUriPermission(
                    Uri.parse(old),
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
        if (tree == null) {
            settings(context).edit().remove("tree").apply()
            return
        }
        resolver.takePersistableUriPermission(
            tree,
            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        settings(context).edit().putString("tree", tree.toString()).apply()
    }

    /** How to show the folder: "Downloads/bodtv", or the picked folder's path ("Movies/IPTV"). */
    fun folderLabel(context: Context): String {
        val tree = customFolder(context) ?: return "Downloads/bodtv"
        val id = runCatching { android.provider.DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return tree.toString()
        // "primary:Movies/IPTV" → "Movies/IPTV"; a memory card shows its id before the colon.
        val (volume, path) = id.substringBefore(':') to id.substringAfter(':', "")
        return if (volume == "primary") path.ifBlank { "/" } else "$volume/$path".trimEnd('/')
    }

    /** Finds or creates [name] as a folder inside [parent] (a document in a picked tree). */
    private fun childFolder(context: Context, tree: Uri, parent: Uri, name: String): Uri {
        val resolver = context.contentResolver
        val children = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(
            tree,
            android.provider.DocumentsContract.getDocumentId(parent),
        )
        resolver.query(
            children,
            arrayOf(
                android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE,
            ),
            null,
            null,
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == name && c.getString(2) == android.provider.DocumentsContract.Document.MIME_TYPE_DIR) {
                    return android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
                }
            }
        }
        return android.provider.DocumentsContract.createDocument(
            resolver,
            parent,
            android.provider.DocumentsContract.Document.MIME_TYPE_DIR,
            name,
        ) ?: error("Can't create the folder")
    }

    fun setWifiOnly(context: Context, value: Boolean) {
        settings(context).edit().putBoolean("wifi_only", value).apply()
        // Restart the queue with the new network rule.
        schedule(context, ExistingWorkPolicy.REPLACE)
    }

    /** True when "Wi-Fi only" is on and the device is on mobile data right now. */
    fun waitingForWifi(context: Context): Boolean {
        if (!wifiOnly(context)) return false
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return true
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    // ------------------------------------------------------------ actions

    /**
     * Downloads go to Downloads/bodtv/<folder>/<file>: one folder per movie or series
     * ([folder] = its name), so episodes of a series end up together.
     */
    fun start(
        context: Context,
        url: String,
        title: String,
        image: String?,
        userAgent: String,
        folder: String? = null,
        fileName: String? = null,
    ) {
        delete(context, url)
        val ext = url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "")
            .lowercase().takeIf { it.length in 2..4 && it.all(Char::isLetterOrDigit) && it != "m3u8" } ?: "mp4"
        val file = safeName(fileName ?: title).ifBlank { "video" } + "." + ext
        val dir = folder?.let { safeName(it, 80) }.orEmpty()
        val meta = JSONObject()
            .put("e", 1)
            .put("t", title)
            .put("dir", dir)
            .put("f", file)
            .put("ua", userAgent)
            .put("st", ST_QUEUED)
            .put("b", 0L)
            .put("n", -1L)
            .put("at", System.currentTimeMillis())
        if (!image.isNullOrBlank()) meta.put("i", image)
        synchronized(lock) { prefs(context).edit().putString(url, meta.toString()).apply() }
        stopRequests.remove(url)
        schedule(context)
    }

    fun pause(context: Context, url: String) {
        val meta = meta(context, url) ?: return
        if (isLegacy(meta)) return
        val st = meta.optString("st")
        if (st != ST_QUEUED && st != ST_RUNNING) return
        liveBytes[url]?.let { meta.put("b", it) }
        meta.put("st", ST_PAUSED)
        saveMeta(context, url, meta)
        stopRequests.add(url)
    }

    fun resume(context: Context, url: String) {
        val meta = meta(context, url) ?: return
        if (isLegacy(meta)) return
        val st = meta.optString("st")
        if (st != ST_PAUSED && st != ST_FAILED) return
        meta.put("st", ST_QUEUED)
        saveMeta(context, url, meta)
        stopRequests.remove(url)
        schedule(context)
    }

    fun pauseAll(context: Context) {
        prefs(context).all.keys.forEach { pause(context, it) }
    }

    /** Cancels a running download, or deletes the downloaded file. */
    fun delete(context: Context, url: String) {
        val meta = meta(context, url)
        synchronized(lock) { prefs(context).edit().remove(url).apply() }
        liveBytes.remove(url)
        if (meta == null) return
        if (isLegacy(meta)) {
            runCatching { manager(context).remove(meta.getLong("id")) }
            return
        }
        stopRequests.add(url)
        deleteFile(context, meta)
    }

    internal fun deleteFile(context: Context, meta: JSONObject) {
        val dest = meta.optString("u").takeIf { it.isNotBlank() } ?: return
        runCatching {
            val uri = Uri.parse(dest)
            when {
                dest.startsWith("content://") && android.provider.DocumentsContract.isDocumentUri(context, uri) ->
                    android.provider.DocumentsContract.deleteDocument(context.contentResolver, uri)
                dest.startsWith("content://") -> context.contentResolver.delete(uri, null, null)
                else -> File(dest).delete()
            }
        }
    }

    /** Starts (or keeps) the background queue. Safe to call any time. */
    fun schedule(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.APPEND_OR_REPLACE) {
        val network = if (wifiOnly(context)) NetworkType.UNMETERED else NetworkType.CONNECTED
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, policy, request)
    }

    /** At app start: carry on with anything that was still waiting or running. */
    fun resumeQueue(context: Context) {
        if (prefs(context).all.values.any { v ->
                (v as? String)?.let { runCatching { JSONObject(it) }.getOrNull() }
                    ?.let { !isLegacy(it) && it.optString("st") in setOf(ST_QUEUED, ST_RUNNING) } == true
            }
        ) schedule(context, ExistingWorkPolicy.KEEP)
    }

    /** The next download to run: the oldest one that is waiting (or was running when the app stopped). */
    internal fun next(context: Context): Pair<String, JSONObject>? =
        prefs(context).all.mapNotNull { (url, v) ->
            val m = (v as? String)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return@mapNotNull null
            if (isLegacy(m) || m.optString("st") !in setOf(ST_QUEUED, ST_RUNNING)) null else url to m
        }.minByOrNull { it.second.optLong("at") }

    // ------------------------------------------------------------ where files go

    /** Opens (creating when needed) the file a download is written to; returns its location. */
    internal fun destination(context: Context, meta: JSONObject, fresh: Boolean): String {
        if (!fresh) meta.optString("u").takeIf { it.isNotBlank() }?.let { return it }
        val dir = meta.optString("dir")
        val file = meta.optString("f").ifBlank { "video.mp4" }
        // A folder the user picked in Settings: the title's folder inside it.
        customFolder(context)?.let { tree ->
            val root = android.provider.DocumentsContract.buildDocumentUriUsingTree(
                tree,
                android.provider.DocumentsContract.getTreeDocumentId(tree),
            )
            val parent = if (dir.isNotBlank()) childFolder(context, tree, root, dir) else root
            val doc = android.provider.DocumentsContract.createDocument(context.contentResolver, parent, mimeFor(file), file)
                ?: error("Can't create the file")
            return doc.toString()
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file)
                put(
                    MediaStore.Downloads.RELATIVE_PATH,
                    Environment.DIRECTORY_DOWNLOADS + "/bodtv" + (if (dir.isNotBlank()) "/$dir" else ""),
                )
                put(MediaStore.Downloads.MIME_TYPE, mimeFor(file))
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                values,
            ) ?: error("Can't create the file")
            uri.toString()
        } else {
            val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
            val folder = if (dir.isNotBlank()) File(base, dir) else base
            folder.mkdirs()
            File(folder, file).absolutePath
        }
    }

    /** Makes a finished file visible to other apps (gallery, file manager). */
    internal fun publish(context: Context, dest: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && dest.startsWith("content://")) {
            runCatching {
                context.contentResolver.update(
                    Uri.parse(dest),
                    ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                    null,
                    null,
                )
            }
        }
    }

    private fun mimeFor(file: String) = when (file.substringAfterLast('.').lowercase()) {
        "mkv" -> "video/x-matroska"
        "avi" -> "video/x-msvideo"
        "ts" -> "video/mp2t"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        else -> "video/mp4"
    }

    // ------------------------------------------------------------ reading

    private fun progressOf(url: String, meta: JSONObject): Float? {
        val total = meta.optLong("n", -1L)
        val done = liveBytes[url] ?: meta.optLong("b", 0L)
        return if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
    }

    fun status(context: Context, url: String): Status {
        val meta = meta(context, url) ?: return Status.None
        if (isLegacy(meta)) return legacyStatus(context, url, meta.getLong("id"))
        return when (meta.optString("st")) {
            ST_QUEUED -> Status.Queued(progressOf(url, meta))
            ST_RUNNING -> Status.Running(progressOf(url, meta))
            ST_PAUSED -> Status.Paused(progressOf(url, meta))
            ST_DONE -> Status.Done
            else -> Status.Failed
        }
    }

    private fun legacyStatus(context: Context, url: String, id: Long): Status {
        val cursor = runCatching { manager(context).query(DownloadManager.Query().setFilterById(id)) }.getOrNull()
            ?: return Status.None
        cursor.use { c ->
            if (!c.moveToFirst()) {
                // Removed from the system's download list (e.g. cleared by the user).
                synchronized(lock) { prefs(context).edit().remove(url).apply() }
                return Status.None
            }
            return when (c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_SUCCESSFUL -> Status.Done
                DownloadManager.STATUS_FAILED -> Status.Failed
                DownloadManager.STATUS_PAUSED -> Status.Paused(null)
                else -> {
                    val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    Status.Running(if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null)
                }
            }
        }
    }

    data class Entry(
        val url: String,
        val title: String,
        val image: String?,
        val status: Status,
        /** Full size when known, otherwise what's been received. */
        val bytes: Long,
        val canPause: Boolean,
    )

    /** Everything the user has downloaded or is downloading, newest first. */
    fun all(context: Context): List<Entry> {
        val raw = prefs(context).all
        return raw.mapNotNull { (url, value) ->
            val meta = (value as? String)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return@mapNotNull null
            val status = status(context, url)
            if (status == Status.None) return@mapNotNull null
            val legacy = isLegacy(meta)
            val bytes = if (legacy) {
                runCatching {
                    manager(context).query(DownloadManager.Query().setFilterById(meta.getLong("id")))?.use { c ->
                        if (c.moveToFirst()) c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)) else 0L
                    } ?: 0L
                }.getOrDefault(0L)
            } else {
                meta.optLong("n", -1L).takeIf { it > 0 } ?: (liveBytes[url] ?: meta.optLong("b", 0L))
            }
            // Older downloads kept their id as the sort key; new ones a timestamp.
            val order = if (legacy) meta.optLong("id") else meta.optLong("at")
            Triple(
                legacy,
                order,
                Entry(url, meta.optString("t"), meta.optString("i").takeIf { it.isNotBlank() }, status, bytes, !legacy),
            )
        }.sortedWith(compareBy<Triple<Boolean, Long, Entry>> { !it.first }.thenBy { it.second })
            .reversed()
            .map { it.third }
    }

    /** Where to play a finished download from, or null to stream it. */
    fun localUri(context: Context, url: String): String? {
        val meta = meta(context, url) ?: return null
        if (isLegacy(meta)) {
            if (legacyStatus(context, url, meta.getLong("id")) != Status.Done) return null
            return runCatching { manager(context).getUriForDownloadedFile(meta.getLong("id"))?.toString() }.getOrNull()
        }
        if (meta.optString("st") != ST_DONE) return null
        val dest = meta.optString("u").takeIf { it.isNotBlank() } ?: return null
        return if (dest.startsWith("content://")) dest else Uri.fromFile(File(dest)).toString()
    }
}
