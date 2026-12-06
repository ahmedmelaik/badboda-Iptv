package com.badboda.iptv.data

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.badboda.iptv.BadbodaApp
import com.badboda.iptv.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.security.MessageDigest

/**
 * Keeps profiles, their favorites and "continue watching" positions the same on every device
 * signed in to the same account (Firebase Auth + Firestore).
 *
 * Phones sign in with Google. A TV can do the same, or show a short code that's entered on a
 * signed-in phone (Settings → Link a TV): the TV then reads and writes that account's data.
 *
 * Subscriptions are not synced (their passwords stay on the device); each device adds its own,
 * and the same subscription gets the same id everywhere (stableSourceId), so favorites match.
 *
 * Data: users/{account}/fav/{hash} {k, on, t}, users/{account}/resume/{hash} {u, p, d, n, i, del, t}.
 * For each item the newest change wins.
 */
object CloudSync {

    data class State(
        val signedIn: Boolean = false,
        /** Shown in settings: e-mail / name, or empty for a linked TV. */
        val who: String = "",
        val linkedDevice: Boolean = false,
        val busy: Boolean = false,
        /** Code a TV is showing while it waits to be linked. */
        val pairingCode: String? = null,
        val error: String? = null,
    )

    val enabled: Boolean get() = BuildConfig.SYNC_ENABLED

    val state = mutableStateOf(State())

    /** Bumped when "continue watching" changed from another device, so lists reload. */
    val resumeVersion = mutableIntStateOf(0)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var app: Context
    private val listeners = mutableListOf<ListenerRegistration>()
    private var pairingListener: ListenerRegistration? = null

    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()
    private fun prefs() = app.getSharedPreferences("sync", Context.MODE_PRIVATE)

    /** The account whose data this device uses (its own uid, or the phone's for a linked TV). */
    private val account: String? get() = if (!::app.isInitialized) null else prefs().getString("account", null)

    fun init(context: Context) {
        app = context.applicationContext
        if (!enabled) return
        runCatching {
            val user = auth.currentUser
            val acc = account
            if (user != null && acc != null) {
                updateSignedIn()
                startListening(acc)
            }
        }
    }

    private fun updateSignedIn() {
        val user = auth.currentUser
        val linked = prefs().getBoolean("linked", false)
        state.value = state.value.copy(
            signedIn = user != null && account != null,
            who = if (linked) "" else (user?.email ?: user?.displayName ?: ""),
            linkedDevice = linked,
            busy = false,
            pairingCode = null,
            error = null,
        )
    }

    // ------------------------------------------------------------ sign in / out

    private fun webClientId(): String? {
        val id = app.resources.getIdentifier("default_web_client_id", "string", app.packageName)
        return if (id != 0) app.getString(id) else null
    }

    suspend fun signInWithGoogle(activity: Activity) {
        if (!enabled) return
        state.value = state.value.copy(busy = true, error = null)
        try {
            val clientId = webClientId() ?: error("Google sign-in isn't set up in Firebase")
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
                .build()
            val result = CredentialManager.create(activity).getCredential(activity, request)
            val cred = result.credential
            if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                error("Unexpected credential")
            }
            val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
            val user = auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await().user
                ?: error("Sign-in failed")
            prefs().edit().putString("account", user.uid).putBoolean("linked", false).apply()
            stopPairing()
            updateSignedIn()
            startListening(user.uid)
        } catch (e: Exception) {
            val cancelled = e.javaClass.simpleName.contains("Cancellation")
            state.value = state.value.copy(busy = false, error = if (cancelled) null else (e.message ?: e.javaClass.simpleName))
        }
    }

    fun signOut() {
        if (!enabled) return
        stopListening()
        stopPairing()
        runCatching { auth.signOut() }
        prefs().edit().clear().apply()
        state.value = State()
    }

    // ------------------------------------------------------------ TV linking

    private val codeChars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    /** TV: shows a code and waits until a signed-in phone enters it. */
    fun startPairing() {
        if (!enabled) return
        state.value = state.value.copy(busy = true, error = null)
        scope.launch {
            try {
                val user = auth.currentUser ?: auth.signInAnonymously().await().user ?: error("Sign-in failed")
                val code = (1..6).map { codeChars.random() }.joinToString("")
                val ref = db.collection("pairing").document(code)
                ref.set(mapOf("tv" to user.uid, "t" to FieldValue.serverTimestamp())).await()
                state.value = state.value.copy(busy = false, pairingCode = code)
                pairingListener?.remove()
                pairingListener = ref.addSnapshotListener { snap, _ ->
                    val acc = snap?.getString("account") ?: return@addSnapshotListener
                    prefs().edit().putString("account", acc).putBoolean("linked", true).apply()
                    stopPairing()
                    // Subscriptions sent by the phone: decrypt, save, then the copy is deleted.
                    snap.getString("src")?.let { enc ->
                        scope.launch {
                            runCatching {
                                val list = json.decodeFromString<List<Source>>(decrypt(enc, linkKey(code, user.uid)))
                                // Saved last = active: the phone's active subscription.
                                list.reversed().forEach { store.save(it) }
                            }
                        }
                    }
                    runCatching { ref.delete() }
                    updateSignedIn()
                    startListening(acc)
                }
            } catch (e: Exception) {
                state.value = state.value.copy(busy = false, error = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun stopPairing() {
        pairingListener?.remove()
        pairingListener = null
        if (state.value.pairingCode != null) state.value = state.value.copy(pairingCode = null)
    }

    /**
     * Phone: links the TV showing [code] to this account. Returns false if the code is unknown.
     * With [sendSources], this phone's subscriptions go along once, encrypted with a key made from
     * the code (which only the TV and this phone know); the TV deletes them as soon as it has read them.
     */
    suspend fun linkDevice(code: String, sendSources: Boolean = true): Boolean {
        val acc = account ?: return false
        if (state.value.linkedDevice) return false
        val clean = code.trim().uppercase()
        val ref = db.collection("pairing").document(clean)
        val snap = ref.get().await()
        val tv = snap.getString("tv") ?: return false
        db.collection("users").document(acc).collection("devices").document(tv)
            .set(mapOf("t" to FieldValue.serverTimestamp())).await()
        val update = mutableMapOf<String, Any>("account" to acc)
        if (sendSources) {
            val activeId = store.activeId.first()
            val list = store.snapshotSources()
                .filter { it.id != "demo" && !it.url.startsWith("content://") && !it.url.startsWith("asset://") }
                .sortedBy { if (it.id == activeId) 0 else 1 }
            if (list.isNotEmpty()) update["src"] = encrypt(json.encodeToString(list), linkKey(clean, tv))
        }
        ref.update(update).await()
        return true
    }

    private fun linkKey(code: String, tv: String) = javax.crypto.spec.SecretKeySpec(
        MessageDigest.getInstance("SHA-256").digest("badboda-link|$code|$tv".toByteArray()), "AES",
    )

    private fun encrypt(text: String, key: javax.crypto.SecretKey): String {
        val iv = ByteArray(12).also { java.security.SecureRandom().nextBytes(it) }
        val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        c.init(javax.crypto.Cipher.ENCRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
        return android.util.Base64.encodeToString(iv + c.doFinal(text.toByteArray()), android.util.Base64.NO_WRAP)
    }

    private fun decrypt(data: String, key: javax.crypto.SecretKey): String {
        val raw = android.util.Base64.decode(data, android.util.Base64.NO_WRAP)
        val c = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        c.init(javax.crypto.Cipher.DECRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, raw.copyOfRange(0, 12)))
        return String(c.doFinal(raw.copyOfRange(12, raw.size)))
    }

    // ------------------------------------------------------------ listening

    private fun stopListening() {
        listeners.forEach { it.remove() }
        listeners.clear()
    }

    private fun col(acc: String, name: String) = db.collection("users").document(acc).collection(name)

    private fun startListening(acc: String) {
        stopListening()
        // Subscriptions (with their passwords) aren't synced any more: remove copies older versions uploaded.
        col(acc, "src").get().addOnSuccessListener { snap -> snap.documents.forEach { it.reference.delete() } }
        listeners += col(acc, "profiles").addSnapshotListener { snap, _ ->
            snap ?: return@addSnapshotListener
            val first = !prefs().getBoolean("seen_profiles", false)
            scope.launch { applyProfiles(acc, snap.documents, first) }
        }
        listeners += col(acc, "fav").addSnapshotListener { snap, _ ->
            snap ?: return@addSnapshotListener
            val first = !prefs().getBoolean("seen_fav", false)
            scope.launch { applyFavorites(acc, snap.documents, first) }
        }
        listeners += col(acc, "watched").addSnapshotListener { snap, _ ->
            snap ?: return@addSnapshotListener
            val first = !prefs().getBoolean("seen_watched", false)
            scope.launch { applyWatched(acc, snap.documents, first) }
        }
        listeners += col(acc, "resume").addSnapshotListener { snap, _ ->
            snap ?: return@addSnapshotListener
            val first = !prefs().getBoolean("seen_resume", false)
            scope.launch { applyResume(acc, snap.documents, first) }
        }
    }

    // Local change times, so the newest change wins.
    private fun localTime(key: String) = prefs().getLong(key, 0L)
    private fun setLocalTime(key: String, t: Long) = prefs().edit().putLong(key, t).apply()

    private fun hash(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(24)

    // The main profile keeps the ids used before profiles existed.
    private fun docId(profile: String, key: String) = if (profile == Profiles.MAIN) hash(key) else hash("$profile|$key")
    private fun favTimeKey(profile: String, key: String) =
        if (profile == Profiles.MAIN) "fav:$key" else "fav:$profile:$key"
    private fun profileOf(d: DocumentSnapshot) = d.getString("pf") ?: Profiles.MAIN

    private val store get() = (app as BadbodaApp).store
    private val json get() = (app as BadbodaApp).json

    private suspend fun applyProfiles(acc: String, docs: List<DocumentSnapshot>, first: Boolean) {
        val remoteIds = mutableSetOf<String>()
        for (d in docs) {
            val id = d.id
            remoteIds += id
            val t = d.getLong("t") ?: 0L
            val deleted = d.getBoolean("del") == true
            val p = if (deleted) null else Profile(
                id = id,
                name = d.getString("n").orEmpty(),
                color = (d.getLong("c") ?: 0L).toInt(),
                pinHash = d.getString("h"),
                salt = d.getString("s"),
                time = t,
            )
            val existed = Profiles.all.value.any { it.id == id }
            Profiles.applyFromSync(p, id, t, deleted)
            if (deleted && existed) store.clearFavorites(id)
        }
        if (first) {
            Profiles.all.value.filter { it.id !in remoteIds }.forEach { pushProfile(acc, it.copy(time = it.time.coerceAtLeast(1L))) }
            prefs().edit().putBoolean("seen_profiles", true).apply()
        }
    }

    private suspend fun applyFavorites(acc: String, docs: List<DocumentSnapshot>, first: Boolean) {
        val remote = mutableSetOf<Pair<String, String>>()
        for (d in docs) {
            val key = d.getString("k") ?: continue
            val profile = profileOf(d)
            remote += profile to key
            val t = d.getLong("t") ?: 0L
            if (t <= localTime(favTimeKey(profile, key))) continue
            setLocalTime(favTimeKey(profile, key), t)
            store.setFavoriteFromSync(profile, key, d.getBoolean("on") == true)
        }
        if (first) {
            for (p in Profiles.all.value) {
                store.snapshotFavorites(p.id).filter { (p.id to it) !in remote }.forEach {
                    pushFavorite(acc, p.id, it, true, localTime(favTimeKey(p.id, it)).coerceAtLeast(1L))
                }
            }
            prefs().edit().putBoolean("seen_fav", true).apply()
        }
    }

    private fun applyWatched(acc: String, docs: List<DocumentSnapshot>, first: Boolean) {
        val remote = mutableSetOf<Pair<String, String>>()
        for (d in docs) {
            val url = d.getString("u") ?: continue
            val profile = profileOf(d)
            remote += profile to url
            val t = d.getLong("t") ?: 0L
            if (t <= Watched.time(app, profile, url)) continue
            Watched.applyFromSync(app, profile, url, d.getBoolean("on") == true, t)
        }
        if (first) {
            for (p in Profiles.all.value) {
                Watched.allWithTimes(app, p.id).filter { (p.id to it.key) !in remote }.forEach { (url, t) ->
                    col(acc, "watched").document(docId(p.id, url))
                        .set(mapOf("u" to url, "pf" to p.id, "on" to (t > 0), "t" to kotlin.math.abs(t)))
                }
            }
            prefs().edit().putBoolean("seen_watched", true).apply()
        }
    }

    fun watchedChanged(profile: String, url: String, on: Boolean, t: Long) = local { acc ->
        col(acc, "watched").document(docId(profile, url)).set(mapOf("u" to url, "pf" to profile, "on" to on, "t" to t))
    }

    private fun applyResume(acc: String, docs: List<DocumentSnapshot>, first: Boolean) {
        val remote = mutableSetOf<Pair<String, String>>()
        var changed = false
        for (d in docs) {
            val url = d.getString("u") ?: continue
            val profile = profileOf(d)
            remote += profile to url
            val t = d.getLong("t") ?: 0L
            if (t <= ResumeStore.time(app, url, profile)) continue
            changed = true
            if (d.getBoolean("del") == true) {
                ResumeStore.removeFromSync(app, profile, url, t)
            } else {
                ResumeStore.putFromSync(
                    app,
                    profile = profile,
                    url = url,
                    position = d.getLong("p") ?: 0L,
                    duration = d.getLong("d") ?: 0L,
                    title = d.getString("n").orEmpty(),
                    image = d.getString("i"),
                    time = t,
                )
            }
        }
        if (first) {
            for (p in Profiles.all.value) {
                ResumeStore.all(app, p.id).filter { (p.id to it.url) !in remote }.forEach { pushResume(acc, p.id, it) }
            }
            prefs().edit().putBoolean("seen_resume", true).apply()
        }
        if (changed) resumeVersion.intValue++
    }

    // ------------------------------------------------------------ local changes → cloud

    private fun pushProfile(acc: String, p: Profile) {
        col(acc, "profiles").document(p.id).set(
            mapOf("n" to p.name, "c" to p.color, "h" to p.pinHash, "s" to p.salt, "del" to false, "t" to p.time),
        )
    }

    private fun pushFavorite(acc: String, profile: String, key: String, on: Boolean, t: Long) {
        col(acc, "fav").document(docId(profile, key)).set(mapOf("k" to key, "pf" to profile, "on" to on, "t" to t))
    }

    private fun pushResume(acc: String, profile: String, e: ResumeEntry) {
        col(acc, "resume").document(docId(profile, e.url)).set(
            mapOf(
                "u" to e.url, "pf" to profile, "p" to e.position, "d" to e.duration, "n" to e.title,
                "i" to e.image, "del" to false, "t" to e.time,
            ),
        )
    }

    fun profileChanged(p: Profile) = local { acc -> pushProfile(acc, p) }

    /** A profile was deleted here: forget its favorites, and remove it (and its data) from the account. */
    fun profileDeleted(id: String) {
        if (::app.isInitialized) scope.launch { runCatching { store.clearFavorites(id) } }
        local { acc ->
            col(acc, "profiles").document(id).set(mapOf("del" to true, "t" to System.currentTimeMillis()))
            for (name in listOf("fav", "resume", "watched")) {
                col(acc, name).whereEqualTo("pf", id).get()
                    .addOnSuccessListener { snap -> snap.documents.forEach { it.reference.delete() } }
            }
        }
    }

    fun favoriteChanged(profile: String, key: String, on: Boolean) = local { acc ->
        val t = System.currentTimeMillis()
        setLocalTime(favTimeKey(profile, key), t)
        pushFavorite(acc, profile, key, on, t)
    }

    fun resumeSaved(profile: String, e: ResumeEntry) = local { acc -> pushResume(acc, profile, e) }

    fun resumeRemoved(profile: String, url: String, t: Long) = local { acc ->
        col(acc, "resume").document(docId(profile, url)).set(mapOf("u" to url, "pf" to profile, "del" to true, "t" to t))
    }

    private fun local(block: (String) -> Unit) {
        if (!enabled || !::app.isInitialized) return
        val acc = account ?: return
        if (auth.currentUser == null) return
        runCatching { block(acc) }
    }
}
