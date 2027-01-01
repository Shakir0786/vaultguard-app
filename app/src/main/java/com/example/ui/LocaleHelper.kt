package com.example.ui

import android.content.Context
import android.content.res.Configuration
import android.text.TextUtils
import android.view.View
import androidx.compose.ui.unit.LayoutDirection
import java.util.Locale

data class AppLanguageOption(
    val tag: String,
    val nativeName: String,
    val englishName: String
)

object LocaleHelper {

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

    fun resolveLocale(languageTag: String): Locale {
        if (languageTag.isBlank()) return Locale.getDefault()
        return Locale.forLanguageTag(languageTag)
    }

    fun wrapContext(base: Context, languageTag: String): Context {
        if (languageTag.isBlank()) return base
        val locale = resolveLocale(languageTag)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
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
