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

    fun save(context: Context, url: String, title: String, image: String?, duration: Long) {
        val now = System.currentTimeMillis()
        val o = JSONObject()
            .put("n", title)
            .put("d", duration)
            .put("t", now)
        if (!image.isNullOrBlank()) o.put("i", image)
        context.getSharedPreferences(META, Context.MODE_PRIVATE).edit().putString(url, o.toString()).apply()
        context.getSharedPreferences(TOMBS, Context.MODE_PRIVATE).edit().remove(url).apply()
        val pos = context.getSharedPreferences(POSITIONS, Context.MODE_PRIVATE).getLong(url, 0L)
        CloudSync.resumeSaved(ResumeEntry(url, title, image?.takeIf { it.isNotBlank() }, pos, duration, now))
    }

    fun remove(context: Context, url: String) {
        val now = System.currentTimeMillis()
        context.getSharedPreferences(META, Context.MODE_PRIVATE).edit().remove(url).apply()
        context.getSharedPreferences(TOMBS, Context.MODE_PRIVATE).edit().putLong(url, now).apply()
        CloudSync.resumeRemoved(url, now)
    }

    /** When this entry last changed on this device (saved or removed); 0 if never. */
    fun time(context: Context, url: String): Long {
        val meta = context.getSharedPreferences(META, Context.MODE_PRIVATE).getString(url, null)
            ?.let { runCatching { JSONObject(it).optLong("t") }.getOrNull() } ?: 0L
        return maxOf(meta, context.getSharedPreferences(TOMBS, Context.MODE_PRIVATE).getLong(url, 0L))
    }

    /** A position saved on another device. */
    fun putFromSync(context: Context, url: String, position: Long, duration: Long, title: String, image: String?, time: Long) {
        context.getSharedPreferences(POSITIONS, Context.MODE_PRIVATE).edit().putLong(url, position).apply()
        val o = JSONObject().put("n", title).put("d", duration).put("t", time)
        if (!image.isNullOrBlank()) o.put("i", image)
        context.getSharedPreferences(META, Context.MODE_PRIVATE).edit().putString(url, o.toString()).apply()
        context.getSharedPreferences(TOMBS, Context.MODE_PRIVATE).edit().remove(url).apply()
    }

    /** Finished or removed on another device. */
    fun removeFromSync(context: Context, url: String, time: Long) {
        context.getSharedPreferences(POSITIONS, Context.MODE_PRIVATE).edit().remove(url).apply()
        context.getSharedPreferences(META, Context.MODE_PRIVATE).edit().remove(url).apply()
        context.getSharedPreferences(TOMBS, Context.MODE_PRIVATE).edit().putLong(url, time).apply()
    }

    fun all(context: Context): List<ResumeEntry> {
        val positions = context.getSharedPreferences(POSITIONS, Context.MODE_PRIVATE).all
        val meta = context.getSharedPreferences(META, Context.MODE_PRIVATE)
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
