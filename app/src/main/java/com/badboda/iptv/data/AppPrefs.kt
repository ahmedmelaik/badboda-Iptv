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

    private fun prefs(context: Context) = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    /** Read by the UI, so changing it restyles the app at once. */
    val themeMode = mutableStateOf(THEME_SYSTEM)

    fun load(context: Context) {
        themeMode.value = prefs(context).getString("theme", THEME_SYSTEM) ?: THEME_SYSTEM
        effects.value = prefs(context).getString("effects", EFFECTS_AUTO) ?: EFFECTS_AUTO
    }

    fun setThemeMode(context: Context, mode: String) {
        themeMode.value = mode
        prefs(context).edit().putString("theme", mode).apply()
    }

    // Effects: shadows / glow and grow-on-focus animations. "auto" = light on TVs, full elsewhere.
    const val EFFECTS_AUTO = "auto"
    const val EFFECTS_FULL = "full"
    const val EFFECTS_LIGHT = "light"

    val effects = mutableStateOf(EFFECTS_AUTO)

    fun setEffects(context: Context, mode: String) {
        effects.value = mode
        prefs(context).edit().putString("effects", mode).apply()
    }

    fun onboarded(context: Context): Boolean = prefs(context).getBoolean("onboarded", false)
    fun setOnboarded(context: Context) = prefs(context).edit().putBoolean("onboarded", true).apply()
}
