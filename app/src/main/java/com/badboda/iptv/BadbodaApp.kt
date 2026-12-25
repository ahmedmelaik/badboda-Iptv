package com.badboda.iptv

import android.app.Application
import com.badboda.iptv.ui.isTv
import com.badboda.iptv.data.Repository
import com.badboda.iptv.data.SourceStore
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class BadbodaApp : Application(), coil.ImageLoaderFactory {
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(com.badboda.iptv.data.AppLanguage.wrap(base))
    }

    private fun reportContext() = runCatching {
        com.badboda.iptv.data.CrashReports.setContext(
            tv = packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK),
            language = com.badboda.iptv.data.AppLanguage.current(this),
        )
    }


    /**
     * Posters and logos. On TVs (weak CPUs, little memory): 16-bit bitmaps (half the memory),
     * and at most two images decoded at a time so scrolling keeps the CPU for the UI.
     */
    override fun newImageLoader(): coil.ImageLoader {
        val tv = isTv()
        return coil.ImageLoader.Builder(this)
            .crossfade(false)
            .allowRgb565(tv)
            .respectCacheHeaders(false)
            .memoryCache {
                coil.memory.MemoryCache.Builder(this).maxSizePercent(if (tv) 0.20 else 0.25).build()
            }
            .diskCache {
                coil.disk.DiskCache.Builder()
                    .directory(cacheDir.resolve("images"))
                    .maxSizeBytes(150L * 1024 * 1024)
                    .build()
            }
            .apply {
                if (tv) {
                    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
                    decoderDispatcher(kotlinx.coroutines.Dispatchers.Default.limitedParallelism(2))
                }
            }
            .build()
    }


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
        reportContext()
        com.badboda.iptv.data.AppPrefs.load(this)
        com.badboda.iptv.data.Profiles.init(this, getString(R.string.profile_main))
        runCatching { com.badboda.iptv.data.CloudSync.init(this) }
        // Playlists from older versions get their stable ids before anything reads them.
        // That check reads the saved playlists from disk while the app starts, so it runs only
        // until it has once found every id stable (new playlists get stable ids when added).
        val flags = getSharedPreferences("startup", MODE_PRIVATE)
        if (!flags.getBoolean("ids_migrated", false)) {
            kotlinx.coroutines.runBlocking {
                runCatching { store.migrateIds() }.onSuccess { flags.edit().putBoolean("ids_migrated", true).apply() }
            }
        }
        // Carry on with downloads that were waiting or running when the app was closed.
        runCatching { com.badboda.iptv.data.Downloads.resumeQueue(this) }
    }
}
