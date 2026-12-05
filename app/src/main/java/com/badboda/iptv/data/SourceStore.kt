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

    suspend fun save(source: Source) {
        context.dataStore.edit { p ->
            val list = decode(p).toMutableList()
            val i = list.indexOfFirst { it.id == source.id }
            if (i >= 0) list[i] = source else list.add(source)
            p[keySources] = encode(list)
            p[keyActive] = source.id
        }
        CloudSync.sourceSaved(source)
    }

    // ---- used by CloudSync for changes made on another device (not sent back)

    suspend fun snapshotSources(): List<Source> = decode(context.dataStore.data.first())
    suspend fun snapshotFavorites(): Set<String> = context.dataStore.data.first()[keyFavorites] ?: emptySet()

    suspend fun putFromSync(source: Source) {
        context.dataStore.edit { p ->
            val list = decode(p).toMutableList()
            val i = list.indexOfFirst { it.id == source.id }
            if (i >= 0) list[i] = source else list.add(source)
            p[keySources] = encode(list)
            if (p[keyActive] == null) p[keyActive] = source.id
        }
    }

    suspend fun deleteFromSync(id: String) {
        context.dataStore.edit { p ->
            val list = decode(p).filterNot { it.id == id }
            p[keySources] = encode(list)
            if (p[keyActive] == id) {
                val next = list.firstOrNull()?.id
                if (next != null) p[keyActive] = next else p.remove(keyActive)
            }
        }
    }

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
        CloudSync.sourceDeleted(id)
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
