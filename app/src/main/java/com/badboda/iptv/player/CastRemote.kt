package com.badboda.iptv.player

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.MediaTrack
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient

/**
 * What's playing on the Cast device, for the remote control screen and the mini bar.
 * Updated from the Cast session and its media client (status changes + progress every half second).
 */
object CastRemote {

    data class Track(val id: Long, val name: String, val active: Boolean)

    data class State(
        val connected: Boolean = false,
        val device: String = "",
        val hasMedia: Boolean = false,
        val title: String = "",
        val image: String? = null,
        val live: Boolean = false,
        val playing: Boolean = false,
        val buffering: Boolean = false,
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val volume: Double = 1.0,
        val muted: Boolean = false,
        val audio: List<Track> = emptyList(),
        val subtitles: List<Track> = emptyList(),
    )

    val state = mutableStateOf(State())

    private var castContext: CastContext? = null
    private var client: RemoteMediaClient? = null

    private val clientCallback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() = refresh()
        override fun onMetadataUpdated() = refresh()
    }
    private val progress = RemoteMediaClient.ProgressListener { pos, dur ->
        state.value = state.value.copy(positionMs = pos, durationMs = dur)
    }

    private val sessions = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) = attach(session)
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = attach(session)
        override fun onSessionEnded(session: CastSession, error: Int) = detach()
        override fun onSessionSuspended(session: CastSession, reason: Int) = Unit
        override fun onSessionStarting(session: CastSession) = Unit
        override fun onSessionStartFailed(session: CastSession, error: Int) = Unit
        override fun onSessionEnding(session: CastSession) = Unit
        override fun onSessionResuming(session: CastSession, sessionId: String) = Unit
        override fun onSessionResumeFailed(session: CastSession, error: Int) = Unit
    }

    /** Call once the app starts (safe without Google Play services: it just does nothing). */
    fun init(context: Context) {
        if (castContext != null) return
        val cc = runCatching {
            @Suppress("DEPRECATION")
            CastContext.getSharedInstance(context.applicationContext)
        }.getOrNull() ?: return
        castContext = cc
        cc.sessionManager.addSessionManagerListener(sessions, CastSession::class.java)
        cc.sessionManager.currentCastSession?.takeIf { it.isConnected }?.let { attach(it) }
    }

    private fun session(): CastSession? = castContext?.sessionManager?.currentCastSession?.takeIf { it.isConnected }

    internal fun attach(session: CastSession) {
        val c = session.remoteMediaClient ?: return
        if (client !== c) {
            client?.unregisterCallback(clientCallback)
            client?.removeProgressListener(progress)
            client = c
            c.registerCallback(clientCallback)
            c.addProgressListener(progress, 500L)
        }
        refresh()
    }

    private fun detach() {
        client?.unregisterCallback(clientCallback)
        client?.removeProgressListener(progress)
        client = null
        state.value = State()
    }

    private fun refresh() {
        val s = session()
        val c = client
        val status: MediaStatus? = c?.mediaStatus
        val info: MediaInfo? = c?.mediaInfo
        val meta = info?.metadata
        val tracks = info?.mediaTracks.orEmpty()
        val active = status?.activeTrackIds?.toSet().orEmpty()
        fun name(t: MediaTrack, i: Int) =
            t.name?.takeIf { it.isNotBlank() }
                ?: t.language?.let { java.util.Locale.forLanguageTag(it).displayLanguage }?.takeIf { it.isNotBlank() }
                ?: "#${i + 1}"
        val audio = tracks.filter { it.type == MediaTrack.TYPE_AUDIO }
            .mapIndexed { i, t -> Track(t.id, name(t, i), t.id in active) }
        val subs = tracks.filter { it.type == MediaTrack.TYPE_TEXT }
            .mapIndexed { i, t -> Track(t.id, name(t, i), t.id in active) }
        val player = status?.playerState ?: MediaStatus.PLAYER_STATE_UNKNOWN
        state.value = state.value.copy(
            connected = s != null,
            device = s?.castDevice?.friendlyName.orEmpty(),
            hasMedia = info != null && player != MediaStatus.PLAYER_STATE_IDLE,
            title = meta?.getString(MediaMetadata.KEY_TITLE).orEmpty(),
            image = meta?.images?.firstOrNull()?.url?.toString(),
            live = info?.streamType == MediaInfo.STREAM_TYPE_LIVE,
            playing = player == MediaStatus.PLAYER_STATE_PLAYING,
            buffering = player == MediaStatus.PLAYER_STATE_BUFFERING || player == MediaStatus.PLAYER_STATE_LOADING,
            durationMs = c?.streamDuration?.takeIf { it > 0 } ?: state.value.durationMs,
            positionMs = c?.approximateStreamPosition ?: state.value.positionMs,
            volume = runCatching { s?.volume ?: 1.0 }.getOrDefault(1.0),
            muted = runCatching { s?.isMute ?: false }.getOrDefault(false),
            audio = audio,
            subtitles = subs,
        )
    }

    // ---------------------------------------------------------------- controls

    fun togglePlay() {
        val c = client ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    fun seekTo(ms: Long) {
        val c = client ?: return
        c.seek(MediaSeekOptions.Builder().setPosition(ms.coerceAtLeast(0L)).build())
        state.value = state.value.copy(positionMs = ms)
    }

    fun seekBy(deltaMs: Long) {
        val c = client ?: return
        val dur = state.value.durationMs
        val target = (c.approximateStreamPosition + deltaMs).let { if (dur > 0) it.coerceAtMost(dur - 1000) else it }
        seekTo(target)
    }

    fun setVolume(v: Double) {
        runCatching { session()?.volume = v.coerceIn(0.0, 1.0) }
        state.value = state.value.copy(volume = v.coerceIn(0.0, 1.0))
    }

    fun toggleMute() {
        val m = !state.value.muted
        runCatching { session()?.isMute = m }
        state.value = state.value.copy(muted = m)
    }

    /** Picks an audio track and / or subtitle (subtitlesOff = no subtitle), keeping the other kind as it is. */
    fun selectTracks(audio: Long? = null, subtitle: Long? = null, subtitlesOff: Boolean = false) {
        val c = client ?: return
        val st = state.value
        val ids = mutableListOf<Long>()
        (audio ?: st.audio.firstOrNull { it.active }?.id)?.let { ids += it }
        if (!subtitlesOff) (subtitle ?: st.subtitles.firstOrNull { it.active }?.id)?.let { ids += it }
        c.setActiveMediaTracks(ids.toLongArray())
    }

    /** Stops playback on the TV and disconnects. */
    fun stopCasting() {
        runCatching { client?.stop() }
        runCatching { castContext?.sessionManager?.endCurrentSession(true) }
    }
}
