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
    private val keyFavorites = stringSetPreferencesKey("favorites")

    private fun decode(p: Preferences): List<Source> =
        p[keySources]?.let { runCatching { json.decodeFromString<List<Source>>(it) }.getOrNull() } ?: emptyList()

    private fun encode(list: List<Source>): String = json.encodeToString(list)

    val sources: Flow<List<Source>> = context.dataStore.data.map { decode(it) }
    val activeId: Flow<String?> = context.dataStore.data.map { it[keyActive] }
    val favorites: Flow<Set<String>> = context.dataStore.data.map { it[keyFavorites] ?: emptySet() }

    /** Saves (or updates) a playlist and makes it active; returns it with its stable id. */
    suspend fun save(source: Source): Source {
        val saved = source.copy(id = stableSourceId(source))
        val moved = mutableListOf<Pair<String, String>>()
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
        val moved = mutableListOf<Pair<String, String>>()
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

    /** Favorites are "sourceId|itemId": move them to the new id. Returns (old key, new key) pairs. */
    private fun renameFavorites(p: androidx.datastore.preferences.core.MutablePreferences, from: String, to: String): List<Pair<String, String>> {
        val favs = p[keyFavorites] ?: return emptyList()
        val pairs = favs.filter { it.startsWith("$from|") }.map { it to to + it.removePrefix(from) }
        if (pairs.isEmpty()) return emptyList()
        p[keyFavorites] = favs - pairs.map { it.first }.toSet() + pairs.map { it.second }
        return pairs
    }

    private fun pushMoved(moved: List<Pair<String, String>>) {
        moved.forEach { (old, new) ->
            CloudSync.favoriteChanged(old, false)
            CloudSync.favoriteChanged(new, true)
        }
    }

    // ---- used by CloudSync for changes made on another device (not sent back)

    suspend fun snapshotFavorites(): Set<String> = context.dataStore.data.first()[keyFavorites] ?: emptySet()

    suspend fun setFavoriteFromSync(key: String, on: Boolean) {
        context.dataStore.edit { p ->
            val current = p[keyFavorites] ?: emptySet()
            p[keyFavorites] = if (on) current + key else current - key
        }
    }

    suspend fun delete(id: String) {
        context.dataStore.edit { p ->
            val list = decode(p).filterNot { it.id == id }
            p[keySources] = encode(list)
            if (p[keyActive] == id) {
                val next = list.firstOrNull()?.id
                if (next != null) p[keyActive] = next else p.remove(keyActive)
            }
            p[keyFavorites] = (p[keyFavorites] ?: emptySet()).filterNot { it.startsWith("$id|") }.toSet()
        }
    }

    suspend fun setActive(id: String) {
        context.dataStore.edit { it[keyActive] = id }
    }

    suspend fun toggleFavorite(key: String) {
        var on = false
        context.dataStore.edit { p ->
            val current = p[keyFavorites] ?: emptySet()
            on = key !in current
            p[keyFavorites] = if (on) current + key else current - key
        }
        CloudSync.favoriteChanged(key, on)
    }
}
