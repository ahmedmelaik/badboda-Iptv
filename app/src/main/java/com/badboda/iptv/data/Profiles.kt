package com.badboda.iptv.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

/** One person watching: their own favorites and "continue watching", optionally behind a PIN. */
data class Profile(
    val id: String,
    val name: String,
    /** Index into the avatar colours. */
    val color: Int,
    /** SHA-256 of salt + PIN, or null when the profile has no PIN. */
    val pinHash: String? = null,
    val salt: String? = null,
    /** Last change (for sync: the newest wins). */
    val time: Long = 0L,
) {
    val locked: Boolean get() = pinHash != null
}

/**
 * Profiles on this device (and, when signed in, on the account: see [CloudSync]).
 * The first profile, "main", holds what was saved before profiles existed.
 * Which profile is in use is per device and isn't synced.
 */
object Profiles {
    const val MAIN = "main"
    const val COLORS = 8

    private lateinit var app: Context
    private fun prefs() = app.getSharedPreferences("profiles", Context.MODE_PRIVATE)

    private val _all = MutableStateFlow<List<Profile>>(emptyList())
    val all: StateFlow<List<Profile>> = _all

    private val _active = MutableStateFlow(MAIN)
    val active: StateFlow<String> = _active

    /** True while "Who's watching?" should be shown. */
    val pickerOpen = mutableStateOf(false)

    /** Opened from Home / Settings (can be closed), rather than required at start. */
    val pickerCanClose = mutableStateOf(false)
    val pickerManage = mutableStateOf(false)

    fun openPicker(manage: Boolean = false) {
        pickerCanClose.value = true
        pickerManage.value = manage
        pickerOpen.value = true
    }

    fun closePicker() {
        pickerOpen.value = false
    }

    fun init(context: Context, defaultName: String) {
        app = context.applicationContext
        val list = read()
        _all.value = list.ifEmpty {
            listOf(Profile(MAIN, defaultName, 0)).also { write(it) }
        }
        val saved = prefs().getString("active", MAIN) ?: MAIN
        _active.value = if (_all.value.any { it.id == saved }) saved else _all.value.first().id
        // Ask who's watching at start when there's a choice, or when the profile is locked.
        pickerOpen.value = _all.value.size > 1 || current().locked
    }

    fun current(): Profile = _all.value.firstOrNull { it.id == _active.value } ?: _all.value.first()

    /** Suffix for this profile's own preference files ("" for the main profile, so old data stays). */
    fun suffix(id: String = _active.value): String = if (id == MAIN) "" else "_$id"

    fun select(id: String) {
        if (_all.value.none { it.id == id }) return
        _active.value = id
        prefs().edit().putString("active", id).apply()
        pickerOpen.value = false
        pickerCanClose.value = false
    }

    fun create(name: String, color: Int, pin: String?): Profile {
        val id = "p" + java.util.UUID.randomUUID().toString().replace("-", "").take(10)
        val p = withPin(Profile(id, name.trim().ifBlank { "?" }, color, time = now()), pin)
        update(_all.value + p)
        CloudSync.profileChanged(p)
        return p
    }

    fun edit(id: String, name: String, color: Int) {
        val list = _all.value.map {
            if (it.id == id) it.copy(name = name.trim().ifBlank { it.name }, color = color, time = now()) else it
        }
        update(list)
        list.firstOrNull { it.id == id }?.let { CloudSync.profileChanged(it) }
    }

    /** Sets a new PIN, or removes it when [pin] is null. */
    fun setPin(id: String, pin: String?) {
        val list = _all.value.map { if (it.id == id) withPin(it.copy(time = now()), pin) else it }
        update(list)
        list.firstOrNull { it.id == id }?.let { CloudSync.profileChanged(it) }
    }

    fun checkPin(p: Profile, pin: String): Boolean = p.pinHash == null || p.pinHash == hash(p.salt.orEmpty(), pin)

    fun delete(context: Context, id: String) {
        if (id == MAIN || _all.value.size <= 1) return
        update(_all.value.filterNot { it.id == id })
        if (_active.value == id) select(MAIN)
        ResumeStore.clearProfile(context, id)
        Watched.clearProfile(context, id)
        CloudSync.profileDeleted(id)
    }

    // ---------------------------------------------------------------- sync

    internal fun applyFromSync(p: Profile?, id: String, time: Long, deleted: Boolean) {
        val local = _all.value.firstOrNull { it.id == id }
        if (local != null && local.time >= time) return
        val list = when {
            deleted -> if (id == MAIN) _all.value else _all.value.filterNot { it.id == id }
            p == null -> return
            local == null -> _all.value + p
            else -> _all.value.map { if (it.id == id) p else it }
        }
        update(list)
        if (deleted && _active.value == id) {
            _active.value = MAIN
            prefs().edit().putString("active", MAIN).apply()
            pickerCanClose.value = false
            pickerOpen.value = true
        }
        if (deleted) ResumeStore.clearProfile(app, id)
    }

    // ---------------------------------------------------------------- storage

    private fun update(list: List<Profile>) {
        // Main first, then in the order they were made.
        val sorted = list.sortedWith(compareBy<Profile> { it.id != MAIN })
        _all.value = sorted
        write(sorted)
    }

    private fun now() = System.currentTimeMillis()

    private fun withPin(p: Profile, pin: String?): Profile {
        if (pin.isNullOrEmpty()) return p.copy(pinHash = null, salt = null)
        val salt = ByteArray(8).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
        return p.copy(pinHash = hash(salt, pin), salt = salt)
    }

    private fun hash(salt: String, pin: String): String =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }

    internal fun toJson(p: Profile): JSONObject = JSONObject()
        .put("id", p.id).put("n", p.name).put("c", p.color).put("t", p.time)
        .apply { if (p.pinHash != null) put("h", p.pinHash).put("s", p.salt) }

    internal fun fromJson(o: JSONObject): Profile = Profile(
        id = o.getString("id"),
        name = o.optString("n"),
        color = o.optInt("c"),
        pinHash = o.optString("h").takeIf { it.isNotBlank() },
        salt = o.optString("s").takeIf { it.isNotBlank() },
        time = o.optLong("t"),
    )

    private fun read(): List<Profile> {
        val raw = prefs().getString("list", null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i -> runCatching { fromJson(arr.getJSONObject(i)) }.getOrNull() }
    }

    private fun write(list: List<Profile>) {
        val arr = JSONArray()
        list.forEach { arr.put(toJson(it)) }
        prefs().edit().putString("list", arr.toString()).apply()
    }
}
