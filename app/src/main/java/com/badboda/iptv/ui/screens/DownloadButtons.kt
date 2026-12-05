package com.badboda.iptv.ui.screens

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

/** Download status for [url]; checks every second while the download is running. */
@Composable
private fun rememberDownloadStatus(url: String, tick: Int): Downloads.Status {
    val context = LocalContext.current
    var status by remember(url) { mutableStateOf<Downloads.Status>(Downloads.Status.None) }
    LaunchedEffect(url, tick) {
        status = withContext(Dispatchers.IO) { Downloads.status(context, url) }
        while (status is Downloads.Status.Running) {
            delay(1000)
            status = withContext(Dispatchers.IO) { Downloads.status(context, url) }
        }
    }
    return status
}

/** Small icon next to an episode: download → progress ring → ✓ (tap ✓ or the ring to delete / cancel). */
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
    var confirm by remember { mutableStateOf(false) }
    val status = rememberDownloadStatus(url, tick)

    IconButton(onClick = {
        when (status) {
            Downloads.Status.None, Downloads.Status.Failed -> {
                Downloads.start(context, url, title, image, userAgent, folder, fileName)
                tick++
            }
            else -> confirm = true
        }
    }) {
        when (status) {
            is Downloads.Status.Running -> Box(contentAlignment = Alignment.Center) {
                val p = status.progress
                if (p != null) {
                    CircularProgressIndicator(progress = { p }, modifier = Modifier.size(26.dp), strokeWidth = 3.dp)
                } else {
                    CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 3.dp)
                }
            }
            Downloads.Status.Done -> Icon(
                Icons.Filled.CheckCircle,
                contentDescription = stringResource(R.string.downloaded),
                tint = MaterialTheme.colorScheme.secondary,
            )
            Downloads.Status.Failed -> Icon(
                DownloadIcon,
                contentDescription = stringResource(R.string.download),
                tint = MaterialTheme.colorScheme.error,
            )
            Downloads.Status.None -> Icon(
                DownloadIcon,
                contentDescription = stringResource(R.string.download),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }

    if (confirm) {
        DeleteDownloadDialog(
            running = status is Downloads.Status.Running,
            onConfirm = {
                Downloads.delete(context, url)
                confirm = false
                tick++
            },
            onDismiss = { confirm = false },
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
    var confirm by remember { mutableStateOf(false) }
    val status = rememberDownloadStatus(url, tick)

    OutlinedButton(
        onClick = {
            when (status) {
                Downloads.Status.None, Downloads.Status.Failed -> {
                    Downloads.start(context, url, title, image, userAgent, folder)
                    tick++
                }
                else -> confirm = true
            }
        },
        modifier = modifier,
    ) {
        when (status) {
            is Downloads.Status.Running -> {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                val p = status.progress
                Text(
                    if (p != null) stringResource(R.string.downloading_fmt, (p * 100).toInt())
                    else stringResource(R.string.downloading),
                )
            }
            Downloads.Status.Done -> {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.downloaded))
            }
            Downloads.Status.Failed -> {
                Icon(DownloadIcon, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.download_failed))
            }
            Downloads.Status.None -> {
                Icon(DownloadIcon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.download))
            }
        }
    }

    if (confirm) {
        DeleteDownloadDialog(
            running = status is Downloads.Status.Running,
            onConfirm = {
                Downloads.delete(context, url)
                confirm = false
                tick++
            },
            onDismiss = { confirm = false },
        )
    }
}

@Composable
private fun DeleteDownloadDialog(running: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (running) R.string.download_cancel_q else R.string.download_delete_q)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(if (running) R.string.download_cancel else R.string.delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.back)) }
        },
    )
}
