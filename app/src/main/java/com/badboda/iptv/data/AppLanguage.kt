package com.badboda.iptv.data

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * The app's own language, picked in Settings ("" = the device's language).
 * Android 13+: kept by the system (per-app language, also shown in the system settings).
 * Older Android: saved here and applied to every screen through [wrap].
 */
object AppLanguage {
    /** Languages the app is translated into, by code, with their own names. */
    val choices: List<Pair<String, String>> = listOf(
        "en" to "English",
        "ar" to "العربية",
        "fr" to "Français",
        "es" to "Español",
        "tr" to "Türkçe",
        "de" to "Deutsch",
    )

    private fun prefs(context: Context) = context.getSharedPreferences("app_language", Context.MODE_PRIVATE)

    /** The chosen language code, or "" for the device's language. */
    fun current(context: Context): String =
        if (Build.VERSION.SDK_INT >= 33) {
            val list = context.getSystemService(LocaleManager::class.java)?.applicationLocales
            if (list == null || list.isEmpty) "" else list[0].language
        } else {
            prefs(context).getString("lang", "").orEmpty()
        }

    fun set(activity: Activity, code: String) {
        if (code == current(activity)) return
        if (Build.VERSION.SDK_INT >= 33) {
            // The system restarts the screens in the new language.
            activity.getSystemService(LocaleManager::class.java)?.applicationLocales =
                if (code.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(code)
        } else {
            prefs(activity).edit().putString("lang", code).commit()
            val locale = if (code.isEmpty()) Resources_systemLocale() else Locale.forLanguageTag(code)
            Locale.setDefault(locale)
            // The app-wide resources (notifications, background work) follow too.
            val app = activity.applicationContext
            val config = Configuration(app.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            @Suppress("DEPRECATION")
            app.resources.updateConfiguration(config, app.resources.displayMetrics)
            activity.recreate()
        }
    }

    /** Android 12 and older: [base] with the chosen language (unchanged when it follows the device). */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val code = prefs(base).getString("lang", "").orEmpty()
        if (code.isEmpty()) return base
        val locale = Locale.forLanguageTag(code)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
        return base.createConfigurationContext(config)
    }

    @Suppress("FunctionName")
    private fun Resources_systemLocale(): Locale =
        android.content.res.Resources.getSystem().configuration.locales[0] ?: Locale.getDefault()

    /** The language in use right now (chosen or the device's), e.g. for TMDB texts. */
    fun effective(): String = Locale.getDefault().language
}
