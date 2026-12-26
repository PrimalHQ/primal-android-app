package net.primal.android.notes.translation

import java.util.Locale

object TranslationLanguages {

    const val DEVICE_DEFAULT = ""

    val supportedLanguageTags: List<String> = listOf(
        "en", "es", "pt", "fr", "de", "it", "nl", "pl", "ru", "uk",
        "tr", "ar", "hi", "bn", "ja", "ko", "zh-CN", "zh-TW", "vi",
        "id", "th", "sv", "cs", "ro", "el", "he", "fa", "fi", "da",
        "no", "hu", "sw",
    )

    fun normalize(languageTag: String): String {
        val lower = languageTag.trim().replace('_', '-').lowercase(Locale.ROOT)
        return when {
            lower.isEmpty() -> "en"
            lower.startsWith("zh-tw") || lower.startsWith("zh-hk") || lower.startsWith("zh-hant") -> "zh-TW"
            lower == "zh" || lower.startsWith("zh-cn") || lower.startsWith("zh-hans") -> "zh-CN"
            lower == "in" -> "id"
            lower == "iw" -> "he"
            else -> lower.substringBefore('-').ifBlank { "en" }
        }
    }

    fun deviceLanguage(locale: Locale = Locale.getDefault()): String {
        val tag = locale.toLanguageTag().ifBlank { locale.language }
        return normalize(tag)
    }

    fun resolveTarget(preferredLanguage: String, locale: Locale = Locale.getDefault()): String {
        val preferred = preferredLanguage.trim()
        return if (preferred.isEmpty()) deviceLanguage(locale) else normalize(preferred)
    }

    fun displayName(languageTag: String, displayLocale: Locale = Locale.getDefault()): String {
        val normalized = normalize(languageTag)
        val locale = Locale.forLanguageTag(normalized)
        val name = locale.getDisplayLanguage(displayLocale)
        return name.ifBlank { normalized }.replaceFirstChar { char ->
            if (char.isLowerCase()) char.titlecase(displayLocale) else char.toString()
        }
    }

    fun sameLanguage(first: String?, second: String?): Boolean {
        if (first.isNullOrBlank() || second.isNullOrBlank()) return false
        return normalize(first).substringBefore('-') == normalize(second).substringBefore('-')
    }
}
