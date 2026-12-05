package com.badboda.iptv.data

import android.content.Context
import androidx.compose.runtime.mutableStateOf

/** Small app-wide settings: day / night look, and whether the intro pages were seen. */
object AppPrefs {
    const val THEME_SYSTEM = "system"
    const val THEME_LIGHT = "light"
    const val THEME_DARK = "dark"

    private fun prefs(context: Context) = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    /** Read by the UI, so changing it restyles the app at once. */
    val themeMode = mutableStateOf(THEME_SYSTEM)

    fun load(context: Context) {
        themeMode.value = prefs(context).getString("theme", THEME_SYSTEM) ?: THEME_SYSTEM
    }

    fun setThemeMode(context: Context, mode: String) {
        themeMode.value = mode
        prefs(context).edit().putString("theme", mode).apply()
    }

    fun onboarded(context: Context): Boolean = prefs(context).getBoolean("onboarded", false)
    fun setOnboarded(context: Context) = prefs(context).edit().putBoolean("onboarded", true).apply()
}
