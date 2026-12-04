package com.badboda.iptv.player

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.badboda.iptv.R
import com.badboda.iptv.ui.theme.BadbodaTheme
import com.badboda.iptv.ui.isTv
import androidx.compose.runtime.getValue
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * [url] is the stream address and the key for the saved position; [localUri] is set when the
 * item was downloaded, so it plays from the device instead.
 */
data class PlayItem(val title: String, val url: String, val image: String? = null, val localUri: String? = null) {
    fun toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(url)
        .setUri(localUri ?: url)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .apply { if (!image.isNullOrBlank()) setArtworkUri(android.net.Uri.parse(image)) }
                .build(),
        )
        .apply { if (localUri == null && url.contains(".m3u8", ignoreCase = true)) setMimeType(MimeTypes.APPLICATION_M3U8) }
        .build()
}

/** What to play. Kept in memory so long channel lists don't go through an Intent. */
object PlaybackQueue {
    var items: List<PlayItem> = emptyList()
    var index: Int = 0
    var isLive: Boolean = false
    var userAgent: String = ""
}

@OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {

    private var player: ExoPlayer? = null
    private var playerView: PlayerView? = null
    private val overlayTitle = mutableStateOf("")
    private val overlayVisible = mutableStateOf(false)
    private val controlsVisible = mutableStateOf(false)
    private val isTvDevice by lazy { isTv() }
    private var overlayJob: Job? = null
    private var retries = 0
    private var swallowKeyUp = -1
    private val resumePrefs by lazy { getSharedPreferences("resume_positions", MODE_PRIVATE) }

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            retries = 0
            mediaItem?.mediaMetadata?.title?.let { showOverlay(it.toString()) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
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
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        setContent {
            BadbodaTheme {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                playerView = this
                                player = this@PlayerActivity.player
                                setShowNextButton(true)
                                setShowPreviousButton(true)
                                setShowSubtitleButton(true)
                                controllerShowTimeoutMs = 4000
                                keepScreenOn = true
                                isFocusable = true
                                setControllerVisibilityListener(
                                    PlayerView.ControllerVisibilityListener { v ->
                                        controlsVisible.value = v == android.view.View.VISIBLE
                                    },
                                )
                                requestFocus()
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                    // "Open in player" / "Open on TV" next to the player controls (touch devices).
                    AnimatedVisibility(
                        visible = controlsVisible.value && !isTvDevice,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                    ) {
                        androidx.compose.foundation.layout.Row {
                            androidx.compose.material3.IconButton(
                                onClick = { openExternally() },
                                modifier = Modifier.background(Color.Black.copy(alpha = 0.45f), androidx.compose.foundation.shape.CircleShape),
                            ) {
                                androidx.compose.material3.Icon(
                                    com.badboda.iptv.ui.screens.AppIcons.OpenInNew,
                                    contentDescription = getString(R.string.open_in_player),
                                    tint = Color.White,
                                )
                            }
                            androidx.compose.foundation.layout.Spacer(Modifier.padding(4.dp))
                            androidx.compose.material3.IconButton(
                                onClick = { castCurrent() },
                                modifier = Modifier.background(Color.Black.copy(alpha = 0.45f), androidx.compose.foundation.shape.CircleShape),
                            ) {
                                androidx.compose.material3.Icon(
                                    com.badboda.iptv.ui.screens.AppIcons.Cast,
                                    contentDescription = getString(R.string.open_on_tv),
                                    tint = Color.White,
                                )
                            }
                        }
                    }
                    AnimatedVisibility(
                        visible = overlayVisible.value,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.TopStart).padding(24.dp),
                    ) {
                        Text(
                            text = overlayTitle.value,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (PlaybackQueue.items.isNotEmpty()) initPlayer()
    }

    override fun onStop() {
        super.onStop()
        releasePlayer()
    }

    private fun initPlayer() {
        if (player != null) return
        val q = PlaybackQueue
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
        if (q.userAgent.isNotBlank()) httpFactory.setUserAgent(q.userAgent)

        val renderers = DefaultRenderersFactory(this)
            .setEnableDecoderFallback(true)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        val exo = ExoPlayer.Builder(this, renderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(this, httpFactory)))
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        val index = q.index.coerceIn(0, q.items.lastIndex)
        val start = if (q.isLive) C.TIME_UNSET else resumePrefs.getLong(q.items[index].url, 0L)
        exo.addListener(listener)
        exo.setMediaItems(q.items.map { it.toMediaItem() }, index, start)
        if (q.isLive) exo.repeatMode = Player.REPEAT_MODE_ALL
        exo.playWhenReady = true
        exo.prepare()

        player = exo
        playerView?.player = exo
        showOverlay(q.items[index].title)
    }

    private fun releasePlayer() {
        val p = player ?: return
        PlaybackQueue.index = p.currentMediaItemIndex
        if (!PlaybackQueue.isLive) saveResume(p)
        p.removeListener(listener)
        p.release()
        player = null
        playerView?.player = null
    }

    private fun saveResume(p: Player) {
        val url = p.currentMediaItem?.mediaId ?: return
        val pos = p.currentPosition
        val dur = p.duration
        val keep = dur > 0 && pos > 10_000 && pos < dur - 30_000
        resumePrefs.edit().apply {
            if (keep) putLong(url, pos) else remove(url)
        }.apply()
        val meta = p.currentMediaItem?.mediaMetadata
        if (keep) {
            com.badboda.iptv.data.ResumeStore.save(
                context = this,
                url = url,
                title = meta?.title?.toString().orEmpty(),
                image = meta?.artworkUri?.toString(),
                duration = dur,
            )
        } else {
            com.badboda.iptv.data.ResumeStore.remove(this, url)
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

    /** Next / previous channel with wrap-around. */
    private fun zap(p: Player, delta: Int) {
        val count = p.mediaItemCount
        if (count <= 1) return
        val next = (p.currentMediaItemIndex + delta + count) % count
        p.seekToDefaultPosition(next)
        if (p.playbackState == Player.STATE_IDLE) p.prepare()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val p = player
        if (event.action == KeyEvent.ACTION_UP && event.keyCode == swallowKeyUp) {
            swallowKeyUp = -1
            return true
        }
        if (p != null && event.action == KeyEvent.ACTION_DOWN) {
            val controllerShown = playerView?.isControllerFullyVisible == true
            val zapWithDpad = PlaybackQueue.isLive && !controllerShown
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
        return playerView?.dispatchKeyEvent(event) == true || super.dispatchKeyEvent(event)
    }

    companion object {
        fun start(context: Context, items: List<PlayItem>, index: Int, isLive: Boolean, userAgent: String) {
            if (items.isEmpty()) return
            PlaybackQueue.items = items
            PlaybackQueue.index = index
            PlaybackQueue.isLive = isLive
            PlaybackQueue.userAgent = userAgent
            context.startActivity(Intent(context, PlayerActivity::class.java))
        }
    }
}
