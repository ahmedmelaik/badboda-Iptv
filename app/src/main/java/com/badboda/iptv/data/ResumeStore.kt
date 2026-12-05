package com.badboda.iptv.data

import android.content.Context
import org.json.JSONObject

/** A movie / episode the user stopped in the middle of. */
data class ResumeEntry(
    val url: String,
    val title: String,
    val image: String?,
    val position: Long,
    val duration: Long,
    val time: Long,
) {
    val progress: Float get() = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
}

/**
 * Playback positions live in "resume_positions" (url -> ms, written by the player);
 * this adds title / poster / duration / time so the Home page can show a "Resume" row.
 */
object ResumeStore {
    private const val POSITIONS = "resume_positions"
    private const val META = "resume_meta"
    private const val TOMBS = "resume_removed"

    // Each profile has its own files (the main profile keeps the original names).
    private fun current() = Profiles.active.value
    private fun positionsPrefs(context: Context, profile: String) =
        context.getSharedPreferences(POSITIONS + Profiles.suffix(profile), Context.MODE_PRIVATE)
    private fun metaPrefs(context: Context, profile: String) =
        context.getSharedPreferences(META + Profiles.suffix(profile), Context.MODE_PRIVATE)
    private fun tombPrefs(context: Context, profile: String) =
        context.getSharedPreferences(TOMBS + Profiles.suffix(profile), Context.MODE_PRIVATE)

    /** Where the player keeps playback positions (url -> ms) for the profile in use. */
    fun positions(context: Context) = positionsPrefs(context, current())

    fun save(context: Context, url: String, title: String, image: String?, duration: Long) {
        val profile = current()
        val now = System.currentTimeMillis()
        val o = JSONObject()
            .put("n", title)
            .put("d", duration)
            .put("t", now)
        if (!image.isNullOrBlank()) o.put("i", image)
        metaPrefs(context, profile).edit().putString(url, o.toString()).apply()
        tombPrefs(context, profile).edit().remove(url).apply()
        val pos = positionsPrefs(context, profile).getLong(url, 0L)
        CloudSync.resumeSaved(profile, ResumeEntry(url, title, image?.takeIf { it.isNotBlank() }, pos, duration, now))
    }

    fun remove(context: Context, url: String) {
        val profile = current()
        val now = System.currentTimeMillis()
        metaPrefs(context, profile).edit().remove(url).apply()
        tombPrefs(context, profile).edit().putLong(url, now).apply()
        CloudSync.resumeRemoved(profile, url, now)
    }

    /** When this entry last changed on this device (saved or removed); 0 if never. */
    fun time(context: Context, url: String, profile: String = current()): Long {
        val meta = metaPrefs(context, profile).getString(url, null)
            ?.let { runCatching { JSONObject(it).optLong("t") }.getOrNull() } ?: 0L
        return maxOf(meta, tombPrefs(context, profile).getLong(url, 0L))
    }

    /** A position saved on another device. */
    fun putFromSync(
        context: Context, profile: String, url: String, position: Long, duration: Long,
        title: String, image: String?, time: Long,
    ) {
        positionsPrefs(context, profile).edit().putLong(url, position).apply()
        val o = JSONObject().put("n", title).put("d", duration).put("t", time)
        if (!image.isNullOrBlank()) o.put("i", image)
        metaPrefs(context, profile).edit().putString(url, o.toString()).apply()
        tombPrefs(context, profile).edit().remove(url).apply()
    }

    /** Finished or removed on another device. */
    fun removeFromSync(context: Context, profile: String, url: String, time: Long) {
        positionsPrefs(context, profile).edit().remove(url).apply()
        metaPrefs(context, profile).edit().remove(url).apply()
        tombPrefs(context, profile).edit().putLong(url, time).apply()
    }

    /** A deleted profile: forget its positions. */
    fun clearProfile(context: Context, profile: String) {
        if (profile == Profiles.MAIN) return
        positionsPrefs(context, profile).edit().clear().apply()
        metaPrefs(context, profile).edit().clear().apply()
        tombPrefs(context, profile).edit().clear().apply()
    }

    fun all(context: Context, profile: String = current()): List<ResumeEntry> {
        val positions = positionsPrefs(context, profile).all
        val meta = metaPrefs(context, profile)
        return positions.mapNotNull { (url, value) ->
            val pos = value as? Long ?: return@mapNotNull null
            val m = meta.getString(url, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
                ?: return@mapNotNull null
            ResumeEntry(
                url = url,
                title = m.optString("n"),
                image = m.optString("i").takeIf { it.isNotBlank() },
                position = pos,
                duration = m.optLong("d"),
                time = m.optLong("t"),
            )
        }.sortedByDescending { it.time }
    }
}
