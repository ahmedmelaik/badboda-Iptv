package com.badboda.iptv.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.badboda.iptv.R
import com.badboda.iptv.data.Epg
import kotlinx.coroutines.delay

/** The clock, ticking every 30 s, so "now" and the progress bar move on their own. */
@Composable
private fun rememberNow(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(30_000)
            value = System.currentTimeMillis()
        }
    }
    return now
}

/** Loads (once) and returns what's on now / next on the channel at [url]. */
@Composable
internal fun rememberNowNext(url: String, userAgent: String): Epg.NowNext? {
    val context = LocalContext.current
    if (!Epg.supports(url)) return null
    LaunchedEffect(url) { Epg.load(context, url, userAgent) }
    @Suppress("UNUSED_VARIABLE") val v = Epg.version.intValue
    return Epg.cached(url, rememberNow())
}

/**
 * Player: "Now: News at 8 · 20:00 – 21:00" with a progress bar, and "Next: …" under it.
 * Shows nothing when the provider has no guide for the channel.
 */
@Composable
internal fun EpgNowNext(url: String, userAgent: String, modifier: Modifier = Modifier) {
    val nn = rememberNowNext(url, userAgent) ?: return
    val now = rememberNow()
    val context = LocalContext.current
    val style = TextStyle(textDirection = TextDirection.Content)
    Column(modifier.widthIn(max = 560.dp)) {
        nn.now?.let { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.epg_now),
                    color = Color(0xFFFFC857),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    p.title,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge.merge(style),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(10.dp))
                Text(Epg.timeRange(context, p), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(6.dp))
            ProgressLine(p.progress(now), Modifier.fillMaxWidth().height(4.dp))
        }
        nn.next?.let { p ->
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.epg_next),
                    color = Color.White.copy(alpha = 0.65f),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    p.title,
                    color = Color.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodyMedium.merge(style),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(10.dp))
                Text(Epg.timeRange(context, p), color = Color.White.copy(alpha = 0.55f), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Channel list row: the programme on now, in one small line, with a thin progress bar. */
@Composable
internal fun EpgNowLine(url: String, userAgent: String, modifier: Modifier = Modifier) {
    val nn = rememberNowNext(url, userAgent) ?: return
    val p = nn.now ?: return
    val now = rememberNow()
    Column(modifier) {
        Text(
            p.title,
            color = Color.White.copy(alpha = 0.65f),
            style = MaterialTheme.typography.bodySmall.merge(TextStyle(textDirection = TextDirection.Content)),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        ProgressLine(p.progress(now), Modifier.fillMaxWidth().height(2.dp))
    }
}

@Composable
private fun ProgressLine(fraction: Float, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.2f))) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction)
                .background(Color(0xFF8B6CFF)),
        )
    }
}
