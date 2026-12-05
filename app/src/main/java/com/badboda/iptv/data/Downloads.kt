package com.badboda.iptv.data

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import org.json.JSONObject

/**
 * Movie / episode downloads through Android's DownloadManager: it keeps going when the app is
 * closed and shows its own progress notification. Files go to Downloads/Badboda IPTV (Android 10+)
 * or to the app's own Movies folder on older versions, so no storage permission is needed.
 */
object Downloads {

    sealed interface Status {
        data object None : Status
        data class Running(val progress: Float?) : Status
        data object Done : Status
        data object Failed : Status
    }

    private const val PREFS = "downloads"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun manager(context: Context) = context.getSystemService(DownloadManager::class.java)

    private fun idFor(context: Context, url: String): Long? =
        prefs(context).getString(url, null)?.let { runCatching { JSONObject(it).getLong("id") }.getOrNull() }

    /** Removes characters that aren't allowed in file / folder names. */
    private fun safeName(s: String, max: Int = 90): String =
        s.replace(Regex("""[\\/:*?"<>|]"""), " ").replace(Regex("""\s+"""), " ").trim().trim('.').take(max)

    /**
     * Downloads go to Downloads/Badboda IPTV/<folder>/<file>: one folder per movie or series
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
        idFor(context, url)?.let { runCatching { manager(context).remove(it) } }
        val ext = url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "")
            .lowercase().takeIf { it.length in 2..4 && it.all(Char::isLetterOrDigit) && it != "m3u8" } ?: "mp4"
        val file = safeName(fileName ?: title).ifBlank { "video" } + "." + ext
        val dir = folder?.let { safeName(it, 80) }?.takeIf { it.isNotBlank() }
        val relative = if (dir != null) "$dir/$file" else file

        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(title)
            .setDescription("Badboda IPTV")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(true)
        request.addRequestHeader("User-Agent", userAgent.ifBlank { DEFAULT_USER_AGENT })
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Badboda IPTV/$relative")
        } else {
            if (dir != null) context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)?.let { java.io.File(it, dir).mkdirs() }
            request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_MOVIES, relative)
        }
        val id = manager(context).enqueue(request)
        val meta = JSONObject().put("id", id).put("t", title)
        if (!image.isNullOrBlank()) meta.put("i", image)
        prefs(context).edit().putString(url, meta.toString()).apply()
    }

    fun status(context: Context, url: String): Status {
        val id = idFor(context, url) ?: return Status.None
        val cursor = runCatching { manager(context).query(DownloadManager.Query().setFilterById(id)) }.getOrNull()
            ?: return Status.None
        cursor.use { c ->
            if (!c.moveToFirst()) {
                // Removed from the system's download list (e.g. cleared by the user).
                prefs(context).edit().remove(url).apply()
                return Status.None
            }
            return when (c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_SUCCESSFUL -> Status.Done
                DownloadManager.STATUS_FAILED -> Status.Failed
                else -> {
                    val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    Status.Running(if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null)
                }
            }
        }
    }

    data class Entry(val url: String, val title: String, val image: String?, val status: Status, val bytes: Long)

    /** Everything the user has downloaded or is downloading, newest first. */
    fun all(context: Context): List<Entry> {
        val raw = prefs(context).all
        return raw.mapNotNull { (url, value) ->
            val meta = (value as? String)?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return@mapNotNull null
            val id = meta.optLong("id", -1L).takeIf { it >= 0 } ?: return@mapNotNull null
            val status = status(context, url)
            if (status == Status.None) return@mapNotNull null
            val bytes = runCatching {
                manager(context).query(DownloadManager.Query().setFilterById(id))?.use { c ->
                    if (c.moveToFirst()) c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)) else 0L
                } ?: 0L
            }.getOrDefault(0L)
            Triple(id, meta, Entry(url, meta.optString("t"), meta.optString("i").takeIf { it.isNotBlank() }, status, bytes))
        }.sortedByDescending { it.first }.map { it.third }
    }

    /** Where to play a finished download from, or null to stream it. */
    fun localUri(context: Context, url: String): String? {
        if (status(context, url) != Status.Done) return null
        val id = idFor(context, url) ?: return null
        return runCatching { manager(context).getUriForDownloadedFile(id)?.toString() }.getOrNull()
    }

    /** Cancels a running download, or deletes the downloaded file. */
    fun delete(context: Context, url: String) {
        idFor(context, url)?.let { runCatching { manager(context).remove(it) } }
        prefs(context).edit().remove(url).apply()
    }
}
