package com.badboda.iptv.data

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf

/** How the favorites are listed, per profile, and when each one was added. */
object FavoriteOrder {
    enum class Mode { NEWEST, OLDEST, NAME, TYPE }

    val version = mutableIntStateOf(0)

    private fun prefs(context: Context, profile: String = Profiles.active.value) =
        context.getSharedPreferences("favorite_order" + Profiles.suffix(profile), Context.MODE_PRIVATE)

    fun mode(context: Context): Mode =
        runCatching { Mode.valueOf(prefs(context).getString("mode", null) ?: "") }.getOrDefault(Mode.NEWEST)

    fun setMode(context: Context, mode: Mode) {
        prefs(context).edit().putString("mode", mode.name).apply()
        version.intValue++
    }

    /** Remembers when a favorite was added (from this device or synced). */
    fun added(context: Context, profile: String, key: String, time: Long = System.currentTimeMillis()) {
        prefs(context, profile).edit().putLong("t:$key", time).apply()
    }

    fun sort(context: Context, sourceId: String, items: List<Item>): List<Item> {
        val p = prefs(context)
        fun t(i: Item) = p.getLong("t:" + favKey(sourceId, i), 0L)
        return when (mode(context)) {
            Mode.NEWEST -> items.sortedByDescending { t(it) }
            Mode.OLDEST -> items.sortedBy { t(it) }
            Mode.NAME -> items.sortedBy { it.name.lowercase() }
            Mode.TYPE -> items.sortedWith(compareBy<Item> { it.kind.ordinal }.thenBy { it.name.lowercase() })
        }
    }
}
