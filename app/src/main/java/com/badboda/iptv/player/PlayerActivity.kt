package com.badboda.iptv.player

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView
import androidx.core.content.res.ResourcesCompat
import com.badboda.iptv.data.SubtitleQuery
import com.badboda.iptv.data.Subtitles
import com.badboda.iptv.R
import com.badboda.iptv.data.ResumeStore
import com.badboda.iptv.ui.isTv
import com.badboda.iptv.ui.screens.AppIcons
import com.badboda.iptv.ui.theme.BadbodaTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * [url] is the stream address and the key for the saved position; [localUri] is set when the
 * item was downloaded, so it plays from the device instead.
 */
data class PlayItem(
    val title: String,
    val url: String,
    val image: String? = null,
    val localUri: String? = null,
    /** What to search online subtitles with; guessed from [title] when null. */
    val sub: SubtitleQuery? = null,
) {
    fun subtitleQuery(): SubtitleQuery {
        sub?.let { return it }
        // "Series · Episode" or a downloaded "Series/S01E03 - …" file.
        val m = Regex("""(?i)\bS(\d{1,2})\s*E(\d{1,3})\b""").find(title)
        val name = title.substringBefore(" · ").replace(Regex("""(?i)\bS\d{1,2}\s*E\d{1,3}\b.*"""), "").trim()
        return SubtitleQuery(name.ifBlank { title }, m?.groupValues?.get(1)?.toInt(), m?.groupValues?.get(2)?.toInt())
    }

    fun toMediaItem(saved: List<Subtitles.Saved> = emptyList()): MediaItem = MediaItem.Builder()
        .setMediaId(url)
        .setUri(localUri ?: url)
        .setSubtitleConfigurations(
            saved.map { s ->
                MediaItem.SubtitleConfiguration.Builder(android.net.Uri.fromFile(java.io.File(s.path)))
                    .setId(subtitleId(s))
                    .setMimeType(s.mime)
                    .setLanguage(s.language)
                    .setLabel(if (s.local) s.label else s.label + " · " + "OpenSubtitles")
                    .build()
            },
        )
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .apply { if (!image.isNullOrBlank()) setArtworkUri(android.net.Uri.parse(image)) }
                .build(),
        )
        .apply { if (localUri == null && url.contains(".m3u8", ignoreCase = true)) setMimeType(MimeTypes.APPLICATION_M3U8) }
        .build()
}

internal fun subtitleId(s: Subtitles.Saved): String = "os-" + java.io.File(s.path).nameWithoutExtension

/** What to play. Kept in memory so long channel lists don't go through an Intent. */
object PlaybackQueue {
    var items: List<PlayItem> = emptyList()
    var index: Int = 0
    var isLive: Boolean = false
    var userAgent: String = ""
}

/**
 * Full-screen player.
 * Touch: double-tap left / right = −10 s / +10 s, swipe up/down on the left = brightness,
 * on the right = volume. Episodes get "Skip intro" and a "Next episode in…" countdown.
 * Live: side channel list. Plus picture-in-picture, picture size, external player and Cast.
 */
@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.badboda.iptv.data.AppLanguage.wrap(newBase))
    }


    private var player: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private val isTvDevice by lazy { isTv() }
    private val resumePrefs by lazy { ResumeStore.positions(this) }
    private val audio by lazy { getSystemService(AUDIO_SERVICE) as AudioManager }

    // UI state read by Compose.
    private val overlayTitle = mutableStateOf("")
    private val overlayVisible = mutableStateOf(false)
    private val controlsVisible = mutableStateOf(false)
    private val isPlaying = mutableStateOf(false)
    private val buffering = mutableStateOf(false)
    private val controlsTouched = androidx.compose.runtime.mutableLongStateOf(0L)
    private val focusSeekRequest = mutableIntStateOf(0)
    private val inPip = mutableStateOf(false)
    private val channelListOpen = mutableStateOf(false)
    private val subtitlesOpen = mutableStateOf(false)
    private val textTracks = mutableStateOf<List<TextTrack>>(emptyList())
    private val audioTracks = mutableStateOf<List<AudioTrack>>(emptyList())
    private val showStreamInfo = mutableStateOf(false)
    private val measuredFps = androidx.compose.runtime.mutableFloatStateOf(0f)
    private val bandwidthMeter by lazy { androidx.media3.exoplayer.upstream.DefaultBandwidthMeter.getSingletonInstance(this) }
    private val frameMeter = FrameRateMeter { rate ->
        runOnUiThread {
            measuredFps.floatValue = rate
            if (com.badboda.iptv.data.AppPrefs.matchFrameRate(this, isTvDevice) && !inPip.value && matchDisplayRate(rate)) {
                watchPictureAfterRateSwitch()
            }
        }
    }

    /**
     * After the screen switched its refresh rate: if no picture comes back within a few seconds
     * (some TVs keep sound but show black), go back to the normal rate and turn the option off.
     */
    private fun watchPictureAfterRateSwitch() {
        lifecycleScope.launch {
            val switchedAt = android.os.SystemClock.elapsedRealtime()
            kotlinx.coroutines.delay(5000)
            val p = player ?: return@launch
            if (!p.isPlaying) return@launch
            if (frameMeter.lastFrameAt < switchedAt + 500) {
                resetDisplayRate()
                com.badboda.iptv.data.CrashReports.note("No picture after refresh-rate switch (${Build.MODEL})")
                com.badboda.iptv.data.AppPrefs.setMatchFrameRate(this@PlayerActivity, false)
                // Re-attach the picture so the video shows again at the normal rate.
                playerView?.let { v -> v.player = null; v.player = p }
                Toast.makeText(this@PlayerActivity, R.string.match_fps_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    private val subtitleSize = mutableIntStateOf(1)

    // Playback speed (movies / episodes) and sleep timer: 0 = off, minutes, or SLEEP_END_OF_ITEM.
    private val speed = androidx.compose.runtime.mutableFloatStateOf(1f)
    private val sleepOption = mutableIntStateOf(0)
    private val sleepEndsAt = androidx.compose.runtime.mutableLongStateOf(0L)
    private var sleepJob: kotlinx.coroutines.Job? = null

    /** The channel watched before this one (-1 = none), for "Previous channel". */
    private val previousChannel = mutableIntStateOf(-1)
    private var pendingSubtitleId: String? = null

    /** A subtitle file from the device (phone storage, USB drive, …) for the playing video. */
    private val subtitlePicker = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val item = currentItem() ?: return@registerForActivityResult
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            runCatching { Subtitles.importLocal(this@PlayerActivity, item.url, uri) }
                .onSuccess { attachSubtitle(it) }
                .onFailure { Toast.makeText(this@PlayerActivity, R.string.subs_local_failed, Toast.LENGTH_LONG).show() }
        }
    }

    private fun pickLocalSubtitle() {
        subtitlesOpen.value = false
        try {
            subtitlePicker.launch(arrayOf("*/*"))
        } catch (e: android.content.ActivityNotFoundException) {
            Toast.makeText(this, R.string.subs_local_none, Toast.LENGTH_LONG).show()
        }
    }
    private val hud = mutableStateOf<String?>(null)
    private val position = mutableLongStateOf(0L)
    private val duration = mutableLongStateOf(0L)
    private val currentIndex = mutableIntStateOf(0)
    private val countdownCancelledFor = mutableIntStateOf(-1)
    private val introSkippedFor = mutableIntStateOf(-1)
    private var resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT

    private var overlayJob: Job? = null
    private var hudJob: Job? = null
    private var tickJob: Job? = null
    private var retries = 0
    private var swallowKeyUp = -1
    private var volumeCarry = 0f

    private val isEpisodeQueue get() = !PlaybackQueue.isLive && PlaybackQueue.items.size > 1

    private fun skipIntroVisible(): Boolean =
        isEpisodeQueue && position.longValue in 10_000L..150_000L && introSkippedFor.intValue != currentIndex.intValue

    private fun countdownVisible(): Boolean {
        val dur = duration.longValue
        val remaining = dur - position.longValue
        return isEpisodeQueue && player?.hasNextMediaItem() == true && dur > 60_000 &&
            sleepOption.intValue != SLEEP_END_OF_ITEM &&
            remaining in 1L..NEXT_COUNTDOWN_MS && countdownCancelledFor.intValue != currentIndex.intValue
    }

    private fun skipIntro() {
        introSkippedFor.intValue = currentIndex.intValue
        seekBy(INTRO_SKIP_MS, withHud = false)
    }

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // Sleep timer "end of this episode": stop instead of playing the next one.
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && sleepOption.intValue == SLEEP_END_OF_ITEM) {
                player?.pause()
                finish()
                return
            }
            // The episode before played to its end: mark it watched.
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && !PlaybackQueue.isLive) {
                PlaybackQueue.items.getOrNull(currentIndex.intValue)?.let {
                    com.badboda.iptv.data.Watched.set(this@PlayerActivity, it.url, true)
                }
            }
            retries = 0
            frameMeter.reset()
            measuredFps.floatValue = 0f
            if (PlaybackQueue.isLive) {
                val old = currentIndex.intValue
                val new = player?.currentMediaItemIndex ?: 0
                if (old != new) previousChannel.intValue = old
                PlaybackQueue.items.getOrNull(new)?.let { com.badboda.iptv.data.RecentChannels.add(this@PlayerActivity, it.url) }
            }
            currentIndex.intValue = player?.currentMediaItemIndex ?: 0
            mediaItem?.mediaMetadata?.title?.let { showOverlay(it.toString()) }
        }

        override fun onTracksChanged(tracks: Tracks) {
            readTextTracks(tracks)
            audioTracks.value = audioTracksOf(tracks) { getString(R.string.audio_track_fmt, it) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            buffering.value = playbackState == Player.STATE_BUFFERING
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            this@PlayerActivity.isPlaying.value = isPlaying
            if (isPlaying) retries = 0
        }

        override fun onPlayerError(error: PlaybackException) {
            val p = player ?: return
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                p.seekToDefaultPosition()
                p.prepare()
                return
            }
            // Live streams drop often; retry a few times before giving up.
            if (PlaybackQueue.isLive && retries < 3) {
                retries++
                lifecycleScope.launch {
                    delay(1500L * retries)
                    player?.prepare()
                }
                return
            }
            com.badboda.iptv.data.CrashReports.playbackFailed(
                error,
                PlaybackQueue.isLive,
                p.videoFormat?.let { "${it.sampleMimeType} ${it.width}x${it.height}" },
                p.audioFormat?.sampleMimeType,
            )
            Toast.makeText(
                this@PlayerActivity,
                getString(R.string.playback_error, error.errorCodeName),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (PlaybackQueue.items.isEmpty()) {
            finish()
            return
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        showStreamInfo.value = com.badboda.iptv.data.AppPrefs.streamInfo(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        subtitleSize.intValue = Subtitles.sizeStep(this)
        setContent { BadbodaTheme(dark = true) { PlayerScreen() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // A new video was chosen while this one was in picture-in-picture.
        releasePlayer()
        countdownCancelledFor.intValue = -1
        introSkippedFor.intValue = -1
        initPlayer()
    }

    override fun onStart() {
        super.onStart()
        if (PlaybackQueue.items.isNotEmpty()) initPlayer()
        startTicker()
    }

    override fun onStop() {
        super.onStop()
        hud.value = null
        tickJob?.cancel()
        releasePlayer()
        resetDisplayRate()
    }

    // ---------------------------------------------------------------- UI

    @Composable
    private fun PlayerScreen() {
        val touch = !isTvDevice
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        playerView = this
                        player = this@PlayerActivity.player
                        // Our own controls (PlayerControls.kt) instead of Media3's.
                        useController = false
                        keepScreenOn = true
                        isFocusable = true
                        resizeMode = this@PlayerActivity.resizeMode
                        styleSubtitles(this)
                        requestFocus()
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            // Gesture layer: only while the controls are hidden, so it never blocks their buttons.
            if (touch && !controlsVisible.value && !channelListOpen.value && !subtitlesOpen.value && !inPip.value) {
                // Volume / brightness swipes don't start in the top and bottom strips, where the
                // phone's own gestures are (notifications, Home / recent apps).
                val density = androidx.compose.ui.platform.LocalDensity.current
                val gestureBottom = androidx.compose.foundation.layout.WindowInsets.systemGestures.getBottom(density)
                val gestureTop = androidx.compose.foundation.layout.WindowInsets.systemGestures.getTop(density)
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { showControls() },
                                onDoubleTap = { offset ->
                                    if (PlaybackQueue.isLive) {
                                        showControls()
                                    } else {
                                        val back = offset.x < size.width / 2f
                                        seekBy(if (back) -10_000L else 10_000L)
                                    }
                                },
                            )
                        }
                        .pointerInput(gestureTop, gestureBottom) {
                            var leftSide = false
                            var active = false
                            detectVerticalDragGestures(
                                onDragStart = { start ->
                                    leftSide = start.x < size.width / 2f
                                    val top = maxOf(gestureTop.toFloat(), 56.dp.toPx())
                                    val bottom = size.height - maxOf(gestureBottom.toFloat(), 0f) - 72.dp.toPx()
                                    active = start.y in top..bottom
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    if (active) {
                                        change.consume()
                                        adjustBy(leftSide, -dragAmount / size.height)
                                    }
                                },
                                onDragEnd = { hideHudSoon() },
                                // Interrupted (e.g. the phone's Home gesture took over): hide it too.
                                onDragCancel = { hideHudSoon() },
                            )
                        },
                )
            }

            if (!inPip.value) {
                // Hide the controls 4 s after the last touch / key, while something plays.
                LaunchedEffect(controlsVisible.value, controlsTouched.longValue, isPlaying.value) {
                    if (controlsVisible.value && isPlaying.value) {
                        delay(4000)
                        controlsVisible.value = false
                    }
                }
                PlayerControls(
                    visible = controlsVisible.value && !channelListOpen.value && !subtitlesOpen.value,
                    tv = !touch,
                    live = PlaybackQueue.isLive,
                    playing = isPlaying.value,
                    buffering = buffering.value,
                    position = position.longValue,
                    duration = duration.longValue,
                    hasPrevious = PlaybackQueue.isLive || currentIndex.intValue > 0 || position.longValue > 3000,
                    hasNext = currentIndex.intValue < PlaybackQueue.items.size - 1,
                    focusSeekRequest = focusSeekRequest.intValue,
                    actions = controlsActions,
                )
                TopActions(touch)
                TitleOverlay()
                Hud()
                StreamInfo()
                SkipIntroButton()
                NextEpisodeCountdown()
                ChannelList()
                SubtitlePanel()
            }
        }
    }

    @Composable
    private fun androidx.compose.foundation.layout.BoxScope.TopActions(touch: Boolean) {
        // With the controls: name of the movie / series (and the episode) on the top left,
        // the action buttons on the right. Always left-to-right, also in Arabic.
        AnimatedVisibility(
            visible = controlsVisible.value && !channelListOpen.value && !subtitlesOpen.value,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)))
                        .padding(start = 24.dp, end = 12.dp, top = 14.dp, bottom = 28.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    PlayingTitle(Modifier.weight(1f).padding(top = 4.dp, end = 16.dp))
                    if (touch) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (PlaybackQueue.isLive && PlaybackQueue.items.size > 1) {
                                RoundAction(Icons.Filled.Menu, getString(R.string.channel_list)) {
                                    hideControls()
                                    channelListOpen.value = true
                                }
                            }
                            RoundAction(
                                if (PlaybackQueue.isLive) AppIcons.Timer else AppIcons.Subtitles,
                                getString(R.string.player_options),
                            ) { openSubtitles() }
                            RoundAction(AppIcons.AspectRatio, getString(R.string.picture_size)) { cycleResizeMode() }
                            if (pipSupported()) {
                                RoundAction(AppIcons.Pip, getString(R.string.pip)) { enterPip() }
                            }
                            RoundAction(AppIcons.OpenInNew, getString(R.string.open_in_player)) { openExternally() }
                            RoundAction(AppIcons.Cast, getString(R.string.open_on_tv)) { castCurrent() }
                        }
                    }
                }
            }
        }
    }

    /** "Series name" in large type, "S01E03 · Episode title" under it (movies / channels: one line). */
    @Composable
    private fun PlayingTitle(modifier: Modifier) {
        val item = PlaybackQueue.items.getOrNull(currentIndex.intValue) ?: return
        val parts = item.title.split(" · ", limit = 2)
        val main = item.sub?.title?.takeIf { it.isNotBlank() } ?: parts[0]
        val episodeName = parts.getOrNull(1)
        val code = item.sub?.let { q ->
            if (q.season != null && q.episode != null) "S%02dE%02d".format(java.util.Locale.ROOT, q.season, q.episode) else null
        }
        val second = listOfNotNull(code, episodeName?.takeIf { it.isNotBlank() && it != code }).joinToString(" · ")
        val style = TextStyle(textDirection = TextDirection.Content)
        Column(modifier) {
            Text(
                main,
                style = MaterialTheme.typography.titleLarge.merge(style),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (second.isNotBlank()) {
                Text(
                    second,
                    style = MaterialTheme.typography.bodyMedium.merge(style),
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (PlaybackQueue.isLive) {
                EpgNowNext(item.url, PlaybackQueue.userAgent, Modifier.padding(top = 8.dp))
            }
        }
    }

    @Composable
    private fun RoundAction(icon: ImageVector, label: String, onClick: () -> Unit) {
        IconButton(onClick = onClick, modifier = Modifier.background(Color.Black.copy(alpha = 0.45f), CircleShape)) {
            Icon(icon, contentDescription = label, tint = Color.White)
        }
    }

    @Composable
    private fun androidx.compose.foundation.layout.BoxScope.TitleOverlay() {
        AnimatedVisibility(
            visible = overlayVisible.value && !controlsVisible.value,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(androidx.compose.ui.AbsoluteAlignment.TopLeft).padding(24.dp),
        ) {
            Column(
                Modifier
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text(
                    text = overlayTitle.value,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                )
                // Channels: what's on now / next under the name.
                val item = PlaybackQueue.items.getOrNull(currentIndex.intValue)
                if (PlaybackQueue.isLive && item != null) {
                    EpgNowNext(item.url, PlaybackQueue.userAgent, Modifier.padding(top = 8.dp))
                }
            }
        }
    }

    /** Resolution, codecs, frame rate, network speed: top right, while switched on. */
    @Composable
    private fun androidx.compose.foundation.layout.BoxScope.StreamInfo() {
        if (!showStreamInfo.value) return
        var lines by remember { mutableStateOf(emptyList<String>()) }
        LaunchedEffect(Unit) {
            while (true) {
                player?.let { p ->
                    @Suppress("DEPRECATION")
                    val refresh = (if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay)?.mode?.refreshRate ?: 0f
                    lines = streamInfoLines(p, measuredFps.floatValue, bandwidthMeter.bitrateEstimate, refresh)
                }
                delay(1000)
            }
        }
        if (lines.isNotEmpty()) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                StreamInfoBox(
                    lines,
                    Modifier.align(androidx.compose.ui.AbsoluteAlignment.TopRight).padding(top = 80.dp, end = 24.dp),
                )
            }
        }
    }

    private fun selectAudioTrack(t: AudioTrack) {
        val p = player ?: return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setOverrideForType(TrackSelectionOverride(t.group.mediaTrackGroup, t.index))
            .apply { t.group.getTrackFormat(t.index).language?.takeIf { it.isNotBlank() && it != "und" }?.let { setPreferredAudioLanguage(it) } }
            .build()
    }

    /** Brightness / volume / seek feedback in the middle of the screen. */
    @Composable
    private fun androidx.compose.foundation.layout.BoxScope.Hud() {
        val text = hud.value
        AnimatedVisibility(
            visible = text != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Text(
                text.orEmpty(),
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 22.dp, vertical = 12.dp),
            )
        }
    }

    @Composable
    private fun androidx.compose.foundation.layout.BoxScope.SkipIntroButton() {
        val show = skipIntroVisible()
        AnimatedVisibility(
            visible = show,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 96.dp),
        ) {
            OutlinedButton(
                onClick = { skipIntro() },
                modifier = Modifier.background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50)),
            ) {
                Text(
                    getString(R.string.skip_intro) + if (isTvDevice) "  ·  " + getString(R.string.press_ok) else "",
                    color = Color.White,
                )
            }
        }
    }

    @Composable
    private fun androidx.compose.foundation.layout.BoxScope.NextEpisodeCountdown() {
        val remaining = duration.longValue - position.longValue
        val show = countdownVisible()
        AnimatedVisibility(
            visible = show,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 96.dp),
        ) {
            val nextTitle = PlaybackQueue.items.getOrNull(currentIndex.intValue + 1)?.title.orEmpty()
            Column(
                Modifier
                    .width(300.dp)
                    .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
                    .padding(16.dp),
            ) {
                Text(
                    getString(R.string.next_episode_in_fmt, ((remaining + 999) / 1000).toInt()),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.8f),
                )
                Text(
                    nextTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.size(10.dp))
                if (isTvDevice) {
                    Text(
                        getString(R.string.remote_next_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.7f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { player?.seekToNextMediaItem() }) { Text(getString(R.string.play_now)) }
                    OutlinedButton(onClick = { countdownCancelledFor.intValue = currentIndex.intValue }) {
                        Text(getString(R.string.cancel), color = Color.White)
                    }
                }
            }
        }
    }

    /** Live: the channel list slides in from the side; pick a channel without leaving the player. */
    @Composable
    private fun androidx.compose.foundation.layout.BoxScope.ChannelList() {
        AnimatedVisibility(
            visible = channelListOpen.value,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
        ) {
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = (currentIndex.intValue - 3).coerceAtLeast(0))
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
            Column(
                Modifier
                    .width(320.dp)
                    .fillMaxHeight()
                    .background(Color(0xE6120E22))
                    .padding(top = 16.dp),
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        getString(R.string.channel_list),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { channelListOpen.value = false }) {
                        Icon(Icons.Filled.Close, getString(R.string.close), tint = Color.White)
                    }
                }
                LazyColumn(state = listState, contentPadding = PaddingValues(8.dp)) {
                    itemsIndexed(PlaybackQueue.items) { i, item ->
                        val current = i == currentIndex.intValue
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (current) Modifier.focusRequester(focus) else Modifier)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (current) Color.White.copy(alpha = 0.10f) else Color.Transparent)
                                .clickable {
                                    player?.let { p ->
                                        p.seekToDefaultPosition(i)
                                        if (p.playbackState == Player.STATE_IDLE) p.prepare()
                                    }
                                    channelListOpen.value = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                item.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (current) MaterialTheme.colorScheme.primary else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            EpgNowLine(item.url, PlaybackQueue.userAgent, Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- player

    /**
     * Movies / episodes keep up to 2 minutes read ahead (default 50 s), so a weak or uneven
     * connection rides out dips instead of stopping. Channels keep Media3's defaults: live
     * streams can't be read far ahead anyway. Start-up wait is unchanged (2.5 s).
     */
    private fun loadControl(live: Boolean): androidx.media3.exoplayer.LoadControl =
        if (live) {
            androidx.media3.exoplayer.DefaultLoadControl()
        } else {
            androidx.media3.exoplayer.DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    /* minBufferMs = */ 50_000,
                    /* maxBufferMs = */ 120_000,
                    /* bufferForPlaybackMs = */ 2_500,
                    /* bufferForPlaybackAfterRebufferMs = */ 5_000,
                )
                .build()
        }

    private fun initPlayer() {
        if (player != null) return
        val q = PlaybackQueue
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
        httpFactory.setUserAgent(q.userAgent.ifBlank { com.badboda.iptv.data.DEFAULT_USER_AGENT })

        // EXTENSION_RENDERER_MODE_ON: the phone's own decoders first, then the bundled FFmpeg
        // audio decoder for AC3 / E-AC3 / DTS that many phones can't play.
        val renderers = DefaultRenderersFactory(this)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        val exo = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, httpFactory)))
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .setBandwidthMeter(bandwidthMeter)
            .setLoadControl(loadControl(q.isLive))
            .build()

        val index = q.index.coerceIn(0, q.items.lastIndex)
        val start = if (q.isLive) C.TIME_UNSET else resumePrefs.getLong(q.items[index].url, 0L)
        exo.addListener(listener)
        frameMeter.reset()
        exo.setVideoFrameMetadataListener(frameMeter)
        exo.trackSelectionParameters = subtitleParams(exo.trackSelectionParameters.buildUpon()).build()
        val items = if (q.isLive) q.items.map { it.toMediaItem() }
        else q.items.map { it.toMediaItem(Subtitles.saved(this, it.url)) }
        exo.setMediaItems(items, index, start)
        if (!q.isLive && speed.floatValue != 1f) exo.setPlaybackSpeed(speed.floatValue)
        if (q.isLive) q.items.getOrNull(index)?.let { com.badboda.iptv.data.RecentChannels.add(this, it.url) }
        if (q.isLive) exo.repeatMode = Player.REPEAT_MODE_ALL
        exo.playWhenReady = true
        exo.prepare()

        player = exo
        playerView?.player = exo
        currentIndex.intValue = index
        showOverlay(q.items[index].title)
    }

    private fun releasePlayer() {
        val p = player ?: return
        PlaybackQueue.index = p.currentMediaItemIndex
        if (!PlaybackQueue.isLive) saveResume(p)
        p.removeListener(listener)
        p.clearVideoFrameMetadataListener(frameMeter)
        p.release()
        player = null
        playerView?.player = null
    }

    /** Keeps position / duration fresh for the skip-intro button and the next-episode countdown. */
    private fun startTicker() {
        tickJob?.cancel()
        tickJob = lifecycleScope.launch {
            while (isActive) {
                player?.let { p ->
                    position.longValue = p.currentPosition
                    duration.longValue = p.duration.takeIf { it != C.TIME_UNSET } ?: 0L
                }
                delay(500)
            }
        }
    }

    private fun saveResume(p: Player) {
        val url = p.currentMediaItem?.mediaId ?: return
        val pos = p.currentPosition
        val dur = p.duration
        val keep = dur > 0 && pos > 10_000 && pos < dur - 30_000
        // Seen to the end (or past 90 %): watched.
        if (!PlaybackQueue.isLive && dur > 60_000 && (pos >= dur - 30_000 || pos >= dur * 0.9)) {
            com.badboda.iptv.data.Watched.set(this, url, true)
        }
        resumePrefs.edit().apply {
            if (keep) putLong(url, pos) else remove(url)
        }.apply()
        val meta = p.currentMediaItem?.mediaMetadata
        if (keep) {
            ResumeStore.save(
                context = this,
                url = url,
                title = meta?.title?.toString().orEmpty(),
                image = meta?.artworkUri?.toString(),
                duration = dur,
            )
            WatchNext.update(
                context = this,
                url = url,
                title = meta?.title?.toString().orEmpty(),
                image = meta?.artworkUri?.toString(),
                position = pos,
                duration = dur,
                episode = isEpisodeQueue,
            )
        } else {
            ResumeStore.remove(this, url)
            WatchNext.remove(this, url)
        }
    }

    private fun showOverlay(title: String) {
        overlayJob?.cancel()
        overlayTitle.value = title
        overlayVisible.value = true
        overlayJob = lifecycleScope.launch {
            delay(3500)
            overlayVisible.value = false
        }
    }

    private fun showHud(text: String) {
        hud.value = text
        hideHudSoon()
    }

    /** Hides the volume / brightness / size label after [ms] (always: nothing can leave it stuck). */
    private fun hideHudSoon(ms: Long = 700) {
        hudJob?.cancel()
        hudJob = lifecycleScope.launch {
            delay(ms)
            hud.value = null
        }
    }

    private fun seekBy(ms: Long, withHud: Boolean = true) {
        val p = player ?: return
        val dur = p.duration.takeIf { it != C.TIME_UNSET && it > 0 }
        val target = (p.currentPosition + ms).coerceAtLeast(0L).let { if (dur != null) it.coerceAtMost(dur) else it }
        p.seekTo(target)
        if (withHud) showHud(if (ms < 0) "⏪  ${-ms / 1000}" else "${ms / 1000}  ⏩")
    }

    /** Swipe on the left = brightness, on the right = volume. [fraction] is the share of the screen height moved. */
    private fun adjustBy(leftSide: Boolean, fraction: Float) {
        if (leftSide) {
            val lp = window.attributes
            val current = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
            val next = (current + fraction).coerceIn(0.02f, 1f)
            lp.screenBrightness = next
            window.attributes = lp
            hud.value = "☀  ${(next * 100).toInt()}%"
            hideHudSoon(1200)
        } else {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            volumeCarry += fraction * max
            val steps = volumeCarry.toInt()
            if (steps != 0) {
                volumeCarry -= steps
                val vol = (audio.getStreamVolume(AudioManager.STREAM_MUSIC) + steps).coerceIn(0, max)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, vol, 0)
            }
            val now = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            hud.value = "🔊  ${if (max > 0) now * 100 / max else 0}%"
            hideHudSoon(1200)
        }
    }

    private fun cycleResizeMode() {
        val (mode, label) = when (resizeMode) {
            AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM to R.string.size_zoom
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL to R.string.size_fill
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT to R.string.size_fit
        }
        resizeMode = mode
        playerView?.resizeMode = mode
        showHud(getString(label))
    }

    // ---------------------------------------------------------------- picture-in-picture

    private fun pipSupported(): Boolean =
        !isTvDevice && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun enterPip() {
        if (!pipSupported()) return
        val size = player?.videoSize
        val ratio = if (size != null && size.width > 0 && size.height > 0) {
            val r = size.width.toFloat() / size.height
            when {
                r > 2.39f -> Rational(239, 100)
                r < 1 / 2.39f -> Rational(100, 239)
                else -> Rational(size.width, size.height)
            }
        } else {
            Rational(16, 9)
        }
        runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(ratio).build()) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Pressing Home while something plays keeps it going in a small window.
        if (player?.isPlaying == true) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip.value = isInPictureInPictureMode
        if (isInPictureInPictureMode) controlsVisible.value = false
        if (isInPictureInPictureMode) {
            hud.value = null
            channelListOpen.value = false
        }
    }

    // ---------------------------------------------------------------- other apps

    private fun currentItem(): PlayItem? {
        val i = player?.currentMediaItemIndex ?: PlaybackQueue.index
        return PlaybackQueue.items.getOrNull(i)
    }

    private fun openExternally() {
        val item = currentItem() ?: return
        player?.pause()
        ExternalPlayer.open(this, item.url, item.title, item.localUri)
    }

    private fun castCurrent() {
        val item = currentItem() ?: return
        player?.pause()
        CastHelper.cast(this, item.url, item.title, item.image, PlaybackQueue.isLive)
    }

    // ---------------------------------------------------------------- remote control

    /** Next / previous channel with wrap-around. */
    private fun zap(p: Player, delta: Int) {
        val count = p.mediaItemCount
        if (count <= 1) return
        val next = (p.currentMediaItemIndex + delta + count) % count
        p.seekToDefaultPosition(next)
        if (p.playbackState == Player.STATE_IDLE) p.prepare()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (subtitlesOpen.value) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) subtitlesOpen.value = false
                return true
            }
            return super.dispatchKeyEvent(event)
        }
        // While the channel list is open the remote moves through it (Compose handles the keys).
        if (channelListOpen.value) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) channelListOpen.value = false
                return true
            }
            return super.dispatchKeyEvent(event)
        }
        val p = player
        // Media keys (any state).
        if (p0MediaKey(event)) return true
        if (event.action == KeyEvent.ACTION_UP && event.keyCode == swallowKeyUp) {
            swallowKeyUp = -1
            return true
        }
        // Controls on screen: Compose moves the focus; every key keeps them up; Back hides them.
        if (controlsVisible.value && !inPip.value) {
            controlsTouched.longValue = System.currentTimeMillis()
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) hideControls()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
        val controllerHidden = true
        val okKey = event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER ||
            event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        if (event.action == KeyEvent.ACTION_DOWN && controllerHidden && p != null) {
            if (okKey && countdownVisible()) {
                p.seekToNextMediaItem()
                swallowKeyUp = event.keyCode
                return true
            }
            if (okKey && skipIntroVisible()) {
                skipIntro()
                swallowKeyUp = event.keyCode
                return true
            }
            // Remote: Menu, the subtitles key, or Up opens the subtitles panel (movies / episodes).
            if (!PlaybackQueue.isLive && (event.keyCode == KeyEvent.KEYCODE_MENU ||
                    event.keyCode == KeyEvent.KEYCODE_CAPTIONS || event.keyCode == KeyEvent.KEYCODE_DPAD_UP)
            ) {
                openSubtitles()
                swallowKeyUp = event.keyCode
                return true
            }
            if (event.keyCode == KeyEvent.KEYCODE_BACK && countdownVisible()) {
                countdownCancelledFor.intValue = currentIndex.intValue
                swallowKeyUp = event.keyCode
                return true
            }
            // Movies / episodes with the controls hidden: ←/→ seek, OK shows the controls,
            // ↓ shows them with the focus on the seek bar.
            if (!PlaybackQueue.isLive) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { seekBy(-10_000L); swallowKeyUp = event.keyCode; return true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { seekBy(10_000L); swallowKeyUp = event.keyCode; return true }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        focusSeekRequest.intValue++
                        showControls()
                        swallowKeyUp = event.keyCode
                        return true
                    }
                }
            }
            if (okKey) {
                showControls()
                swallowKeyUp = event.keyCode
                return true
            }
        }
        if (p != null && event.action == KeyEvent.ACTION_DOWN) {
            val controllerShown = controlsVisible.value
            val live = PlaybackQueue.isLive
            val zapWithDpad = live && !controllerShown
            if (live && event.keyCode == KeyEvent.KEYCODE_LAST_CHANNEL) {
                goToPreviousChannel()
                swallowKeyUp = event.keyCode
                return true
            }
            // Channels: Right (or Info) opens the options (sleep timer); Left / Menu the channel list.
            if (live && !controllerShown &&
                (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || event.keyCode == KeyEvent.KEYCODE_INFO)
            ) {
                openSubtitles()
                swallowKeyUp = event.keyCode
                return true
            }
            if (live && !controllerShown && PlaybackQueue.items.size > 1 &&
                (event.keyCode == KeyEvent.KEYCODE_MENU || event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT)
            ) {
                channelListOpen.value = true
                swallowKeyUp = event.keyCode
                return true
            }
            val delta = when (event.keyCode) {
                KeyEvent.KEYCODE_CHANNEL_UP -> 1
                KeyEvent.KEYCODE_CHANNEL_DOWN -> -1
                KeyEvent.KEYCODE_DPAD_UP -> if (zapWithDpad) 1 else 0
                KeyEvent.KEYCODE_DPAD_DOWN -> if (zapWithDpad) -1 else 0
                else -> 0
            }
            if (delta != 0) {
                zap(p, delta)
                swallowKeyUp = event.keyCode
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    /** Play / pause / seek / next / previous keys on remotes and headsets. */
    private fun p0MediaKey(event: KeyEvent): Boolean {
        val p = player ?: return false
        val handled = when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_PLAY,
            KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.KEYCODE_MEDIA_REWIND,
            KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> true
            else -> false
        }
        if (!handled) return false
        if (event.action != KeyEvent.ACTION_DOWN) return true
        when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> togglePlay()
            KeyEvent.KEYCODE_MEDIA_PLAY -> p.play()
            KeyEvent.KEYCODE_MEDIA_PAUSE -> p.pause()
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> if (!PlaybackQueue.isLive) seekBy(30_000L)
            KeyEvent.KEYCODE_MEDIA_REWIND -> if (!PlaybackQueue.isLive) seekBy(-10_000L)
            KeyEvent.KEYCODE_MEDIA_NEXT -> if (PlaybackQueue.isLive) zap(p, 1) else if (p.hasNextMediaItem()) p.seekToNextMediaItem()
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> if (PlaybackQueue.isLive) zap(p, -1) else p.seekToPrevious()
        }
        return true
    }

    private fun togglePlay() {
        val p = player ?: return
        if (p.isPlaying) p.pause() else {
            if (p.playbackState == Player.STATE_ENDED) p.seekTo(0)
            if (p.playbackState == Player.STATE_IDLE) p.prepare()
            p.play()
        }
    }

    private fun showControls() {
        controlsTouched.longValue = System.currentTimeMillis()
        controlsVisible.value = true
    }

    private fun hideControls() {
        controlsVisible.value = false
    }

    private val controlsActions by lazy {
        ControlsActions(
            playPause = { togglePlay() },
            seekBy = { seekBy(it, withHud = false) },
            seekTo = { player?.seekTo(it) },
            previous = {
                val p = player
                if (p != null) {
                    if (PlaybackQueue.isLive) zap(p, -1) else p.seekToPrevious()
                }
            },
            next = {
                val p = player
                if (p != null) {
                    if (PlaybackQueue.isLive) zap(p, 1) else if (p.hasNextMediaItem()) p.seekToNextMediaItem()
                }
            },
            options = { openSubtitles() },
            aspect = { cycleResizeMode() },
            channelList = if (PlaybackQueue.isLive && PlaybackQueue.items.size > 1) {
                { hideControls(); channelListOpen.value = true }
            } else null,
            bump = { controlsTouched.longValue = System.currentTimeMillis() },
            hide = { hideControls() },
        )
    }

    // ---------------------------------------------------------------- subtitles

    data class TextTrack(val label: String, val language: String?, val group: Tracks.Group, val index: Int, val selected: Boolean)

    private fun readTextTracks(tracks: Tracks) {
        val list = mutableListOf<TextTrack>()
        tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }.forEach { g ->
            for (i in 0 until g.length) {
                if (!g.isTrackSupported(i)) continue
                val f = g.getTrackFormat(i)
                val label = f.label?.takeIf { it.isNotBlank() }
                    ?: f.language?.takeIf { it.isNotBlank() && it != "und" }?.let { Subtitles.languageLabel(it) }
                    ?: getString(R.string.subtitle_track_fmt, list.size + 1)
                list += TextTrack(label, f.language, g, i, g.isTrackSelected(i))
            }
        }
        textTracks.value = list
        // A subtitle that was just downloaded: switch it on once the player has loaded it.
        val pending = pendingSubtitleId ?: return
        list.firstOrNull { it.group.getTrackFormat(it.index).id?.contains(pending) == true }?.let {
            pendingSubtitleId = null
            if (!it.selected) selectTextTrack(it)
        }
    }

    private fun subtitleParams(b: TrackSelectionParameters.Builder): TrackSelectionParameters.Builder {
        when (val lang = Subtitles.preferredLanguage(this)) {
            "" -> Unit
            "off" -> b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            else -> b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setPreferredTextLanguage(lang)
        }
        return b
    }

    private fun selectTextTrack(t: TextTrack) {
        val p = player ?: return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(t.group.mediaTrackGroup, t.index))
            .apply { t.language?.takeIf { it.isNotBlank() && it != "und" }?.let { setPreferredTextLanguage(it) } }
            .build()
        t.language?.takeIf { it.isNotBlank() && it != "und" }?.let { Subtitles.setPreferredLanguage(this, it) }
    }

    private fun subtitlesOff() {
        val p = player ?: return
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        Subtitles.setPreferredLanguage(this, "off")
    }

    /** Adds a subtitle file that was just downloaded to the video that's playing and turns it on. */
    private fun attachSubtitle(saved: Subtitles.Saved) {
        val p = player ?: return
        val idx = p.currentMediaItemIndex
        val item = PlaybackQueue.items.getOrNull(idx) ?: return
        val pos = p.currentPosition
        pendingSubtitleId = subtitleId(saved)
        Subtitles.setPreferredLanguage(this, saved.language)
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setPreferredTextLanguage(saved.language)
            .build()
        p.replaceMediaItem(idx, item.toMediaItem(Subtitles.saved(this, item.url)))
        p.seekTo(idx, pos)
        if (p.playbackState == Player.STATE_IDLE) p.prepare()
    }

    /** Back to the channel watched before (remote: the "Last" / "Previous channel" key). */
    private fun goToPreviousChannel() {
        val p = player ?: return
        val prev = previousChannel.intValue
        if (!PlaybackQueue.isLive || prev !in PlaybackQueue.items.indices) return
        p.seekTo(prev, C.TIME_UNSET)
        p.play()
    }

    private fun setSpeed(s: Float) {
        speed.floatValue = s
        player?.setPlaybackSpeed(s)
    }

    /** 0 = off, N minutes, or [SLEEP_END_OF_ITEM]. When the time is up: pause and close. */
    private fun setSleep(option: Int) {
        sleepJob?.cancel()
        sleepOption.intValue = option
        sleepEndsAt.longValue = 0L
        if (option > 0) {
            val ms = option * 60_000L
            sleepEndsAt.longValue = System.currentTimeMillis() + ms
            sleepJob = lifecycleScope.launch {
                delay(ms)
                player?.pause()
                android.widget.Toast.makeText(this@PlayerActivity, R.string.sleep_done, android.widget.Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    private fun openSubtitles() {
        hideControls()
        subtitlesOpen.value = true
    }

    private fun styleSubtitles(view: PlayerView? = playerView) {
        val sv = view?.subtitleView ?: return
        val scale = when (subtitleSize.intValue) { 0 -> 0.8f; 2 -> 1.3f; 3 -> 1.6f; else -> 1f }
        val font = runCatching { ResourcesCompat.getFont(this, R.font.noto_kufi_arabic_medium) }.getOrNull()
        sv.setApplyEmbeddedStyles(false)
        sv.setApplyEmbeddedFontSizes(false)
        sv.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * scale)
        sv.setBottomPaddingFraction(0.07f)
        sv.setStyle(
            CaptionStyleCompat(
                android.graphics.Color.WHITE,
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_OUTLINE,
                android.graphics.Color.BLACK,
                font,
            ),
        )
    }

    @Composable
    private fun androidx.compose.foundation.layout.BoxScope.SubtitlePanel() {
        AnimatedVisibility(
            visible = subtitlesOpen.value,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
        ) {
            SubtitleSheet(
                tracks = textTracks.value,
                textDisabled = player?.trackSelectionParameters?.disabledTrackTypes?.contains(C.TRACK_TYPE_TEXT) == true,
                sizeStep = subtitleSize.intValue,
                query = currentItem()?.subtitleQuery() ?: SubtitleQuery(""),
                videoUrl = currentItem()?.url.orEmpty(),
                onSelect = { selectTextTrack(it) },
                onOff = { subtitlesOff() },
                onSize = { step ->
                    subtitleSize.intValue = step
                    Subtitles.setSizeStep(this@PlayerActivity, step)
                    styleSubtitles()
                },
                onDownloaded = { attachSubtitle(it) },
                onPickLocal = { pickLocalSubtitle() },
                onClose = { subtitlesOpen.value = false },
                live = PlaybackQueue.isLive,
                speed = speed.floatValue,
                onSpeed = { setSpeed(it) },
                sleepOption = sleepOption.intValue,
                sleepEndsAt = sleepEndsAt.longValue,
                onSleep = { setSleep(it) },
                previousChannel = PlaybackQueue.items.getOrNull(previousChannel.intValue)
                    ?.takeIf { PlaybackQueue.isLive }?.title,
                onPreviousChannel = { goToPreviousChannel(); subtitlesOpen.value = false },
                audioTracks = audioTracks.value,
                onAudio = { selectAudioTrack(it) },
                streamInfo = showStreamInfo.value,
                onStreamInfo = {
                    showStreamInfo.value = it
                    com.badboda.iptv.data.AppPrefs.setStreamInfo(this@PlayerActivity, it)
                },
            )
        }
    }

    companion object {
        /** Typical TV intro length; "Skip intro" jumps this far ahead. */
        private const val INTRO_SKIP_MS = 85_000L
        private const val NEXT_COUNTDOWN_MS = 15_000L
        const val SLEEP_END_OF_ITEM = -1

        fun start(context: Context, items: List<PlayItem>, index: Int, isLive: Boolean, userAgent: String) {
            if (items.isEmpty()) return
            PlaybackQueue.items = items
            PlaybackQueue.index = index
            PlaybackQueue.isLive = isLive
            PlaybackQueue.userAgent = userAgent
            context.startActivity(Intent(context, PlayerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
    }
}
