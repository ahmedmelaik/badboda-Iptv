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

    fun save(context: Context, url: String, title: String, image: String?, duration: Long) {
        val o = JSONObject()
            .put("n", title)
            .put("d", duration)
            .put("t", System.currentTimeMillis())
        if (!image.isNullOrBlank()) o.put("i", image)
        context.getSharedPreferences(META, Context.MODE_PRIVATE).edit().putString(url, o.toString()).apply()
    }

    fun remove(context: Context, url: String) {
        context.getSharedPreferences(META, Context.MODE_PRIVATE).edit().remove(url).apply()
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
