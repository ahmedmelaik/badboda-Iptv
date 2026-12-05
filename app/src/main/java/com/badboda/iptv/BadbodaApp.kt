package com.badboda.iptv

import android.app.Application
import com.badboda.iptv.data.Repository
import com.badboda.iptv.data.SourceStore
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class BadbodaApp : Application() {

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    val store: SourceStore by lazy { SourceStore(this, json) }
    val repo: Repository by lazy { Repository(this, http, json) }
    val updater: com.badboda.iptv.data.Updater by lazy { com.badboda.iptv.data.Updater(this, http, json) }

    override fun onCreate() {
        super.onCreate()
        com.badboda.iptv.data.AppPrefs.load(this)
        com.badboda.iptv.data.Profiles.init(this, getString(R.string.profile_main))
        runCatching { com.badboda.iptv.data.CloudSync.init(this) }
        // Playlists from older versions get their stable ids before anything reads them.
        kotlinx.coroutines.runBlocking { runCatching { store.migrateIds() } }
        // Carry on with downloads that were waiting or running when the app was closed.
        runCatching { com.badboda.iptv.data.Downloads.resumeQueue(this) }
    }
}
