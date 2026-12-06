package com.badboda.iptv.player

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.tvprovider.media.tv.ChannelLogoUtils
import androidx.tvprovider.media.tv.PreviewChannel
import androidx.tvprovider.media.tv.PreviewChannelHelper
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import com.badboda.iptv.R
import com.badboda.iptv.data.ContentKind
import com.badboda.iptv.data.Item
import com.badboda.iptv.ui.isTv

/**
 * A "Badboda – Favorites" row on the Android TV home screen with the main profile's favorites.
 * Each card opens the title in the app (movie / series page) or plays the channel.
 */
object TvChannel {
    private const val PREFS = "tv_channel"
    private const val MAX = 30

    /** A link from the home screen, waiting for the library to be loaded. */
    val pendingLink = mutableStateOf<Uri?>(null)

    fun openUri(item: Item): Uri =
        Uri.parse("badboda://open").buildUpon()
            .appendQueryParameter("kind", item.kind.name)
            .appendQueryParameter("id", item.id)
            .build()

    /** Replaces the row's cards with [favorites] (main profile). Runs off the main thread. */
    fun sync(context: Context, favorites: List<Item>) {
        if (!context.isTv()) return
        runCatching {
            val helper = PreviewChannelHelper(context)
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val list = favorites.take(MAX)
            // Nothing changed since last time: leave the row as it is.
            val signature = list.joinToString("|") { it.kind.name + it.id + it.logo.orEmpty() }.hashCode()
            var channelId = prefs.getLong("channel", -1L)
            if (channelId >= 0 && prefs.getInt("signature", 0) == signature) return

            if (channelId < 0 || runCatching { helper.getPreviewChannel(channelId) }.getOrNull() == null) {
                val channel = PreviewChannel.Builder()
                    .setDisplayName(context.getString(R.string.tv_channel_favorites))
                    .setAppLinkIntentUri(Uri.parse("badboda://home"))
                    .setInternalProviderId("favorites")
                    .build()
                channelId = helper.publishChannel(channel)
                prefs.edit().putLong("channel", channelId).apply()
                runCatching {
                    BitmapFactory.decodeResource(context.resources, R.drawable.tv_banner)?.let {
                        ChannelLogoUtils.storeChannelLogo(context, channelId, it)
                    }
                }
                // The app's first row may show without asking the user.
                runCatching { TvContractCompat.requestChannelBrowsable(context, channelId) }
            }

            // Simplest correct update: clear the old cards, add the current ones.
            context.contentResolver.delete(TvContractCompat.buildPreviewProgramsUriForChannel(channelId), null, null)
            list.forEachIndexed { i, item ->
                val live = item.kind == ContentKind.LIVE
                val poster = item.logo?.takeIf { it.isNotBlank() }
                    ?: "android.resource://${context.packageName}/drawable/tv_banner"
                val program = PreviewProgram.Builder()
                    .setChannelId(channelId)
                    .setType(
                        when (item.kind) {
                            ContentKind.LIVE -> TvContractCompat.PreviewPrograms.TYPE_CHANNEL
                            ContentKind.SERIES -> TvContractCompat.PreviewPrograms.TYPE_TV_SERIES
                            ContentKind.MOVIE -> TvContractCompat.PreviewPrograms.TYPE_MOVIE
                        },
                    )
                    .setTitle(item.name)
                    .setPosterArtUri(Uri.parse(poster))
                    .setPosterArtAspectRatio(
                        if (live) TvContractCompat.PreviewPrograms.ASPECT_RATIO_16_9
                        else TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3,
                    )
                    .setIntentUri(openUri(item))
                    .setInternalProviderId(item.kind.name + ":" + item.id)
                    .setWeight(MAX - i)
                    .build()
                helper.publishPreviewProgram(program)
            }
            prefs.edit().putInt("signature", signature).apply()
        }
    }
}
