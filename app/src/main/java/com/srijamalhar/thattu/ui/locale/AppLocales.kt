package com.srijamalhar.thattu.ui.locale

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * Switches the app's language without touching the phone's.
 *
 * Android 13 and later keep a per-app language themselves (it also shows under the phone's
 * Settings, App languages, thanks to res/xml/locales_config.xml), so we hand the choice to
 * LocaleManager and the system restarts the screen. Older phones get the same effect from a
 * saved preference applied in [wrap], which MainActivity calls from attachBaseContext.
 */
object AppLocales {
    private const val PREFS = "app_language"
    private const val KEY = "tag"

    fun current(context: Context): AppLanguage = AppLanguage.resolve(chosenTag(context), systemTags())

    fun set(activity: Activity, language: AppLanguage) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(language.tag)
        } else {
            prefs(activity).edit().putString(KEY, language.tag).apply()
            activity.recreate()
        }
    }

    /** Applies the saved language on Android 12 and older; a no-op where the system does it. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val language = AppLanguage.fromTag(prefs(base).getString(KEY, null)) ?: return base
        val locale = Locale.forLanguageTag(language.tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(locale))
        return base.createConfigurationContext(config)
    }

    private fun chosenTag(context: Context): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags().ifEmpty { null }
        } else {
            prefs(context).getString(KEY, null)
        }

    private fun systemTags(): List<String> {
        val list = Resources.getSystem().configuration.locales
        return (0 until list.size()).map { list[it].toLanguageTag() }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
