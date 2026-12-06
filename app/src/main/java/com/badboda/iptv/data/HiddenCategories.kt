package com.badboda.iptv.data

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf

/**
 * Categories a profile doesn't want to see (e.g. other countries' channels). Hidden ones disappear
 * from the section, Home rows and search. Keys are "LIVE|group", "MOVIE|group", "SERIES|group".
 */
object HiddenCategories {
    val version = mutableIntStateOf(0)

    private fun prefs(context: Context) =
        context.getSharedPreferences("hidden_categories" + Profiles.suffix(), Context.MODE_PRIVATE)

    private fun key(kind: ContentKind, group: String) = kind.name + "|" + group

    fun all(context: Context): Set<String> = prefs(context).getStringSet("set", emptySet()).orEmpty()

    fun isHidden(context: Context, kind: ContentKind, group: String) = key(kind, group) in all(context)

    fun setHidden(context: Context, kind: ContentKind, group: String, hidden: Boolean) {
        val now = all(context).toMutableSet()
        if (hidden) now += key(kind, group) else now -= key(kind, group)
        prefs(context).edit().putStringSet("set", now).apply()
        version.intValue++
    }

    fun unhideAll(context: Context) {
        prefs(context).edit().remove("set").apply()
        version.intValue++
    }

    /** The library without the hidden categories (the same object when nothing is hidden). */
    fun apply(context: Context, lib: Library?): Library? {
        lib ?: return null
        val hidden = all(context)
        if (hidden.isEmpty()) return lib
        fun List<Item>.keep() = filter { key(it.kind, it.group) !in hidden }
        return lib.copy(live = lib.live.keep(), movies = lib.movies.keep(), series = lib.series.keep())
    }

    /** "Movies · Action" for the settings list. */
    fun split(k: String): Pair<String, String> = k.substringBefore('|') to k.substringAfter('|')
}
