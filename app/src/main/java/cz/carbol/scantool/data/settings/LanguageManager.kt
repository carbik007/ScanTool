package cz.carbol.scantool.data.settings

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object LanguageManager {
    private const val PREFS = "scantool_locale"
    private const val KEY = "language"

    fun wrap(base: Context): Context {
        val language = runCatching {
            AppLanguage.valueOf(base.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, AppLanguage.SYSTEM.name).orEmpty())
        }.getOrDefault(AppLanguage.SYSTEM)
        val locale = language.locale ?: return base
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun persist(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, language.name).apply()
    }
}

val AppLanguage.locale: Locale?
    get() = when (this) {
        AppLanguage.SYSTEM -> null
        AppLanguage.CZECH -> Locale("cs", "CZ")
        AppLanguage.SLOVAK -> Locale("sk", "SK")
        AppLanguage.POLISH -> Locale("pl", "PL")
        AppLanguage.GERMAN -> Locale.GERMAN
        AppLanguage.ENGLISH -> Locale.ENGLISH
        AppLanguage.SPANISH -> Locale("es", "ES")
        AppLanguage.FRENCH -> Locale.FRENCH
    }
