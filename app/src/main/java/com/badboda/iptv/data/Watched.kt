package com.badboda.iptv.data

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf

/**
 * "Watched" marks on episodes (and movies), per profile. Set automatically when an episode is
 * played to the end (or past 90 %), or by hand (long-press an episode, or a whole season).
 * Stored as url -> time: positive = watched, negative = unmarked (so the newest change wins in sync).
 */
object Watched {
    /** Bumped on every change, so screens re-read the marks. */
    val version = mutableIntStateOf(0)

    private fun prefs(context: Context, profile: String = Profiles.active.value) =
        context.getSharedPreferences("watched" + Profiles.suffix(profile), Context.MODE_PRIVATE)

    fun isWatched(context: Context, url: String): Boolean = prefs(context).getLong(url, 0L) > 0L

    fun all(context: Context): Set<String> =
        prefs(context).all.filterValues { (it as? Long ?: 0L) > 0L }.keys

    fun set(context: Context, url: String, watched: Boolean) = setMany(context, listOf(url), watched)

    fun setMany(context: Context, urls: List<String>, watched: Boolean) {
        val profile = Profiles.active.value
        val now = System.currentTimeMillis()
        val t = if (watched) now else -now
        prefs(context, profile).edit().apply { urls.forEach { putLong(it, t) } }.apply()
        version.intValue++
        urls.forEach { CloudSync.watchedChanged(profile, it, watched, now) }
    }

    // ---- sync

    internal fun time(context: Context, profile: String, url: String): Long =
        kotlin.math.abs(prefs(context, profile).getLong(url, 0L))

    internal fun applyFromSync(context: Context, profile: String, url: String, watched: Boolean, time: Long) {
        prefs(context, profile).edit().putLong(url, if (watched) time else -time).apply()
        version.intValue++
    }

    internal fun allWithTimes(context: Context, profile: String): Map<String, Long> =
        prefs(context, profile).all.mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap()

    fun clearProfile(context: Context, profile: String) {
        if (profile == Profiles.MAIN) return
        prefs(context, profile).edit().clear().apply()
    }
}
