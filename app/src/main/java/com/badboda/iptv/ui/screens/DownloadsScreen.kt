package com.badboda.iptv.ui.screens

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import com.badboda.iptv.R
import com.badboda.iptv.data.Downloads
import com.badboda.iptv.player.PlayItem
import com.badboda.iptv.player.PlayerActivity
import com.badboda.iptv.ui.Initials
import com.badboda.iptv.ui.MessageBox
import com.badboda.iptv.ui.theme.appBackground
import com.badboda.iptv.ui.theme.softCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Everything downloaded in one place: play offline, see sizes, delete. */
@Composable
fun DownloadsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var entries by remember { mutableStateOf<List<Downloads.Entry>?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var toDelete by remember { mutableStateOf<Downloads.Entry?>(null) }
    val startDownload = rememberDownloadStarter()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    LaunchedEffect(tick) {
        // Refresh every 1.5 s while anything is still downloading.
        do {
            entries = withContext(Dispatchers.IO) { Downloads.all(context) }
            val running = entries.orEmpty().any { it.status.isActive() }
            if (running) delay(1500)
        } while (running)
    }

    Column(Modifier.fillMaxSize().appBackground().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(stringResource(R.string.downloads), style = MaterialTheme.typography.titleLarge)
                val list = entries.orEmpty()
                if (list.isNotEmpty()) {
                    val total = list.filter { it.status == Downloads.Status.Done }.sumOf { it.bytes }
                    Text(
                        stringResource(R.string.downloads_summary_fmt, list.size, Formatter.formatShortFileSize(context, total)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        val list = entries
        when {
            list == null -> Unit
            list.isEmpty() -> MessageBox(
                title = stringResource(R.string.downloads_empty),
                body = stringResource(R.string.downloads_empty_hint),
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(list, key = { it.url }) { e ->
                    DownloadRow(
                        e = e,
                        onPlay = {
                            PlayerActivity.start(
                                context = context,
                                items = listOf(PlayItem(e.title, e.url, e.image, Downloads.localUri(context, e.url))),
                                index = 0,
                                isLive = false,
                                userAgent = "",
                            )
                        },
                        onDelete = { toDelete = e },
                        onPause = {
                            Downloads.pause(context, e.url)
                            tick++
                        },
                        onResume = {
                            startDownload { Downloads.resume(context, e.url) }
                            tick++
                        },
                    )
                }
            }
        }
    }

    toDelete?.let { e ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = {
                Text(
                    stringResource(
                        if (e.status == Downloads.Status.Done) R.string.download_delete_q else R.string.download_cancel_q,
                    ),
                )
            },
            text = { Text(e.title) },
            confirmButton = {
                TextButton(onClick = {
                    Downloads.delete(context, e.url)
                    toDelete = null
                    tick++
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun DownloadRow(
    e: Downloads.Entry,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
) {
    val context = LocalContext.current
    val done = e.status == Downloads.Status.Done
    Row(
        Modifier
            .fillMaxWidth()
            .softCard(RoundedCornerShape(18.dp), 18.dp)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(120.dp)
                .aspectRatio(16f / 10f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Initials(e.title)
            if (e.image != null) {
                AsyncImage(model = e.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            val st = e.status
            if (st == Downloads.Status.Done) {
                Text(
                    Formatter.formatShortFileSize(context, e.bytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val color = when (st) {
                    is Downloads.Status.Running -> MaterialTheme.colorScheme.primary
                    Downloads.Status.Failed -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(downloadStatusText(st), style = MaterialTheme.typography.labelSmall, color = color)
                if (st != Downloads.Status.Failed) {
                    val p = st.progressOrNull()
                    val barColor = if (st is Downloads.Status.Running) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                    if (p != null) {
                        LinearProgressIndicator(progress = { p }, color = barColor, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                    } else if (st is Downloads.Status.Running) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                    }
                    if (e.bytes > 0 && p != null) {
                        Text(
                            Formatter.formatShortFileSize(context, e.bytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
        if (e.canPause) {
            when (e.status) {
                is Downloads.Status.Running, is Downloads.Status.Queued -> IconButton(onClick = onPause) {
                    Icon(AppIcons.Pause, contentDescription = stringResource(R.string.download_pause), tint = MaterialTheme.colorScheme.primary)
                }
                is Downloads.Status.Paused, Downloads.Status.Failed -> IconButton(onClick = onResume) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.download_resume),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                else -> Unit
            }
        }
        if (done) {
            IconButton(onClick = onPlay) {
                Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(R.string.play), tint = MaterialTheme.colorScheme.primary)
            }
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
