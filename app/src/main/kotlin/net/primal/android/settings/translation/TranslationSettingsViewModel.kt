package net.primal.android.settings.translation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import net.primal.android.settings.translation.TranslationSettingsContract.TestState
import net.primal.android.settings.translation.TranslationSettingsContract.UiEvent
import net.primal.android.settings.translation.TranslationSettingsContract.UiState
import net.primal.android.translation.LibreTranslateProvider
import net.primal.android.translation.NoteTranslationRepository
import net.primal.android.translation.TranslationPreferences
import net.primal.android.translation.TranslationProviderMode
import net.primal.android.translation.asTranslationPreferences
import net.primal.android.user.accounts.active.ActiveAccountStore
import net.primal.android.user.repository.UserRepository
import net.primal.core.utils.onFailure
import net.primal.core.utils.onSuccess

@HiltViewModel
class TranslationSettingsViewModel @Inject constructor(
    private val userRepository: UserRepository,
    private val activeAccountStore: ActiveAccountStore,
    private val translationRepository: NoteTranslationRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(UiState())
    val uiState = _uiState.asStateFlow()
    private fun setState(reducer: UiState.() -> UiState) = viewModelScope.launch { _uiState.update(reducer) }

    private val events = MutableSharedFlow<UiEvent>()
    fun setEvent(event: UiEvent) = viewModelScope.launch { events.emit(event) }

    init {
        observeEvents()
        observeUserAccount()
        observeOnDeviceAvailability()
    }

    private fun observeEvents() {
        viewModelScope.launch {
            events.collect {
                when (it) {
                    is UiEvent.UpdateTargetLanguage -> handleTargetLanguageUpdate(it)
                    is UiEvent.UpdateAutoTranslate -> handleAutoTranslateUpdate(it)
                    is UiEvent.UpdateProviderMode -> handleProviderModeUpdate(it)
                    is UiEvent.UpdateProviderUrl -> setState {
                        copy(providerUrl = it.url, providerUrlError = false, testState = TestState.Idle)
                    }
                    is UiEvent.UpdateProviderApiKey -> setState {
                        copy(providerApiKey = it.apiKey, testState = TestState.Idle)
                    }
                    UiEvent.SaveProvider -> handleSaveProvider()
                    UiEvent.UsePublicInstance -> setState {
                        copy(providerUrl = PUBLIC_INSTANCE_URL, providerUrlError = false, testState = TestState.Idle)
                    }
                    UiEvent.TestProvider -> handleTestProvider()
                    UiEvent.ClearCache -> handleClearCache()
                }
            }
        }
    }

    private fun observeUserAccount() =
        viewModelScope.launch {
            activeAccountStore.activeUserAccount.collect {
                val preferences = it.contentDisplaySettings.asTranslationPreferences()
                setState {
                    copy(
                        targetLanguage = preferences.targetLanguage,
                        autoTranslate = preferences.autoTranslate,
                        providerMode = preferences.providerMode,
                        // Keep in-progress edits; only seed fields once.
                        providerUrl = providerUrl.ifEmpty { preferences.providerUrl },
                        providerApiKey = providerApiKey.ifEmpty { preferences.providerApiKey },
                    )
                }
            }
        }

    private fun handleTargetLanguageUpdate(event: UiEvent.UpdateTargetLanguage) {
        setState { copy(targetLanguage = event.languageTag) }
        viewModelScope.launch {
            userRepository.updateContentDisplaySettings(userId = activeAccountStore.activeUserId()) {
                copy(translationTargetLanguage = event.languageTag)
            }
        }
    }

    private fun handleAutoTranslateUpdate(event: UiEvent.UpdateAutoTranslate) {
        setState { copy(autoTranslate = event.enabled) }
        viewModelScope.launch {
            userRepository.updateContentDisplaySettings(userId = activeAccountStore.activeUserId()) {
                copy(translationAutoTranslate = event.enabled)
            }
        }
    }

    private fun observeOnDeviceAvailability() =
        viewModelScope.launch {
            val available = translationRepository.isOnDeviceTranslationSupported()
            setState { copy(onDeviceAvailable = available) }
        }

    private fun handleProviderModeUpdate(event: UiEvent.UpdateProviderMode) {
        setState { copy(providerMode = event.mode, testState = TestState.Idle) }
        viewModelScope.launch {
            userRepository.updateContentDisplaySettings(userId = activeAccountStore.activeUserId()) {
                copy(translationProviderMode = event.mode.storageValue)
            }
        }
    }

    private fun handleSaveProvider() {
        val state = _uiState.value
        val url = LibreTranslateProvider.normalizeLibreEndpoint(state.providerUrl)
        if (url.isNotEmpty() && !LibreTranslateProvider.isValidLibreEndpoint(url)) {
            setState { copy(providerUrlError = true) }
            return
        }
        setState { copy(providerUrl = url, providerUrlError = false) }
        viewModelScope.launch {
            userRepository.updateContentDisplaySettings(userId = activeAccountStore.activeUserId()) {
                copy(
                    translationProviderUrl = url,
                    translationProviderApiKey = state.providerApiKey.trim(),
                )
            }
        }
    }

    private fun handleTestProvider() {
        val state = _uiState.value
        val url = LibreTranslateProvider.normalizeLibreEndpoint(state.providerUrl)
        val urlInvalid = url.isNotEmpty() && !LibreTranslateProvider.isValidLibreEndpoint(url)
        val serverRequired = state.providerMode == TranslationProviderMode.LibreOnly && url.isEmpty()
        if (urlInvalid || serverRequired) {
            setState { copy(providerUrlError = true, testState = TestState.Failed) }
            return
        }
        setState { copy(testState = TestState.Running) }
        viewModelScope.launch {
            val preferences = TranslationPreferences(
                targetLanguage = state.targetLanguage,
                autoTranslate = state.autoTranslate,
                providerUrl = url,
                providerApiKey = state.providerApiKey.trim(),
                providerMode = state.providerMode,
            )
            translationRepository.testProvider(preferences)
                .onSuccess { sample -> setState { copy(testState = TestState.Success(sample)) } }
                .onFailure { setState { copy(testState = TestState.Failed) } }
        }
    }

    private fun handleClearCache() {
        translationRepository.clearCache()
        setState { copy(cacheCleared = true) }
    }

    companion object {
        const val PUBLIC_INSTANCE_URL = "https://libretranslate.com"
    }
}
