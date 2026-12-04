package com.badboda.iptv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.badboda.iptv.R
import com.badboda.iptv.data.ContentKind
import com.badboda.iptv.data.Item
import com.badboda.iptv.data.Programme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Loads the guide for a channel; provided by the app (null where there is no guide). */
val LocalEpgLoader = staticCompositionLocalOf<(suspend (Item, Int) -> List<Programme>)?> { null }

private fun hm(ms: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ms))

/** "Now: … (progress)  ·  Next 21:00 …" under a channel name. Shows nothing if the guide is empty. */
@Composable
fun NowNext(item: Item) {
    if (item.kind != ContentKind.LIVE || !item.id.startsWith("live_")) return
    val loader = LocalEpgLoader.current ?: return
    var programmes by remember(item.id) { mutableStateOf<List<Programme>?>(null) }
    LaunchedEffect(item.id) { programmes = runCatching { loader(item, 4) }.getOrNull() }
    val list = programmes ?: return
    val now = System.currentTimeMillis()
    val current = list.firstOrNull { it.start <= now && it.end > now }
    val next = list.firstOrNull { it.start >= (current?.end ?: now) && it !== current }
    if (current == null && next == null) return

    Column(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        if (current != null) {
            Text(
                stringResource(R.string.epg_now_fmt, current.title),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val progress = ((now - current.start).toFloat() / (current.end - current.start).coerceAtLeast(1)).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).height(2.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.outline,
            )
        }
        if (next != null) {
            Text(
                stringResource(R.string.epg_next_fmt, hm(next.start), next.title),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The channel's full schedule (today and the coming days), grouped by day. */
@Composable
fun ScheduleDialog(item: Item, onDismiss: () -> Unit) {
    val loader = LocalEpgLoader.current
    var programmes by remember(item.id) { mutableStateOf<List<Programme>?>(null) }
    LaunchedEffect(item.id) { programmes = loader?.let { runCatching { it(item, 60) }.getOrNull() }.orEmpty() }
    val dayFormat = remember { SimpleDateFormat("EEEE d MMM", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            val list = programmes
            when {
                list == null -> Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                list.isEmpty() -> Text(stringResource(R.string.epg_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> {
                    val now = System.currentTimeMillis()
                    val byDay = list.groupBy { dayFormat.format(Date(it.start)) }
                    LazyColumn(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        byDay.forEach { (day, shows) ->
                            item {
                                Text(
                                    day,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                                )
                            }
                            items(shows) { p -> ProgrammeRow(p, live = p.start <= now && p.end > now) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun ProgrammeRow(p: Programme, live: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                if (live) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else androidx.compose.ui.graphics.Color.Transparent,
                RoundedCornerShape(10.dp),
            )
            .then(
                if (!p.description.isNullOrBlank()) {
                    Modifier.clickable { expanded = !expanded }
                } else {
                    Modifier
                },
            )
            .padding(8.dp),
    ) {
        Text(
            hm(p.start),
            style = MaterialTheme.typography.labelLarge,
            color = if (live) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(52.dp),
        )
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(p.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!p.description.isNullOrBlank()) {
                Text(
                    p.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
