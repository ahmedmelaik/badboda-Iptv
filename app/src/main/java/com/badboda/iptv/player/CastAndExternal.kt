package com.badboda.iptv.player

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.appcompat.view.ContextThemeWrapper
import androidx.mediarouter.app.MediaRouteChooserDialog
import com.badboda.iptv.R
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.SessionProvider
import com.google.android.gms.cast.framework.media.CastMediaOptions
import com.google.android.gms.cast.framework.media.NotificationOptions
import com.google.android.gms.common.images.WebImage

/** Google Cast setup: the standard media receiver, with a notification to control what's playing. */
class CastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions =
        CastOptions.Builder()
            .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
            .setCastMediaOptions(
                CastMediaOptions.Builder()
                    .setNotificationOptions(
                        NotificationOptions.Builder()
                            // -30 s, play / pause, +30 s, stop casting (also on the lock screen).
                            .setActions(
                                listOf(
                                    com.google.android.gms.cast.framework.media.MediaIntentReceiver.ACTION_REWIND,
                                    com.google.android.gms.cast.framework.media.MediaIntentReceiver.ACTION_TOGGLE_PLAYBACK,
                                    com.google.android.gms.cast.framework.media.MediaIntentReceiver.ACTION_FORWARD,
                                    com.google.android.gms.cast.framework.media.MediaIntentReceiver.ACTION_STOP_CASTING,
                                ),
                                intArrayOf(0, 1, 2),
                            )
                            .setSkipStepMs(30_000)
                            .setTargetActivityClassName(CastControlActivity::class.java.name)
                            .build(),
                    )
                    .build(),
            )
            .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

/** "Open on TV": sends the stream to a Chromecast / Google TV / Android TV with Cast. */
object CastHelper {

    private var pending: ((CastSession) -> Unit)? = null
    private var listening = false

    private val listener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) = runPending(session)
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = runPending(session)
        override fun onSessionStartFailed(session: CastSession, error: Int) {
            pending = null
        }
        override fun onSessionStarting(session: CastSession) = Unit
        override fun onSessionEnding(session: CastSession) = Unit
        override fun onSessionEnded(session: CastSession, error: Int) = Unit
        override fun onSessionResuming(session: CastSession, sessionId: String) = Unit
        override fun onSessionResumeFailed(session: CastSession, error: Int) = Unit
        override fun onSessionSuspended(session: CastSession, reason: Int) = Unit
    }

    private fun runPending(session: CastSession) {
        val p = pending
        pending = null
        p?.invoke(session)
    }

    fun cast(context: Context, url: String, title: String, image: String?, live: Boolean) {
        val castContext = try {
            @Suppress("DEPRECATION")
            CastContext.getSharedInstance(context)
        } catch (e: Exception) {
            Toast.makeText(context, R.string.cast_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        // Chromecast can't play raw MPEG-TS; Xtream live channels also exist as HLS.
        val castUrl = if (live && url.endsWith(".ts")) url.removeSuffix(".ts") + ".m3u8" else url
        val load: (CastSession) -> Unit = { session -> load(context, session, castUrl, title, image, live) }

        val current = castContext.sessionManager.currentCastSession
        if (current != null && current.isConnected) {
            load(current)
            return
        }
        if (!listening) {
            castContext.sessionManager.addSessionManagerListener(listener, CastSession::class.java)
            listening = true
        }
        pending = load
        val selector = castContext.mergedSelector
        if (selector == null) {
            Toast.makeText(context, R.string.cast_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        MediaRouteChooserDialog(ContextThemeWrapper(context, androidx.appcompat.R.style.Theme_AppCompat_Dialog)).apply {
            routeSelector = selector
            show()
        }
    }

    private fun load(context: Context, session: CastSession, url: String, title: String, image: String?, live: Boolean) {
        val client = session.remoteMediaClient ?: return
        val meta = MediaMetadata(if (live) MediaMetadata.MEDIA_TYPE_GENERIC else MediaMetadata.MEDIA_TYPE_MOVIE).apply {
            putString(MediaMetadata.KEY_TITLE, title)
            if (!image.isNullOrBlank()) addImage(WebImage(Uri.parse(image)))
        }
        val info = MediaInfo.Builder(url)
            .setStreamType(if (live) MediaInfo.STREAM_TYPE_LIVE else MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(mimeOf(url))
            .setMetadata(meta)
            .build()
        client.load(MediaLoadRequestData.Builder().setMediaInfo(info).setAutoplay(true).build())
        val device = session.castDevice?.friendlyName.orEmpty()
        Toast.makeText(context, context.getString(R.string.casting_to_fmt, device), Toast.LENGTH_SHORT).show()
        // Controls on the phone: seek, pause, volume, tracks…
        CastRemote.init(context)
        CastRemote.attach(session)
        CastControlActivity.open(context)
    }

    private fun mimeOf(url: String): String {
        val path = url.substringBefore('?').lowercase()
        return when {
            path.endsWith(".m3u8") -> "application/x-mpegURL"
            path.endsWith(".ts") -> "video/mp2t"
            path.endsWith(".mkv") -> "video/x-matroska"
            path.endsWith(".webm") -> "video/webm"
            else -> "video/mp4"
        }
    }
}

/** "Open in player": hands the stream (or the downloaded file) to VLC, MX Player, etc. */
object ExternalPlayer {
    fun open(context: Context, url: String, title: String, localUri: String? = null) {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.parse(localUri ?: url), "video/*")
            .putExtra("title", title)
            .putExtra(Intent.EXTRA_TITLE, title)
        if (localUri != null) intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            context.startActivity(Intent.createChooser(intent, context.getString(R.string.open_with)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.no_external_player, Toast.LENGTH_LONG).show()
        }
    }
}
