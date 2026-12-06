package com.badboda.iptv.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "badboda")

/** Saved playlists, the active one, and favorites. */
class SourceStore(private val context: Context, private val json: Json) {

    private val keySources = stringPreferencesKey("sources")
    private val keyActive = stringPreferencesKey("active_source")
    /** Each profile has its own favorites ("favorites" for the main profile, as before). */
    private fun favKeyFor(profile: String) =
        stringSetPreferencesKey(if (profile == Profiles.MAIN) "favorites" else "favorites_$profile")

    private fun allFavKeys(p: Preferences) =
        p.asMap().keys.filter { it.name == "favorites" || it.name.startsWith("favorites_") }
            .map { stringSetPreferencesKey(it.name) }

    private fun profileOf(keyName: String) = if (keyName == "favorites") Profiles.MAIN else keyName.removePrefix("favorites_")

    private fun decode(p: Preferences): List<Source> =
        p[keySources]?.let { runCatching { json.decodeFromString<List<Source>>(it) }.getOrNull() } ?: emptyList()

    private fun encode(list: List<Source>): String = json.encodeToString(list)

    val sources: Flow<List<Source>> = context.dataStore.data.map { decode(it) }
    val activeId: Flow<String?> = context.dataStore.data.map { it[keyActive] }
    val favorites: Flow<Set<String>> =
        kotlinx.coroutines.flow.combine(context.dataStore.data, Profiles.active) { p, profile -> p[favKeyFor(profile)] ?: emptySet() }

    /** Saves (or updates) a playlist and makes it active; returns it with its stable id. */
    suspend fun save(source: Source): Source {
        val saved = source.copy(id = stableSourceId(source))
        val moved = mutableListOf<Triple<String, String, String>>()
        context.dataStore.edit { p ->
            val list = decode(p).filterNot { it.id == source.id || it.id == saved.id }.toMutableList()
            val i = decode(p).indexOfFirst { it.id == source.id || it.id == saved.id }
            if (i >= 0 && i <= list.size) list.add(i, saved) else list.add(saved)
            p[keySources] = encode(list)
            p[keyActive] = saved.id
            if (source.id != saved.id) moved += renameFavorites(p, source.id, saved.id)
        }
        pushMoved(moved)
        return saved
    }

    /** Older versions gave playlists random ids; switch them to stable ones (once). */
    suspend fun migrateIds() {
        val moved = mutableListOf<Triple<String, String, String>>()
        context.dataStore.edit { p ->
            val list = decode(p)
            if (list.all { it.id == stableSourceId(it) }) return@edit
            val updated = list.map { s ->
                val id = stableSourceId(s)
                if (id != s.id) {
                    moved += renameFavorites(p, s.id, id)
                    if (p[keyActive] == s.id) p[keyActive] = id
                }
                s.copy(id = id)
            }.distinctBy { it.id }
            p[keySources] = encode(updated)
        }
        pushMoved(moved)
    }

    /** Favorites are "sourceId|itemId": move them to the new id, in every profile. Returns (profile, old, new). */
    private fun renameFavorites(
        p: androidx.datastore.preferences.core.MutablePreferences,
        from: String,
        to: String,
    ): List<Triple<String, String, String>> {
        val out = mutableListOf<Triple<String, String, String>>()
        for (key in allFavKeys(p)) {
            val favs = p[key] ?: continue
            val pairs = favs.filter { it.startsWith("$from|") }.map { it to to + it.removePrefix(from) }
            if (pairs.isEmpty()) continue
            p[key] = favs - pairs.map { it.first }.toSet() + pairs.map { it.second }
            val profile = profileOf(key.name)
            pairs.forEach { (old, new) -> out += Triple(profile, old, new) }
        }
        return out
    }

    private fun pushMoved(moved: List<Triple<String, String, String>>) {
        moved.forEach { (profile, old, new) ->
            CloudSync.favoriteChanged(profile, old, false)
            CloudSync.favoriteChanged(profile, new, true)
        }
    }

    suspend fun snapshotSources(): List<Source> = decode(context.dataStore.data.first())

    suspend fun snapshotFavorites(profile: String): Set<String> = context.dataStore.data.first()[favKeyFor(profile)] ?: emptySet()

    suspend fun setFavoriteFromSync(profile: String, key: String, on: Boolean) {
        context.dataStore.edit { p ->
            val current = p[favKeyFor(profile)] ?: emptySet()
            p[favKeyFor(profile)] = if (on) current + key else current - key
        }
        if (on) FavoriteOrder.added(context, profile, key)
    }

    /** A deleted profile: forget its favorites. */
    suspend fun clearFavorites(profile: String) {
        if (profile == Profiles.MAIN) return
        context.dataStore.edit { it.remove(favKeyFor(profile)) }
    }

    suspend fun delete(id: String) {
        context.dataStore.edit { p ->
            val list = decode(p).filterNot { it.id == id }
            p[keySources] = encode(list)
            if (p[keyActive] == id) {
                val next = list.firstOrNull()?.id
                if (next != null) p[keyActive] = next else p.remove(keyActive)
            }
            for (key in allFavKeys(p)) {
                p[key] = (p[key] ?: emptySet()).filterNot { it.startsWith("$id|") }.toSet()
            }
        }
    }

    suspend fun setActive(id: String) {
        context.dataStore.edit { it[keyActive] = id }
    }

    suspend fun toggleFavorite(key: String) {
        var on = false
        val profile = Profiles.active.value
        context.dataStore.edit { p ->
            val current = p[favKeyFor(profile)] ?: emptySet()
            on = key !in current
            p[favKeyFor(profile)] = if (on) current + key else current - key
        }
        if (on) FavoriteOrder.added(context, profile, key)
        CloudSync.favoriteChanged(profile, key, on)
    }
}
