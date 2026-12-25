plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Sync between devices (Firebase) is built in only when app/google-services.json exists
// (GitHub secret GOOGLE_SERVICES_JSON); without it the app builds and works without sync.
val syncEnabled = file("google-services.json").exists()
if (syncEnabled) {
    apply(plugin = "com.google.gms.google-services")
    // Crash reports (Firebase Crashlytics), with the R8 mapping uploaded so stack traces are readable.
    apply(plugin = "com.google.firebase.crashlytics")
}

// Release signing comes from environment variables (see README), so no secrets live in the repo.
val releaseKeystore: String? = System.getenv("BADBODA_KEYSTORE")

// TMDB read token for online movie / episode info: GitHub secret TMDB_TOKEN, or tmdb.token in
// ~/.gradle/gradle.properties for local builds. It can also be pasted in the app's settings.
val tmdbToken: String = System.getenv("TMDB_TOKEN")?.takeIf { it.isNotBlank() }
    ?: (findProperty("tmdb.token") as String?) ?: ""

// OpenSubtitles API key for online subtitles: GitHub secret OPENSUBTITLES_KEY, or
// opensubtitles.key in ~/.gradle/gradle.properties. It can also be pasted in the app's settings.
val openSubtitlesKey: String = System.getenv("OPENSUBTITLES_KEY")?.takeIf { it.isNotBlank() }
    ?: (findProperty("opensubtitles.key") as String?) ?: ""

android {
    namespace = "com.badboda.iptv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.badboda.iptv"
        minSdk = 26
        targetSdk = 35
        versionCode = 51
        versionName = "1.26.0"
        buildConfigField("String", "TMDB_TOKEN", "\"$tmdbToken\"")
        buildConfigField("String", "OPENSUBTITLES_KEY", "\"$openSubtitlesKey\"")
        buildConfigField("boolean", "SYNC_ENABLED", syncEnabled.toString())
        // In-app updates come from this repo's GitHub Releases (sideloaded builds only).
        buildConfigField("String", "UPDATE_REPO", "\"ahmedmelaik/badboda-iptv-releases\"")
        buildConfigField("boolean", "SELF_UPDATE", "false")
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("BADBODA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("BADBODA_KEY_ALIAS")
                keyPassword = System.getenv("BADBODA_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
        }
        // The APK people install themselves (GitHub releases, in-app updates): optimized like the
        // Play build (R8, no debugging overhead, Compose baseline profiles), but with the same
        // package name and key as the old debug APK, so it installs over it.
        create("sideload") {
            initWith(getByName("release"))
            applicationIdSuffix = ".debug"
            matchingFallbacks += listOf("release")
            signingConfig = if (releaseKeystore != null) signingConfigs.getByName("release")
            else signingConfigs.getByName("debug")
            buildConfigField("boolean", "SELF_UPDATE", "true")
        }
        debug {
            applicationIdSuffix = ".debug"
            // Same key for every build, so a new APK installs over the old one (in-app updates).
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
            buildConfigField("boolean", "SELF_UPDATE", "true")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    sourceSets {
        getByName("sideload") {
            manifest.srcFile("src/debug/AndroidManifest.xml")
            assets.srcDirs("src/debug/assets")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.ui)
    // FFmpeg audio decoder (AC3 / E-AC3 / DTS / TrueHD) for phones without hardware support.
    implementation(libs.media3.ffmpeg.decoder)

    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil.compose)

    // Google Cast ("Open on TV")
    implementation(libs.play.services.cast)
    implementation(libs.androidx.mediarouter)
    implementation(libs.androidx.appcompat)

    // Android TV home screen "Play Next" row
    implementation(libs.androidx.tvprovider)
    implementation(libs.androidx.work)

    // Sync of favorites, watch progress and subscriptions between devices
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.crashlytics)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play)
    implementation(libs.googleid)
    implementation(libs.kotlinx.coroutines.play.services)
}
