package com.badboda.iptv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.badboda.iptv.R
import com.badboda.iptv.data.Epg
import com.badboda.iptv.data.Item
import com.badboda.iptv.ui.theme.LocalAppStyle
import kotlinx.coroutines.delay

private val GuideAccent = Color(0xFF7A55F5)
private const val WINDOW_MIN = 6 * 60

/** One cell of a channel's row: a programme, or a gap with no information. */
private data class Slot(val programme: Epg.Programme?, val start: Long, val end: Long)

/**
 * Programme guide grid: the channels of the current category down the side, the next hours
 * across, each programme a box sized by its length. ←/→ move through a channel's programmes
 * (all rows scroll together), ↑/↓ change channel, OK plays the channel. Opens on the programme
 * on now.
 */
@Composable
internal fun TvGuide(
    channels: List<Item>,
    userAgent: String,
    onPlay: (List<Item>, Int) -> Unit,
    onClose: () -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(onBack = onClose)
        GuideContent(channels, userAgent, onPlay)
    }
}

@Composable
private fun GuideContent(channels: List<Item>, userAgent: String, onPlay: (List<Item>, Int) -> Unit) {
    val context = LocalContext.current
    val narrow = LocalConfiguration.current.screenWidthDp < 600
    val perMinute: Dp = if (narrow) 3.dp else 5.dp
    val channelWidth: Dp = if (narrow) 120.dp else 210.dp
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(60_000)
            value = System.currentTimeMillis()
        }
    }
    // From the last half hour before now, six hours wide.
    val windowStart = remember { (System.currentTimeMillis() / 1_800_000L) * 1_800_000L - 1_800_000L }
    val windowEnd = windowStart + WINDOW_MIN * 60_000L
    val totalWidth = perMinute * WINDOW_MIN
    val shared = rememberScrollState()
    val version = Epg.version.intValue
    var focused by remember { mutableStateOf<Pair<Item, Epg.Programme?>?>(null) }
    val firstFocus = remember { FocusRequester() }
    val timeFormat = remember { android.text.format.DateFormat.getTimeFormat(context) }
    fun minutesWidth(fromMs: Long, toMs: Long): Dp = perMinute * (((toMs - fromMs) / 60_000L).toInt().coerceAtLeast(1))

    Column(
        Modifier
            .fillMaxSize()
            .background(LocalAppStyle.current.base)
            .padding(horizontal = if (narrow) 8.dp else 28.dp, vertical = if (narrow) 10.dp else 20.dp),
    ) {
        // What the focus is on: channel, programme, time and story.
        Column(Modifier.fillMaxWidth().height(if (narrow) 96.dp else 120.dp)) {
            Text(stringResource(R.string.guide_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            val f = focused
            if (f != null) {
                val p = f.second
                Text(
                    listOfNotNull(
                        f.first.name,
                        p?.let { timeFormat.format(java.util.Date(it.start)) + " – " + timeFormat.format(java.util.Date(it.end)) },
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    p?.title ?: stringResource(R.string.guide_no_info),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!p?.description.isNullOrBlank()) {
                    Text(
                        p!!.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // Hours across the top.
        Row(Modifier.fillMaxWidth().height(28.dp)) {
            Spacer(Modifier.width(channelWidth))
            Row(Modifier.horizontalScroll(shared)) {
                Box(Modifier.width(totalWidth).fillMaxHeight()) {
                    var t = windowStart
                    while (t < windowEnd) {
                        Text(
                            timeFormat.format(java.util.Date(t)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.offset(x = minutesWidth(windowStart, t).takeIf { t > windowStart } ?: 0.dp).padding(start = 6.dp),
                        )
                        t += 1_800_000L
                    }
                }
            }
        }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(channels, key = { _, it -> it.id }) { index, channel ->
                LaunchedEffect(channel.url) { Epg.load(context, channel.url, userAgent) }
                val slots = remember(channel.url, version, windowStart) {
                    slotsFor(Epg.programmes(channel.url), windowStart, windowEnd)
                }
                Row(Modifier.fillMaxWidth().height(if (narrow) 56.dp else 64.dp)) {
                    // Channel: logo and name.
                    Row(
                        Modifier.width(channelWidth).fillMaxHeight().padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(if (narrow) 36.dp else 44.dp).clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (!channel.logo.isNullOrBlank()) {
                                AsyncImage(channel.logo, null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(4.dp))
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(channel.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Row(Modifier.horizontalScroll(shared)) {
                        Box(Modifier.width(totalWidth).fillMaxHeight()) {
                            Row(Modifier.fillMaxSize()) {
                                slots.forEach { slot ->
                                    val onNow = now in slot.start until slot.end
                                    GuideCell(
                                        title = slot.programme?.title ?: stringResource(R.string.guide_no_info),
                                        time = slot.programme?.let { timeFormat.format(java.util.Date(it.start)) },
                                        onNow = onNow,
                                        width = minutesWidth(slot.start, slot.end),
                                        modifier = if (index == 0 && onNow) Modifier.focusRequester(firstFocus) else Modifier,
                                        onFocus = { focused = channel to slot.programme },
                                        onClick = { onPlay(channels, index) },
                                    )
                                }
                            }
                            // "Now" line.
                            if (now in windowStart until windowEnd) {
                                Box(
                                    Modifier
                                        .offset(x = minutesWidth(windowStart, now))
                                        .width(2.dp)
                                        .fillMaxHeight()
                                        .background(Color(0xFFFF4D5E)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        delay(300)
        runCatching { firstFocus.requestFocus() }
    }
}

/** The window filled from left to right: programmes clipped to it, gaps as "no information". */
private fun slotsFor(programmes: List<Epg.Programme>, from: Long, to: Long): List<Slot> {
    val out = ArrayList<Slot>()
    var t = from
    for (p in programmes.sortedBy { it.start }) {
        if (p.end <= t || p.start >= to) continue
        val start = maxOf(p.start, t)
        if (start > t) out += Slot(null, t, start)
        val end = minOf(p.end, to)
        if (end > start) out += Slot(p, start, end)
        t = end
        if (t >= to) break
    }
    if (t < to) out += Slot(null, t, to)
    return out
}

@Composable
private fun GuideCell(
    title: String,
    time: String?,
    onNow: Boolean,
    width: Dp,
    modifier: Modifier,
    onFocus: () -> Unit,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val isFocused by source.collectIsFocusedAsState()
    LaunchedEffect(isFocused) { if (isFocused) onFocus() }
    val shape = RoundedCornerShape(10.dp)
    val surface = MaterialTheme.colorScheme.onSurface
    Box(
        modifier
            .width(width)
            .fillMaxHeight()
            .padding(end = 3.dp)
            .clip(shape)
            .background(
                when {
                    isFocused -> GuideAccent
                    onNow -> GuideAccent.copy(alpha = 0.22f)
                    else -> surface.copy(alpha = 0.07f)
                },
            )
            .border(if (isFocused) 3.dp else 0.dp, if (isFocused) Color.White else Color.Transparent, shape)
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Column {
            Text(
                title,
                fontSize = 14.sp,
                fontWeight = if (onNow || isFocused) FontWeight.Bold else FontWeight.Normal,
                color = if (isFocused) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (time != null) {
                Text(
                    time,
                    fontSize = 12.sp,
                    color = if (isFocused) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
