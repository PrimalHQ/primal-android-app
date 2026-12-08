package net.primal.android.settings.translation

import net.primal.android.translation.TranslationProviderMode

interface TranslationSettingsContract {

    data class UiState(
        val targetLanguage: String = "",
        val autoTranslate: Boolean = false,
        val providerMode: TranslationProviderMode = TranslationProviderMode.Auto,
        val onDeviceAvailable: Boolean = false,
        val providerUrl: String = "",
        val providerApiKey: String = "",
        val providerUrlError: Boolean = false,
        val testState: TestState = TestState.Idle,
        val cacheCleared: Boolean = false,
    )

    sealed interface TestState {
        data object Idle : TestState
        data object Running : TestState
        data class Success(val sampleTranslation: String) : TestState
        data object Failed : TestState
    }

    sealed class UiEvent {
        data class UpdateTargetLanguage(val languageTag: String) : UiEvent()
        data class UpdateAutoTranslate(val enabled: Boolean) : UiEvent()
        data class UpdateProviderMode(val mode: TranslationProviderMode) : UiEvent()
        data class UpdateProviderUrl(val url: String) : UiEvent()
        data class UpdateProviderApiKey(val apiKey: String) : UiEvent()
        data object SaveProvider : UiEvent()
        data object UsePublicInstance : UiEvent()
        data object TestProvider : UiEvent()
        data object ClearCache : UiEvent()
    }
}
