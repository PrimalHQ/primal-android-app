package net.primal.android.translation

import net.primal.android.user.domain.ContentDisplaySettings

/**
 * Which providers may translate notes, in which order. Persisted as
 * [storageValue] in [ContentDisplaySettings].
 */
enum class TranslationProviderMode(val storageValue: String) {
    /** On-device translation first, configured server as fallback. */
    Auto("auto"),

    /** Only the user-configured LibreTranslate-compatible server. */
    LibreOnly("libre_only"),
    ;

    companion object {
        fun fromStorage(value: String): TranslationProviderMode =
            entries.firstOrNull { it.storageValue == value } ?: Auto
    }
}

/**
 * User preferences for note translation, persisted locally per account as
 * part of [ContentDisplaySettings]. Nothing here is synced or shared: the
 * provider endpoint and API key stay on the device.
 */
data class TranslationPreferences(
    /** BCP-47 tag, or empty to follow the device language. */
    val targetLanguage: String = "",
    val autoTranslate: Boolean = false,
    /** LibreTranslate-compatible base URL; empty means no fallback server is set up. */
    val providerUrl: String = "",
    val providerApiKey: String = "",
    val providerMode: TranslationProviderMode = TranslationProviderMode.Auto,
) {
    val isLibreConfigured: Boolean
        get() = providerUrl.isNotBlank()

    fun resolveTargetLanguage(): String =
        normalizeLanguage(targetLanguage.ifBlank { deviceLanguageTag() }).full
}

fun ContentDisplaySettings.asTranslationPreferences(): TranslationPreferences =
    TranslationPreferences(
        targetLanguage = translationTargetLanguage,
        autoTranslate = translationAutoTranslate,
        providerUrl = translationProviderUrl,
        providerApiKey = translationProviderApiKey,
        providerMode = TranslationProviderMode.fromStorage(translationProviderMode),
    )
