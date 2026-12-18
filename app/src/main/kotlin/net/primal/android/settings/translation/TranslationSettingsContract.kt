package net.primal.android.settings.translation

interface TranslationSettingsContract {

    data class UiState(
        val instanceUrl: String = "https://libretranslate.com",
        val targetLanguage: String = "en",
        val apiKeyConfigured: Boolean = false,
    )

    sealed class UiEvent {
        data class UpdateInstanceUrl(val url: String) : UiEvent()
        data class UpdateTargetLanguage(val language: String) : UiEvent()
        data class UpdateApiKey(val key: String) : UiEvent()
    }
}
