package com.badboda.iptv.ui.screens

import com.badboda.iptv.ui.theme.goldGlassSafe
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.badboda.iptv.R
import com.badboda.iptv.data.Downloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val DownloadIcon: ImageVector = ImageVector.Builder(
    name = "Download", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
).addPath(pathData = addPathNodes("M19 9h-4V3H9v6H5l7 7 7-7zM5 18v2h14v-2H5z"), fill = SolidColor(Color.Black)).build()

/** Download status for [url]; checks every second while it's waiting or running. */
@Composable
private fun rememberDownloadStatus(url: String, tick: Int): Downloads.Status {
    val context = LocalContext.current
    var status by remember(url) { mutableStateOf<Downloads.Status>(Downloads.Status.None) }
    LaunchedEffect(url, tick) {
        status = withContext(Dispatchers.IO) { Downloads.status(context, url) }
        while (status.isActive()) {
            delay(1000)
            status = withContext(Dispatchers.IO) { Downloads.status(context, url) }
        }
    }
    return status
}

internal fun Downloads.Status.isActive() = this is Downloads.Status.Running || this is Downloads.Status.Queued

internal fun Downloads.Status.progressOrNull(): Float? = when (this) {
    is Downloads.Status.Running -> progress
    is Downloads.Status.Queued -> progress
    is Downloads.Status.Paused -> progress
    else -> null
}

/** Starts a download, asking once for permission to show its notification (Android 13+). */
@Composable
internal fun rememberDownloadStarter(): (() -> Unit) -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return { action ->
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
        action()
    }
}

/** One line describing a download that isn't finished: "Downloading 45%", "Paused · 45%", "Waiting for Wi-Fi". */
@Composable
internal fun downloadStatusText(status: Downloads.Status): String {
    val context = LocalContext.current
    val pct = status.progressOrNull()?.let { (it * 100).toInt() }
    return when (status) {
        is Downloads.Status.Running ->
            if (pct != null) stringResource(R.string.downloading_fmt, pct) else stringResource(R.string.downloading)
        is Downloads.Status.Queued ->
            if (Downloads.waitingForWifi(context)) stringResource(R.string.download_waiting_wifi)
            else stringResource(R.string.download_queued)
        is Downloads.Status.Paused ->
            if (pct != null) stringResource(R.string.download_paused_fmt, pct) else stringResource(R.string.download_paused)
        Downloads.Status.Failed -> stringResource(R.string.download_failed)
        Downloads.Status.Done -> stringResource(R.string.downloaded)
        Downloads.Status.None -> stringResource(R.string.download)
    }
}

/** Small icon next to an episode: download → progress ring (‖ when paused) → ✓. Tap for pause / resume / delete. */
@Composable
internal fun DownloadIconButton(
    url: String,
    title: String,
    image: String?,
    userAgent: String,
    folder: String? = null,
    fileName: String? = null,
) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val status = rememberDownloadStatus(url, tick)
    val startDownload = rememberDownloadStarter()

    IconButton(onClick = {
        when (status) {
            Downloads.Status.None -> startDownload {
                Downloads.start(context, url, title, image, userAgent, folder, fileName)
                tick++
            }
            else -> menu = true
        }
    }) {
        when (status) {
            is Downloads.Status.Running, is Downloads.Status.Queued -> Box(contentAlignment = Alignment.Center) {
                val p = status.progressOrNull()
                val queued = status is Downloads.Status.Queued
                val color = if (queued) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                if (p != null) {
                    CircularProgressIndicator(progress = { p }, modifier = Modifier.size(26.dp), strokeWidth = 3.dp, color = color)
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 3.dp, color = color)
                }
            }
            is Downloads.Status.Paused -> Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { status.progress ?: 0f },
                    modifier = Modifier.size(26.dp),
                    strokeWidth = 3.dp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Icon(
                    AppIcons.Pause,
                    contentDescription = stringResource(R.string.download_paused),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
            }
            Downloads.Status.Done -> Icon(
                Icons.Filled.CheckCircle,
                contentDescription = stringResource(R.string.downloaded),
                tint = MaterialTheme.colorScheme.secondary,
            )
            Downloads.Status.Failed -> Icon(
                DownloadIcon,
                contentDescription = stringResource(R.string.download_failed),
                tint = MaterialTheme.colorScheme.error,
            )
            Downloads.Status.None -> Icon(
                DownloadIcon,
                contentDescription = stringResource(R.string.download),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }

    if (menu) {
        DownloadActionsDialog(
            title = title,
            status = status,
            onPause = { Downloads.pause(context, url) },
            onResume = { startDownload { Downloads.resume(context, url) } },
            onRetry = { startDownload { Downloads.start(context, url, title, image, userAgent, folder, fileName) } },
            onDelete = { Downloads.delete(context, url) },
            onDismiss = { menu = false; tick++ },
        )
    }
}

/** Wide button for the movie page: "Download" → "Downloading 45%" → "Downloaded ✓". */
@Composable
internal fun DownloadWideButton(
    url: String,
    title: String,
    image: String?,
    userAgent: String,
    modifier: Modifier = Modifier,
    folder: String? = null,
) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val status = rememberDownloadStatus(url, tick)
    val startDownload = rememberDownloadStarter()

    OutlinedButton(
        colors = com.badboda.iptv.ui.theme.goldButtonColors(false),
        border = com.badboda.iptv.ui.theme.goldOutline(androidx.compose.material3.ButtonDefaults.outlinedButtonBorder(true)),
        onClick = {
            when (status) {
                Downloads.Status.None -> startDownload {
                    Downloads.start(context, url, title, image, userAgent, folder)
                    tick++
                }
                else -> menu = true
            }
        },
        modifier = modifier.goldGlassSafe(false),
    ) {
        when (status) {
            is Downloads.Status.Running, is Downloads.Status.Queued ->
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            is Downloads.Status.Paused ->
                Icon(AppIcons.Pause, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Downloads.Status.Done ->
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            Downloads.Status.Failed ->
                Icon(DownloadIcon, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Downloads.Status.None ->
                Icon(DownloadIcon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.width(8.dp))
        Text(downloadStatusText(status))
    }

    if (menu) {
        DownloadActionsDialog(
            title = title,
            status = status,
            onPause = { Downloads.pause(context, url) },
            onResume = { startDownload { Downloads.resume(context, url) } },
            onRetry = { startDownload { Downloads.start(context, url, title, image, userAgent, folder) } },
            onDelete = { Downloads.delete(context, url) },
            onDismiss = { menu = false; tick++ },
        )
    }
}

/** What can be done with a download in its current state. */
@Composable
internal fun DownloadActionsDialog(
    title: String,
    status: Downloads.Status,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val finished = status == Downloads.Status.Done
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (finished) R.string.download_delete_q else R.string.download))
        },
        text = {
            Text(if (finished) title else title + "\n" + downloadStatusText(status))
        },
        confirmButton = {
            when (status) {
                is Downloads.Status.Running, is Downloads.Status.Queued ->
                    TextButton(onClick = { onPause(); onDismiss() }) { Text(stringResource(R.string.download_pause)) }
                is Downloads.Status.Paused ->
                    TextButton(onClick = { onResume(); onDismiss() }) { Text(stringResource(R.string.download_resume)) }
                Downloads.Status.Failed ->
                    TextButton(onClick = { onRetry(); onDismiss() }) { Text(stringResource(R.string.retry)) }
                else ->
                    TextButton(onClick = { onDelete(); onDismiss() }) { Text(stringResource(R.string.delete)) }
            }
        },
        dismissButton = {
            if (finished) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.back)) }
            } else {
                TextButton(onClick = { onDelete(); onDismiss() }) {
                    Text(stringResource(R.string.download_cancel), color = MaterialTheme.colorScheme.error)
                }
            }
        },
    )
}
