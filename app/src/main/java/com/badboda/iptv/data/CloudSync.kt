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
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.security.MessageDigest

/**
 * Keeps favorites, "continue watching" positions and subscriptions the same on every device
 * signed in to the same account (Firebase Auth + Firestore).
 *
 * Phones sign in with Google. A TV can do the same, or show a short code that's entered on a
 * signed-in phone (Settings → Link a TV): the TV then reads and writes that account's data.
 *
 * Data: users/{account}/fav/{hash} {k, on, t}, users/{account}/src/{id} {j, del, t},
 * users/{account}/resume/{hash} {u, p, d, n, i, del, t}. For each item the newest change wins.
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

    /** Phone: links the TV showing [code] to this account. Returns false if the code is unknown. */
    suspend fun linkDevice(code: String): Boolean {
        val acc = account ?: return false
        if (state.value.linkedDevice) return false
        val ref = db.collection("pairing").document(code.trim().uppercase())
        val snap = ref.get().await()
        val tv = snap.getString("tv") ?: return false
        db.collection("users").document(acc).collection("devices").document(tv)
            .set(mapOf("t" to FieldValue.serverTimestamp())).await()
        ref.update("account", acc).await()
        return true
    }

    // ------------------------------------------------------------ listening

    private fun stopListening() {
        listeners.forEach { it.remove() }
        listeners.clear()
    }

    private fun col(acc: String, name: String) = db.collection("users").document(acc).collection(name)

    private fun startListening(acc: String) {
        stopListening()
        listeners += col(acc, "src").addSnapshotListener { snap, _ ->
            snap ?: return@addSnapshotListener
            val first = !prefs().getBoolean("seen_src", false)
            scope.launch { applySources(acc, snap.documents, first) }
        }
        listeners += col(acc, "fav").addSnapshotListener { snap, _ ->
            snap ?: return@addSnapshotListener
            val first = !prefs().getBoolean("seen_fav", false)
            scope.launch { applyFavorites(acc, snap.documents, first) }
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

    private val store get() = (app as BadbodaApp).store
    private val json get() = (app as BadbodaApp).json

    private suspend fun applySources(acc: String, docs: List<DocumentSnapshot>, first: Boolean) {
        val local = store.snapshotSources()
        val remoteIds = mutableSetOf<String>()
        for (d in docs) {
            val id = d.id
            remoteIds += id
            val t = d.getLong("t") ?: 0L
            if (t <= localTime("src:$id")) continue
            setLocalTime("src:$id", t)
            if (d.getBoolean("del") == true) {
                store.deleteFromSync(id)
            } else {
                val source = d.getString("j")?.let { runCatching { json.decodeFromString<Source>(it) }.getOrNull() } ?: continue
                store.putFromSync(source)
            }
        }
        if (first) {
            // First sync on this device: upload what's only here.
            local.filter { it.id !in remoteIds }.forEach { pushSource(acc, it, localTime("src:${it.id}").coerceAtLeast(1L)) }
            prefs().edit().putBoolean("seen_src", true).apply()
        }
    }

    private suspend fun applyFavorites(acc: String, docs: List<DocumentSnapshot>, first: Boolean) {
        val local = store.snapshotFavorites()
        val remoteKeys = mutableSetOf<String>()
        for (d in docs) {
            val key = d.getString("k") ?: continue
            remoteKeys += key
            val t = d.getLong("t") ?: 0L
            if (t <= localTime("fav:$key")) continue
            setLocalTime("fav:$key", t)
            store.setFavoriteFromSync(key, d.getBoolean("on") == true)
        }
        if (first) {
            local.filter { it !in remoteKeys }.forEach { pushFavorite(acc, it, true, localTime("fav:$it").coerceAtLeast(1L)) }
            prefs().edit().putBoolean("seen_fav", true).apply()
        }
    }

    private fun applyResume(acc: String, docs: List<DocumentSnapshot>, first: Boolean) {
        val remoteUrls = mutableSetOf<String>()
        var changed = false
        for (d in docs) {
            val url = d.getString("u") ?: continue
            remoteUrls += url
            val t = d.getLong("t") ?: 0L
            if (t <= ResumeStore.time(app, url)) continue
            changed = true
            if (d.getBoolean("del") == true) {
                ResumeStore.removeFromSync(app, url, t)
            } else {
                ResumeStore.putFromSync(
                    app,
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
            ResumeStore.all(app).filter { it.url !in remoteUrls }.forEach { pushResume(acc, it) }
            prefs().edit().putBoolean("seen_resume", true).apply()
        }
        if (changed) resumeVersion.intValue++
    }

    // ------------------------------------------------------------ local changes → cloud

    private fun pushSource(acc: String, s: Source, t: Long) {
        col(acc, "src").document(s.id).set(mapOf("j" to json.encodeToString(s), "del" to false, "t" to t), SetOptions.merge())
    }

    private fun pushFavorite(acc: String, key: String, on: Boolean, t: Long) {
        col(acc, "fav").document(hash(key)).set(mapOf("k" to key, "on" to on, "t" to t))
    }

    private fun pushResume(acc: String, e: ResumeEntry) {
        col(acc, "resume").document(hash(e.url)).set(
            mapOf(
                "u" to e.url, "p" to e.position, "d" to e.duration, "n" to e.title,
                "i" to e.image, "del" to false, "t" to e.time,
            ),
        )
    }

    fun sourceSaved(s: Source) = local { acc ->
        val t = System.currentTimeMillis()
        setLocalTime("src:${s.id}", t)
        pushSource(acc, s, t)
    }

    fun sourceDeleted(id: String) = local { acc ->
        val t = System.currentTimeMillis()
        setLocalTime("src:$id", t)
        col(acc, "src").document(id).set(mapOf("del" to true, "j" to null, "t" to t))
    }

    fun favoriteChanged(key: String, on: Boolean) = local { acc ->
        val t = System.currentTimeMillis()
        setLocalTime("fav:$key", t)
        pushFavorite(acc, key, on, t)
    }

    fun resumeSaved(e: ResumeEntry) = local { acc -> pushResume(acc, e) }

    fun resumeRemoved(url: String, t: Long) = local { acc ->
        col(acc, "resume").document(hash(url)).set(mapOf("u" to url, "del" to true, "t" to t))
    }

    private inline fun local(block: (String) -> Unit) {
        if (!enabled || !::app.isInitialized) return
        val acc = account ?: return
        if (auth.currentUser == null) return
        runCatching { block(acc) }
    }
}
