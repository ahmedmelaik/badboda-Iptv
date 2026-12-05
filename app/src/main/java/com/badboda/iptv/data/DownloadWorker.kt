package com.badboda.iptv.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.badboda.iptv.MainActivity
import com.badboda.iptv.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.TimeUnit

/**
 * Runs the download queue one file at a time. Resumes partly downloaded files with an HTTP
 * Range request; if the server doesn't support that, the file starts over.
 */
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val ctx = context.applicationContext
    private val nm = NotificationManagerCompat.from(ctx)

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        createChannel(ctx)
        while (!isStopped) {
            val (url, meta) = Downloads.next(ctx) ?: break
            if (Downloads.waitingForWifi(ctx)) return@withContext Result.retry()
            runCatching { setForeground(foregroundInfo(meta.optString("t"), null, url)) }
            val ok = download(url, meta)
            if (!ok && isStopped) break
        }
        Result.success()
    }

    /** Returns false when stopped part-way (paused, deleted, or the system stopped the work). */
    private suspend fun download(url: String, meta: JSONObject): Boolean {
        meta.put("st", Downloads.ST_RUNNING)
        Downloads.saveMeta(ctx, url, meta)
        Downloads.stopRequests.remove(url)

        var attempt = 0
        while (true) {
            val result = try {
                transfer(url, meta)
            } catch (e: IOException) {
                Outcome.Error(e)
            } catch (e: Exception) {
                Outcome.Error(e)
            }
            when (result) {
                Outcome.Finished -> {
                    Downloads.liveBytes.remove(url)
                    meta.put("st", Downloads.ST_DONE)
                    Downloads.saveMeta(ctx, url, meta)
                    Downloads.publish(ctx, meta.optString("u"))
                    notifyDone(meta.optString("t"), url, ok = true)
                    return true
                }
                Outcome.Stopped -> {
                    Downloads.liveBytes[url]?.let { meta.put("b", it) }
                    Downloads.liveBytes.remove(url)
                    val current = Downloads.meta(ctx, url)
                    when {
                        // Deleted by the user while running.
                        current == null -> Downloads.deleteFile(ctx, meta)
                        // Paused by the user: keep "paused" (set by Downloads.pause) plus the bytes.
                        current.optString("st") == Downloads.ST_PAUSED -> {
                            current.put("b", meta.optLong("b"))
                            current.put("u", meta.optString("u"))
                            current.put("n", meta.optLong("n", -1L))
                            Downloads.saveMeta(ctx, url, current)
                        }
                        // Stopped by the system (network lost, Wi-Fi only…): it goes on later.
                        else -> {
                            meta.put("st", Downloads.ST_QUEUED)
                            Downloads.saveMeta(ctx, url, meta)
                        }
                    }
                    return false
                }
                is Outcome.Error -> {
                    Downloads.liveBytes[url]?.let { meta.put("b", it) }
                    if (isStopped) {
                        meta.put("st", Downloads.ST_QUEUED)
                        Downloads.saveMeta(ctx, url, meta)
                        return false
                    }
                    if (++attempt <= 3) {
                        delay(3000L * attempt)
                        continue
                    }
                    Downloads.liveBytes.remove(url)
                    meta.put("st", Downloads.ST_FAILED)
                    Downloads.saveMeta(ctx, url, meta)
                    notifyDone(meta.optString("t"), url, ok = false)
                    return true
                }
            }
        }
    }

    private sealed interface Outcome {
        data object Finished : Outcome
        data object Stopped : Outcome
        data class Error(val e: Exception) : Outcome
    }

    private suspend fun transfer(url: String, meta: JSONObject): Outcome {
        if (Downloads.stopRequests.contains(url)) return Outcome.Stopped
        var offset = meta.optLong("b", 0L).coerceAtLeast(0L)

        // Where the file goes; a missing file (e.g. cleared by the system) starts over.
        var dest = runCatching { Downloads.destination(ctx, meta, fresh = false) }.getOrNull()
            ?: Downloads.destination(ctx, meta, fresh = true)
        var out = openOut(dest)
        if (out == null) {
            dest = Downloads.destination(ctx, meta, fresh = true)
            offset = 0L
            out = openOut(dest) ?: throw IOException("Can't open the file")
        }
        meta.put("u", dest)
        Downloads.saveMeta(ctx, url, meta)

        out.use { o ->
            val channel = o.channel
            // Never trust more than what's actually in the file.
            offset = offset.coerceAtMost(channel.size())

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", meta.optString("ua").ifBlank { DEFAULT_USER_AGENT })
                .apply { if (offset > 0) header("Range", "bytes=$offset-") }
                .build()
            val call = http.newCall(req)
            call.execute().use { r ->
                when {
                    r.code == 416 && offset > 0 -> {
                        // Already complete (the server has nothing past this point).
                        val total = meta.optLong("n", -1L)
                        if (total <= 0 || offset >= total) {
                            meta.put("b", offset).put("n", offset)
                            return Outcome.Finished
                        }
                        // Otherwise the partial file is wrong; start over.
                        meta.put("b", 0L)
                        channel.truncate(0)
                        throw IOException("Range not satisfiable")
                    }
                    !r.isSuccessful -> throw IOException("HTTP ${r.code}")
                }
                val body = r.body ?: throw IOException("Empty response")
                val total: Long
                if (r.code == 206) {
                    total = r.header("Content-Range")?.substringAfter('/')?.toLongOrNull()
                        ?: (body.contentLength().takeIf { it > 0 }?.plus(offset) ?: -1L)
                } else {
                    // The server ignored the Range header: start from the beginning.
                    offset = 0L
                    channel.truncate(0)
                    total = body.contentLength()
                }
                meta.put("n", total)
                channel.position(offset)

                val buffer = ByteArray(128 * 1024)
                val input = body.byteStream()
                var lastSave = System.currentTimeMillis()
                var lastNotify = 0L
                Downloads.liveBytes[url] = offset
                while (true) {
                    if (isStopped || Downloads.stopRequests.contains(url)) {
                        call.cancel()
                        meta.put("b", offset)
                        return Outcome.Stopped
                    }
                    val n = input.read(buffer)
                    if (n < 0) break
                    channel.write(ByteBuffer.wrap(buffer, 0, n))
                    offset += n
                    Downloads.liveBytes[url] = offset
                    val now = System.currentTimeMillis()
                    if (now - lastSave > 3000) {
                        lastSave = now
                        meta.put("b", offset)
                        // Keep the state the user set (e.g. paused) if it changed meanwhile.
                        if (Downloads.meta(ctx, url)?.optString("st") == Downloads.ST_RUNNING) {
                            Downloads.saveMeta(ctx, url, meta)
                        }
                    }
                    if (now - lastNotify > 1000) {
                        lastNotify = now
                        val p = if (total > 0) (offset * 100 / total).toInt() else null
                        runCatching { setForeground(foregroundInfo(meta.optString("t"), p, url)) }
                    }
                }
                o.flush()
                meta.put("b", offset)
                if (total > 0 && offset < total) throw IOException("Connection closed early")
                if (total <= 0) meta.put("n", offset)
                return Outcome.Finished
            }
        }
    }

    /** The file opened for writing at any position, or null if it no longer exists. */
    private fun openOut(dest: String): Out? = runCatching {
        if (dest.startsWith("content://")) {
            val pfd = ctx.contentResolver.openFileDescriptor(Uri.parse(dest), "rw") ?: return null
            val stream = FileOutputStream(pfd.fileDescriptor)
            Out(stream.channel, sync = { stream.fd.sync() }, onClose = {
                runCatching { stream.close() }
                runCatching { pfd.close() }
            })
        } else {
            File(dest).parentFile?.mkdirs()
            val raf = RandomAccessFile(dest, "rw")
            Out(raf.channel, sync = { raf.fd.sync() }, onClose = { runCatching { raf.close() } })
        }
    }.getOrNull()

    private class Out(val channel: FileChannel, private val sync: () -> Unit, private val onClose: () -> Unit) :
        java.io.Closeable {
        fun flush() {
            runCatching { sync() }
        }

        override fun close() = onClose()
    }

    // ------------------------------------------------------------ notifications

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        ctx, 0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun foregroundInfo(title: String, percent: Int?, url: String): ForegroundInfo {
        val pause = PendingIntent.getBroadcast(
            ctx, 1,
            Intent(ctx, DownloadActionReceiver::class.java).setAction(DownloadActionReceiver.PAUSE).putExtra("url", url),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(
                if (percent != null) ctx.getString(R.string.downloading_fmt, percent) else ctx.getString(R.string.downloading),
            )
            .setProgress(100, percent ?: 0, percent == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openAppIntent())
            .addAction(0, ctx.getString(R.string.download_pause), pause)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, n)
        }
    }

    private fun notifyDone(title: String, url: String, ok: Boolean) {
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(if (ok) android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(ctx.getString(if (ok) R.string.downloaded else R.string.download_failed))
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        runCatching { nm.notify(url.hashCode(), n) }
    }

    companion object {
        const val CHANNEL = "downloads"
        private const val NOTIFICATION_ID = 4201

        fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val mgr = context.getSystemService(NotificationManager::class.java) ?: return
            if (mgr.getNotificationChannel(CHANNEL) != null) return
            mgr.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.downloads), NotificationManager.IMPORTANCE_LOW),
            )
        }
    }
}

/** "Pause" in the download notification. */
class DownloadActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == PAUSE) {
            intent.getStringExtra("url")?.let { Downloads.pause(context, it) }
        }
    }

    companion object {
        const val PAUSE = "com.badboda.iptv.DOWNLOAD_PAUSE"
    }
}
