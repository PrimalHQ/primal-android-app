package net.primal.android.translation

import net.primal.android.user.domain.ContentDisplaySettings

/**
 * User preferences for note translation, persisted locally per account as
 * part of [ContentDisplaySettings]. Nothing here is synced or shared: the
 * provider endpoint and API key stay on the device.
 */
data class TranslationPreferences(
    /** BCP-47 tag, or empty to follow the device language. */
    val targetLanguage: String = "",
    val autoTranslate: Boolean = false,
    /** LibreTranslate-compatible base URL; empty means translation is not set up. */
    val providerUrl: String = "",
    val providerApiKey: String = "",
) {
    val isProviderConfigured: Boolean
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
    )
