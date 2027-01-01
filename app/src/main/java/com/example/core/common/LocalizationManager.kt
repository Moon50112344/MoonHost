package com.example.core.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.LayoutDirection

@Immutable
data class AppLanguage(
    val code: String,
    val englishName: String,
    val nativeName: String,
    val isRtl: Boolean = false
)

/**
 * Ambient active app language code provided at the root of MainActivity so every composable
 * recomposes instantly the moment the user picks a new language.
 */
val LocalAppLanguage = staticCompositionLocalOf { "en" }

@Composable
fun tr(key: String): String = LocalizationManager.string(LocalAppLanguage.current, key)

@Composable
fun tr(key: String, vararg args: Any): String {
    val template = LocalizationManager.string(LocalAppLanguage.current, key)
    return try {
        String.format(template, *args)
    } catch (_: Exception) {
        template
    }
}

/**
 * Expandable localization system with 13 full world languages, native names, RTL support,
 * and automatic English fallback so zero missing keys ever surface in UI.
 */
object LocalizationManager {
    val supportedLanguages: List<AppLanguage> = listOf(
        AppLanguage("en", "English", "English", isRtl = false),
        AppLanguage("vi", "Vietnamese", "Tiếng Việt", isRtl = false),
        AppLanguage("es", "Spanish", "Español", isRtl = false),
        AppLanguage("ja", "Japanese", "日本語", isRtl = false),
        AppLanguage("zh-Hans", "Chinese (Simplified)", "简体中文", isRtl = false),
        AppLanguage("zh-Hant", "Chinese (Traditional)", "繁體中文", isRtl = false),
        AppLanguage("ko", "Korean", "한국어", isRtl = false),
        AppLanguage("fr", "French", "Français", isRtl = false),
        AppLanguage("de", "German", "Deutsch", isRtl = false),
        AppLanguage("pt", "Portuguese", "Português", isRtl = false),
        AppLanguage("ar", "Arabic", "العربية", isRtl = true),
        AppLanguage("hi", "Hindi", "हिन्दी", isRtl = false),
        AppLanguage("ru", "Russian", "Русский", isRtl = false)
    )

    val expandableCatalog: List<AppLanguage> = listOf(
        AppLanguage("id", "Indonesian", "Bahasa Indonesia"),
        AppLanguage("th", "Thai", "ไทย"),
        AppLanguage("tr", "Turkish", "Türkçe"),
        AppLanguage("it", "Italian", "Italiano"),
        AppLanguage("nl", "Dutch", "Nederlands"),
        AppLanguage("pl", "Polish", "Polski"),
        AppLanguage("uk", "Ukrainian", "Українська"),
        AppLanguage("he", "Hebrew", "עברית", isRtl = true),
        AppLanguage("fa", "Persian", "فارسی", isRtl = true),
        AppLanguage("ur", "Urdu", "اردو", isRtl = true),
        AppLanguage("sv", "Swedish", "Svenska"),
        AppLanguage("tl", "Filipino", "Tagalog"),
        AppLanguage("ms", "Malay", "Bahasa Melayu"),
        AppLanguage("bn", "Bengali", "বাংলা")
    )

    val allLanguages: List<AppLanguage> = supportedLanguages + expandableCatalog

    private val dynamicPacks = mutableMapOf<String, Map<String, String>>()

    fun registerLanguagePack(code: String, translations: Map<String, String>) {
        dynamicPacks[code.lowercase()] = translations
    }

    fun languageForCode(code: String): AppLanguage =
        allLanguages.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: supportedLanguages.first()

    fun layoutDirectionFor(code: String): LayoutDirection =
        if (languageForCode(code).isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    fun string(code: String, key: String): String {
        val pack = dynamicPacks[code.lowercase()] ?: TranslationCatalog.bundleFor(code)
        return pack[key] ?: TranslationCatalog.ENGLISH[key] ?: key.replace('_', ' ')
    }
}
