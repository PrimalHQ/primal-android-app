package net.primal.android.translation

import java.util.Locale

data class NormalizedLanguage(val full: String, val base: String)

fun normalizeLanguage(tag: String): NormalizedLanguage {
    val cleaned = tag.trim().replace('_', '-')
    if (cleaned.isEmpty()) return NormalizedLanguage(full = "en", base = "en")

    val locale = Locale.forLanguageTag(cleaned)
    val language = locale.language.lowercase(Locale.ROOT)
    return if (language.isEmpty()) {
        val base = cleaned.substringBefore('-').lowercase(Locale.ROOT).ifEmpty { "en" }
        NormalizedLanguage(full = base, base = base)
    } else {
        NormalizedLanguage(full = locale.toLanguageTag(), base = language)
    }
}

fun languageDisplayName(tag: String, inLanguage: String = Locale.getDefault().toLanguageTag()): String {
    val locale = Locale.forLanguageTag(tag)
    val displayLocale = Locale.forLanguageTag(inLanguage)
    val name = locale.getDisplayLanguage(displayLocale)
    return name.ifEmpty { tag }
}

fun deviceLanguageTag(): String = Locale.getDefault().toLanguageTag()

/**
 * Languages offered in the translation settings picker. Values are BCP-47
 * tags; the LibreTranslate provider maps them to ISO 639-1 where needed.
 */
val translationLanguages: List<Pair<String, String>> = listOf(
    "en" to "English",
    "es" to "Español",
    "pt" to "Português",
    "de" to "Deutsch",
    "fr" to "Français",
    "it" to "Italiano",
    "nl" to "Nederlands",
    "pl" to "Polski",
    "ru" to "Русский",
    "uk" to "Українська",
    "tr" to "Türkçe",
    "ar" to "العربية",
    "fa" to "فارسی",
    "hi" to "हिन्दी",
    "id" to "Bahasa Indonesia",
    "vi" to "Tiếng Việt",
    "th" to "ไทย",
    "ja" to "日本語",
    "ko" to "한국어",
    "zh-CN" to "简体中文",
    "zh-TW" to "繁體中文",
    "sv" to "Svenska",
    "fi" to "Suomi",
    "cs" to "Čeština",
    "el" to "Ελληνικά",
    "he" to "עברית",
)
