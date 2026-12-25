package com.badboda.iptv.data

import com.badboda.iptv.BuildConfig

/**
 * Crash reports (Firebase Crashlytics, on only in builds with Firebase). Crashes are sent by
 * themselves; this adds the problems that don't crash the app but matter, such as a channel or
 * movie that would not play, with what kind of video it was.
 */
object CrashReports {
    private fun crashlytics() =
        if (!BuildConfig.SYNC_ENABLED) null
        else runCatching { com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance() }.getOrNull()

    /** Device facts that help read every report (TV or phone, app language). */
    fun setContext(tv: Boolean, language: String) {
        crashlytics()?.apply {
            setCustomKey("tv", tv)
            setCustomKey("app_language", language.ifBlank { "system" })
        }
    }

    /** Playback that failed for good (after the retries). No stream address or account is sent. */
    fun playbackFailed(error: Throwable, live: Boolean, video: String?, audio: String?) {
        crashlytics()?.apply {
            setCustomKey("playback_live", live)
            setCustomKey("playback_video", video ?: "?")
            setCustomKey("playback_audio", audio ?: "?")
            recordException(error)
        }
    }

    /** Something worth knowing that is not an exception (e.g. no picture after a refresh-rate switch). */
    fun note(message: String) {
        crashlytics()?.recordException(IllegalStateException(message))
    }
}
