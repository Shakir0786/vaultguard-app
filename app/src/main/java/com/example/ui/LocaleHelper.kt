package com.example.ui

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import android.text.TextUtils
import android.view.View
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.edit
import java.util.Locale

data class AppLanguageOption(
    val tag: String,
    val nativeName: String,
    val englishName: String
)

object LocaleHelper {

    private const val PREFS_NAME = "vaultguard_locale_prefs"
    private const val KEY_LANGUAGE_TAG = "language_tag"
    private val systemDefaultLocale: Locale = Locale.getDefault()

    val supportedLanguages: List<AppLanguageOption> = listOf(
        AppLanguageOption(tag = "", nativeName = "System Default", englishName = "Follow device language"),
        AppLanguageOption(tag = "en", nativeName = "English", englishName = "English"),
        AppLanguageOption(tag = "hi", nativeName = "हिन्दी", englishName = "Hindi"),
        AppLanguageOption(tag = "ar", nativeName = "العربية", englishName = "Arabic"),
        AppLanguageOption(tag = "bn", nativeName = "বাংলা", englishName = "Bengali"),
        AppLanguageOption(tag = "zh-CN", nativeName = "简体中文", englishName = "Chinese (Simplified)"),
        AppLanguageOption(tag = "fr", nativeName = "Français", englishName = "French"),
        AppLanguageOption(tag = "de", nativeName = "Deutsch", englishName = "German"),
        AppLanguageOption(tag = "id", nativeName = "Bahasa Indonesia", englishName = "Indonesian"),
        AppLanguageOption(tag = "it", nativeName = "Italiano", englishName = "Italian"),
        AppLanguageOption(tag = "ja", nativeName = "日本語", englishName = "Japanese"),
        AppLanguageOption(tag = "ko", nativeName = "한국어", englishName = "Korean"),
        AppLanguageOption(tag = "pt", nativeName = "Português", englishName = "Portuguese"),
        AppLanguageOption(tag = "ru", nativeName = "Русский", englishName = "Russian"),
        AppLanguageOption(tag = "es", nativeName = "Español", englishName = "Spanish"),
        AppLanguageOption(tag = "tr", nativeName = "Türkçe", englishName = "Turkish"),
        AppLanguageOption(tag = "ur", nativeName = "اردو", englishName = "Urdu")
    )

    fun hasSavedLanguagePreference(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .contains(KEY_LANGUAGE_TAG)
    }

    fun getSavedLanguageTag(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE_TAG, "")
            .orEmpty()
    }

    fun saveLanguageTagSync(context: Context, languageTag: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit(commit = true) {
                putString(KEY_LANGUAGE_TAG, languageTag)
            }
    }

    fun resolveLocale(languageTag: String): Locale {
        if (languageTag.isBlank()) return systemDefaultLocale
        return Locale.forLanguageTag(languageTag)
    }

    fun applyDefaultLocale(languageTag: String): Locale {
        val locale = resolveLocale(languageTag)
        Locale.setDefault(locale)
        return locale
    }

    fun buildOverrideConfiguration(languageTag: String): Configuration {
        val locale = applyDefaultLocale(languageTag)
        return Configuration().apply {
            fontScale = 0f
            setLocale(locale)
            setLocales(LocaleList(locale))
            setLayoutDirection(locale)
        }
    }

    fun buildLocalizedConfiguration(base: Context, languageTag: String): Configuration {
        val locale = applyDefaultLocale(languageTag)
        return Configuration(base.resources.configuration).apply {
            setLocale(locale)
            setLocales(LocaleList(locale))
            setLayoutDirection(locale)
        }
    }

    fun wrapContext(base: Context, languageTag: String): Context {
        if (languageTag.isBlank()) {
            applyDefaultLocale("")
            return base
        }
        val config = buildLocalizedConfiguration(base, languageTag)
        return base.createConfigurationContext(config)
    }

    fun layoutDirectionFor(languageTag: String): LayoutDirection {
        val locale = resolveLocale(languageTag)
        return if (TextUtils.getLayoutDirectionFromLocale(locale) == View.LAYOUT_DIRECTION_RTL) {
            LayoutDirection.Rtl
        } else {
            LayoutDirection.Ltr
        }
    }

    fun optionFor(tag: String): AppLanguageOption {
        return supportedLanguages.firstOrNull { it.tag.equals(tag, ignoreCase = true) }
            ?: supportedLanguages.first()
    }
}
