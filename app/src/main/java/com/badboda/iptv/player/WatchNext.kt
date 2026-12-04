package com.badboda.iptv.player

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import com.badboda.iptv.ui.isTv

/**
 * Android TV "Play Next" row on the TV's own home screen: what the user stopped in the middle of,
 * so it can be resumed without opening the app first. Each entry opens badboda://play?….
 */
object WatchNext {
    private const val PREFS = "watch_next"

    fun update(context: Context, url: String, title: String, image: String?, position: Long, duration: Long, episode: Boolean) {
        if (!context.isTv()) return
        runCatching {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val poster = image?.takeIf { it.isNotBlank() }
                ?: "android.resource://${context.packageName}/drawable/tv_banner"
            val program = WatchNextProgram.Builder()
                .setType(if (episode) TvContractCompat.WatchNextPrograms.TYPE_TV_EPISODE else TvContractCompat.WatchNextPrograms.TYPE_MOVIE)
                .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
                .setLastEngagementTimeUtcMillis(System.currentTimeMillis())
                .setTitle(title)
                .setPosterArtUri(Uri.parse(poster))
                .setPosterArtAspectRatio(TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3)
                .setLastPlaybackPositionMillis(position.toInt())
                .setDurationMillis(duration.toInt())
                .setInternalProviderId(url)
                .setIntentUri(playUri(url, title, image))
                .build()
            val existing = prefs.getLong(url, -1L)
            if (existing >= 0) {
                val updated = context.contentResolver.update(
                    TvContractCompat.buildWatchNextProgramUri(existing),
                    program.toContentValues(),
                    null,
                    null,
                )
                if (updated > 0) return
            }
            val uri = context.contentResolver.insert(TvContractCompat.WatchNextPrograms.CONTENT_URI, program.toContentValues())
            if (uri != null) prefs.edit().putLong(url, ContentUris.parseId(uri)).apply()
        }
    }

    fun remove(context: Context, url: String) {
        if (!context.isTv()) return
        runCatching {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val id = prefs.getLong(url, -1L)
            if (id >= 0) context.contentResolver.delete(TvContractCompat.buildWatchNextProgramUri(id), null, null)
            prefs.edit().remove(url).apply()
        }
    }

    fun playUri(url: String, title: String, image: String?): Uri =
        Uri.parse("badboda://play").buildUpon()
            .appendQueryParameter("url", url)
            .appendQueryParameter("title", title)
            .apply { if (!image.isNullOrBlank()) appendQueryParameter("image", image) }
            .build()
}
