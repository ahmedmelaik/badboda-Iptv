package com.badboda.iptv.player

import android.app.Activity
import android.os.Build
import android.view.Display
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.video.VideoFrameMetadataListener
import com.badboda.iptv.data.Subtitles
import kotlin.math.abs
import kotlin.math.roundToInt

/** An audio track of the playing video (language / dub). */
data class AudioTrack(val label: String, val group: Tracks.Group, val index: Int, val selected: Boolean)

internal fun audioTracksOf(tracks: Tracks, fallback: (Int) -> String): List<AudioTrack> {
    val list = mutableListOf<AudioTrack>()
    tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.forEach { g ->
        for (i in 0 until g.length) {
            if (!g.isTrackSupported(i, true)) continue
            val f = g.getTrackFormat(i)
            val name = f.label?.takeIf { it.isNotBlank() }
                ?: f.language?.takeIf { it.isNotBlank() && it != "und" }?.let { Subtitles.languageLabel(it) }
                ?: fallback(list.size + 1)
            val extra = listOfNotNull(codecName(f.sampleMimeType), channelsName(f.channelCount)).joinToString(" ")
            list += AudioTrack(if (extra.isBlank()) name else "$name · $extra", g, i, g.isTrackSelected(i))
        }
    }
    return list
}

private fun codecName(mime: String?): String? = when (mime) {
    null -> null
    MimeTypes.AUDIO_AAC -> "AAC"
    MimeTypes.AUDIO_AC3 -> "AC3"
    MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> "E-AC3"
    MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD -> "DTS"
    MimeTypes.AUDIO_MPEG, MimeTypes.AUDIO_MPEG_L2 -> "MP3"
    MimeTypes.AUDIO_OPUS -> "Opus"
    MimeTypes.VIDEO_H264 -> "H.264"
    MimeTypes.VIDEO_H265 -> "HEVC"
    MimeTypes.VIDEO_VP9 -> "VP9"
    MimeTypes.VIDEO_AV1 -> "AV1"
    MimeTypes.VIDEO_MPEG2 -> "MPEG-2"
    else -> mime.substringAfter('/').uppercase()
}

private fun channelsName(n: Int): String? = when {
    n <= 0 -> null
    n == 1 -> "Mono"
    n == 2 -> "2.0"
    n == 6 -> "5.1"
    n == 8 -> "7.1"
    else -> "${n}ch"
}

/**
 * Measures the video's real frame rate from the frames' timestamps (live TS streams don't say),
 * then reports it once through [onRate]. Feed it with [ExoPlayer.setVideoFrameMetadataListener].
 */
@OptIn(UnstableApi::class)
internal class FrameRateMeter(private val onRate: (Float) -> Unit) : VideoFrameMetadataListener {
    private val stamps = ArrayList<Long>(64)
    @Volatile private var done = false

    /** When the last video frame was drawn (elapsedRealtime ms): a picture is really showing. */
    @Volatile var lastFrameAt = 0L
        private set

    fun reset() {
        synchronized(stamps) { stamps.clear() }
        done = false
    }

    override fun onVideoFrameAboutToBeRendered(
        presentationTimeUs: Long,
        releaseTimeNs: Long,
        format: Format,
        mediaFormat: android.media.MediaFormat?,
    ) {
        lastFrameAt = android.os.SystemClock.elapsedRealtime()
        if (done) return
        if (format.frameRate > 0f) {
            done = true
            onRate(format.frameRate)
            return
        }
        val rate: Float
        synchronized(stamps) {
            stamps += presentationTimeUs
            if (stamps.size < 48) return
            val deltas = stamps.sorted().zipWithNext { a, b -> b - a }.filter { it in 5_000..200_000 }.sorted()
            stamps.clear()
            if (deltas.size < 20) return
            val median = deltas[deltas.size / 2]
            rate = snapRate(1_000_000f / median)
        }
        done = true
        onRate(rate)
    }

    /** 23.98, 24, 25, 29.97, 30, 50, 59.94, 60: the nearest common rate. */
    private fun snapRate(r: Float): Float {
        val common = floatArrayOf(23.976f, 24f, 25f, 29.97f, 30f, 47.952f, 48f, 50f, 59.94f, 60f)
        return common.minByOrNull { abs(it - r) }?.takeIf { abs(it - r) < 1.2f } ?: r
    }
}

/**
 * Switches the TV's refresh rate to suit the video (24 → 24/48 Hz, 25 → 50 Hz, 30 → 60 Hz…),
 * so movies and channels move smoothly instead of judder. Same resolution only; nothing to do
 * when the screen has no fitting mode. The TV goes back to its own rate when the player closes.
 */
internal fun Activity.matchDisplayRate(fps: Float): Boolean {
    if (fps <= 0f) return false
    @Suppress("DEPRECATION")
    val display: Display = (if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay) ?: return false
    val current = display.mode
    val modes = display.supportedModes.filter {
        it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight
    }
    // The lowest refresh rate that is a whole multiple of the video's (within 0.5 %).
    val best = modes
        .mapNotNull { m ->
            val k = (m.refreshRate / fps).roundToInt()
            if (k < 1) return@mapNotNull null
            val err = abs(m.refreshRate - fps * k) / m.refreshRate
            if (err > 0.005f) null else m to k
        }
        .minByOrNull { (m, k) -> k * 1000 + abs(m.refreshRate - fps * k).times(100).roundToInt() }
        ?.first ?: return false
    if (best.modeId == current.modeId) return false
    window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
    return true
}

internal fun Activity.resetDisplayRate() {
    if (window.attributes.preferredDisplayModeId != 0) {
        window.attributes = window.attributes.apply { preferredDisplayModeId = 0 }
    }
}

/** The lines of the "Stream info" box. */
@OptIn(UnstableApi::class)
internal fun streamInfoLines(p: ExoPlayer, fps: Float, bandwidth: Long, refresh: Float): List<String> {
    val lines = mutableListOf<String>()
    p.videoFormat?.let { v ->
        val res = when {
            v.height >= 2000 || v.width >= 3800 -> "4K"
            v.height >= 1000 || v.width >= 1900 -> "1080p"
            v.height >= 700 || v.width >= 1260 -> "720p"
            v.height > 0 -> "${v.height}p"
            else -> null
        }
        val rate = (if (v.frameRate > 0) v.frameRate else fps).takeIf { it > 0 }?.let { "%.2f fps".format(it).replace(".00", "") }
        lines += listOfNotNull(
            "Video",
            res?.let { r -> if (v.width > 0) "$r (${v.width}×${v.height})" else r },
            codecName(v.sampleMimeType),
            rate,
        ).joinToString("  ")
        if (v.bitrate > 0) lines += "Bitrate  %.1f Mb/s".format(v.bitrate / 1_000_000f)
    }
    p.audioFormat?.let { a ->
        lines += listOfNotNull(
            "Audio",
            a.language?.takeIf { it.isNotBlank() && it != "und" }?.let { Subtitles.languageLabel(it) },
            codecName(a.sampleMimeType),
            channelsName(a.channelCount),
        ).joinToString("  ")
    }
    if (bandwidth > 0) lines += "Network  %.1f Mb/s".format(bandwidth / 1_000_000f)
    lines += "Buffer  %.1f s".format(p.totalBufferedDuration / 1000f)
    if (refresh > 0) lines += "Screen  %.2f Hz".format(refresh).replace(".00", "")
    return lines
}

@Composable
internal fun StreamInfoBox(lines: List<String>, modifier: Modifier = Modifier) {
    Column(
        modifier
            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        lines.forEach {
            Text(it, color = Color.White, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
        }
    }
}
