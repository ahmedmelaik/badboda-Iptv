package com.badboda.iptv.data

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import com.badboda.iptv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/**
 * Self-update for the sideloaded build: reads the latest GitHub Release of [BuildConfig.UPDATE_REPO],
 * downloads its APK with DownloadManager and hands it to Android's installer.
 */
class Updater(private val context: Context, private val http: OkHttpClient, private val json: Json) {

    data class Release(
        val versionCode: Int,
        val versionName: String,
        val notes: String,
        val apkUrl: String,
        val bytes: Long,
    )

    val enabled: Boolean get() = BuildConfig.SELF_UPDATE

    private val prefs = context.getSharedPreferences("updater", Context.MODE_PRIVATE)

    /** The newest release if it is newer than this build, otherwise null. */
    suspend fun check(): Release? = withContext(Dispatchers.IO) {
        if (!enabled) return@withContext null
        val request = Request.Builder()
            // The public releases repo holds every platform (android-…, windows-…, tizen-…):
            // take the newest Android one.
            .url("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases?per_page=30")
            .header("Accept", "application/vnd.github+json")
            .build()
        http.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw HttpStatusException(resp.code)
            val all = json.parseToJsonElement(resp.body?.string().orEmpty()).arr().orEmpty().mapNotNull { it.obj() }
            prefs.edit().putLong("checked_at", System.currentTimeMillis()).apply()
            fun codeOf(o: kotlinx.serialization.json.JsonObject) =
                Regex("""versionCode:\s*(\d+)""").find(o.str("body").orEmpty())?.groupValues?.get(1)?.toIntOrNull()
            val o = all
                .filter { it.str("tag_name").orEmpty().startsWith("android-") && it.str("prerelease") != "true" && it.str("draft") != "true" }
                .maxByOrNull { codeOf(it) ?: 0 } ?: return@withContext null
            val notes = o.str("body").orEmpty()
            val code = codeOf(o) ?: return@withContext null
            if (code <= BuildConfig.VERSION_CODE) return@withContext null
            val apk = o["assets"].arr().orEmpty().mapNotNull { it.obj() }
                .firstOrNull { it.str("name")?.endsWith(".apk") == true } ?: return@withContext null
            Release(
                versionCode = code,
                versionName = o.str("name") ?: o.str("tag_name").orEmpty(),
                notes = notes.lineSequence().filterNot { it.startsWith("versionCode:") }.joinToString("\n").trim(),
                apkUrl = apk.str("browser_download_url") ?: return@withContext null,
                bytes = apk.str("size")?.toLongOrNull() ?: 0L,
            )
        }
    }

    /** Automatic checks at most every 6 hours. */
    fun dueForCheck(): Boolean =
        enabled && System.currentTimeMillis() - prefs.getLong("checked_at", 0L) > 6 * 60 * 60 * 1000L

    fun skipped(code: Int): Boolean = prefs.getInt("skipped", 0) == code
    fun skip(code: Int) = prefs.edit().putInt("skipped", code).apply()

    private fun manager() = context.getSystemService(DownloadManager::class.java)

    fun startDownload(release: Release): Long {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        val name = "badboda-update-${release.versionCode}.apk"
        dir?.listFiles()?.filter { it.name.startsWith("badboda-update") }?.forEach { it.delete() }
        val request = DownloadManager.Request(Uri.parse(release.apkUrl))
            .setTitle("Badboda IPTV ${release.versionName}")
            .setMimeType(APK_MIME)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, name)
        return manager().enqueue(request)
    }

    /** Progress 0..1, 1 = done, -1 = failed, null = unknown size yet. */
    fun progress(id: Long): Float? {
        manager().query(DownloadManager.Query().setFilterById(id))?.use { c ->
            if (!c.moveToFirst()) return -1f
            return when (c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_SUCCESSFUL -> 1f
                DownloadManager.STATUS_FAILED -> -1f
                else -> {
                    val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    if (total > 0) (done.toFloat() / total).coerceIn(0f, 0.99f) else null
                }
            }
        }
        return null
    }

    /**
     * Opens Android's installer. Returns false when the user first has to allow
     * "install unknown apps" for Badboda (that settings page is opened instead).
     */
    fun install(id: Long): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return false
        }
        val uri = manager().getUriForDownloadedFile(id) ?: return false
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, APK_MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return true
    }

    companion object {
        private const val APK_MIME = "application/vnd.android.package-archive"
    }
}
