package com.badboda.iptv.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/** Small app-wide settings: day / night look, and whether the intro pages were seen. */
object AppPrefs {
    const val THEME_SYSTEM = "system"
    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"
    /** Dark with a true-black background (OLED screens). */
    const val THEME_AMOLED = "amoled"
    /** "Dusk": dark slate-green with a peach accent, serif titles and full-bleed pictures on phones. */
    const val THEME_DUSK = "dusk"

    private fun prefs(context: Context) = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    /** Read by the UI, so changing it restyles the app at once. */
    val themeMode = mutableStateOf(THEME_SYSTEM)

    fun load(context: Context) {
        themeMode.value = prefs(context).getString("theme", THEME_SYSTEM) ?: THEME_SYSTEM
        effects.value = prefs(context).getString("effects", EFFECTS_AUTO) ?: EFFECTS_AUTO
        tvHome.value = prefs(context).getString("tv_home", HOME_CLASSIC) ?: HOME_CLASSIC
    }

    fun setThemeMode(context: Context, mode: String) {
        themeMode.value = mode
        prefs(context).edit().putString("theme", mode).apply()
    }

    // Effects: shadows / glow and grow-on-focus animations. "auto" = light on TVs, full elsewhere.
    const val EFFECTS_AUTO = "auto"
    const val EFFECTS_FULL = "full"
    const val EFFECTS_LIGHT = "light"

    /** TV home look: the section posters ("classic"), a big film backdrop ("cinematic") or "glass". */
    const val HOME_CLASSIC = "classic"
    const val HOME_CINEMATIC = "cinematic"
    const val HOME_GLASS = "glass"
    val tvHome = mutableStateOf(HOME_CLASSIC)
    fun setTvHome(context: Context, style: String) {
        tvHome.value = style
        prefs(context).edit().putString("tv_home", style).apply()
    }

    val effects = mutableStateOf(EFFECTS_AUTO)

    fun setEffects(context: Context, mode: String) {
        effects.value = mode
        prefs(context).edit().putString("effects", mode).apply()
    }

    /** TV: switch the screen's refresh rate to the video's frame rate (on by default on TVs). */
    // Off unless switched on: on some TVs / boxes the picture goes black (sound only) after the
    // screen changes its refresh rate. [tv] is kept for callers; it no longer turns it on.
    @Suppress("UNUSED_PARAMETER")
    fun matchFrameRate(context: Context, tv: Boolean): Boolean = prefs(context).getBoolean("match_fps2", false)
    fun setMatchFrameRate(context: Context, on: Boolean) = prefs(context).edit().putBoolean("match_fps2", on).apply()

    /** Opening Live plays the last channel watched at once. */
    fun openLastChannel(context: Context): Boolean = prefs(context).getBoolean("open_last_channel", false)
    fun setOpenLastChannel(context: Context, on: Boolean) = prefs(context).edit().putBoolean("open_last_channel", on).apply()

    /** The player's stream info box (resolution, codec, speed) stays on. */
    fun streamInfo(context: Context): Boolean = prefs(context).getBoolean("stream_info", false)
    fun setStreamInfo(context: Context, on: Boolean) = prefs(context).edit().putBoolean("stream_info", on).apply()

    fun onboarded(context: Context): Boolean = prefs(context).getBoolean("onboarded", false)
    fun setOnboarded(context: Context) = prefs(context).edit().putBoolean("onboarded", true).apply()
}
