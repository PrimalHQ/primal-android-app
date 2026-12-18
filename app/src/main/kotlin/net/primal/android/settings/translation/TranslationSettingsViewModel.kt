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
import net.primal.android.settings.translation.TranslationSettingsContract.UiEvent
import net.primal.android.settings.translation.TranslationSettingsContract.UiState

@HiltViewModel
class TranslationSettingsViewModel @Inject constructor() : ViewModel() {

    private val _uiState = MutableStateFlow(UiState())
    val uiState = _uiState.asStateFlow()

    private fun setState(reducer: UiState.() -> UiState) = viewModelScope.launch { _uiState.update(reducer) }

    private val events = MutableSharedFlow<UiEvent>()
    fun setEvent(event: UiEvent) = viewModelScope.launch { events.emit(event) }

    init {
        viewModelScope.launch {
            events.collect {
                when (it) {
                    is UiEvent.UpdateInstanceUrl -> setState { copy(instanceUrl = it.url) }
                    is UiEvent.UpdateTargetLanguage -> setState { copy(targetLanguage = it.language) }
                    is UiEvent.UpdateApiKey -> setState { copy(apiKeyConfigured = it.key.isNotBlank()) }
                }
            }
        }
    }
}
