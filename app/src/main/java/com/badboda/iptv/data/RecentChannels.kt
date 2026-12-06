package com.badboda.iptv.data

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import org.json.JSONArray

/** The last channels watched, newest first, per profile (for the "Recent channels" row). */
object RecentChannels {
    private const val MAX = 15

    /** Bumped on every change, so Home re-reads the list. */
    val version = mutableIntStateOf(0)

    private fun prefs(context: Context) =
        context.getSharedPreferences("recent_channels" + Profiles.suffix(), Context.MODE_PRIVATE)

    fun urls(context: Context): List<String> {
        val raw = prefs(context).getString("list", null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).map { arr.getString(it) }
    }

    fun add(context: Context, url: String) {
        if (url.isBlank()) return
        val list = (listOf(url) + urls(context).filter { it != url }).take(MAX)
        prefs(context).edit().putString("list", JSONArray(list).toString()).apply()
        version.intValue++
    }

    /** The recent channels that are in [live] (the current playlist), in order. */
    fun items(context: Context, live: List<Item>): List<Item> {
        val byUrl = live.associateBy { it.url }
        return urls(context).mapNotNull { byUrl[it] }
    }
}
