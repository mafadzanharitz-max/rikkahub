package me.rerere.rikkahub.utils

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

enum class AppLanguage(val preferenceValue: String, val localeTag: String?) {
    SYSTEM("system", null),
    INDONESIAN("id", "id"),
    ENGLISH("en", "en"),
}

object AppLocale {
    private const val PREFERENCES = "app_language"
    private const val KEY_LANGUAGE = "language"

    fun get(context: Context): AppLanguage {
        val value = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, AppLanguage.SYSTEM.preferenceValue)
        return AppLanguage.entries.firstOrNull { it.preferenceValue == value } ?: AppLanguage.SYSTEM
    }

    fun set(context: Context, language: AppLanguage): Boolean =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.preferenceValue)
            .commit()

    fun wrap(context: Context): Context {
        val tag = get(context).localeTag ?: return context
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLocales(LocaleList(locale))
        return ContextWrapper(context.createConfigurationContext(configuration))
    }
}
